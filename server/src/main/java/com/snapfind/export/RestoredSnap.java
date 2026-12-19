package com.snapfind.export;

import com.snapfind.common.Amounts;
import com.snapfind.common.Text;
import com.snapfind.read.Word;
import com.snapfind.snap.Kind;
import com.snapfind.snap.Snap;
import com.snapfind.understand.Found.Details;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Makes sure the details of a snap from a backup are ones SnapFind could have written itself. */
@Component
class RestoredSnap {
    private static final int MAX_TEXT = 600_000;
    private static final Instant EARLIEST = Instant.parse("1970-01-01T00:00:00Z");
    private final JsonMapper json;

    RestoredSnap(JsonMapper json) {
        this.json = json;
    }

    /** Also removes the owner, which the library fills in again. */
    Snap check(Snap s) {
        s.owner = null;
        s.name = s.name == null || s.name.isBlank() ? "Untitled" : Text.limit(s.name, 200);
        s.text = s.text == null ? "" : Text.limit(s.text, MAX_TEXT);
        s.note = s.note == null ? "" : Text.limit(s.note, 2000);
        s.kindReason = s.kindReason == null ? null : Text.limit(s.kindReason, 500);
        s.problem = s.problem == null ? null : Text.limit(s.problem, 255);
        s.status = s.status == null ? Snap.Status.WAITING : s.status;
        s.kind = s.kind == null ? Kind.OTHER : s.kind;
        s.width = Math.max(0, s.width);
        s.height = Math.max(0, s.height);
        s.amount = Amounts.check(s.amount);
        if (s.mentionedDate != null && (s.mentionedDate.getYear() < 1900 || s.mentionedDate.getYear() > 2200)) s.mentionedDate = null;
        s.takenAt = sensible(s.takenAt);
        s.addedAt = sensible(s.addedAt);
        TreeSet<String> tags = new TreeSet<>();
        if (s.tags != null) s.tags.stream().filter(Objects::nonNull).map(Text::tag).filter(t -> !t.isEmpty()).limit(20).forEach(tags::add);
        s.tags = tags;
        // These two are passed on to the app as they are, so write them out afresh
        List<Word> words = json.readValue(s.words == null ? "[]" : s.words, new TypeReference<List<Word>>() {});
        s.words = json.writeValueAsString(words.stream().filter(w -> w != null && w.t() != null).toList());
        Details d = json.readValue(s.details == null ? "{}" : s.details, Details.class);
        s.details = json.writeValueAsString(new Details(web(d.links()), text(d.emails()), text(d.phones()), text(d.upi()), text(d.codes())));
        return s;
    }

    private static Instant sensible(Instant t) {
        Instant now = Instant.now();
        return t == null || t.isBefore(EARLIEST) || t.isAfter(now.plus(Duration.ofDays(1))) ? now : t;
    }

    private static List<String> text(List<String> list) {
        return (list == null ? Stream.<String>empty() : list.stream()).filter(Objects::nonNull).limit(50).map(t -> Text.limit(t, 2000)).toList();
    }

    /** A link that runs code instead of opening a page has no business here. */
    private static List<String> web(List<String> links) {
        return text(links).stream().filter(l -> !l.strip().matches("(?is)(javascript|data|vbscript|file|blob)\\s*:.*") && l.chars().noneMatch(Character::isISOControl)).toList();
    }
}
