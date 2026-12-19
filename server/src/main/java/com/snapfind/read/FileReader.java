package com.snapfind.read;

import com.snapfind.config.AppSettings;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.RenderedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.sourceforge.tess4j.ITessAPI.TessPageIteratorLevel;
import net.sourceforge.tess4j.Tesseract;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

/** Turns any supported file into text. Images go through OCR, as do scanned PDFs. */
@Component
public class FileReader {
    private static final int MAX_SCANNED_PAGES = 15;
    private static final int NORMAL_PAGE = 3, SCATTERED_TEXT = 11; // Tesseract layout modes
    private final AppSettings settings;

    public FileReader(AppSettings settings) {
        this.settings = settings;
    }

    public ReadResult read(Path file, String contentType) throws IOException {
        return switch (contentType) {
            case "application/pdf" -> readPdf(file);
            case "text/plain" -> new ReadResult(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), List.of(), null);
            default -> {
                BufferedImage img = Pictures.open(file);
                List<Word> words = new ArrayList<>();
                yield new ReadResult(ocr(img, words), words, img);
            }
        };
    }

    private ReadResult readPdf(Path file) throws IOException {
        try (PDDocument pdf = Loader.loadPDF(file.toFile())) {
            PDFRenderer renderer = new PDFRenderer(pdf);
            BufferedImage cover = pdf.getNumberOfPages() == 0 ? null : draw(pdf, renderer, 0, 130);
            String text = new PDFTextStripper().getText(pdf).strip();
            List<Word> words = new ArrayList<>();
            if (text.length() >= 20) {
                if (cover != null) ocr(cover, words); // only for the highlight positions on page one
                return new ReadResult(text, words, cover);
            }
            StringBuilder scanned = new StringBuilder();
            for (int i = 0; i < Math.min(pdf.getNumberOfPages(), MAX_SCANNED_PAGES); i++) {
                BufferedImage page = draw(pdf, renderer, i, 200);
                scanned.append(ocr(page, i == 0 ? words : new ArrayList<>())).append('\n');
            }
            return new ReadResult(scanned.toString(), words, cover);
        }
    }

    /** Pages can claim to be enormous, so those get drawn smaller. */
    private static BufferedImage draw(PDDocument pdf, PDFRenderer renderer, int page, float dpi) throws IOException {
        var size = pdf.getPage(page).getCropBox();
        double pixels = (double) size.getWidth() * size.getHeight() * (dpi / 72) * (dpi / 72);
        double most = Pictures.MAX_PIXELS / 2.0;
        return renderer.renderImageWithDPI(page, pixels > most ? (float) (dpi * Math.sqrt(most / pixels)) : dpi);
    }

    /** Reads the picture and adds each word's position to {@code words}. */
    private String ocr(BufferedImage picture, List<Word> words) {
        BufferedImage img = Pictures.forReading(picture);
        List<net.sourceforge.tess4j.Word> found = new ArrayList<>(scan(img, NORMAL_PAGE, 25));
        // Headings on coloured bands are often missed. They show up once the picture is inverted.
        for (var extra : scan(Pictures.invert(img), SCATTERED_TEXT, 70))
            if (found.stream().noneMatch(w -> w.getBoundingBox().intersects(extra.getBoundingBox()))) insert(found, extra);

        double w = img.getWidth(), h = img.getHeight();
        StringBuilder text = new StringBuilder();
        Rectangle last = null;
        for (var word : found) {
            String t = word.getText().strip();
            Rectangle b = word.getBoundingBox();
            if (last != null) text.append(sameLine(last, b) ? ' ' : '\n');
            text.append(t);
            last = b;
            words.add(new Word(t, b.x / w, b.y / h, b.width / w, b.height / h));
        }
        return RupeeFix.apply(text.toString());
    }

    private List<net.sourceforge.tess4j.Word> scan(BufferedImage img, int layout, int minConfidence) {
        // A Tesseract object can't be shared between threads, so each call gets its own
        Tesseract tess = new GreyTesseract();
        tess.setDatapath(Path.of(settings.tessdata()).toAbsolutePath().normalize().toString());
        tess.setLanguage(settings.languages());
        tess.setPageSegMode(layout);
        tess.setVariable("user_defined_dpi", "200");
        return tess.getWords(img, TessPageIteratorLevel.RIL_WORD).stream()
                .filter(w -> !w.getText().isBlank() && w.getConfidence() >= minConfidence).toList();
    }

    /**
     * Gives Tesseract the grey pixels directly. Tess4J would convert them with another native library, Leptonica,
     * but the version Linux ships has a different name and won't load.
     */
    private static final class GreyTesseract extends Tesseract {
        @Override
        protected void setImage(RenderedImage image) {
            int w = image.getWidth(), h = image.getHeight();
            byte[] pixels = ((DataBufferByte) ((BufferedImage) image).getRaster().getDataBuffer()).getData();
            ByteBuffer direct = ByteBuffer.allocateDirect(pixels.length).put(pixels).flip();
            getAPI().TessBaseAPISetImage(getHandle(), direct, w, h, 1, w);
        }
    }

    /** Puts a word after the last one on its own line, or before the first one below it. */
    private static void insert(List<net.sourceforge.tess4j.Word> words, net.sourceforge.tess4j.Word extra) {
        Rectangle b = extra.getBoundingBox();
        int at = words.size();
        for (int i = words.size() - 1; i >= 0; i--) {
            Rectangle o = words.get(i).getBoundingBox();
            if (sameLine(o, b) && o.x < b.x) {
                at = i + 1;
                break;
            }
            if (o.y > b.y) at = i;
        }
        words.add(at, extra);
    }

    private static boolean sameLine(Rectangle a, Rectangle b) {
        int overlap = Math.min(a.y + a.height, b.y + b.height) - Math.max(a.y, b.y);
        return overlap * 2 > Math.min(a.height, b.height);
    }
}
