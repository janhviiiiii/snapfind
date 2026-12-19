package com.snapfind.web;

import com.snapfind.config.AppSettings;
import com.snapfind.export.Backup;
import com.snapfind.export.PdfMaker;
import com.snapfind.library.Library;
import com.snapfind.store.Who;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

/** Taking things with you, and bringing them back. */
@RestController
@RequestMapping("/api")
class ExportController {
    private final AppSettings settings;
    private final Library library;
    private final Who who;
    private final Backup backup;
    private final PdfMaker pdf;
    private final HeavyWork heavy;

    ExportController(AppSettings settings, Library library, Who who, Backup backup, PdfMaker pdf, HeavyWork heavy) {
        this.settings = settings;
        this.library = library;
        this.who = who;
        this.backup = backup;
        this.pdf = pdf;
        this.heavy = heavy;
    }

    @PostMapping(value = "/pdf", produces = "application/pdf")
    byte[] pdf(@RequestBody List<String> ids) throws IOException {
        if (ids.size() > 100) throw new IllegalArgumentException("Pick up to 100 at a time for a PDF");
        return heavy.run(who.owner(), () -> pdf.make(library.some(ids)));
    }

    @GetMapping("/backup")
    void backup(HttpServletResponse res) throws IOException {
        if (settings.demo()) throw new IllegalArgumentException("The demo has nothing to back up");
        heavy.run(who.owner(), () -> {
            res.setContentType("application/zip");
            res.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"snapfind-" + LocalDate.now() + ".zip\"");
            backup.write(res.getOutputStream());
            return null;
        });
    }

    @PostMapping("/restore")
    Backup.Restored restore(InputStream body) throws IOException {
        try {
            return heavy.run(who.owner(), () -> backup.read(body));
        } catch (IllegalArgumentException | IllegalStateException e) {
            body.transferTo(OutputStream.nullOutputStream()); // finish listening, or the browser never sees the reason
            throw e;
        }
    }
}
