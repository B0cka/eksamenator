package com.B0cka.ege.service.impl;

import com.B0cka.common.dto.ImageTransferDto;
import com.B0cka.ege.service.ImageImportService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;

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

            log.debug("Uploaded {} -> {}", key, url);
            return url;
        } catch (Exception e) {
            log.error("❌ Failed to upload {}: {}", key, e.getMessage());
            throw new RuntimeException("S3 upload failed: " + key, e);
        }
    }

    @Override
    public String getPublicUrl(String key) {
        String base = publicUrl.endsWith("/")
                ? publicUrl.substring(0, publicUrl.length() - 1)
                : publicUrl;

        if (base.contains(bucket)) {
            return base + "/" + key;
        }
        return base + "/" + bucket + "/" + key;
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
                log.warn("Skipped image {}: {}", dto.getFileName(), e.getMessage());
            }
        }

        log.info("Imported {}/{} images to S3", count, images.size());
        return count;
    }

    @PostConstruct
    public void initBucket() {
        try {
            try {
                s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            } catch (NoSuchBucketException e) {
                s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
                log.info("✅ Bucket '{}' created", bucket);
            }
            String policy = """
                    {
                        "Version": "2012-10-17",
                        "Statement": [{
                            "Effect": "Allow",
                            "Principal": "*",
                            "Action": ["s3:GetObject"],
                            "Resource": ["arn:aws:s3:::%s/*"]
                        }]
                    }
                    """.formatted(bucket);

            s3Client.putBucketPolicy(PutBucketPolicyRequest.builder()
                    .bucket(bucket)
                    .policy(policy)
                    .build());
            log.info("Bucket '{}' set to public read", bucket);
        } catch (Exception e) {
            log.error("❌ Failed to initialize bucket '{}': {}", bucket, e.getMessage());
        }
    }
}