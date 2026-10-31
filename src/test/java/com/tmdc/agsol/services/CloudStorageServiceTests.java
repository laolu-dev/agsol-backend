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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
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
