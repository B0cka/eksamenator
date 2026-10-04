package com.B0cka.serviceInterfase.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

@Slf4j
@Component
public class ImageBackgroundFlattener {

    public record Result(byte[] bytes, String contentType) {}

    /**
     * Заливает прозрачность белым фоном, GIF -> PNG.
     * Если прозрачности нет и это не GIF — возвращает оригинал как есть.
     * Любая ошибка = оригинал, пайплайн не ломаем.
     */
    public Result flatten(byte[] source, String contentType) {
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(source));
            if (src == null) return new Result(source, contentType); // svg/webp — не трогаем

            boolean isGif = contentType != null && contentType.toLowerCase().contains("gif");
            boolean hasAlpha = src.getColorModel().hasAlpha();
            if (!isGif && !hasAlpha) return new Result(source, contentType);

            BufferedImage flat = new BufferedImage(
                    src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = flat.createGraphics();
            try {
                g.setColor(Color.WHITE); // штрихи у ФИПИ чёрные → фон белый
                g.fillRect(0, 0, flat.getWidth(), flat.getHeight());
                g.drawImage(src, 0, 0, null);
            } finally {
                g.dispose();
            }

            // ОПЦИОНАЛЬНО: мелкие формулы визжен читает сильно лучше апскейлом.
            // Не зайдёт — просто удали блок.
            if (flat.getHeight() < 60) {
                BufferedImage big = new BufferedImage(
                        flat.getWidth() * 3, flat.getHeight() * 3, BufferedImage.TYPE_INT_RGB);
                Graphics2D g2 = big.createGraphics();
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.drawImage(flat, 0, 0, big.getWidth(), big.getHeight(), null);
                g2.dispose();
                flat = big;
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(flat, "png", out);
            return new Result(out.toByteArray(), "image/png");
        } catch (Exception e) {
            log.warn("flatten не смог ({}), оставляю оригинал", e.getMessage());
            return new Result(source, contentType);
        }
    }
}