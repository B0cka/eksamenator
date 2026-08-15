package com.B0cka.ege.service.impl;

import com.B0cka.common.dto.ImageTransferDto;
import com.B0cka.ege.component.image.S3StorageService;
import com.B0cka.ege.service.ImageImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.util.Base64;
import java.util.List;
@Service
@Slf4j
@RequiredArgsConstructor
public class ImageImportServiceImpl implements ImageImportService {

    private final S3Client s3Client;

    @Value("${silo.bucket-name}")
    private String bucket;

    @Value("${silo.public-url}")
    private String publicUrl;

    public String uploadImage(String fileName, byte[] fileBytes, String contentType) {
        String key = fileName.toLowerCase();

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(contentType != null ? contentType : "image/png")
                .build();

        try {
            s3Client.putObject(request, RequestBody.fromBytes(fileBytes));

            String baseUrl = publicUrl.endsWith("/")
                    ? publicUrl.substring(0, publicUrl.length() - 1)
                    : publicUrl;
            String url = baseUrl + "/" + bucket + "/" + key;

            log.debug("✅ Uploaded {} -> {}", key, url);
            return url;
        } catch (Exception e) {
            log.error("❌ Failed to upload {}: {}", key, e.getMessage());
            throw new RuntimeException("S3 upload failed: " + key, e);
        }
    }

    @Override
    public int importImagesFromJson(List<ImageTransferDto> images) {
        if (images == null || images.isEmpty()) return 0;

        int count = 0;
        for (ImageTransferDto dto : images) {
            try {
                byte[] bytes = Base64.getDecoder().decode(dto.getBase64().trim());
                uploadImage(dto.getFileName(), bytes, "image/png");
                count++;
            } catch (Exception e) {
                log.warn("⚠️ Skipped image {}: {}", dto.getFileName(), e.getMessage());
            }
        }

        log.info("Imported {}/{} images to S3", count, images.size());
        return count;
    }
}