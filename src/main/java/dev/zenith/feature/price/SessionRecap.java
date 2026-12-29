package dev.zenith.feature.price;

import com.google.gson.JsonObject;
import dev.zenith.Zenith;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.*;
import dev.zenith.feature.Afk;
import dev.zenith.profile.Http;
import dev.zenith.setting.*;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Keeps the session going across lobbies and short disconnects. Drops arrive from Drop History, already revealed. */
public final class SessionRecap extends Feature implements Hud.Element {
    private static final long SAVE_EVERY = 30_000, SKILLS_EVERY = 300_000, WORTH_KEEPING = 60_000;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("Zenith sessions").factory());
    private static SessionRecap recap;

    private final IntSetting gap = add(new IntSetting("gap","Same session within","Coming back within this many minutes carries on the same session.",10,1,120,"m"));
    private final IntSetting idle = add(new IntSetting("afk","Count as AFK after","Minutes without moving, clicking or using the mouse. AFK mode counts right away.",3,1,30,"m"));
    private final IntSetting notable = add(new IntSetting("notable","Notable drops from","The least one item must be worth to be listed, in millions. The rarest drop tiers always are.",10,0,1000,"M"));
    private final IntSetting keep = add(new IntSetting("keep","Sessions to keep","Older ones are deleted.",30,5,200,""));
    private final BoolSetting skills = add(new BoolSetting("skills","Skill XP gained","Compares your public DragSim profile every few minutes.",true));
    private final BoolSetting leave = add(new BoolSetting("leave","Show when I leave","Opens the recap after you leave DragSim.",false));
    private final BoolSetting panel = add(new BoolSetting("panel","Session panel","Time, profit and best drop on your screen. Move it in Edit HUD.",false));
    private final BoolSetting hideName = add(new BoolSetting("hideName","Hide name on images","Leaves your name off copied and saved cards.",false));
    private final BoolSetting hideCoins = add(new BoolSetting("hideCoins","Hide coins on images","Leaves profit and prices off copied and saved cards.",false));

    /** Written from the disk thread too, when a server is left before its drops have settled. */
    private final Queue<Consumer<PlaySession>> waiting = new ConcurrentLinkedQueue<>();
    private Path folder;
    private CompletableFuture<List<PlaySession>> loading;
    private List<PlaySession> past = new ArrayList<>();
    private PlaySession session;
    private long lastTick, still, saveAt, skillsAt, leftAt, linesAt;
    private boolean wasPlaying, away, demo;
    private double[] pose = {};
    private List<String> lines = List.of();
    private int[] size;

    public SessionRecap() {
        super("sessionRecap","Session Recap","What you did since you joined: time, profit, drops and kills. Also /z recap.",Category.TRACKERS,true);
        recap = this;
        add(new ActionSetting("open","Your sessions","Look back, compare two and share a card.","Open",RecapScreen::open));
    }

    static boolean on() { return recap != null && recap.enabled(); }
    public static double least() { return recap.notable.get()*1e6; }
    public static BoolSetting nameHidden() { return recap.hideName; }
    public static BoolSetting coinsHidden() { return recap.hideCoins; }
    public static PlaySession current() { return recap.session; }
    /** The one going on first, then the saved ones, newest first. */
    public static List<PlaySession> all() {
        List<PlaySession> out = new ArrayList<>();
        if (recap.session != null) out.add(recap.session);
        for (PlaySession s : recap.past) if (s != recap.session) out.add(s);
        return out;
    }

    // ---- what the other trackers tell it ----

    private static void tell(Consumer<PlaySession> what) { if (on()) recap.waiting.add(what); }
    static void killed(String boss) { tell(s -> s.killed(boss)); }
    static void found(DropBook.Find f, boolean first, long previous) { tell(s -> s.found(f,first,previous)); }
    static void missed(String item, String source, double points, long at) { tell(s -> s.missed(item,source,points,at)); }
    /** These come straight from chat, so the test menu's pretend ones are left out here. */
    private static boolean real() { return !TestMode.running() && !Tracker.trial() && recap != null && recap.playing(); }
    static void spent(double coins) { if (coins > 0 && real()) tell(s -> s.spent += coins); }
    static boolean belongsHere() {
        var player=Minecraft.getInstance().player;
        return on() && player!=null && recap.folder!=null && recap.folder.endsWith(player.getUUID().toString());
    }
    public static boolean timing() { return on() || Achievements.on(); }
    public static void timed(String boss, long ms) { Achievements.timed(ms); if (real()) tell(s -> s.timed(boss,ms)); }

    @Override public void init() {
        Hud.register(this);
        ZenithChannel.listen("slayer_quest",quest -> spent(quest.number("cost")));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc) -> mc.execute(this::left));
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            drain();
            save();
            IO.shutdown();
            try {
                IO.awaitTermination(3,TimeUnit.SECONDS);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
    }

    private boolean playing() {
        return enabled() && !DragSimOnly.hidden() && Minecraft.getInstance().player != null
            && (ZenithChannel.on() || DropHistory.onServer());
    }

    private void drain() {
        if (session == null) return;
        for (Consumer<PlaySession> next; (next = waiting.poll()) != null; ) next.accept(session);
    }

    private void left() {
        if (!wasPlaying) return;
        wasPlaying = false;
        lastTick = 0;
        drain();
        readSkills(System.currentTimeMillis(),15_000);
        save();
        if (leave.on() && session != null && session.total() >= WORTH_KEEPING) leftAt = System.currentTimeMillis();
    }

    private void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        // Preview channels also report being connected. Do not create a session for them.
        if (TestMode.running() || Tracker.trial()) {
            lastTick=0;
            if (wasPlaying && session!=null) session.end=now;
            return;
        }
        if (!playing()) {
            lastTick = 0;
            drain();
            // Waits for a real menu, so a reconnect in progress isn't covered.
            if (leftAt > 0 && mc.level == null && (mc.screen instanceof TitleScreen || mc.screen instanceof JoinMultiplayerScreen)) {
                leftAt = 0;
                RecapScreen.open();
            }
            return;
        }
        leftAt = 0;
        wasPlaying = true;
        if (!ready(mc)) return;
        if (session == null || now-session.end > gap.get()*60_000L) begin(mc,now);
        drain();
        clock(mc,now);
        readSkills(now,SKILLS_EVERY);
        if (now >= saveAt) save();
    }

    /** Opens this account's own folder; true once its sessions are read. */
    private boolean ready(Minecraft mc) {
        Path mine = FabricLoader.getInstance().getConfigDir().resolve("zenith/sessions").resolve(mc.player.getUUID().toString());
        if (!mine.equals(folder)) {
            save();
            folder = mine;
            session = null;
            past = new ArrayList<>();
            loading = CompletableFuture.supplyAsync(() -> {
                try {
                    return PlaySession.load(mine);
                } catch (Exception e) {
                    Zenith.LOG.error("Could not open {}",mine,e);
                    return new ArrayList<>();
                }
            },IO);
        }
        if (loading == null) return true;
        if (!loading.isDone()) return false;
        past = loading.join();
        loading = null;
        return true;
    }

    private void begin(Minecraft mc, long now) {
        save();
        PlaySession last = session != null || past.isEmpty() ? null : past.getFirst();
        if (last != null && continues(last,now,gap.get()*60_000L)) session = last;
        else {
            if (session != null && !past.contains(session) && session.total() >= WORTH_KEEPING) past.addFirst(session);
            session = new PlaySession(now,mc.player.getGameProfile().name());
            List<Long> old = new ArrayList<>();
            while (past.size() >= keep.get()) old.add(past.removeLast().start);
            Path where = folder;
            if (!old.isEmpty()) IO.execute(() -> PlaySession.delete(where,old));
        }
        lastTick = 0;
        still = 0;
        away = false;
        skillsAt = 0;
        saveAt = now+SAVE_EVERY;
    }

    static boolean continues(PlaySession last, long now, long gap) { return now >= last.end && now-last.end <= gap; }

    private void clock(Minecraft mc, long now) {
        // A frozen or sleeping computer isn't play time.
        long passed = lastTick == 0 ? 0 : Math.clamp(now-lastTick,0,5_000);
        lastTick = now;
        session.end = now;
        var o = mc.options;
        double keys = 0;
        for (var key : List.of(o.keyUp,o.keyDown,o.keyLeft,o.keyRight,o.keyJump,o.keyShift,o.keyAttack,o.keyUse)) keys = keys*2+(key.isDown() ? 1 : 0);
        double[] next = {mc.mouseHandler.xpos(),mc.mouseHandler.ypos(),keys,mc.player.getInventory().getSelectedSlot()};
        if (!Arrays.equals(pose,next)) { pose = next; still = 0; }
        else still += passed;
        boolean gone = Afk.active() || still >= idle.get()*60_000L;
        if (gone && !away && !Afk.active()) session.wentAfk(still-passed);
        away = gone;
        if (away) session.afk += passed;
        else session.played += passed;
    }

    /** Your profile's own totals, so the gain is exact however the action bar shows it. */
    private void readSkills(long now, long every) {
        if (!skills.on() || session == null || now-skillsAt < every) return;
        skillsAt = now;
        PlaySession to = session;
        Http.json("/api/player/"+Http.encode(to.name)+"?mode=main").whenComplete((json,error) -> {
            if (error != null || !(json instanceof JsonObject all) || !(all.get("profile") instanceof JsonObject profile)
                || !(profile.get("skills") instanceof JsonObject have)) return;
            Map<String,Double> totals = new LinkedHashMap<>();
            have.entrySet().forEach(e -> {
                if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) totals.put(e.getKey(),e.getValue().getAsDouble());
            });
            String id = profile.has("id") && profile.get("id").isJsonPrimitive() ? profile.get("id").getAsString() : "";
            Minecraft.getInstance().execute(() -> {
                to.skills(id,totals);
                if (!wasPlaying) save();
            });
        });
    }
    /** Fresh numbers for someone looking at the recap. */
    public static void refresh() { if (real()) recap.readSkills(System.currentTimeMillis(),15_000); }

    private void save() {
        saveAt = System.currentTimeMillis()+SAVE_EVERY;
        if (session == null || folder == null || session.total() < WORTH_KEEPING || IO.isShutdown()) return;
        Path file = session.file(folder);
        String body = PlaySession.JSON.toJson(session);
        IO.execute(() -> PlaySession.write(file,body));
    }

    /** Forgets a finished session. */
    public static void delete(PlaySession s) {
        if (s == recap.session || !recap.past.remove(s) || recap.folder == null) return;
        Path where = recap.folder;
        IO.execute(() -> PlaySession.delete(where,List.of(s.start)));
    }

    // ---- the panel ----

    public static void preview() { if (TestMode.running()) recap.demo = true; }
    @Override public String id() { return id; }
    @Override public String name() { return name; }
    @Override public float defaultX() { return .02f; }
    @Override public float defaultY() { return .55f; }
    @Override public void turnOff() { panel.set(false); }

    private List<String> read(PlaySession s) {
        List<String> out = new ArrayList<>(List.of("Session · "+PlaySession.time(s.played)));
        if (s.afk >= 60_000) out.add("§7AFK §f"+PlaySession.time(s.afk));
        if (!s.empty()) out.add("§7Profit §"+(s.profit() < 0 ? "c" : "a")+PlaySession.signed(s.profit()));
        if (!s.empty() && Double.isFinite(s.hourly())) out.add("§7Per hour §f"+PlaySession.signed(s.hourly()));
        long bosses = s.kills.entrySet().stream().filter(k -> PlaySession.boss(k.getKey())).mapToLong(Map.Entry::getValue).sum();
        if (bosses > 0) out.add("§7Bosses §f"+bosses);
        var best = s.best();
        if (best != null) out.add("§7Best §f"+best.getKey());
        return out;
    }
    @Override public int[] size(boolean sample) {
        long now = System.currentTimeMillis();
        if (!TestMode.running()) demo = false;
        if (sample || demo) { lines = read(sample()); linesAt = 0; }
        else if (!enabled() || !panel.on() || session == null || !playing()) return size = null;
        else if (now >= linesAt) { lines = read(session); linesAt = now+500; }
        var font = Minecraft.getInstance().font;
        return size = new int[]{lines.stream().mapToInt(font::width).max().orElse(0)+14,lines.size()*11+8};
    }
    @Override public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
        if (size == null) return;
        HudStyle.panel(g,x,y,size[0],size[1]);
        for (int i = 0; i < lines.size(); i++) {
            int row = y+5+i*11;
            Draw.text(g,Minecraft.getInstance().font,HudStyle.plain(lines.get(i)),x+7,row,i == 0 ? HudStyle.accent(x,row) : HudStyle.text());
        }
    }

    // ---- made-up sessions for previews and tests ----

    public static PlaySession sample() { return samples().getFirst(); }
    public static List<PlaySession> samples() {
        long now = System.currentTimeMillis(), hour = 3_600_000;
        PlaySession a = new PlaySession(now-3*hour,"Player"), b = new PlaySession(now-28*hour,"Player");
        a.end = now; a.played = 2*hour+27*60_000; a.afk = 33*60_000; a.spent = 184_000_000;
        b.end = b.start+hour; b.played = hour; b.spent = 90_000_000;
        String seraph = "Riftborn Seraph";
        a.kills.putAll(Map.of(seraph,46L,"Superior Dragon",3L,"Golden Dragon",1L,"Zealot",812L));
        b.kills.putAll(Map.of(seraph,21L,"Zealot",140L));
        a.found(new DropBook.Find("Judgement Core",1,seraph,now-hour,900_000_000,"CRAZY RARE",316.5,.012,430,412),true,296);
        a.found(new DropBook.Find("Null Atom",212,seraph,now-hour/2,424_000_000,"NONE",null,null,440,-1),false,0);
        a.found(new DropBook.Find("Golden Eye",9,seraph,now-hour/3,243_000_000,"EPIC",null,null,441,4),false,9);
        a.found(new DropBook.Find("Golden Droplet",1,"Golden Dragon",now-hour/4,515_000_000,"LEGENDARY",null,null,1,-1),false,0);
        a.found(new DropBook.Find("Dragon Claw",6,"Superior Dragon",now-hour/5,34_000_000,"NONE",null,null,3,-1),false,0);
        b.found(new DropBook.Find("Null Atom",96,seraph,b.end,192_000_000,"NONE",null,null,21,-1),false,0);
        b.found(new DropBook.Find("Etherwarp Conduit",1,seraph,b.end,160_000_000,"RARE",null,null,21,18),false,40);
        a.timed(seraph,14_300); a.timed("Superior Dragon",48_200); b.timed(seraph,16_900);
        a.missed("Judgement Core",seraph,.0042,now-hour/2);
        a.xp.put("combat",38_450_000d); a.xp.put("taming",12_900_000d); b.xp.put("combat",17_300_000d);
        return List.of(a,b);
    }
}
