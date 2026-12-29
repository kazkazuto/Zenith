package dev.zenith.feature.price;

import com.google.gson.Gson;
import dev.zenith.Zenith;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** What happened in one stretch of play. Each is its own small file, so a damaged one costs only itself. */
public final class PlaySession {
    static final Gson JSON = new Gson();
    private static final Set<String> TOP_TIERS = Set.of("CRAZY RARE","LEGENDARY","RNGESUS");
    private static final int MISSES = 60;

    public static final class Loot {
        public long count, time;
        public double value, best;
        public String tier = "", source = "";
        public double each() { return best; }
    }
    public record Miss(double points, String source, long time) {}
    public record Drought(String item, String source, long kills, boolean longest) {}
    /** One line of a recap: what it is, its answer, and a quieter note. */
    public record Line(String label, String value, String note) {}

    public long start, end, played, afk;
    public double spent;
    public String name = "";
    public Map<String,Long> kills = new LinkedHashMap<>();
    public Map<String,Loot> drops = new LinkedHashMap<>();
    public Map<String,Long> fastest = new LinkedHashMap<>();
    public Map<String,Miss> misses = new LinkedHashMap<>();
    public Set<String> fresh = new LinkedHashSet<>();
    public Drought drought;
    public Map<String,Double> xp = new LinkedHashMap<>();
    /** The profile's totals when last read; a gain is the difference to the next reading. */
    Map<String,Double> xpTotals = new LinkedHashMap<>();
    String xpProfile = "";

    PlaySession() {}
    PlaySession(long now, String name) { start = end = now; this.name = name; }

    void killed(String boss) { kills.merge(boss,1L,Long::sum); }

    void found(DropBook.Find f, boolean first, long previous) {
        Loot loot = drops.computeIfAbsent(f.item(),k -> new Loot());
        loot.count += f.count();
        double worth = Double.isFinite(f.value()) ? Math.max(0,f.value()) : 0;
        loot.value += worth;
        loot.best = Math.max(loot.best,worth/Math.max(1,f.count()));
        loot.time = f.time();
        loot.source = f.source();
        if (!f.tier().isBlank() && !f.tier().equals("NONE")) loot.tier = f.tier();
        if (first) fresh.add(f.item());
        if (f.gap() > 0 && (drought == null || f.gap() > drought.kills))
            drought = new Drought(f.item(),f.source(),f.gap(),previous > 0 && f.gap() > previous);
    }

    void missed(String item, String source, double points, long at) {
        if (!Double.isFinite(points) || points < 0) return;
        Miss old = misses.get(item);
        if (old != null ? points < old.points : misses.size() < MISSES) misses.put(item,new Miss(points,source,at));
    }

    void timed(String boss, long ms) { if (ms > 0) fastest.merge(boss,ms,Math::min); }

    void skills(String profile, Map<String,Double> totals) {
        if (profile.equals(xpProfile)) totals.forEach((skill,total) -> {
            Double before = xpTotals.get(skill);
            if (before != null && total > before) xp.merge(skill,total-before,Double::sum);
        });
        xpProfile = profile;
        xpTotals = new LinkedHashMap<>(totals);
    }

    /** Time that turned out to be idle moves over, so none is counted twice. */
    void wentAfk(long ms) {
        long moved = Math.clamp(ms,0,played);
        played -= moved;
        afk += moved;
    }

    public long total() { return played+afk; }
    public double earned() { return drops.values().stream().mapToDouble(d -> d.value).sum(); }
    public double profit() { return earned()-spent; }
    /** Coins for each hour really played, or NaN while there is too little to tell. */
    public double hourly() { return played < 60_000 ? Double.NaN : profit()*3_600_000/played; }
    public boolean empty() { return drops.isEmpty() && kills.isEmpty() && xp.isEmpty() && spent == 0; }

    public List<Map.Entry<String,Loot>> notable(double least) {
        return drops.entrySet().stream().filter(d -> d.getValue().best >= least || TOP_TIERS.contains(d.getValue().tier))
            .sorted(Comparator.comparingDouble((Map.Entry<String,Loot> d) -> d.getValue().value).reversed()).toList();
    }
    public Map.Entry<String,Loot> best() {
        return drops.entrySet().stream().filter(d -> d.getValue().best > 0)
            .max(Comparator.comparingDouble(d -> d.getValue().best)).orElse(null);
    }
    public static boolean boss(String source) {
        return source.equals("Orion") || source.equals("The Disturbed")
            || DropTable.all().containsKey("Slayers|"+source) || DropTable.all().containsKey("Bosses|"+source);
    }
    /** Bosses first, each group by count. */
    public List<Map.Entry<String,Long>> ranked() {
        return kills.entrySet().stream().sorted(Comparator.comparing((Map.Entry<String,Long> k) -> !boss(k.getKey()))
            .thenComparing(Map.Entry.comparingByValue(Comparator.reverseOrder()))).toList();
    }
    private static String plain(String boss) { return boss.toLowerCase(Locale.ROOT).replaceAll("[^a-z ]",""); }
    /** Only bosses you got a kill on: a dragon that others beat has a time too. */
    public Map.Entry<String,Long> quickest() {
        return fastest.entrySet().stream().filter(f -> f.getKey().equals("Slayer boss")
                || kills.keySet().stream().anyMatch(k -> plain(k).startsWith(plain(f.getKey()))))
            .min(Map.Entry.comparingByValue()).orElse(null);
    }
    /** The nearest roll for something worth having: near misses on common drops happen all the time. */
    public Map.Entry<String,Miss> closest(double least) {
        return misses.entrySet().stream().filter(m -> Tracker.each(m.getKey()) >= least)
            .min(Comparator.comparingDouble(m -> m.getValue().points)).orElse(null);
    }

    public List<Line> highlights(double least, boolean coins) {
        List<Line> out = new ArrayList<>();
        var top = best();
        if (top != null) out.add(new Line("Best drop",top.getKey(),coins ? PriceMath.coins(top.getValue().best)+" coins" : top.getValue().source));
        var quick = quickest();
        if (quick != null) out.add(new Line("Fastest kill",seconds(quick.getValue()),quick.getKey()));
        var near = closest(least);
        if (near != null) out.add(new Line("Closest miss",near.getKey(),points(near.getValue().points)+" points away"));
        if (drought != null) out.add(new Line("Longest drought ended",drought.item,
            String.format(Locale.US,"%,d",drought.kills)+(drought.kills==1?" kill":" kills")+(drought.longest?" · your longest yet":"")));
        if (!fresh.isEmpty()) out.add(new Line("New in your log",fresh.size()==1 ? fresh.iterator().next() : fresh.size()+" items",
            fresh.size()==1 ? "First find" : String.join(", ",fresh)));
        xp.entrySet().stream().filter(e -> e.getValue() >= 1).sorted(Map.Entry.<String,Double>comparingByValue().reversed()).limit(3)
            .forEach(e -> out.add(new Line(title(e.getKey())+" XP","+"+PriceMath.coins(e.getValue()),"")));
        return out;
    }

    public static String title(String id) {
        return id.isEmpty() ? id : Character.toUpperCase(id.charAt(0))+id.substring(1).replace('_',' ');
    }
    private static String points(double p) {
        return java.math.BigDecimal.valueOf(p).round(new java.math.MathContext(2)).stripTrailingZeros().toPlainString();
    }
    public static String seconds(long ms) {
        double s = ms/1000.0;
        return s < 60 ? String.format(Locale.ROOT,"%.1fs",s) : String.format(Locale.ROOT,"%dm %.1fs",(long)s/60,s%60);
    }
    public static String time(long ms) {
        long s = ms/1000;
        return s >= 3600 ? s/3600+"h "+s/60%60+"m" : s >= 60 ? s/60+"m" : s+"s";
    }
    public static String signed(double coins) { return coins < 0 ? "-"+PriceMath.coins(-coins) : PriceMath.coins(coins); }

    // ---- files ----

    /** Drops anything unreadable inside, so later code can trust every field. False when there is no session left. */
    private boolean repair() {
        if (start <= 0 || end < start || played < 0 || afk < 0) return false;
        if (!Double.isFinite(spent)) spent = 0;
        if (name == null) name = "";
        if (xpProfile == null) xpProfile = "";
        kills = clean(kills); drops = clean(drops); fastest = clean(fastest);
        misses = clean(misses); xp = clean(xp); xpTotals = clean(xpTotals);
        fresh = fresh == null ? new LinkedHashSet<>() : new LinkedHashSet<>(fresh);
        fresh.remove(null);
        drops.values().removeIf(d -> d.count <= 0 || !Double.isFinite(d.value) || !Double.isFinite(d.best));
        drops.values().forEach(d -> { if (d.tier == null) d.tier = ""; if (d.source == null) d.source = ""; });
        if (drought != null && drought.item == null) drought = null;
        return true;
    }
    private static <V> Map<String,V> clean(Map<String,V> map) {
        Map<String,V> out = new LinkedHashMap<>();
        if (map != null) map.forEach((k,v) -> { if (k != null && v != null) out.put(k,v); });
        return out;
    }

    Path file(Path folder) { return folder.resolve(start+".json"); }

    static void write(Path file, String body) {
        try {
            Tracker.writeSaved(file,body);
        } catch (IOException e) { Zenith.LOG.error("Could not save {}",file,e); }
    }

    private static List<Path> files(Path folder) throws IOException {
        try (var list = Files.list(folder)) {
            return list.filter(f -> f.getFileName().toString().matches("\\d{1,18}\\.json(?:\\.bak)?")).toList();
        }
    }
    private static long stamp(Path file) { return Long.parseLong(file.getFileName().toString().split("\\.")[0]); }

    /** Every saved session, newest first. */
    static List<PlaySession> load(Path folder) throws IOException {
        Files.createDirectories(folder);
        Map<Long,PlaySession> out = new TreeMap<>(Comparator.reverseOrder());
        for (Path file : files(folder).stream().sorted(Comparator.comparing((Path f) -> f.toString().endsWith(".bak"))).toList()) {
            if (out.containsKey(stamp(file))) continue;
            try {
                PlaySession s = JSON.fromJson(Files.readString(file),PlaySession.class);
                if (s != null && s.start == stamp(file) && s.repair()) out.put(s.start,s);
            } catch (RuntimeException | IOException e) { Zenith.LOG.warn("Unreadable session {}",file,e); }
        }
        return new ArrayList<>(out.values());
    }

    static void delete(Path folder, Collection<Long> starts) {
        try {
            for (Path file : files(folder)) if (starts.contains(stamp(file))) Files.deleteIfExists(file);
        } catch (IOException e) { Zenith.LOG.warn("Could not tidy {}",folder,e); }
    }
}
