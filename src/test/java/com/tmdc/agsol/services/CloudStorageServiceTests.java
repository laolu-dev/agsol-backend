package com.tmdc.agsol.services;

import com.tmdc.agsol.exception.CloudStorageException;
import com.tmdc.agsol.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** The API tests mock this service, so its real calls to Supabase Storage are checked here. */
@RestClientTest(value = CloudStorageService.class, properties = {
        "storage.service.url=https://project.supabase.co",
        "storage.service.key=service-key",
        "storage.service.bucket=geo_files"
})
class CloudStorageServiceTests {
    private static final String OBJECT = "https://project.supabase.co/storage/v1/object/geo_files/farm-boundaries/f/a.geojson";

    @Autowired
    private CloudStorageService storage;

    @Autowired
    private MockRestServiceServer server;

    @Test
    void uploadsWithTheServiceKeyAndWithoutOverwriting() {
        server.expect(requestTo(OBJECT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer service-key"))
                .andExpect(header("x-upsert", "false"))
                .andExpect(header("Content-Type", "application/geo+json"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        String url = storage.upload("{}".getBytes(), "farm-boundaries/f/a.geojson", "application/geo+json");

        assertThat(url).isEqualTo("https://project.supabase.co/storage/v1/object/public/geo_files/farm-boundaries/f/a.geojson");
        server.verify();
    }

    @Test
    void failedUploadIsAStorageError() {
        server.expect(requestTo(OBJECT)).andRespond(withServerError());

        assertThatThrownBy(() -> storage.upload(new byte[1], "farm-boundaries/f/a.geojson", "application/geo+json"))
                .isInstanceOf(CloudStorageException.class);
    }

    @Test
    void downloadsAndReportsMissingFiles() {
        server.expect(requestTo(OBJECT)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("data", MediaType.APPLICATION_OCTET_STREAM));
        assertThat(storage.download("farm-boundaries/f/a.geojson")).isEqualTo("data".getBytes());

        server.reset();
        server.expect(requestTo(OBJECT)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> storage.download("farm-boundaries/f/a.geojson")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void listingReadsEveryPageAndTellsFoldersFromFiles() {
        String list = "https://project.supabase.co/storage/v1/object/list/geo_files";
        StringBuilder fullPage = new StringBuilder("[");
        for (int i = 0; i < 1000; i++) {
            fullPage.append(i == 0 ? "" : ",")
                    .append("{\"name\":\"f").append(i).append("\",\"id\":null}");
        }
        fullPage.append("]");
        server.expect(requestTo(list))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.prefix").value("farm-boundaries"))
                .andExpect(jsonPath("$.offset").value(0))
                .andRespond(withSuccess(fullPage.toString(), MediaType.APPLICATION_JSON));
        server.expect(requestTo(list))
                .andExpect(jsonPath("$.offset").value(1000))
                .andRespond(withSuccess("[{\"name\":\"a.kml\",\"id\":\"x\",\"created_at\":\"2026-11-01T10:00:00.000Z\"}]",
                        MediaType.APPLICATION_JSON));

        List<CloudStorageService.StoredObject> objects = storage.list("farm-boundaries");

        assertThat(objects).hasSize(1001);
        assertThat(objects.getFirst().isFolder()).isTrue();
        assertThat(objects.getLast()).isEqualTo(
                new CloudStorageService.StoredObject("a.kml", Instant.parse("2026-11-01T10:00:00Z")));
        server.verify();
    }

    @Test
    void failedListingIsAStorageError() {
        server.expect(requestTo("https://project.supabase.co/storage/v1/object/list/geo_files"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> storage.list("farm-boundaries")).isInstanceOf(CloudStorageException.class);
    }

    @Test
    void rangedReadReturnsThePartAndTheFileSize() {
        server.expect(requestTo(OBJECT)).andExpect(method(HttpMethod.GET))
                .andExpect(header("Range", "bytes=0-3"))
                .andRespond(withStatus(HttpStatus.PARTIAL_CONTENT)
                        .header("Content-Range", "bytes 0-3/1000")
                        .body("abcd"));

        CloudStorageService.FilePart part = storage.readRange("farm-boundaries/f/a.geojson", 0, 4);
        assertThat(part.bytes()).isEqualTo("abcd".getBytes());
        assertThat(part.fileSize()).isEqualTo(1000);
    }

    @Test
    void rangedReadCopesWithStorageSendingTheWholeFile() {
        server.expect(requestTo(OBJECT)).andRespond(withSuccess("abcdef", MediaType.APPLICATION_OCTET_STREAM));

        CloudStorageService.FilePart part = storage.readRange("farm-boundaries/f/a.geojson", 2, 3);
        assertThat(part.bytes()).isEqualTo("cde".getBytes());
        assertThat(part.fileSize()).isEqualTo(6);
    }

    @Test
    void rangedReadOfAnEmptyOrMissingFile() {
        server.expect(requestTo(OBJECT)).andRespond(withStatus(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE));
        assertThat(storage.readRange("farm-boundaries/f/a.geojson", 0, 4).fileSize()).isZero();

        server.reset();
        server.expect(requestTo(OBJECT)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> storage.readRange("farm-boundaries/f/a.geojson", 0, 4))
                .isInstanceOf(NotFoundException.class);

        server.reset();
        server.expect(requestTo(OBJECT)).andRespond(withStatus(HttpStatus.PARTIAL_CONTENT).body("ab"));
        assertThatThrownBy(() -> storage.readRange("farm-boundaries/f/a.geojson", 0, 4))
                .isInstanceOf(CloudStorageException.class);
    }

    @Test
    void manyFilesAreDeletedInBatchesOfAThousand() {
        List<String> paths = IntStream.range(0, 1500).mapToObj(i -> "farm-boundaries/f/" + i + ".kml").toList();
        server.expect(requestTo("https://project.supabase.co/storage/v1/object/geo_files"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(jsonPath("$.prefixes.length()").value(1000))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://project.supabase.co/storage/v1/object/geo_files"))
                .andExpect(jsonPath("$.prefixes.length()").value(500))
                .andExpect(jsonPath("$.prefixes[0]").value("farm-boundaries/f/1000.kml"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        storage.deleteAll(paths);
        server.verify();

        server.reset();
        server.expect(requestTo("https://project.supabase.co/storage/v1/object/geo_files")).andRespond(withServerError());
        assertThatThrownBy(() -> storage.deleteAll(List.of("x.kml"))).isInstanceOf(CloudStorageException.class);
    }

    @Test
    void deletingAMissingFileIsNotAnError() {
        server.expect(requestTo(OBJECT)).andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThatCode(() -> storage.delete("farm-boundaries/f/a.geojson")).doesNotThrowAnyException();

        server.reset();
        server.expect(requestTo(OBJECT)).andRespond(withServerError());
        assertThatThrownBy(() -> storage.delete("farm-boundaries/f/a.geojson")).isInstanceOf(CloudStorageException.class);
    }

    @Test
    void signedUploadUrlIsMadeAbsolute() {
        server.expect(requestTo("https://project.supabase.co/storage/v1/object/upload/sign/geo_files/farm-boundaries/f/a.geojson"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer service-key"))
                .andRespond(withSuccess("{\"url\":\"/object/upload/sign/geo_files/farm-boundaries/f/a.geojson?token=t\"}",
                        MediaType.APPLICATION_JSON));

        assertThat(storage.createSignedUploadUrl("farm-boundaries/f/a.geojson")).isEqualTo(
                "https://project.supabase.co/storage/v1/object/upload/sign/geo_files/farm-boundaries/f/a.geojson?token=t");
    }

    @Test
    void signedDownloadUrlAsksForTheLifetime() {
        server.expect(requestTo("https://project.supabase.co/storage/v1/object/sign/geo_files/farm-boundaries/f/a.geojson"))
                .andExpect(content().json("{\"expiresIn\":300}"))
                .andRespond(withSuccess("{\"signedURL\":\"/object/sign/geo_files/farm-boundaries/f/a.geojson?token=t\"}",
                        MediaType.APPLICATION_JSON));

        assertThat(storage.createSignedDownloadUrl("farm-boundaries/f/a.geojson", Duration.ofMinutes(5))).isEqualTo(
                "https://project.supabase.co/storage/v1/object/sign/geo_files/farm-boundaries/f/a.geojson?token=t");
    }

    @Test
    void signingFailureIsAStorageError() {
        server.expect(requestTo("https://project.supabase.co/storage/v1/object/sign/geo_files/x.kml"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> storage.createSignedDownloadUrl("x.kml", Duration.ofMinutes(5)))
                .isInstanceOf(CloudStorageException.class);
    }
}
