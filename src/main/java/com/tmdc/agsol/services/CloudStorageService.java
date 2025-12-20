package com.tmdc.agsol.services;

import com.tmdc.agsol.exception.CloudStorageException;
import com.tmdc.agsol.exception.NotFoundException;
import com.tmdc.agsol.responses.StorageServiceResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Slf4j
@Service
public class CloudStorageService {
    private final RestTemplate restTemplateBuilder;

    @Value("${storage.service.url}")
    private String supabaseUrl;

    @Value("${storage.service.key}")
    private String serviceKey;

    @Value("${storage.service.bucket}")
    private String bucket;

    public CloudStorageService(RestTemplateBuilder restTemplateBuilder) {
        this.restTemplateBuilder = restTemplateBuilder
                .connectTimeout(Duration.ofSeconds(30))
                .readTimeout(Duration.ofSeconds(60))
                .build();
    }

    /**
     * Upload file using byte array
     */
    public String upload(byte[] fileBytes, String path, String contentType) {
        String url = String.format("%s/storage/v1/object/%s/%s",
                supabaseUrl, bucket, path);

        HttpHeaders headers = createHeaders();
        headers.setContentType(MediaType.parseMediaType(contentType));
        headers.set("x-upsert", "false"); // Don't overwrite existing files

        HttpEntity<byte[]> request = new HttpEntity<>(fileBytes, headers);

        try {
            ResponseEntity<StorageServiceResponse> response = restTemplateBuilder.exchange(
                    url,
                    HttpMethod.POST,
                    request,
                    StorageServiceResponse.class
            );

            if (response.getStatusCode().is2xxSuccessful()) {
                String publicUrl = getPublicUrl(path);
                log.info("Successfully uploaded file to: {}", publicUrl);
                return publicUrl;
            } else {
                throw new CloudStorageException("Upload failed with status: " + response.getStatusCode());
            }
        } catch (HttpClientErrorException | HttpServerErrorException e) {
            log.error("HTTP error during upload: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new CloudStorageException("Failed to upload file: " + e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error during upload to path: {}", path, e);
            throw new CloudStorageException("Failed to upload file: " + e.getMessage());
        }
    }

    /**
     * Download file as byte array
     */
    public byte[] download(String path) {
        String url = String.format("%s/storage/v1/object/%s/%s",
                supabaseUrl, bucket, path);

        HttpHeaders headers = createHeaders();
        HttpEntity<Void> request = new HttpEntity<>(headers);

        try {
            ResponseEntity<byte[]> response = restTemplateBuilder.exchange(
                    url,
                    HttpMethod.GET,
                    request,
                    byte[].class
            );

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                log.info("Successfully downloaded file from: {}", path);
                return response.getBody();
            } else {
                throw new CloudStorageException("Download failed with status: " + response.getStatusCode());
            }
        } catch (HttpClientErrorException.NotFound e) {
            log.error("File not found: {}", path);
            throw new NotFoundException("File not found: " + path);
        } catch (HttpClientErrorException | HttpServerErrorException e) {
            log.error("HTTP error during download: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new CloudStorageException("Failed to download file: " + e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error during download from path: {}", path, e);
            throw new CloudStorageException("Failed to download file: " + e.getMessage());
        }
    }

    /**
     * Delete file from storage
     */
    public void delete(String path) {
        String url = String.format("%s/storage/v1/object/%s/%s",
                supabaseUrl, bucket, path);

        HttpHeaders headers = createHeaders();
        HttpEntity<Void> request = new HttpEntity<>(headers);

        try {
            ResponseEntity<Void> response = restTemplateBuilder.exchange(
                    url,
                    HttpMethod.DELETE,
                    request,
                    Void.class
            );

            if (response.getStatusCode().is2xxSuccessful()) {
                log.info("Successfully deleted file: {}", path);
            } else {
                throw new CloudStorageException("Delete failed with status: " + response.getStatusCode());
            }
        } catch (HttpClientErrorException.NotFound e) {
            log.warn("File not found during delete (may already be deleted): {}", path);
            // Don't throw exception - file is already gone
        } catch (HttpClientErrorException | HttpServerErrorException e) {
            log.error("HTTP error during delete: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new CloudStorageException("Failed to delete file: " + e.getMessage());
        } catch (Exception e) {
            log.error("Unexpected error during delete of path: {}", path, e);
            throw new CloudStorageException("Failed to delete file: " + e.getMessage());
        }
    }


    private HttpHeaders createHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(serviceKey);
        return headers;
    }

    /**
     * Get public URL for a file (if bucket is public)
     */
    public String getPublicUrl(String path) {
        return String.format("%s/storage/v1/object/public/%s/%s",
                supabaseUrl, bucket, path);
    }
}
