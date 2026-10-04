package com.B0cka.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Картинка задания. i-й элемент списка images соответствует маркеру [РИС i+1]
 * в поле formulation.
 *
 * Прямые ссылки на ege.fipi.ru с чужого фронта, скорее всего, не откроются
 * (DDoS-Guard), поэтому парсер скачивает картинки через живую Selenium-сессию
 * и подменяет url на локальную копию. sourceUrl всегда хранит оригинал.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FipiTaskImageDto {

    /** Рабочий URL: локальная копия, если зеркалирование удалось, иначе = sourceUrl */
    private String url;

    /** Исходный абсолютный URL на ege.fipi.ru */
    private String sourceUrl;

    /** Реальные размеры в пикселях (naturalWidth/naturalHeight), 0 = неизвестно */
    private int width;
    private int height;

    /** FORMULA — строчная формула, FIGURE — чертёж/график (обязателен к показу) */
    private FipiImageKind kind;

    /** true — картинка скачана и лежит в нашем хранилище */
    private boolean mirrored;

    private int position;
}

