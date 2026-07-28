package com.B0cka.serviceInterfase.impl;

import com.B0cka.serviceInterfase.FipiImageStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Дефолтное хранилище: папка на диске.
 *
 * TODO ЗАГЛУШКА: раздачу папки нужно подключить самим — например, в nginx:
 *
 *   location /fipi-images/ {
 *       alias /var/eksamenator/fipi-images/;
 *       expires 30d;
 *   }
 *
 *  и тогда в конфиге приложения:
 *   fipi.images.dir=/var/eksamenator/fipi-images
 *   fipi.images.public-base-url=/fipi-images/
 *
 *  Для S3/CDN — написать другую реализацию FipiImageStorage и пометить её
 *  @Primary (или убрать эту).
 */
@Service
@Slf4j
public class LocalDiskFipiImageStorage implements FipiImageStorage {

    @Value("${fipi.images.dir:fipi-images}")
    private String dir;

    @Value("${fipi.images.public-base-url:/fipi-images/}")
    private String publicBaseUrl;

    @Override
    public String store(String fileName, byte[] data, String contentType) {
        try {
            Path folder = Paths.get(dir);
            Files.createDirectories(folder);
            Files.write(folder.resolve(fileName), data);
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось сохранить картинку " + fileName, e);
        }
        return publicBaseUrl.endsWith("/")
                ? publicBaseUrl + fileName
                : publicBaseUrl + "/" + fileName;
    }
}