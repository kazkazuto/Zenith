package dev.zenith.feature.emote;

import com.google.gson.Gson;
import dev.zenith.Zenith;
import dev.zenith.feature.price.Tracker;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/** One block list per Minecraft account. Only immutable snapshots cross to the IO thread. */
public final class EmotePreferences {
    private record Saved(Set<String> blocks) {}
    private static final Gson JSON=new Gson();
    private static CompletableFuture<Void> io=CompletableFuture.completedFuture(null);
    private static Path path;
    private static final Set<String> blocks=new HashSet<>();
    public static final Set<String> blocked=Collections.unmodifiableSet(blocks);
    private static boolean ready;

    static void load() {
        Minecraft mc=Minecraft.getInstance();
        path=FabricLoader.getInstance().getConfigDir().resolve("zenith/emotes").resolve(mc.getUser().getProfileId()+".json");
        CompletableFuture.supplyAsync(()->{
            try {
                if(Files.exists(path)) return JSON.fromJson(Tracker.readSaved(path),Saved.class);
            } catch(Exception e) { Zenith.LOG.warn("Could not read emote preferences",e); }
            return null;
        }).thenAccept(s->mc.execute(()->{
            if(s!=null) {
                if(s.blocks!=null) for(String id:s.blocks)
                    if(id!=null && id.matches("[a-z0-9_]{1,16}")) blocks.add(id);
            }
            ready=true;
        }));
    }
    static boolean ready() { return ready; }
    static void block(String name,boolean block) {
        if(!ready) return;
        if(block) blocks.add(name); else blocks.remove(name);
        save();
    }
    static void save() {
        if(!ready) return;
        var snapshot=new Saved(Set.copyOf(blocks));
        io=io.thenRunAsync(()->{
            try { Tracker.writeSaved(path,JSON.toJson(snapshot)); }
            catch(Exception ex) { Zenith.LOG.warn("Could not save emote preferences",ex); }
        });
    }
}
