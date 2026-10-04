package com.B0cka.solver.client;

import java.util.List;

/**
 * Клиент к Ollama Vision API для расшифровки изображений формул.
 * Принимает байты изображения, возвращает расшифрованный текст (LaTeX).
 */
public interface OllamaVisionClient {

    /**
     * Отправляет изображение в VL-модель и возвращает расшифрованный текст.
     *
     * @param imageBytes байты изображения (PNG)
     * @param prompt     системный/пользовательский промпт
     * @return расшифрованный текст (обычно LaTeX), или {@code null} при ошибке
     */
    String transcribe(byte[] imageBytes, String prompt);
}