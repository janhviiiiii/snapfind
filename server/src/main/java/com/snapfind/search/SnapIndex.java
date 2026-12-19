package com.snapfind.search;

import com.snapfind.common.KeptOpen;
import com.snapfind.snap.Kind;
import com.snapfind.snap.Snap;
import com.snapfind.store.Place;
import com.snapfind.understand.Question;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.util.*;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.en.EnglishAnalyzer;
import org.apache.lucene.analysis.miscellaneous.PerFieldAnalyzerWrapper;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.*;
import org.apache.lucene.index.*;
import org.apache.lucene.queries.mlt.MoreLikeThis;
import org.apache.lucene.search.*;
import org.apache.lucene.store.FSDirectory;
import org.springframework.stereotype.Component;

/**
 * The search engine, built on Apache Lucene. Each library has an index of its own.
 * "text" is stemmed ("payments" finds "payment"); "plain" keeps words as written, for part-words and typos.
 */
@Component
public class SnapIndex {
    /** Goes up when the index holds something new, so older ones get rebuilt. */
    private static final String FORMAT = "2";

    public record Hits(List<String> ids, long total, Map<Kind, Integer> kinds) {}

    private final Analyzer analyzer = new PerFieldAnalyzerWrapper(new EnglishAnalyzer(),
            Map.of("plain", new StandardAnalyzer(), "label", new StandardAnalyzer()));
    private final Place place;
    private final KeptOpen<One> open = new KeptOpen<>(40, 10 * 60_000, this::open);

    SnapIndex(Place place) {
        this.place = place;
    }

    /** One person's index, in their own folder. */
    private record One(FSDirectory directory, IndexWriter writer, SearcherManager searchers) implements AutoCloseable {
        synchronized void save() throws IOException {
            writer.commit();
            searchers.maybeRefreshBlocking();
        }

        @Override
        public void close() throws IOException {
            searchers.close();
            writer.close();
            directory.close();
        }
    }

    private One open(String owner) throws IOException {
        FSDirectory directory = FSDirectory.open(place.index(owner));
        IndexWriter writer = new IndexWriter(directory, new IndexWriterConfig(analyzer));
        return new One(directory, writer, new SearcherManager(writer, null));
    }

    public void put(Snap s) throws IOException {
        putAll(s.owner, List.of(s));
    }

    public synchronized void putAll(String owner, Collection<Snap> snaps) throws IOException {
        if (snaps.isEmpty()) return;
        open.use(owner, one -> {
            for (Snap s : snaps) {
                if (!owner.equals(s.owner)) throw new IllegalArgumentException("That belongs in another library");
                one.writer.updateDocument(new Term("id", s.id), document(s));
            }
            one.save();
            return null;
        });
    }

    public synchronized void remove(String owner, String id) throws IOException {
        open.use(owner, one -> {
            one.writer.deleteDocuments(new Term("id", id));
            one.save();
            return null;
        });
    }

    public boolean outdated(String owner) {
        return open.use(owner, one -> {
            var saved = one.writer.getLiveCommitData();
            if (saved != null) for (var e : saved) if (e.getKey().equals("format")) return !e.getValue().equals(FORMAT);
            return true;
        });
    }

    public synchronized void clear(String owner) throws IOException {
        open.use(owner, one -> {
            one.writer.deleteAll();
            one.save();
            return null;
        });
    }

    /** Call once every snap is back in. */
    public synchronized void markCurrent(String owner) throws IOException {
        open.use(owner, one -> {
            one.writer.setLiveCommitData(Map.of("format", FORMAT).entrySet());
            one.save();
            return null;
        });
    }

    public int size(String owner) {
        return open.use(owner, one -> one.writer.getDocStats().numDocs);
    }

    /** Call before deleting a library, since its files can't be deleted while they're open. */
    public synchronized void close(String owner) {
        open.drop(owner);
    }

    private static Document document(Snap s) {
        Document d = new Document();
        d.add(new StringField("id", s.id, Field.Store.YES));
        d.add(new StringField("owner", s.owner, Field.Store.NO));
        d.add(new TextField("text", s.text, Field.Store.NO));
        d.add(new TextField("plain", s.text, Field.Store.NO));
        d.add(new TextField("label", s.name.replaceAll("[._-]", " ") + " " + String.join(" ", s.tags) + " " + s.note, Field.Store.NO));
        for (String tag : s.tags) d.add(new StringField("tag", tag, Field.Store.NO));
        d.add(new StringField("kind", s.kind.name(), Field.Store.NO));
        d.add(new StringField("starred", String.valueOf(s.starred), Field.Store.NO));
        d.add(new StringField("trashed", String.valueOf(s.trashed), Field.Store.NO));
        if (s.amount != null) d.add(new DoublePoint("amount", s.amount.doubleValue()));
        d.add(new LongPoint("day", s.day().toEpochDay()));
        d.add(new IntPoint("month", s.day().getMonthValue()));
        d.add(new NumericDocValuesField("taken", s.takenAt.toEpochMilli()));
        return d;
    }

    public Hits search(String owner, Question q, Kind kind, String tag, boolean starred, boolean trashed, int limit) throws IOException {
        var base = new BooleanQuery.Builder();
        if (q.words().isEmpty()) base.add(new MatchAllDocsQuery(), BooleanClause.Occur.MUST);
        else {
            var words = new BooleanQuery.Builder();
            for (String w : q.words()) words.add(word(w), BooleanClause.Occur.SHOULD);
            // Short searches must match every word. Longer ones may miss a few.
            int n = q.words().size();
            words.setMinimumNumberShouldMatch(n <= 2 ? n : (int) Math.ceil(n * 0.7));
            base.add(words.build(), BooleanClause.Occur.MUST);
        }
        filter(base, new TermQuery(new Term("owner", Objects.requireNonNull(owner))));
        filter(base, new TermQuery(new Term("trashed", String.valueOf(trashed))));
        if (q.minAmount() != null || q.maxAmount() != null)
            filter(base, DoublePoint.newRangeQuery("amount", q.minAmount() == null ? 0 : q.minAmount(),
                    q.maxAmount() == null ? Double.MAX_VALUE : q.maxAmount()));
        if (q.from() != null) filter(base, LongPoint.newRangeQuery("day", q.from().toEpochDay(), q.to().toEpochDay()));
        if (q.month() != null) filter(base, IntPoint.newExactQuery("month", q.month()));
        if (starred || q.starred()) filter(base, new TermQuery(new Term("starred", "true")));
        if (tag != null && !tag.isBlank()) filter(base, new TermQuery(new Term("tag", tag)));

        return open.use(owner, one -> find(one.searchers, base, q, kind, limit));
    }

    private static Hits find(SearcherManager searchers, BooleanQuery.Builder base, Question q, Kind kind, int limit) throws IOException {
        IndexSearcher searcher = searchers.acquire();
        try {
            Kind wanted = kind != null ? kind : q.kind();
            Map<Kind, Integer> counts = new EnumMap<>(Kind.class);
            Query everyKind = base.build();
            for (Kind k : Kind.values()) {
                int n = searcher.count(withKind(everyKind, k));
                if (n > 0) counts.put(k, n);
            }
            Query query = wanted == null ? everyKind : withKind(everyKind, wanted);
            SortField newest = new SortField("taken", SortField.Type.LONG, true);
            Sort sort = q.words().isEmpty() ? new Sort(newest) : new Sort(SortField.FIELD_SCORE, newest);
            return new Hits(ids(searcher, searcher.search(query, limit, sort)), searcher.count(query), counts);
        } finally {
            searchers.release(searcher);
        }
    }

    private static Query withKind(Query q, Kind k) {
        return new BooleanQuery.Builder().add(q, BooleanClause.Occur.MUST)
                .add(new TermQuery(new Term("kind", k.name())), BooleanClause.Occur.FILTER).build();
    }

    private static void filter(BooleanQuery.Builder b, Query q) {
        b.add(q, BooleanClause.Occur.FILTER);
    }

    /** One search word: exact matches count most, then other forms of the word, then part-words and typos. */
    private static Query word(String w) {
        var b = new BooleanQuery.Builder();
        for (String stem : WordMatcher.stems(w)) should(b, new TermQuery(new Term("text", stem)), 3);
        // The index splits "a@b.com" or "spring-boot" into pieces, so look for those pieces in order
        String[] pieces = w.split("[@_-]+");
        if (pieces.length > 1) should(b, new PhraseQuery(1, "plain", pieces), 4);
        for (String field : List.of("plain", "label")) {
            float boost = field.equals("label") ? 2 : 1;
            should(b, new TermQuery(new Term(field, w)), 2 * boost);
            if (w.length() >= 3) should(b, new PrefixQuery(new Term(field, w)), boost);
            // Forgives one wrong letter, because OCR misreads and people mistype
            if (w.length() >= 5) should(b, new FuzzyQuery(new Term(field, w), 1, 1), 0.5f * boost);
        }
        return b.build();
    }

    private static void should(BooleanQuery.Builder b, Query q, float boost) {
        b.add(new BoostQuery(q, boost), BooleanClause.Occur.SHOULD);
    }

    /** Other snaps that share unusual words with this one. */
    public List<String> similar(String owner, Snap s, int limit) throws IOException {
        return open.use(owner, one -> similar(one.searchers, owner, s, limit));
    }

    private List<String> similar(SearcherManager searchers, String owner, Snap s, int limit) throws IOException {
        IndexSearcher searcher = searchers.acquire();
        try {
            MoreLikeThis more = new MoreLikeThis(searcher.getIndexReader());
            more.setAnalyzer(analyzer);
            more.setMinTermFreq(1);
            more.setMinDocFreq(2);
            more.setMinWordLen(4);
            more.setMaxQueryTerms(20);
            // One shared word is usually a coincidence, so ask for at least three
            var shared = new BooleanQuery.Builder().setMinimumNumberShouldMatch(3);
            for (BooleanClause c : ((BooleanQuery) more.like("text", new StringReader(s.text))).clauses()) shared.add(c);
            Query q = new BooleanQuery.Builder()
                    .add(shared.build(), BooleanClause.Occur.MUST)
                    .add(new TermQuery(new Term("owner", Objects.requireNonNull(owner))), BooleanClause.Occur.FILTER)
                    .add(new TermQuery(new Term("trashed", "false")), BooleanClause.Occur.FILTER)
                    .add(new TermQuery(new Term("id", s.id)), BooleanClause.Occur.MUST_NOT).build();
            return ids(searcher, searcher.search(q, limit));
        } finally {
            searchers.release(searcher);
        }
    }

    private static List<String> ids(IndexSearcher searcher, TopDocs found) throws IOException {
        List<String> ids = new ArrayList<>();
        for (ScoreDoc hit : found.scoreDocs) ids.add(searcher.storedFields().document(hit.doc).get("id"));
        return ids;
    }

    @PreDestroy
    void close() {
        open.close();
    }
}
