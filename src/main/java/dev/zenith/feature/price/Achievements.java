package dev.zenith.feature.price;

import com.google.gson.*;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.feature.Panel;
import dev.zenith.feature.ZenithFriends;
import dev.zenith.feature.clip.ClipThat;
import dev.zenith.setting.*;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.AchievementScreen;
import dev.zenith.ui.Toasts;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executor;


/** Private, cosmetic milestones. No claims or reward IDs go to the Worker. */
public final class Achievements extends Panel {
    private static Achievements instance;
    private final BoolSetting notice=add(new BoolSetting("toast","Unlock notifications","Show a short note when you earn points.",true));
    private final BoolSetting sound=add(new BoolSetting("sound","Unlock sound","Play a chime for new achievements.",true));
    private boolean heard;
    private static Medals book;
    private static long next, nextSave;
    private static boolean refresh;
    private static List<Row> badge=List.of();
    public enum Reward {
        TITLE(10,"Treasure hunter","Title in your achievement HUD"),
        BADGE(30,"North star","Gold star badge on your HUD"),
        STARS(60,"Polar night","Ice blue and lilac constellation in third person"),
        SALUTE(100,"Star salute","Play a local burst of stars above your head"),
        NOVA(150,"Supernova","A new finisher for slayer bosses with Kill Effects on"),
        CAPE(250,"Event horizon","A violet star cape in third person");
        public final int cost;
        public final String name,detail;
        Reward(int cost,String name,String detail) { this.cost=cost; this.name=name; this.detail=detail; }
    }

    public Achievements() {
        super("achievements","Achievements","Earn points for milestones and equip local cosmetic rewards.",Category.TRACKERS,true,.03f,.39f);
        instance=this;
        add(new ActionSetting("book","Achievement book","Search goals, progress and rewards.","Open",AchievementScreen::open));
    }
    @Override public void init() {
        super.init();
        heard=sound.on();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if(heard!=sound.on()) { heard=sound.on(); if(heard && enabled()) DropHistory.chime(); }
        });
    }
    @Override protected List<Row> rows(boolean sample) {
        return sample ? List.of(new Row("✦ Treasure hunter","125 pts",0xFFFFCE78)) : badge;
    }
    public static boolean on() { return instance!=null && instance.enabled(); }
    public static Medals current() { return on()?book:null; }
    public static boolean wearing(Reward r) { return on() && book!=null && book.worn.contains(r.name()); }
    public static void buy(Reward r) {
        if(on() && book!=null && !TestMode.running() && !Tracker.trial() && book.buy(r)) {
            nextSave=0;
            DropHistory.chime();
        }
    }
    public static void dancers(int count) {
        if(on() && book!=null && !TestMode.running() && !Tracker.trial()) book.best("dancers",count);
    }
    public static boolean unlocked(Reward reward) {
        return book!=null && book.owned.contains(reward.name());
    }
    public static void equip(Reward r) {
        if(!on() || book==null || TestMode.running() || Tracker.trial() || !book.owned.contains(r.name())) return;
        if (r==Reward.SALUTE) {
            dev.zenith.feature.fx.ParticleCosmetics.salute();
            return;
        }
        if(!book.worn.remove(r.name())) book.worn.add(r.name());
        book.dirty=true;
        nextSave=0;
        badge();
    }
    private static void badge() {
        boolean star=wearing(Reward.BADGE), title=wearing(Reward.TITLE);
        badge=star || title ? List.of(new Row((star?"✦ ":"")+(title?Reward.TITLE.name:"Zenith"),book.points()+" pts",0xFFFFCE78)) : List.of();
    }
    public static void preview() {
        if(TestMode.running()) {
            Toasts.show("Preview  ✦  Photo finish  +20 pts",0xFFFFCE78);
            DropHistory.chime();
        }
    }

    private record Saved(Map<String,Long> progress,Map<String,Long> dates,Set<String> worn,Set<String> owned,Set<String> purchases) {}
    static Medals load(Path dir) {
        Medals data=new Medals();
        Path file=dir.resolve("achievements.json");
        for(Path source:List.of(file,dir.resolve("achievements.json.bak"))) {
            if(!Files.exists(source)) continue;
            try {
                var json=JsonParser.parseString(Files.readString(source)).getAsJsonObject();
                var values=json.getAsJsonObject("progress");
                var dates=json.getAsJsonObject("dates");
                if(values==null || dates==null) continue;
                for(var goal:Medals.ALL) {
                    long n=positive(values.get(goal.metric()));
                    if(n>0) data.progress.put(goal.metric(),n);
                    long date=positive(dates.get(goal.id()));
                    if(date>0 && data.value(goal)>=goal.need()) data.dates.put(goal.id(),date);
                }
                for(var r:Reward.values()) {
                    String id=r.name();
                    var key=new JsonPrimitive(id);
                    boolean equipped=json.get("worn") instanceof JsonArray worn && worn.contains(key);
                    if(json.get("purchases") instanceof JsonArray paid && paid.contains(key)) data.buy(r);
                    else if(json.get("owned") instanceof JsonArray owned ? owned.contains(key) : equipped) data.owned.add(id);
                    if(equipped && data.owned.contains(id) && r!=Reward.SALUTE) data.worn.add(id);
                }
                data.dirty=!source.equals(file) || !json.has("owned");
                break;
            } catch(Exception ex) { Zenith.LOG.warn("Unreadable achievements {}",source,ex); }
        }
        return data;
    }
    private static long positive(JsonElement v) {
        try { return v instanceof JsonPrimitive p && p.isNumber()?Math.max(0,p.getAsLong()):0; }
        catch(RuntimeException ignored) { return 0; }
    }
    static void save(Medals data,Path dir,Executor io) {
        if(data==null || !data.dirty) return;
        var snapshot=new Saved(Map.copyOf(data.progress),Map.copyOf(data.dates),Set.copyOf(data.worn),Set.copyOf(data.owned),Set.copyOf(data.purchases));
        data.dirty=false;
        io.execute(() -> {
            try { Tracker.writeSaved(dir.resolve("achievements.json"),DropBook.JSON.toJson(snapshot)); }
            catch(Exception e) { Zenith.LOG.error("Could not save achievements",e); }
        });
    }
    static void close(Path path, Executor io) {
        if(book!=null) save(book,path,io);
        book=null; badge=List.of(); next=nextSave=0;
    }
    static void attach(Medals data,DropBook drops,boolean legacyOwner) {
        book=data;
        book.scan(drops);
        // Only the original owner can claim old, unscoped tracker totals. Never add overlapping counts.
        if(legacyOwner && data.dates.isEmpty()) for(var feature:dev.zenith.core.Features.all()) {
            if(feature instanceof SlayerProfit slayer) book.best("slayer",slayer.historicalBosses());
            if(feature instanceof DragonProfit dragons) {
                book.best("dragon",dragons.total.count("kills"));
                book.best("gold",dragons.total.count("goldenKills"));
            }
            if(feature instanceof OrionProfit orion) book.best("orion",orion.total.count("kills"));
        }
        if(SessionRecap.belongsHere()) for(var s:SessionRecap.all()) if(sameProfile(s)) book.session(s);
        refresh=true;
        badge();
    }
    private static boolean sameProfile(PlaySession s) {
        return DropHistory.profileMatches(s.xpProfile);
    }
    static void missed(double d) { if(on() && book!=null) book.miss(d); }
    static void timed(long ms) { if(on() && book!=null && DropHistory.active()) book.timed(ms); }

    static void tick(DropBook drops,Path dir,Executor io,long now) {
        if(!on() || book==null || now<next || TestMode.running() || Tracker.trial()) return;
        next=now+1000;
        book.scan(drops);
        if(SessionRecap.belongsHere() && SessionRecap.current()!=null && sameProfile(SessionRecap.current())) book.session(SessionRecap.current());
        if(ZenithFriends.enabled() && ZenithFriends.connected()) {
            var friends=ZenithFriends.friends();
            book.best("friends",friends.size());
            book.best("online",friends.stream().filter(ZenithFriends.Person::online).count());
        }
        var added=book.award(now);
        if(!added.isEmpty()) {
            badge();
            var best=added.stream().max(Comparator.comparingInt(g->g.tier().points)).orElseThrow();
            int points=added.stream().mapToInt(g->g.tier().points).sum();
            String title=refresh ? added.size()+" achievements from your history" : best.name()+(added.size()>1?" +"+(added.size()-1)+" more":"");
            if(instance.notice.on()) Toasts.show("✦  "+title+"  ·  +"+points+" pts",best.tier().color);
            if(!refresh && instance.sound.on()) DropHistory.chime();
            if(!refresh) ClipThat.achievement(best.name(),now);
        }
        refresh=false;
        if(!added.isEmpty() || now>=nextSave) { save(book,dir,io); nextSave=now+30000; }
    }
}
