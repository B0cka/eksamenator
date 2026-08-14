package com.B0cka.solver.component;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import net.sourceforge.tess4j.Tesseract;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
@Slf4j
public class ImageTranscriber {

    @Value("${solver.ocr.datapath:tessdata}")
    private String dataPath;
    @Value("${solver.ocr.lang:eng}")
    private String lang;

    private final Tesseract tesseract = new Tesseract();

    @PostConstruct
    void init() {
        tesseract.setDatapath(dataPath);
        tesseract.setLanguage(lang);
    }

    /** null = не удалось распознать, маркер остаётся как был */
    public synchronized String transcribe(Path file) {
        try {
            BufferedImage src = ImageIO.read(Files.newInputStream(file));
            if (src == null) return null;
            BufferedImage img = prepare(src);
            // 7 = SINGLE_LINE, 8 = SINGLE_WORD
            tesseract.setPageSegMode(img.getWidth() > img.getHeight() * 1.5 ? 7 : 8);
            String text = normalize(tesseract.doOCR(img));
            log.info("OCR {} -> '{}'", file.getFileName(), text);
            return text.isBlank() ? null : text;
        } catch (Exception e) {
            log.warn("OCR failed for {}: {}", file.getFileName(), e.getMessage());
            return null;
        }
    }

    private BufferedImage prepare(BufferedImage src) {
        int scale = src.getHeight() < 60 ? 3 : 2;
        int w = src.getWidth() * scale, h = src.getHeight() * scale;
        BufferedImage up = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = up.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = up.getRGB(x, y);
                int lum = (int) (0.299 * ((rgb >> 16) & 255) + 0.587 * ((rgb >> 8) & 255) + 0.114 * (rgb & 255));
                up.setRGB(x, y, lum < 128 ? 0x000000 : 0xFFFFFF);
            }
        }
        return up;
    }

    private String normalize(String raw) {
        String t = raw.replaceAll("\\s+", " ").trim();
        t = t.replaceAll("(?<=\\d)\\s*[o0](?=\\s*[CС])", "°");  // "36,8 oC" -> "36,8 °C"
        t = t.replaceAll("(?<=\\d)\\s*[Vv](?=\\s*\\d)", "√");    // "3 V2" -> "3√2"
        return t;
    }
}