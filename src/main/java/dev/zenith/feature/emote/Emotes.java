package dev.zenith.feature.emote;

import dev.zenith.Keys;
import dev.zenith.Zenith;
import dev.zenith.core.*;
import dev.zenith.feature.ZenithFriends;
import dev.zenith.feature.price.*;
import dev.zenith.setting.*;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.Toasts;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

public final class Emotes extends Feature {
    private static Emotes instance;
    private final BoolSetting camera=add(new BoolSetting("camera","Third person","Face the camera during your emote and restore your view afterward.",true));
    private final BoolSetting share=add(new BoolSetting("share","Share emotes","Use Zenith Friends sign-in to share moves in your DragSim area. No coordinates.",false));
    private final BoolSetting see=add(new BoolSetting("see","Show others","See other players while sharing.",true));
    private final BoolSetting friends=add(new BoolSetting("friends","Friends only","Only show and hear your Zenith friends.",false));
    private final IntSetting range=add(new IntSetting("range","Distance","How far away to show moves.",32,4,80," blocks"));
    private final BoolSetting mute=add(new BoolSetting("mute","Mute","Silence all emotes.",false));
    private final BoolSetting hear=add(new BoolSetting("hear","Hear others","Allow nearby emote sounds.",true));
    private final IntSetting own=add(new IntSetting("own","Your volume","Your gestures and dance music.",55,0,100,"%"));
    private final IntSetting other=add(new IntSetting("other","Others' volume","Nearby gestures and dance music.",30,0,100,"%"));
    private final Map<Integer,Playing> active=new HashMap<>();
    private final EmoteLink link=new EmoteLink(this);
    private CameraType before;
    private Playing mine;
    private Object level;
    private boolean muted,heard,canConnect;

    public Emotes() {
        super("emotes","Emotes","Play a motion capture on your character.",Category.COSMETICS,true);
        instance=this;
    }
    public void init() {
        Move.load();
        EmotePreferences.load();
        muted=mute.on(); heard=hear.on();
        own.preview(()->cue(own.get()));
        other.preview(()->cue(other.get()));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }
    private void cue(int volume) {
        if(enabled() && !mute.on() && volume>0) new Tone(null,null,volume);
    }
    public static boolean on() { return instance!=null && instance.enabled(); }
    public static List<String> names() {
        var names=new ArrayList<>(List.of("join","stop","block","unblock"));
        for(Move move:Move.all()) if(move.available()) names.add(move.command());
        return names;
    }
    public static String status() { return !on()?"Disabled":!instance.share.on()?"Local":instance.link.online()?"Sharing":"Local · offline"; }
    public static boolean joinable() { return on() && instance.closest()!=null; }
    public static void wake() { instance.link.wake(); }
    public static void command(String input) {
        var mc=Minecraft.getInstance();
        if(mc.player==null || instance==null) return;
        var id=input.strip().toLowerCase(Locale.ROOT);
        if(id.startsWith("block ") || id.startsWith("unblock ")) {
            String name=id.substring(id.indexOf(' ')+1);
            if(!name.matches("[a-z0-9_]{1,16}")) { Toasts.show("Enter a Minecraft name",false); return; }
            boolean block=id.startsWith("block ");
            EmotePreferences.block(name,block);
            Toasts.show((block?"Muted and hidden  ·  ":"Unblocked  ·  ")+name,true); return;
        }
        id=id.replace(' ','_');
        if(id.equals("stop")) { instance.stop(); return; }
        if(!on()) { Toasts.show("Turn on Emotes in Cosmetics",false); return; }
        if(id.equals("join")) {
            Playing p=instance.closest();
            if(p==null) Toasts.show("No shared dance nearby",false);
            else instance.start(p.move,p);
            return;
        }
        Move m=Move.get(id);
        if(m==null) Toasts.show("Choose an available dance in /z emote",false);
        else instance.start(m,null);
    }
    private Playing closest() {
        Player me=Minecraft.getInstance().player;
        if(me==null || !link.online()) return null;
        Playing best=null;
        for(Playing p:active.values()) if(p!=mine && p.beat>0 && p.move.available() && allowed(p.player) &&
            (best==null || me.distanceToSqr(p.player)<me.distanceToSqr(best.player))) best=p;
        return best;
    }
    static String uuid(Player p) { return p.getUUID().toString().replace("-",""); }
    private boolean allowed(Player p) {
        var mc=Minecraft.getInstance();
        if(!see.on() || mc.player==null || p.isRemoved() || p.distanceToSqr(mc.player)>range.get()*range.get()
            || EmotePreferences.blocked.contains(p.getGameProfile().name().toLowerCase(Locale.ROOT))) return false;
        if(!friends.on()) return true;
        for(var f:ZenithFriends.friends()) if(f.uuid().equals(uuid(p))) return true;
        return false;
    }
    private void start(Move move,Playing group) {
        if(!move.available()) return;
        var mc=Minecraft.getInstance();
        stop();
        var me=mc.player;
        if(me==null || !me.isAlive()) return;
        level=mc.level;
        if(camera.on()) {
            before=mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        mine=new Playing(me,move,group==null?Util.getMillis():group.start);
        active.put(me.getId(),mine);
        if(group==null && !mute.on()) mine.audio(own.get());
        if(canShare(mc)) link.start(move,group==null?null:uuid(group.player));
    }
    private void stop() {
        if(mine==null) return;
        active.remove(mine.player.getId());
        link.stop();
        mine.silence(); mine=null;
        if(before!=null) Minecraft.getInstance().options.setCameraType(before);
        before=null;
    }
    void clearOthers() {
        if(mine!=null) mine.beat=0;
        active.values().removeIf(p->{ if(p==mine) return false; p.silence(); return true; });
    }
    void received(String uuid,Move move,long beat,long age) {
        var mc=Minecraft.getInstance();
        if(!canShare(mc) || mc.level!=level) return;
        for(Player player:mc.level.players()) {
            if(!uuid(player).equals(uuid)) continue;
            if(player==mc.player) {
                if(mine!=null && mine.move==move) { mine.beat=beat; if(Math.abs(Util.getMillis()-age-mine.start)>90) mine.start=Util.getMillis()-age; }
                return;
            }
            Playing old=active.remove(player.getId());
            if(old!=null) old.silence();
            if(move!=null && Move.allowed(move.id(),player.getUUID()) && age<move.duration() && allowed(player)) {
                Playing p=new Playing(player,move,Util.getMillis()-age);
                p.beat=beat;
                active.put(player.getId(),p);
            }
            return;
        }
    }
    private static String area(Minecraft mc) {
        if(mc.level==null) return null;
        var key=mc.level.dimension().identifier();
        if(key.getNamespace().equals("dragsim")) {
            // Event sidebars can displace the area name.
            return switch(key.getPath()) {
                case "village","hub" -> "hub";
                case "end","the_end" -> "end";
                case "crypts","rift","dungeons" -> key.getPath();
                default -> Area.server();
            };
        }
        return Area.server();
    }
    private boolean canShare(Minecraft mc) {
        return enabled() && EmotePreferences.ready() && share.on() && mc.player!=null && !TestMode.running() && !Tracker.trial()
            && mc.getCurrentServer()!=null && DragSimOnly.isDragSim(mc.getCurrentServer().ip)
            && ZenithFriends.enabled() && ZenithFriends.connected() && area(mc)!=null;
    }
    private void tick(Minecraft mc) {
        if(!enabled() && level==null && active.isEmpty()) return;
        if(!enabled() || mc.level!=level || mc.player==null) {
            stop(); link.close(); level=enabled()?mc.level:null;
            link.wake();
            if(!enabled() || mc.player==null) return;
        }
        if(muted!=mute.on() || heard!=hear.on()) {
            muted=mute.on(); heard=hear.on();
            if(!muted) cue(heard?other.get():own.get());
        }
        while(Zenith.EMOTE_KEY.consumeClick()) if(mc.screen==null && Keys.allows(Zenith.EMOTE_KEY)) {
            link.wake(); mc.setScreen(new dev.zenith.ui.EmoteWheel());
        }
        if(canShare(mc)) {
            if(!canConnect) link.wake();
            canConnect=true;
            link.tick(area(mc),mine!=null);
        } else {
            canConnect=false;
            link.close();
        }
        if(active.isEmpty()) return;
        var me=mc.player;
        var opts=mc.options;
        if(mine!=null && (mine.player!=me || !me.isAlive() || me.hurtTime>0 || me.isShiftKeyDown() || me.swinging ||
            (!mine.move.traversal() && opts.keyUp.isDown()) || opts.keyDown.isDown() || opts.keyLeft.isDown() || opts.keyRight.isDown() ||
            me.isPassenger() || me.isSleeping() || opts.keyJump.isDown() || opts.keyShift.isDown() || opts.keyAttack.isDown() ||
            (!mine.move.traversal() && me.distanceToSqr(mine.x,mine.y,mine.z)>.04))) stop();
        if(mine!=null && mine.finished()) {
            // Renew the existing time-limited broadcast. Peers still expire stale plays.
            mine.start+=((Util.getMillis()-mine.start)/mine.move.duration())*mine.move.duration();
            mine.silence();
            mine.started=false;
            if(canShare(mc)) link.start(mine.move,null);
        }
        int partners=0;
        for(var it=active.values().iterator();it.hasNext();) {
            Playing p=it.next();
            if(p!=mine && (!allowed(p.player) || p.finished() || !p.player.isAlive())) {
                p.silence(); it.remove(); continue;
            }
            if(p!=mine && mine!=null && p.move==mine.move && p.beat>0 && p.beat==mine.beat) partners++;
            int volume=mute.on()?0:p==mine?own.get():hear.on()?other.get():0;
            if(volume>0 && active.size()>1) for(Playing q:active.values()) {
                if(q==p || q.move!=p.move || q.tone==null || (q.beat!=p.beat && Math.abs(p.start-q.start)>=100)) continue;
                if(p==mine && p.tone!=null) q.silence();
                else { volume=0; break; }
            }
            p.audio(volume);
        }
        if(partners>0) Achievements.dancers(partners);
    }
    public static boolean traversing() {
        return instance!=null && instance.mine!=null && instance.mine.move.traversal();
    }
    static Move.Frame pose(int id) {
        if(instance==null || instance.active.isEmpty()) return null;
        Playing p=instance.active.get(id);
        if(p==null) return null;
        return new Move.Frame(p.move,Util.getMillis()-p.start);
    }
    private static final class Playing {
        final Player player;
        final Move move;
        final double x,y,z;
        long start,beat;
        boolean started;
        Tone tone;
        Playing(Player p,Move m,long start) {
            player=p; move=m; this.start=start;
            x=p.getX(); y=p.getY(); z=p.getZ();
        }
        boolean finished() { return Util.getMillis()-start >= move.duration(); }
        void silence() { if(tone!=null) { tone.stop(); tone=null; } }
        void audio(int volume) {
            if(volume<=0) { silence(); return; }
            if(started || Util.getMillis()-start>220) return;
            started=true;
            tone=new Tone(player,move,volume);
        }
    }
    private static final class Tone extends AbstractSoundInstance {
        Tone(Player p,Move move,int vol) {
            super(SoundEvent.createVariableRangeEvent(p==null?Identifier.withDefaultNamespace("block.note_block.pling"):
                Identifier.fromNamespaceAndPath("zenith","emote_"+move.id())),SoundSource.PLAYERS,RandomSource.create());
            relative=p==null || p==Minecraft.getInstance().player;
            if(!relative) { x=p.getX(); y=p.getEyeY(); z=p.getZ(); }
            volume=vol*.01f;
            Minecraft.getInstance().getSoundManager().play(this);
        }
        void stop() { Minecraft.getInstance().getSoundManager().stop(this); }
    }
}
