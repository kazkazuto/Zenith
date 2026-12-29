package dev.zenith.feature.emote;

import com.google.gson.JsonParser;
import dev.zenith.feature.ZenithFriends;
import java.net.http.WebSocket;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

/** State is confined to client ticks. Old listeners cannot publish into a new world or room. */
final class EmoteLink {
    private final Emotes owner;
    private String room="",pending;
    private long awake=Util.getMillis(),retry,requested;
    private Listener listener;
    private WebSocket socket;
    private CompletableFuture<?> tail=CompletableFuture.completedFuture(null);
    EmoteLink(Emotes owner) { this.owner=owner; }
    boolean online() { return socket!=null; }
    void wake() { awake=Util.getMillis(); }
    void start(Move move,String target) {
        if(!move.available()) return;
        wake();
        String line=target==null?"start "+move.id():"join "+target;
        if(online()) send(line);
        else { pending=line; requested=awake; }
    }
    void stop() {
        pending=null;
        if(online()) send("stop");
    }
    private void send(String line) {
        var ws=socket;
        tail=tail.thenComposeAsync(v->ws.sendText(line,true)).exceptionally(e->{
            Minecraft.getInstance().execute(()->{if(socket==ws) close();}); return null;
        });
    }
    void close() {
        if(listener==null && room.isEmpty() && pending==null) return;
        owner.clearOthers();
        var old=socket;
        socket=null; listener=null; room=""; pending=null;
        if(old!=null) CompletableFuture.runAsync(()->old.sendClose(1000,"").orTimeout(2,TimeUnit.SECONDS)
            .exceptionally(e->{old.abort(); return null;}));
        tail=CompletableFuture.completedFuture(null);
    }
    void tick(String area,boolean playing) {
        long now=Util.getMillis();
        if(!room.isEmpty() && !room.equals(area)) { close(); wake(); retry=0; }
        if(playing) wake();
        if(now-awake>300000) { close(); return; }
        if(listener!=null || now<retry) return;
        room=area; retry=now+30000;
        var next=listener=new Listener();
        CompletableFuture.supplyAsync(()->ZenithFriends.openEmotes(area,next)).thenCompose(f->f)
            .whenComplete((ws,e)->Minecraft.getInstance().execute(()->{
                if(listener!=next) { if(ws!=null) ws.abort(); return; }
                if(e!=null) { close(); return; }
                socket=ws;
                if(pending!=null && Util.getMillis()-requested<900) send(pending);
                pending=null;
                ws.request(1);
            }));
    }
    private final class Listener implements WebSocket.Listener {
        final StringBuilder buf=new StringBuilder();
        @Override public void onOpen(WebSocket ws) {} // request after the world check
        @Override public CompletionStage<?> onText(WebSocket ws,CharSequence data,boolean last) {
            if(data.length()+buf.length()>256) { ws.abort(); lost(); return null; }
            buf.append(data);
            if(!last) { ws.request(1); return null; }
            String line=buf.toString(); buf.setLength(0);
            Minecraft.getInstance().execute(()->{
                if(socket!=ws) return;
                try {
                    var obj=JsonParser.parseString(line).getAsJsonObject();
                    String id=obj.get("uuid").getAsString(), name=obj.get("move").getAsString();
                    long beat=obj.get("beat").getAsLong(), age=obj.get("age").getAsLong();
                    Move move=Move.remote(name);
                    if(id.matches("[0-9a-f]{32}") && (name.isEmpty() || move!=null) && age>=0 && age<300000 && beat>=0) {
                        wake(); owner.received(id,move,beat,age);
                    }
                } catch(RuntimeException ignored) {}
                ws.request(1);
            });
            return null;
        }
        void lost() { Minecraft.getInstance().execute(()->{ if(listener==this) close(); }); }
        @Override public CompletionStage<?> onClose(WebSocket ws,int code,String reason) { lost(); return null; }
        @Override public void onError(WebSocket ws,Throwable error) { lost(); }
    }
}
