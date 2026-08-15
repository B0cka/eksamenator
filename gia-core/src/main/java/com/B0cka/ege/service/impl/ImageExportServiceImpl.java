package com.B0cka.ege.service.impl;

import com.B0cka.common.dto.FipiImageKind;
import com.B0cka.common.dto.ImageTransferDto;
import com.B0cka.ege.entity.ImageEntity;
import com.B0cka.ege.repository.ImageRepository;
import com.B0cka.ege.service.ImageExportService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class ImageExportServiceImpl implements ImageExportService {

    private final ImageRepository imageRepository;
    private final EntityManager entityManager;

    @Value("${fipi.images.dir:fipi-images}")
    private String imagesDir;

    @Override
    @Transactional(readOnly = true)
    public List<ImageTransferDto> exportImages(int batchSize) {
        int page = 0;
        log.info("Экспорт FIGURE images: page={}, batchSize={}", page, batchSize);

        Page<ImageEntity> pageResult = imageRepository.findByKind(
                FipiImageKind.FIGURE,
                PageRequest.of(page, batchSize)
        );

        List<ImageEntity> entities = pageResult.getContent();

        log.info("Найдено {} картинок FIGURE на странице {} (всего страниц: {}, всего записей: {})",
                entities.size(), page, pageResult.getTotalPages(), pageResult.getTotalElements());

        return entities.stream()
                .map(this::toTransferDto)
                .filter(Objects::nonNull) // Пропускаем файлы, которые не удалось прочитать
                .toList();
    }

    private ImageTransferDto toTransferDto(ImageEntity entity) {
        entityManager.detach(entity);

        String fileName = extractFileName(entity.getUrl());
        if (fileName.isBlank()) {
            log.warn("Пустое имя файла для ImageEntity id={}", entity.getId());
            return null;
        }

        Path filePath = Paths.get(imagesDir, fileName);

        if (!Files.exists(filePath)) {
            log.warn("Файл не найден на диске (пропускаем): {}", filePath);
            return null;
        }

        try {
            byte[] imageBytes = Files.readAllBytes(filePath);
            String base64 = Base64.getEncoder().encodeToString(imageBytes);

            return ImageTransferDto.builder()
                    .fileName(fileName)
                    .kind(entity.getKind())
                    .position(entity.getPosition())
                    .base64(base64)
                    .build();

        } catch (IOException e) {
            log.error("Ошибка чтения файла {} (пропускаем): {}", filePath, e.getMessage());
            return null;
        }
    }

    private String extractFileName(String url) {
        if (url == null || url.isBlank()) return "";
        int lastSlash = url.lastIndexOf('/');
        return lastSlash >= 0 ? url.substring(lastSlash + 1) : url;
    }
}