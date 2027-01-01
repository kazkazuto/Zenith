package dev.zenith.feature.price;

import dev.zenith.Zenith;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.*;
import dev.zenith.feature.clip.ClipThat;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.setting.*;
import dev.zenith.testmode.TestMode;
import dev.zenith.feature.fx.KillEffects;
import dev.zenith.ui.CollectionScreen;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import static dev.zenith.feature.price.DropBook.*;

/** One ordered stream for the log and the HUD. A roll enriches a reward but cannot create one. */
public final class DropHistory extends Feature {
    private static DropHistory log;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("Zenith drop history").factory());
    private static final Map<String,String> SOURCES = new HashMap<>(), NAMES = new HashMap<>();
    static final Map<String,List<String>> POOLS = new LinkedHashMap<>();
    private final BoolSetting names = add(new BoolSetting("names","Reveal missing names","Show names under undiscovered items.",true));
    private final BoolSetting toast = add(new BoolSetting("new","First finds","Show New! when an item joins your collection.",true));
    private final BoolSetting sound = add(new BoolSetting("chime","First find sound","Play a chime with the first find.",true));
    private boolean heard;
    private String profile = "", quest = "", slayer = "", bossMob = "";
    private long saveAt, notifyAt, coreUntil;
    private Stream stream = new Stream(true);
    private Path path;
    private DropBook book;
    private CompletableFuture<DropBook> loading;
    private CompletableFuture<Medals> medals;
    // Detached on disconnect so a pending disk load can finish without touching a new session.
    static final class Stream {
        /** Only what really happened reaches the session recap. */
        private final boolean real;
        Stream() { this(false); }
        Stream(boolean real) { this.real = real; }
        private final ArrayDeque<Pending> queue = new ArrayDeque<>();
        private final ArrayDeque<String> notices = new ArrayDeque<>();
        private final List<Hit> hits = new ArrayList<>();
        private final List<Reward> recent = new ArrayList<>();
        private final Map<String,Death> deaths = new HashMap<>();
        private record Pending(long due, BiConsumer<DropBook,Boolean> action) {}
        private record Hit(long time, String item, LootLines.Details details) {}
        private record Death(long at, boolean summary) {}
        private static final class Reward {
            String source, tier;
            final String item;
            final long at;
            int count;
            double unit;
            int routes;
            Reward(String source, String item, int count, String tier, long at, int route) {
                this.source = source; this.item = item; this.count = count; this.tier = tier; this.at = at; this.routes = 1 << route;
                unit = Tracker.each(item);
            }
        }

        private String last = "", lastMob = "";
        private long lastAt;
        private String resolve(String mob, long at) {
            if (mob.startsWith("starfall_")) return "Orion";
            if (at - lastAt < 3500 && mob.equals(lastMob)) return last;
            return source(mob);
        }
        private String infer(String item, long at) {
            if (Area.inDungeon()) return "Dungeon Chest";
            if (at - lastAt < 3500 && POOLS.getOrDefault(last,List.of()).contains(item)) return last;
            return "Other";
        }

        void death(String from, String mob, long now, boolean summary) {
            if (from.equals("Other") || from.length() > 96) return;
            Death old = deaths.get(from);
            if (old != null && old.summary != summary && Math.abs(now-old.at) < 4500) {
                deaths.remove(from);
                if (!summary) lastMob = mob;
                return;
            }
            deaths.put(from,new Death(now,summary));
            last = from; lastAt = now; lastMob = mob;
            // Misses can report the rate just before a death, even without a confirmed reward.
            for (Hit h : hits) if (h.details.roll().miss() && h.time <= now && now-h.time < 1200
                    && POOLS.getOrDefault(from,List.of()).contains(h.item)) {
                Target target = new Target(from,h.item);
                queue.add(new Pending(now+1650,(b,live) -> b.odds(target,h.details.odds())));
            }
            // A reward packet may precede its own boss summary.
            boolean early = false;
            if (old == null || now-old.at > 4500) {
                for (Reward r : recent) if (now-r.at < 1600 && (r.source.equals(from)
                        || r.source.equals("Other") && POOLS.getOrDefault(from,List.of()).contains(r.item))) {
                    r.source = from;
                    early = true;
                }
            }
            Pending kill = new Pending(now+1650,(b,live) -> {
                b.kill(from);
                if (real) SessionRecap.killed(from);
                if (live) DryStreaks.fighting(from,now);
            });
            if (early) queue.addFirst(kill);
            else queue.add(kill);
        }
        void debug(String line, long now) {
            LootLines.Details details = LootLines.details(line);
            if (details == null) return;
            String item = item(details.roll().item().replaceFirst("(?i)^bonus\\s+",""));
            if (!details.roll().miss() || details.odds() != null) hits.add(new Hit(now,item,details));
            if (real && details.roll().miss() && Double.isFinite(details.roll().distance())) {
                String from = now-lastAt < 3500 ? last : "";
                queue.add(new Pending(now+1650,(b,live) -> {
                    SessionRecap.missed(item,from,details.roll().distance(),now);
                    if (live) Achievements.missed(details.roll().distance());
                    if (live) ClipThat.missed(item,from,details.roll().distance(),now);
                }));
            }
            if (details.odds() != null && now-lastAt < 3500 && POOLS.getOrDefault(last,List.of()).contains(item)) {
                Target target = new Target(last,item);
                queue.add(new Pending(now+1650,(b,live) -> b.odds(target,details.odds())));
            }
        }

        // The channel sometimes gives the family ID and chat gives the full slayer tier.
        private boolean sameBoss(String a,String b) {
            if (a.equals(b) || a.equals("Other") || b.equals("Other")) return true;
            if (POOLS.containsKey(a) && POOLS.containsKey(b)) return false;
            return key(a).replaceFirst(" [iv]+$","").equals(key(b).replaceFirst(" [iv]+$",""));
        }
        void reward(String source, String item, int n, String tier, long now, int route) {
            if (n <= 0 || item.isBlank() || item.length() > 128 || source.length() > 96) return;
            for (Reward r : recent) {
                if ((r.routes & (1 << route)) != 0 || Math.abs(now-r.at)>1500 || !item.equalsIgnoreCase(r.item)
                        || !sameBoss(r.source,source)) continue;
                r.routes |= 1 << route;
                if (r.source.equals("Other") || POOLS.containsKey(source)) r.source = source;
                if (!tier.isBlank() && !tier.equals("NONE")) r.tier = tier;
                r.count = Math.max(n,r.count);
                return;
            }
            Reward r = new Reward(source,item,n,tier,now,route);
            recent.add(r);
            queue.add(new Pending(now+1650,(b,live) -> commit(b,r,live)));
        }

        private void commit(DropBook data, Reward r, boolean live) {
            recent.remove(r);
            Hit hit = null;
            for (Hit h : hits) if (!h.details.roll().miss() && h.item.equalsIgnoreCase(r.item) && Math.abs(h.time-r.at) < 1600
                    && (hit == null || Math.abs(h.time-r.at) < Math.abs(hit.time-r.at))) hit = h;
            if (hit != null) hits.remove(hit);
            var details = hit == null ? null : hit.details;
            Double number = details != null && Double.isFinite(details.roll().number()) ? details.roll().number() : null;
            Target target = new Target(r.source,r.item);
            if (details != null && details.odds() != null) data.odds(target,details.odds());
            boolean first = !data.items.containsKey(r.item);
            long previous = data.runs.containsKey(target) ? data.runs.get(target).longest : 0;
            // The market may only have answered since it dropped.
            if (r.unit <= 0) r.unit = Tracker.each(r.item);
            Find f = data.record(r.item,r.count,r.source,r.at,r.unit*r.count,r.tier,details == null ? null : details.magic(),number);
            if (live && first && log.enabled() && log.toast.on()) notices.add(r.item);
            if (live) DryStreaks.landed(f,previous);
            if (real) SessionRecap.found(f,first,previous);
            if (real && live) ClipThat.found(f,first);
        }


        void drain(DropBook data, long now, boolean hidden, boolean live) {
            if (hidden) return;
            while (!queue.isEmpty() && queue.peek().due <= now) queue.remove().action.accept(data,live);
            hits.removeIf(h -> now-h.time > 4000);
        }
    }

    public DropHistory() {
        super("collectionLog","Collection Log","Keep a local record of your drops and explore each source.",Category.TRACKERS,true);
        log = this;
        add(new ActionSetting("browse","Collection book","Search, inspect history and pin a dry streak.","Open",CollectionScreen::open));
    }

    static boolean profileMatches(String id) { return log!=null && (log.profile.isEmpty() || log.profile.equals(id)); }
    public static DropBook current() { return log == null ? null : log.book; }
    public static boolean showNames() { return log.names.on(); }
    public static boolean active() {
        return log != null && (log.enabled() || DryStreaks.on() || SessionRecap.on() || Achievements.on() || ClipThat.wantsDrops()) && !Tracker.trial() && !TestMode.running()
            && !DragSimOnly.hidden() && Minecraft.getInstance().player != null && (ZenithChannel.on() || onServer());
    }
    static boolean onServer() {
        var server = Minecraft.getInstance().getCurrentServer();
        return server != null && DragSimOnly.isDragSim(server.ip);
    }
    static String key(String text) {
        return text.toLowerCase(Locale.ROOT).replace('_',' ').replaceFirst("^\\[lvl \\d+]\\s*","").replaceFirst(" mob$","").strip();
    }
    /** A saved source under the name it goes by now: new mobs were kept as the server writes them until their drops were known. */
    static String known(String source) {
        String now = POOLS.containsKey(source) ? source : source(source);
        return POOLS.containsKey(now) ? now : source;
    }
    static String source(String text) {
        if (DropTable.nihil(text)) return DropTable.NIHIL;
        String k = key(text);
        if (k.equals("nest zealot")) return "Zealot";
        if (k.equals("nest zealot bruiser")) return "Zealot Bruiser";
        if (k.equals("nest defender")) return "Obsidian Defender";
        if (k.startsWith("nest enderman ")) return "Enderman";
        if (k.equals("revenant horror v")) return "Atoned Horror";
        if (k.equals("voidgloom seraph v")) return "Riftborn Seraph";
        return SOURCES.getOrDefault(k, k.isEmpty() ? "Other" : Character.toUpperCase(k.charAt(0))+k.substring(1));
    }
    static String item(String raw) {
        String label = DropBook.name(raw);
        return NAMES.getOrDefault(label.toLowerCase(Locale.ROOT), label);
    }
    static void pool(String source, List<String> items) {
        SOURCES.put(key(source), source);
        List<String> labels = new ArrayList<>();
        for (String raw : items) {
            String label = DropBook.name(raw);
            NAMES.putIfAbsent(label.toLowerCase(Locale.ROOT), label);
            labels.add(label);
        }
        POOLS.put(source, List.copyOf(labels));
    }

    @Override public void init() {
        DropTable.all().forEach((k,v) -> pool(k.substring(k.indexOf('|')+1), v));
        for (Feature f : Features.all()) {
            if (f instanceof CacheProfit c) pool("Crypt Cache", c.known());
            if (f instanceof OrionProfit o) pool("Orion", o.known());
        }
        pool("Wormhole Core", Gamble.coreRewards());
        pool("Dungeon Chest", dev.zenith.feature.dungeon.ChestProfit.rewards());
        IO.execute(DropGuide::load);
        heard = sound.on();
        ZenithChannel.listen("profile", line -> {
            if (!active()) return;
            String id = line.text("profileId");
            if (id.isBlank()) id = line.text("id");
            if (id.matches("[a-zA-Z0-9_-]{1,64}") && !profile.equals(id)) {
                close();
                profile = id;
            }
        });
        for (String event : List.of("slayer","slayer_quest")) ZenithChannel.listen(event, line -> {
            if (active()) quest = SlayerProfit.questBoss(line.text("type"),line.count("tier"));
        });
        ZenithChannel.listen("slayer_boss", line -> {
            if (!active()) return;
            bossMob = line.text("mob");
            slayer = source(line.text("name").isBlank() ? bossMob : line.text("name"));
            if (!quest.isEmpty() && !POOLS.containsKey(slayer)) slayer = quest;
        });
        ZenithChannel.listen("kill", line -> {
            if (!active()) return;
            String mob = line.text("mob"), name = line.text("name");
            String boss = source(name.isBlank() ? mob : name);
            if (DropTable.nihil(mob)) boss = DropTable.NIHIL;
            if (!POOLS.containsKey(boss) && POOLS.containsKey(source(mob))) boss = source(mob);
            if (!slayer.isEmpty() && mob.equals(bossMob)) {
                if (!POOLS.containsKey(boss)) boss = slayer;
                else slayer = boss;
            }
            if (mob.startsWith("starfall_")) boss = "Orion";
            open();
            stream.death(boss, mob, System.currentTimeMillis(), false);
        });
        LootFeed.confirmed(loot -> {
            if (!active()) return;
            String label = item(loot.drop().item());
            String from = loot.drop().source() == Drops.Source.ADVENT ? "Advent Calendar"
                : loot.mob() != null ? stream.resolve(loot.mob(), loot.at()) : stream.infer(label,loot.at());
            if (!slayer.isEmpty() && bossMob.equals(loot.mob()) && !POOLS.containsKey(from)) from = slayer;
            open();
            stream.reward(from, label, loot.drop().count(), loot.tier(), loot.at(), loot.mob() == null ? 1 : 2);
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> { close(); profile = ""; });
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> { close(); IO.shutdown(); });
    }

    static void slayerSlain(long now) {
        KillEffects.slain();
        if (active() && !log.slayer.isBlank()) {
            summary(log.slayer, now);
            log.stream.lastMob = log.bossMob;
            log.slayer = "";
        }
    }
    static void summary(String from, long now) {
        KillEffects.boss(from);
        if (active()) { log.open(); log.stream.death(source(from), "", now, true); }
    }
    static void fallback(String source, String label, int count, long at) {
        if (active()) { log.open(); log.stream.reward(source(source),item(label),count,"",at,3); }
    }

    public static void debug(String line) {
        if (!active()) return;
        long now = System.currentTimeMillis();
        if (line.startsWith("WORMHOLE RUN •")) log.coreUntil = now + 1000;
        else if (now < log.coreUntil && line.contains("×")) {
            var found = Gamble.reward(line);
            if (found != null) fallback("Wormhole Core",found.drop().item(),found.drop().count(),now);
        }
        if (!line.startsWith("[Debug]") && !line.contains("→") && !line.contains("»")) return;
        log.stream.debug(line, now);
    }
    private void open() {
        if (path != null) return;
        var mc = Minecraft.getInstance();
        path = FabricLoader.getInstance().getConfigDir().resolve("zenith/drop-history")
            .resolve(mc.player.getUUID() + (profile.isEmpty() ? "" : "_"+profile));
        Path file = path;
        var previous = Tracker.previousDrops();
        loading = CompletableFuture.supplyAsync(() -> {
            try {
                DropBook data = DropBook.load(file,previous);
                catalog(data);
                return data;
            } catch (Exception e) {
                Zenith.LOG.error("Could not open {}", file,e);
                return null;
            }
        },IO);
    }

    private void tick() {
        if (heard != sound.on()) { heard = sound.on(); if (heard && !TestMode.running()) chime(); }
        if (!active()) {
            if (path != null && !TestMode.running() && !Tracker.trial()) close();
            return;
        }
        open();
        if (book == null) {
            if (!loading.isDone()) return;
            book = loading.getNow(null);
            if (book == null) return;
        }
        if (Achievements.on()) {
            if (medals == null) {
                Path folder = path;
                medals = CompletableFuture.supplyAsync(() -> Achievements.load(folder), IO);
            }
            if (medals.isDone() && Achievements.current()==null) Achievements.attach(medals.join(),book,book.legacyOwner);
        } else if (medals!=null) {
            Achievements.close(path,IO);
            medals=null;
        }
        long now = System.currentTimeMillis();
        boolean hidden = Gamble.hidesHistory();
        stream.drain(book, now, hidden, true);
        if (!hidden) {
            var notices = stream.notices;
            if (!notices.isEmpty() && now >= notifyAt) {
                if (enabled() && toast.on()) {
                    Toasts.show("New!  " + notices.remove(),true);
                    if (sound.on()) chime();
                    notifyAt = now+1800;
                } else notices.clear();
            }
        }
        if (!hidden) Achievements.tick(book,path,IO,now);
        if (now >= saveAt) { book.save(path,IO); saveAt = now+3000; }
    }

    static void chime() {
        var player = Minecraft.getInstance().player;
        if (player != null) player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(),.65f,1.45f);
    }
    private void close() {
        if (path != null) {
            var pending = stream;
            var saved = book;
            book = null;
            if (saved != null) {
                pending.drain(saved,Long.MAX_VALUE,false,false);
                saved.save(path,IO);
            } else if (!pending.queue.isEmpty()) {
                var future = loading;
                Path folder = path;
                IO.execute(() -> {
                    DropBook data = future.join();
                    if (data != null) {
                        pending.drain(data,Long.MAX_VALUE,false,false);
                        data.save(folder,Runnable::run);
                    }
                });
            }
        }
        Achievements.close(path,IO);
        medals=null;
        path = null;
        loading = null;
        stream = new Stream(true);
        quest = slayer = bossMob = "";
        coreUntil = notifyAt = saveAt = 0;
        DryStreaks.clear();
    }

    public static DropBook sample() {
        DropBook data = new DropBook();
        data.catalog.putAll(POOLS);
        data.catalog.put("Advent Calendar", List.of("Santa's Gift"));
        String boss = "Riftborn Seraph";
        data.importCount("Summoning Eye",18);
        data.importCount("Warden Heart",1);
        long now = System.currentTimeMillis();
        data.kills.put(boss,1L);
        data.record("Judgement Core",1,boss,now-86400000,810000000,"RNGESUS",290.0,0.012);
        data.kills.put(boss,18L);
        data.record("Judgement Core",1,boss,now-43200000,875000000,"RNGESUS",316.5,0.007);
        data.kills.put(boss,430L);
        data.record("Judgement Core",1,boss,now,900000000,"RNGESUS",320.5,0.015);
        return data;
    }

    static void catalog(DropBook data) throws java.io.IOException {
        POOLS.forEach((s,list) -> data.catalog.put(s,new ArrayList<>(list)));
        try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                DropHistory.class.getResourceAsStream("/assets/zenith/accessories.tsv"),java.nio.charset.StandardCharsets.UTF_8))) {
            reader.lines().forEach(line -> {
                String[] fields = line.split("\t");
                if (fields.length < 3 || line.startsWith("#")) return;
                String group = fields.length > 3 && fields[3].equals("Dungeon") ? "Dungeon Chest"
                    : fields[2].contains("Halloween") ? "Halloween" : fields[2].contains("Advent") ? "Advent Calendar" : "";
                if (!group.isEmpty()) data.catalog.computeIfAbsent(group,k -> new ArrayList<>()).add(fields[0]);
            });
        }
    }
}
