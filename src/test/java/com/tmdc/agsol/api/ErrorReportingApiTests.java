package com.tmdc.agsol.api;

import com.tmdc.agsol.exception.CloudStorageException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ErrorReportingApiTests extends ApiTestSupport {

    private String uploadGeoJson(Session ada, UUID farm) throws Exception {
        return read(mvc.perform(multipart("/api/v1/farms/{farmId}/farmer/{farmerId}/boundaries", farm, ada.id())
                        .file(new MockMultipartFile("file", "field.geojson", "application/geo+json",
                                "{\"type\":\"FeatureCollection\",\"features\":[]}".getBytes()))
                        .header("Authorization", ada.bearer()))
                .andExpect(status().isCreated())
                .andReturn()).path("data").path("id").asText();
    }

    private String downloadUrlPath(Session ada, UUID farm, String fileId) {
        return "/api/v1/farms/" + farm + "/farmer/" + ada.id() + "/boundaries/" + fileId + "/download-url";
    }

    @Test
    void failuresTheUserSeesAsA500AreReported() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        UUID farm = createFarm(ada, "North field");
        String fileId = uploadGeoJson(ada, farm);
        when(storageService.createSignedDownloadUrl(anyString(), any()))
                .thenThrow(new IllegalStateException("storage client bug"));

        String path = downloadUrlPath(ada, farm, fileId);
        mvc.perform(get(path).header("Authorization", ada.bearer()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Something went wrong. Please try again."));

        verify(errorReporter).report(any(IllegalStateException.class), eq(path));
    }

    @Test
    void storageOutagesAreReportedToo() throws Exception {
        Session ada = registerAndLogin("ada@example.com");
        UUID farm = createFarm(ada, "North field");
        String fileId = uploadGeoJson(ada, farm);
        when(storageService.createSignedDownloadUrl(anyString(), any()))
                .thenThrow(new CloudStorageException("Failed to create a signed URL"));

        mvc.perform(get(downloadUrlPath(ada, farm, fileId)).header("Authorization", ada.bearer()))
                .andExpect(status().isInternalServerError());

        verify(errorReporter).report(any(CloudStorageException.class), anyString());
    }

    @Test
    void clientErrorsAreNotReported() throws Exception {
        Session ada = registerAndLogin("ada@example.com");

        mvc.perform(get("/api/v1/farms/" + UUID.randomUUID()).header("Authorization", ada.bearer()))
                .andExpect(status().isNotFound());

        verify(errorReporter, never()).report(any(), any());
    }
}
