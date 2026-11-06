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
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
public class CloudStorageService {
    private static final int MAX_PATHS_PER_DELETE = 1000;
    private static final int LIST_PAGE_SIZE = 1000;

    private final RestTemplate restTemplateBuilder;

    @Value("${storage.service.url}")
    private String supabaseUrl;

    @Value("${storage.service.key}")
    private String serviceKey;

    @Value("${storage.service.bucket}")
    private String bucket;

    public CloudStorageService(RestTemplateBuilder restTemplateBuilder) {
        // Calls run on the request thread, so fail fast if storage is unreachable. The read
        // timeout is long enough to pull a 50 MB upload back for checking.
        this.restTemplateBuilder = restTemplateBuilder
                .connectTimeout(Duration.ofSeconds(3))
                .readTimeout(Duration.ofSeconds(30))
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

    /** Part of a stored file, and the whole file's size. */
    public record FilePart(byte[] bytes, long fileSize) {
    }

    /**
     * Reads length bytes of a stored file from the given offset, with an HTTP Range request,
     * so a file can be checked without downloading all of it.
     */
    public FilePart readRange(String path, long from, int length) {
        String url = String.format("%s/storage/v1/object/%s/%s", supabaseUrl, bucket, path);

        HttpHeaders headers = createHeaders();
        headers.set(HttpHeaders.RANGE, "bytes=" + from + "-" + (from + length - 1));

        try {
            ResponseEntity<byte[]> response = restTemplateBuilder.exchange(
                    url, HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
            byte[] body = response.getBody() == null ? new byte[0] : response.getBody();

            if (response.getStatusCode().value() == HttpStatus.PARTIAL_CONTENT.value()) {
                // Content-Range: bytes <first>-<last>/<size>
                String contentRange = response.getHeaders().getFirst(HttpHeaders.CONTENT_RANGE);
                if (contentRange == null || !contentRange.matches("bytes \\d+-\\d+/\\d+")) {
                    throw new CloudStorageException("Storage sent an unusable Content-Range: " + contentRange);
                }
                return new FilePart(body, Long.parseLong(contentRange.substring(contentRange.lastIndexOf('/') + 1)));
            }

            // Storage ignored the range and sent the whole file
            int start = (int) Math.min(from, body.length);
            int end = (int) Math.min(from + length, body.length);
            return new FilePart(Arrays.copyOfRange(body, start, end), body.length);
        } catch (HttpClientErrorException.NotFound e) {
            throw new NotFoundException("File not found: " + path);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE.value()) {
                // Only an empty file has no byte 0
                return new FilePart(new byte[0], 0);
            }
            log.error("HTTP error during ranged read: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new CloudStorageException("Failed to read file: " + e.getMessage());
        } catch (HttpServerErrorException e) {
            log.error("HTTP error during ranged read: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new CloudStorageException("Failed to read file: " + e.getMessage());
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


    /**
     * Deletes many files with one request per 1000 paths (Supabase's limit), instead of one
     * request per file. Paths that don't exist are skipped by storage, not reported.
     */
    public void deleteAll(List<String> paths) {
        String url = String.format("%s/storage/v1/object/%s", supabaseUrl, bucket);

        for (int from = 0; from < paths.size(); from += MAX_PATHS_PER_DELETE) {
            List<String> batch = paths.subList(from, Math.min(from + MAX_PATHS_PER_DELETE, paths.size()));
            HttpHeaders headers = createHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            try {
                restTemplateBuilder.exchange(url, HttpMethod.DELETE,
                        new HttpEntity<>(Map.of("prefixes", batch), headers), Void.class);
                log.info("Deleted {} stored files", batch.size());
            } catch (HttpClientErrorException | HttpServerErrorException e) {
                log.error("HTTP error during bulk delete: {} - {}", e.getStatusCode(), e.getResponseBodyAsString());
                throw new CloudStorageException("Failed to delete files: " + e.getMessage());
            }
        }
    }

    /** An entry in a storage folder: a file, or a subfolder (no creation time). */
    public record StoredObject(String name, Instant createdAt) {
        public boolean isFolder() {
            return createdAt == null;
        }
    }

    /** Lists a folder's direct entries (names relative to the folder), every page of them. */
    public List<StoredObject> list(String folder) {
        String url = String.format("%s/storage/v1/object/list/%s", supabaseUrl, bucket);
        HttpHeaders headers = createHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        List<StoredObject> objects = new ArrayList<>();
        for (int offset = 0; ; offset += LIST_PAGE_SIZE) {
            Map<String, Object> body = Map.of(
                    "prefix", folder,
                    "limit", LIST_PAGE_SIZE,
                    "offset", offset,
                    "sortBy", Map.of("column", "name", "order", "asc"));
            List<?> page;
            try {
                page = restTemplateBuilder.exchange(url, HttpMethod.POST,
                        new HttpEntity<>(body, headers), List.class).getBody();
            } catch (HttpClientErrorException | HttpServerErrorException e) {
                log.error("HTTP error while listing {}: {} - {}", folder, e.getStatusCode(), e.getResponseBodyAsString());
                throw new CloudStorageException("Failed to list files: " + e.getMessage());
            }
            if (page == null) {
                return objects;
            }
            for (Object entry : page) {
                Map<?, ?> item = (Map<?, ?>) entry;
                // Folders have no id and no creation time
                Object createdAt = item.get("id") == null ? null : item.get("created_at");
                objects.add(new StoredObject(String.valueOf(item.get("name")),
                        createdAt == null ? null : Instant.parse(createdAt.toString())));
            }
            if (page.size() < LIST_PAGE_SIZE) {
                return objects;
            }
        }
    }

    /**
     * A URL the browser can PUT the file to directly, so large files never pass through
     * this API (Vercel rejects request bodies over 4.5 MB). Supabase fixes its lifetime at
     * 2 hours and doesn't limit size or type, so the upload is checked afterwards.
     */
    public String createSignedUploadUrl(String path) {
        String url = String.format("%s/storage/v1/object/upload/sign/%s/%s", supabaseUrl, bucket, path);
        return absoluteStorageUrl(postForSignedUrl(url, Map.of()));
    }

    /** A short-lived URL the browser can download the file from directly. Works for private buckets. */
    public String createSignedDownloadUrl(String path, Duration lifetime) {
        String url = String.format("%s/storage/v1/object/sign/%s/%s", supabaseUrl, bucket, path);
        return absoluteStorageUrl(postForSignedUrl(url, Map.of("expiresIn", lifetime.toSeconds())));
    }

    private String postForSignedUrl(String url, Map<String, Object> body) {
        HttpHeaders headers = createHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        try {
            ResponseEntity<Map> response = restTemplateBuilder.exchange(
                    url, HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);

            Map<?, ?> result = response.getBody();
            // Upload signing answers {"url": ...}; download signing {"signedURL": ...}
            Object signed = result == null ? null
                    : result.containsKey("url") ? result.get("url")
                    : result.containsKey("signedURL") ? result.get("signedURL")
                    : result.get("signedUrl");
            if (signed == null) {
                throw new CloudStorageException("Storage returned no signed URL");
            }
            return signed.toString();
        } catch (HttpClientErrorException | HttpServerErrorException e) {
            log.error("HTTP error while signing {}: {} - {}", url, e.getStatusCode(), e.getResponseBodyAsString());
            throw new CloudStorageException("Failed to create a signed URL");
        }
    }

    // Storage returns paths relative to /storage/v1
    private String absoluteStorageUrl(String signed) {
        if (signed.startsWith("http")) {
            return signed;
        }
        return supabaseUrl.replaceAll("/+$", "") + "/storage/v1" + (signed.startsWith("/") ? "" : "/") + signed;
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
