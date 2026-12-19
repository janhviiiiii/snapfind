package com.snapfind.export;

import com.snapfind.library.Library;
import com.snapfind.read.Pictures;
import com.snapfind.snap.Snap;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.graphics.image.*;
import org.springframework.stereotype.Component;

/** Puts several snaps into one PDF, a page each, ready to print or send. */
@Component
public class PdfMaker {
    private static final float MARGIN = 28;
    private final Library library;

    PdfMaker(Library library) {
        this.library = library;
    }

    /** Text files are left out, since they have no picture. */
    public byte[] make(List<Snap> snaps) throws IOException {
        List<PDDocument> sources = new ArrayList<>(); // have to stay open until the new PDF is saved
        try (PDDocument out = new PDDocument(IOUtils.createTempFileOnlyStreamCache())) {
            PDFMergerUtility merger = new PDFMergerUtility();
            for (Snap s : snaps) {
                if (s.contentType.equals("application/pdf")) {
                    PDDocument source = open(s);
                    sources.add(source);
                    merger.appendDocument(out, source);
                } else if (s.contentType.startsWith("image/")) addPicture(out, s);
            }
            if (out.getNumberOfPages() == 0) throw new IllegalArgumentException("Pick at least one picture or PDF");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            out.save(bytes);
            return bytes.toByteArray();
        } finally {
            for (PDDocument d : sources) d.close();
        }
    }

    private PDDocument open(Snap s) throws IOException {
        try {
            return Loader.loadPDF(library.file(s).toFile());
        } catch (InvalidPasswordException e) {
            throw new IllegalArgumentException(s.name + " is locked with a password, so it can't be added");
        }
    }

    private void addPicture(PDDocument out, Snap s) throws IOException {
        BufferedImage raw = Pictures.open(library.file(s));
        BufferedImage img = Pictures.resize(raw, raw.getWidth(), raw.getHeight(), BufferedImage.TYPE_INT_RGB);
        PDImageXObject picture = s.contentType.equals("image/jpeg") ? JPEGFactory.createFromImage(out, img, 0.9f) : LosslessFactory.createFromImage(out, img);
        boolean wide = img.getWidth() > img.getHeight();
        PDRectangle size = wide ? new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()) : PDRectangle.A4;
        float scale = Math.min((size.getWidth() - 2 * MARGIN) / img.getWidth(), (size.getHeight() - 2 * MARGIN) / img.getHeight());
        float w = img.getWidth() * scale, h = img.getHeight() * scale;
        PDPage page = new PDPage(size);
        out.addPage(page);
        try (PDPageContentStream draw = new PDPageContentStream(out, page)) {
            draw.drawImage(picture, (size.getWidth() - w) / 2, (size.getHeight() - h) / 2, w, h);
        }
    }
}
