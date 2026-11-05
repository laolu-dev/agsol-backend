package com.tmdc.agsol.api;

import com.tmdc.agsol.services.CloudStorageService;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Requests that race each other. Each instance only has a few database connections, so these
 * also check that nothing waits on email or storage while holding one.
 */
class ConcurrencyApiTests extends ApiTestSupport {
    private static final byte[] GEOJSON = "{\"type\":\"FeatureCollection\",\"features\":[]}"
            .getBytes(StandardCharsets.UTF_8);

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    /** Runs the call on n threads at once and returns every result. */
    private static <T> List<T> inParallel(int n, Callable<T> call) throws Exception {
        ExecutorService threads = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                futures.add(threads.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            start.countDown();

            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            threads.shutdownNow();
        }
    }

    private int activeConnections() {
        return ((HikariDataSource) dataSource).getHikariPoolMXBean().getActiveConnections();
    }

    private String message(MvcResult result) {
        try {
            return read(result).path("message").asText();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String wrongCode(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }

    @Test
    void parallelWrongGuessesAreEachCounted() throws Exception {
        signUpAndConfirm("ada@example.com");
        String code = requestCode("ada@example.com");

        // More parallel requests than the pool has connections: none may stall or fail
        List<MvcResult> guesses = inParallel(10, () -> submitCode("ada@example.com", wrongCode(code)));

        assertThat(guesses).allSatisfy(result -> assertThat(result.getResponse().getStatus()).isEqualTo(400));
        long tooMany = guesses.stream()
                .filter(result -> message(result).startsWith("Too many"))
                .count();
        assertThat(tooMany).isEqualTo(1);

        // The fifth wrong guess used the code up
        assertThat(submitCode("ada@example.com", code).getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void aCodeLogsInOnceEvenWhenSubmittedTwiceAtOnce() throws Exception {
        signUpAndConfirm("ada@example.com");
        String code = requestCode("ada@example.com");

        List<Integer> statuses = inParallel(4, () -> submitCode("ada@example.com", code).getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(200, 400, 400, 400);
    }

    @Test
    void parallelCodeRequestsSendOneEmail() throws Exception {
        signUpAndConfirm("ada@example.com");

        inParallel(5, () -> mvc.perform(post("/api/v1/auth/login/otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", "ada@example.com"))))
                .andReturn().getResponse().getStatus());

        verify(emailService, times(1)).sendOtp(eq("ada@example.com"), anyString(), anyString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM otp_code", Integer.class)).isEqualTo(1);
    }

    @Test
    void parallelSignUpsWithOneEmailCreateOneAccount() throws Exception {
        List<Integer> statuses = inParallel(3, () -> mvc.perform(post("/api/v1/auth/sign-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("firstName", "Ada", "lastName", "Farmer", "email", "ada@example.com"))))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409);
    }

    @Test
    void emailsAreSentWithNoDatabaseConnectionHeld() throws Exception {
        List<Integer> heldWhileSending = new CopyOnWriteArrayList<>();
        doAnswer(call -> heldWhileSending.add(activeConnections()))
                .when(emailService).sendVerificationEmail(anyString(), anyString(), anyString());
        doAnswer(call -> heldWhileSending.add(activeConnections()))
                .when(emailService).sendOtp(anyString(), anyString(), anyString());

        mvc.perform(post("/api/v1/auth/sign-up")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("firstName", "Ada", "lastName", "Farmer", "email", "ada@example.com"))));
        // Unverified: asking for a code sends the verification email again (after the cooldown)
        jdbc.update("UPDATE verification_tokens SET created_at = created_at - interval '1 hour'");
        mvc.perform(post("/api/v1/auth/login/otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", "ada@example.com"))));
        jdbc.update("UPDATE farmer SET email_verified = true, account_enabled = true");
        mvc.perform(post("/api/v1/auth/login/otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("email", "ada@example.com"))));

        assertThat(heldWhileSending).containsExactly(0, 0, 0);
    }

    @Test
    void storageIsCalledWithNoDatabaseConnectionHeld() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        UUID farm = createFarm(ada, "North field");

        List<Integer> heldDuringStorage = new CopyOnWriteArrayList<>();
        when(storageService.upload(any(), anyString(), anyString()))
                .thenAnswer(call -> heldDuringStorage.add(activeConnections()) ? "uploaded" : null);
        doAnswer(call -> heldDuringStorage.add(activeConnections())).when(storageService).deleteAll(anyList());

        MvcResult uploaded = mvc.perform(multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", farm, ada.id())
                        .file(new MockMultipartFile("file", "field.geojson", "application/geo+json", GEOJSON))
                        .header("Authorization", ada.bearer()))
                .andReturn();
        assertThat(uploaded.getResponse().getStatus()).isEqualTo(201);
        String fileId = read(uploaded).path("data").path("id").asText();

        mvc.perform(delete("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/{fileId}", farm, ada.id(), fileId)
                .header("Authorization", ada.bearer()));

        assertThat(heldDuringStorage).containsExactly(0, 0);
    }

    @Test
    void parallelUploadsGiveAFarmOneBoundary() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        UUID farm = createFarm(ada, "North field");

        // Both uploads reach storage before either is recorded
        CyclicBarrier bothUploading = new CyclicBarrier(2);
        when(storageService.upload(any(), anyString(), anyString())).thenAnswer(call -> {
            bothUploading.await(10, TimeUnit.SECONDS);
            return "uploaded";
        });

        List<Integer> statuses = inParallel(2, () -> mvc.perform(
                        multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", farm, ada.id())
                                .file(new MockMultipartFile("file", "field.geojson", "application/geo+json", GEOJSON))
                                .header("Authorization", ada.bearer()))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM farm_boundary_file", Integer.class)).isEqualTo(1);
        // The upload that lost is removed from storage; the one that was recorded is kept
        String recorded = jdbc.queryForObject("SELECT file_path FROM farm_boundary_file", String.class);
        verify(storageService, times(1)).delete(anyString());
        verify(storageService, never()).delete(recorded);
    }

    @Test
    void confirmingOneUploadTwiceAtOnceKeepsTheFile() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        UUID farm = createFarm(ada, "North field");
        String path = "farm-boundaries/" + farm + "/" + UUID.randomUUID() + "_field.geojson";

        // Both confirms have checked the file before either records it
        CyclicBarrier bothChecking = new CyclicBarrier(2);
        when(storageService.readRange(eq(path), anyLong(), anyInt())).thenAnswer(call -> {
            bothChecking.await(10, TimeUnit.SECONDS);
            return new CloudStorageService.FilePart(GEOJSON, GEOJSON.length);
        });

        List<Integer> statuses = inParallel(2, () -> mvc.perform(
                        post("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries/confirm", farm, ada.id())
                                .header("Authorization", ada.bearer())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(Map.of("storagePath", path, "fileName", "field.geojson"))))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM farm_boundary_file", Integer.class)).isEqualTo(1);
        verify(storageService, never()).delete(path);
    }
}
