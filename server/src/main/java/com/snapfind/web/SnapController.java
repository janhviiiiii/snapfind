package com.snapfind.web;

import com.snapfind.add.Importer;
import com.snapfind.common.Amounts;
import com.snapfind.common.Text;
import com.snapfind.config.AppSettings;
import com.snapfind.library.Library;
import com.snapfind.read.Word;
import com.snapfind.search.WordMatcher;
import com.snapfind.snap.Kind;
import com.snapfind.snap.Snap;
import com.snapfind.understand.QuestionParser;
import com.snapfind.web.Views.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Adding, opening, changing and deleting snaps. */
@RestController
@RequestMapping("/api")
class SnapController {
    private final Library library;
    private final QuestionParser parser;
    private final AppSettings settings;
    private final JsonMapper json;

    SnapController(Library library, QuestionParser parser, AppSettings settings, JsonMapper json) {
        this.library = library;
        this.parser = parser;
        this.settings = settings;
        this.json = json;
    }

    @PostMapping("/snaps")
    List<Importer.Added> add(@RequestParam("files") List<MultipartFile> files, @RequestParam(name = "taken", required = false) List<Long> taken) throws IOException {
        List<Importer.Added> out = new ArrayList<>();
        for (int i = 0; i < files.size(); i++)
            out.add(library.add(files.get(i).getOriginalFilename(), files.get(i).getBytes(), takenAt(taken != null && i < taken.size() ? taken.get(i) : null)));
        return out;
    }

    /** The device says when the file was made. Ignore it if that makes no sense. */
    private static Instant takenAt(Long millis) {
        Instant now = Instant.now();
        return millis == null || millis < 0 || millis > now.toEpochMilli() ? now : Instant.ofEpochMilli(millis);
    }

    @PostMapping("/samples")
    void samples() throws IOException {
        library.addSamples();
    }

    @GetMapping("/snaps/{id}")
    Full one(@PathVariable String id, @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") Set<String> ignore) throws IOException {
        Snap s = library.one(id);
        WordMatcher matcher = new WordMatcher(parser.parse(Text.limit(q, 300), LocalDate.now(), ignore).words());
        List<Word> words = json.readValue(s.words, new TypeReference<List<Word>>() {});
        return new Full(Card.of(s), s.text, s.note, s.kindReason, s.size, s.details,
                words.stream().filter(w -> matcher.matches(w.t())).toList(), library.similar(s, 4).stream().map(Card::of).toList());
    }

    @PatchMapping("/snaps/{id}")
    Card change(@PathVariable String id, @RequestBody Map<String, Object> changes) throws IOException {
        Snap s = library.one(id);
        apply(s, changes);
        return Card.of(library.save(s));
    }

    /** Stars, tags or bins several at once. Returns how many it changed. */
    @PostMapping("/snaps/many")
    int changeMany(@RequestBody Many many) throws IOException {
        List<Snap> chosen = library.some(many.ids());
        for (Snap s : chosen) {
            if (many.changes() != null) apply(s, many.changes());
            if (many.addTag() != null && !many.addTag().isBlank() && s.tags.size() < 20) s.tags.add(Text.tag(many.addTag()));
        }
        return library.saveAll(chosen).size();
    }

    private static void apply(Snap s, Map<String, Object> changes) {
        changes.forEach((field, value) -> {
            switch (field) {
                case "name" -> {
                    if (value == null || String.valueOf(value).isBlank()) throw new IllegalArgumentException("A snap needs a name");
                    s.name = Text.limit(String.valueOf(value), 200);
                }
                case "kind" -> {
                    s.kind = kind(String.valueOf(value));
                    s.kindReason = "You chose this.";
                }
                case "note" -> s.note = value == null ? "" : Text.limit(String.valueOf(value), 2000);
                case "amount" -> s.amount = Amounts.check(value);
                case "mentionedDate" -> s.mentionedDate = value == null ? null : day(String.valueOf(value));
                case "starred" -> s.starred = Boolean.TRUE.equals(value);
                case "trashed" -> s.trashed = Boolean.TRUE.equals(value);
                case "sensitive" -> s.sensitive = Boolean.TRUE.equals(value);
                case "tags" -> {
                    s.tags.clear();
                    if (value instanceof List<?> list) list.stream().map(t -> Text.tag(String.valueOf(t))).filter(t -> !t.isEmpty()).limit(20).forEach(s.tags::add);
                }
                default -> throw new IllegalArgumentException("That can't be changed");
            }
        });
    }

    private static Kind kind(String name) {
        for (Kind k : Kind.values()) if (k.name().equals(name)) return k;
        throw new IllegalArgumentException("That isn't a kind of snap");
    }

    private static LocalDate day(String s) {
        try {
            LocalDate day = LocalDate.parse(s);
            if (day.getYear() >= 1900 && day.getYear() <= 2200) return day;
        } catch (DateTimeException e) {
            // falls through to the message below
        }
        throw new IllegalArgumentException("That isn't a real date");
    }

    @PostMapping("/snaps/{id}/retry")
    void retry(@PathVariable String id) {
        library.retry(library.one(id));
    }

    /** Only works on things already in the trash. */
    @DeleteMapping("/snaps/{id}")
    void delete(@PathVariable String id) throws IOException {
        Snap s = library.one(id);
        if (!s.trashed) throw new IllegalArgumentException("Move it to the trash first");
        library.deleteForever(s);
    }

    @GetMapping("/thumbs/{id}")
    ResponseEntity<Resource> thumb(@PathVariable String id) throws IOException {
        return send(library.thumb(library.one(id)), "image/jpeg", null);
    }

    @GetMapping("/files/{id}")
    ResponseEntity<Resource> file(@PathVariable String id, @RequestParam(defaultValue = "false") boolean download) throws IOException {
        Snap s = library.one(id);
        var how = (download ? ContentDisposition.attachment() : ContentDisposition.inline()).filename(s.name, StandardCharsets.UTF_8).build();
        return send(library.file(s), s.contentType.equals("text/plain") ? "text/plain;charset=UTF-8" : s.contentType, how.toString());
    }

    private ResponseEntity<Resource> send(Path path, String type, String disposition) throws IOException {
        if (!Files.exists(path)) return ResponseEntity.notFound().build();
        // With accounts, the browser has to ask every time, so a picture can't be opened after logging out
        CacheControl keep = settings.keepPictures().isZero() ? CacheControl.noCache().cachePrivate() : CacheControl.maxAge(settings.keepPictures()).cachePrivate();
        var res = ResponseEntity.ok().header(HttpHeaders.CONTENT_TYPE, type).cacheControl(keep).lastModified(Files.getLastModifiedTime(path).toInstant());
        if (disposition != null) res.header(HttpHeaders.CONTENT_DISPOSITION, disposition);
        return res.body(new FileSystemResource(path));
    }
}
