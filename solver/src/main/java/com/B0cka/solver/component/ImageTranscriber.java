package com.B0cka.solver.component;

import com.B0cka.solver.client.OllamaVisionClient;
import com.B0cka.solver.config.OllamaVisionProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Расшифровка изображений формул через Ollama Vision модель (заменяет Tesseract OCR).
 * Отправляет картинку формулы в VL-модель, получает LaTeX-строку.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ImageTranscriber {

    private final OllamaVisionClient ollamaVisionClient;
    private final OllamaVisionProperties ollamaProperties;

    /**
     * Расшифровывает изображение формулы в LaTeX-строку.
     *
     * @param file путь к файлу изображения (обычно из fipi-images/)
     * @return LaTeX-строка, или {@code null} если не удалось расшифровать
     */
    public String transcribe(Path file) {
        try {
            byte[] imageBytes = Files.readAllBytes(file);
            if (imageBytes.length == 0) {
                log.warn("Empty image file: {}", file);
                return null;
            }

            String prompt = ollamaProperties.getTranscribePrompt();
            String result = ollamaVisionClient.transcribe(imageBytes, prompt);

            if (result != null && !result.isBlank()) {
                log.info("Formula transcribed: {} -> '{}'", file.getFileName(), truncate(result, 100));
                return result;
            }

            log.warn("Failed to transcribe formula: {}", file.getFileName());
            return null;

        } catch (Exception e) {
            log.error("Error transcribing formula {}: {}", file.getFileName(), e.getMessage());
            return null;
        }
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "null";
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }
}