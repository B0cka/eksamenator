package com.B0cka.ege.component.image;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.services.s3.S3Client;
import java.net.URI;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

@Configuration
public class S3StorageService {

    @Value("${silo.server-url}")
    private String serverUrl;
    @Value("${silo.access-key}")
    private String accessKey;
    @Value("${silo.secret-key}")
    private String secretKey;
    @Value("${silo.bucket-name}")
    private String bucketName;

    @Bean
    public S3Client s3Client() {
        S3Client s3Client = S3Client.builder()
                .endpointOverride(URI.create(serverUrl))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(accessKey, secretKey)
                ))
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .build())
                .build();

        if (bucketName != null && !bucketName.isBlank()) {
            try {
                s3Client.headBucket(HeadBucketRequest.builder().bucket(bucketName).build());
                System.out.println("[S3] Бакет '" + bucketName + "' уже существует.");
            } catch (NoSuchBucketException e) {
                s3Client.createBucket(CreateBucketRequest.builder().bucket(bucketName).build());
                System.out.println("[S3] Бакет '" + bucketName + "' успешно создан автоматически.");
            } catch (Exception e) {
                e.printStackTrace();
                throw new IllegalStateException("Ошибка при проверке/создании S3 бакета", e);
            }
        }
        return s3Client;
    }

}
