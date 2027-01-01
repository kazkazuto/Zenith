package dev.zenith.feature.price;

import com.google.gson.Gson;
import dev.zenith.Zenith;
import dev.zenith.core.ChatPicks;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executor;

/** One account's log. Only immutable records and copied maps cross to the disk thread. */
public final class DropBook {
    static final Gson JSON = new Gson();
    static final int PAGE = 256;
    public record Find(String item, int count, String source, long time, double value, String tier,
                       Double magic, Double roll, long kills, long gap) {}
    public record Target(String source, String item) {}
    public static final class Item {
        public long prior, count, best = -1, worst = -1;
        public double peak;
        public final Set<String> sources = new LinkedHashSet<>();
        public final List<Find> finds = new ArrayList<>();
        public long latest() { return finds.isEmpty() ? 0 : finds.getLast().time; }
    }
    public static final class Run {
        public long last = -1, longest, total, ended;
        public String odds;
        public String average() { return ended == 0 ? "—" : String.valueOf(Math.round((double)total / ended)); }
    }

    public final Map<String,Item> items = new LinkedHashMap<>();
    public final Map<String,Long> kills = new HashMap<>();
    public final Map<Target,Run> runs = new HashMap<>();
    public final Set<Target> pins = new LinkedHashSet<>();
    public final Map<String,List<String>> catalog = new LinkedHashMap<>();
    private final Map<String,Long> prior = new HashMap<>();
    private final List<Find> tail = new ArrayList<>();
    private int page;
    private boolean dirty, additions;
    boolean legacyOwner;
    public int revision;

    public static String name(String raw) { return Tracker.canonical(ChatPicks.dropName(raw)).strip(); }

    public long dry(Target t) {
        Run run = runs.get(t);
        return Math.max(0, kills.getOrDefault(t.source, 0L) - (run == null ? 0 : Math.max(0, run.last)));
    }

    void kill(String source) {
        kills.merge(source, 1L, Long::sum);
        dirty = true;
    }

    void odds(Target t, String value) {
        Run run = runs.computeIfAbsent(t, ignored -> new Run());
        if (!value.equals(run.odds)) { run.odds = value; dirty = true; }
    }

    public void pin(Target t) {
        if (!pins.remove(t)) {
            if (pins.size() >= 4) return;
            pins.add(t);
        }
        dirty = true;
        revision++;
    }

    void importCount(String item, long n) {
        if (n <= 0) return;
        Item state = items.computeIfAbsent(item, ignored -> new Item());
        state.prior += n;
        state.count += n;
        prior.merge(item, n, Long::sum);
        dirty = true;
    }

    Find record(String item, int count, String source, long at, double value, String tier, Double magic, Double roll) {
        long now = kills.getOrDefault(source, -1L);
        Run run = runs.get(new Target(source, item));
        long gap = run == null || run.last < 0 || now <= run.last ? -1 : now - run.last;
        Find f = new Find(item, count, source, at, value, tier, magic, roll, now, gap);
        index(f);
        tail.add(f);
        dirty = additions = true;
        revision++;
        return f;
    }

    private void index(Find f) {
        Item entry = items.computeIfAbsent(f.item, ignored -> new Item());
        entry.count += f.count;
        entry.peak = Math.max(entry.peak, f.value);
        entry.sources.add(f.source);
        entry.finds.add(f);
        if (f.kills < 0) return;
        kills.merge(f.source, f.kills, Math::max);
        Run r = runs.computeIfAbsent(new Target(f.source, f.item), ignored -> new Run());
        r.last = f.kills;
        if (f.gap > 0) {
            r.ended++;
            r.total += f.gap;
            r.longest = Math.max(r.longest, f.gap);
            entry.best = entry.best < 0 ? f.gap : Math.min(entry.best, f.gap);
            entry.worst = Math.max(entry.worst, f.gap);
        }
    }

    private record Rate(Target target, String odds) {}
    private record State(Map<String,Long> kills, Map<String,Long> prior, List<Target> pins, List<Rate> rates) {}

    // Only the current page changes. A damaged line cannot invalidate the rest of the journal.
    void save(Path folder, Executor disk) {
        if (!dirty) return;
        if (additions) {
            while (!tail.isEmpty()) {
                int n = Math.min(PAGE, tail.size());
                List<Find> copy = List.copyOf(tail.subList(0, n));
                Path file = folder.resolve("%08d.jsonl".formatted(page));
                disk.execute(() -> write(file, copy.stream().map(JSON::toJson).collect(java.util.stream.Collectors.joining("\n"))));
                if (n < PAGE) break;
                tail.subList(0, n).clear();
                page++;
            }
        }
        List<Rate> rates = new ArrayList<>();
        runs.forEach((t, r) -> { if (r.odds != null) rates.add(new Rate(t, r.odds)); });
        State state = new State(Map.copyOf(kills), Map.copyOf(prior), List.copyOf(pins), rates);
        disk.execute(() -> write(folder.resolve("state.json"), JSON.toJson(state)));
        dirty = additions = false;
    }

    private static void write(Path file, String body) {
        try {
            Tracker.writeSaved(file, body);
        } catch (IOException e) { Zenith.LOG.error("Could not save {}", file, e); }
    }

    static DropBook load(Path folder, Map<String,Long> legacy) throws IOException {
        DropBook b = new DropBook();
        Files.createDirectories(folder);
        Path file = folder.resolve("state.json");
        boolean exists = Files.exists(file) || Files.exists(folder.resolve("state.json.bak"));
        for (Path path : List.of(file, folder.resolve("state.json.bak"))) {
            if (!Files.exists(path)) continue;
            try {
                State state = JSON.fromJson(Files.readString(path), State.class);
                Map.copyOf(state.kills);
                Map.copyOf(state.prior);
                List.copyOf(state.pins);
                List.copyOf(state.rates);
                state.kills.forEach((s,n) -> { if (n >= 0) b.kills.merge(DropHistory.known(s),n,Long::sum); });
                state.prior.forEach(b::importCount);
                for (Target t : state.pins) if (valid(t) && b.pins.size() < 4) b.pins.add(known(t));
                for (Rate r : state.rates) if (valid(r.target) && r.odds != null) b.odds(known(r.target),r.odds);
                b.dirty = !path.equals(file);
                break;
            } catch (RuntimeException | IOException e) { Zenith.LOG.warn("Unreadable drop state {}", path, e); }
        }
        try (var files = Files.list(folder)) {
            for (Path p : files.filter(f -> f.getFileName().toString().matches("[0-9]{8}\\.jsonl")).sorted().toList()) {
                exists = true;
                b.page = Integer.parseInt(p.getFileName().toString().substring(0,8)) + 1;
                // A torn UTF-8 character at the end must not discard earlier finds.
                try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                        Files.newInputStream(p),java.nio.charset.StandardCharsets.UTF_8))) {
                    for (String line; (line = reader.readLine()) != null; ) readFind(b,line);
                } catch (IOException e) {
                    Zenith.LOG.warn("Unreadable drop journal {}", p, e);
                }
            }
        }
        if (!exists) {
            importLegacy(folder,legacy,b);
        }
        try {
            Path owner=folder.getParent().resolve("legacy-owner");
            b.legacyOwner=Files.exists(owner) && Files.readString(owner).equals(folder.getFileName().toString());
        } catch(IOException e) { Zenith.LOG.warn("Could not check legacy tracker ownership",e); }
        return b;
    }

    private static void readFind(DropBook b, String line) {
        try {
            Find f = JSON.fromJson(line, Find.class);
            if (f != null && f.item != null && f.source != null && f.tier != null && f.count > 0
                    && f.time > 0 && Double.isFinite(f.value)) {
                String source = DropHistory.known(f.source);
                b.index(source.equals(f.source) ? f : new Find(f.item,f.count,source,f.time,f.value,f.tier,f.magic,f.roll,f.kills,f.gap));
            }
        } catch (RuntimeException ignored) { }
    }

    private static void importLegacy(Path folder, Map<String,Long> legacy, DropBook b) throws IOException {
        // The old trackers have no owner or profile field. Claim them once across the instance.
        Path claim = folder.getParent().resolve("legacy-owner");
        if (!Files.exists(claim)) Files.writeString(claim, folder.getFileName().toString(), StandardOpenOption.CREATE_NEW);
        if (Files.readString(claim).equals(folder.getFileName().toString())) legacy.forEach(b::importCount);
        b.dirty = true;
        b.save(folder, Runnable::run);
    }

    private static Target known(Target t) { return new Target(DropHistory.known(t.source), t.item); }

    static boolean valid(Target t) { return t != null && t.item != null && t.source != null; }
}
