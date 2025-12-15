package com.tmdc.agsol.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeoFileStorageService {
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${storage.service.url}")
    private String supabaseUrl;

    @Value("${storage.service.key}")
    private String serviceKey;

    @Value("${storage.service.bucket}")
    private String bucket;

    public void upload(byte[] fileBytes, String path, String contentType) {

        String url = supabaseUrl +
                "/storage/v1/object/" +
                bucket + "/" + path;

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(contentType));
        headers.setBearerAuth(serviceKey);

        HttpEntity<byte[]> request = new HttpEntity<>(fileBytes, headers);

        restTemplate.exchange(
                url,
                HttpMethod.POST,
                request,
                String.class
        );
    }
}
