package com.B0cka.serviceInterfase;

/**
 * Хранилище скачанных картинок заданий ФИПИ.
 *
 * TODO ЗАГЛУШКА: дефолтная реализация LocalDiskFipiImageStorage пишет на диск
 *  и отдаёт URL вида {public-base-url}/{fileName} — раздачу этой папки нужно
 *  подключить самим (location в nginx или spring static resources).
 *  Для продакшена сюда напрашивается реализация под S3/CDN — интерфейс
 *  менять не придётся.
 */
public interface FipiImageStorage {

    /**
     * Сохраняет картинку и возвращает публичный URL, по которому её увидит фронт.
     *
     * @param fileName    имя файла (детерминированное, от хэша исходного URL —
     *                    повторный парсинг перезапишет тот же файл, дублей не будет)
     * @param data        байты картинки
     * @param contentType MIME-тип (image/png, image/gif, ...)
     */
    String store(String fileName, byte[] data, String contentType);
}