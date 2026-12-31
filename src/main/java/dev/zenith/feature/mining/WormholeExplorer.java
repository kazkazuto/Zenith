package dev.zenith.feature.mining;

import dev.zenith.Zenith;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.feature.Waypoints;
import dev.zenith.feature.rift.Rift;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import dev.zenith.ui.Quads;
import dev.zenith.ui.Toasts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleToIntFunction;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class WormholeExplorer extends Feature implements Hud.Element {
   static final int LAYER = 8;
   private static final byte OPEN = 1;
   private static final byte WALL = 2;
   private static final byte CRYSTAL = 3;
   private static final int SIZE = 128;
   private final BoolSetting crumbs = this.add(new BoolSetting("crumbs", "Breadcrumbs", "The path you've walked, dead ends in red.", true));
   private final BoolSetting map = this.add(new BoolSetting("map", "Map", "A map of what you've seen, on a panel you can move.", true));
   private final IntSetting zoom = this.add(new IntSetting("zoom", "Map zoom", "Pixels to a block.", 2, 1, 4, "x"));
   private final BoolSetting spawnAlert = this.add(
      new BoolSetting("spawnAlert", "Wormhole pop-up", "A pop-up and a chime when a wormhole opens near you.", true)
   );
   final List<WormholeExplorer.Flag> flags = new ArrayList<>();
   private final Set<Integer> announced = new HashSet<>();
   private long enteredAt;
   private long alertedAt;
   private boolean hadClock;
   private int noClock;
   private final Trail trail = new Trail();
   private final Map<Integer, Map<Long, Byte>> layers = new HashMap<>();
   private Object level;
   private boolean entered;
   private static WormholeExplorer instance;
   private Vec3 last;
   private int ticks;

   static boolean inside() {
      if (instance != null && instance.entered) {
         return true;
      } else {
         for (String line : Area.sidebar()) {
            String area = BEFORE_WORDS.matcher(line.toLowerCase(Locale.ROOT)).replaceFirst("");
            if (area.startsWith("wormhole") && area.indexOf(58) < 0) {
               return true;
            }
         }

         return false;
      }
   }

   public WormholeExplorer() {
      super("wormholeExplorer", "Wormhole Map", "Breadcrumbs that mark dead ends, and a map that fills in as you explore.", Category.MINING, true);
      instance = this;
      this.add(new ActionSetting("clear", "Clear", "Forget this wormhole's trail and map.", "Clear", this::clear));
   }

   @Override
   public void init() {
      Hud.register(this);
      Chat.listen(l -> {
         String t = l.text().trim();
         if (!Chat.fromPlayer(t)) {
            if (t.startsWith("Return Portal • Walk into") || t.startsWith("Shatter the core in")) {
               this.clear();
               this.entered = true;
               this.enteredAt = Util.getMillis();
               this.hadClock = false;
               this.noClock = 0;
            } else if (t.startsWith("Opened a wormhole")) {
               this.opened();
            }
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);
      World.paint(this::paint);
   }

   private void clear() {
      this.trail.clear();
      this.layers.clear();
      this.flags.clear();
      this.last = null;
   }

   private void opened() {
      Minecraft mc = Minecraft.getInstance();
      if (this.enabled() && this.spawnAlert.on() && mc.player != null && Util.getMillis() - this.alertedAt >= 20000L) {
         this.alertedAt = Util.getMillis();
         Toasts.show("§d◆ §fWormhole opened! §7Step in before it closes", -2601473);
         mc.player.playSound((SoundEvent)SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0F, 1.8F);
      }
   }

   private void watch(Minecraft mc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         String name = Entities.name(e).toLowerCase(Locale.ROOT);
         if (name.contains("step in") && name.contains("closes in") && this.announced.add(e.getId())) {
            this.opened();
         }
      }
   }

   private static final java.util.regex.Pattern BEFORE_WORDS = java.util.regex.Pattern.compile("^[^a-z]+");

   private boolean active() {
      if (!this.enabled()) {
         return false;
      } else if (this.entered) {
         return true;
      } else {
         for (String line : Area.sidebar()) {
            String area = BEFORE_WORDS.matcher(line.toLowerCase(Locale.ROOT)).replaceFirst("");
            if (area.startsWith("wormhole") && area.indexOf(58) < 0) {
               return true;
            }
         }

         return false;
      }
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.trail.clear();
         this.layers.clear();
         this.flags.clear();
         this.announced.clear();
         this.last = null;
         if (Util.getMillis() - this.enteredAt > 10000L) {
            this.entered = false;
         }
      }

      boolean open = false;

      while (Zenith.WORMHOLE_MAP_KEY.consumeClick()) {
         open = true;
      }

      if (mc.level != null && mc.player != null) {
         if (++this.ticks % 10 == 0 && this.enabled()) {
            this.watch(mc);
         }

         if (this.entered) {
            if (Rift.clock() != null) {
               this.hadClock = true;
               this.noClock = 0;
            } else if (this.hadClock && ++this.noClock > 100) {
               this.entered = false;
               this.clear();
            }
         }

         if (open) {
            if (this.active()) {
               mc.setScreen(new WormholeMapScreen(this));
            } else {
               Toasts.show("§7The wormhole map only opens in a wormhole", false);
            }
         }

         if (this.active()) {
            Vec3 at = mc.player.position();
            if (this.last != null && this.last.distanceTo(at) > 150.0) {
               this.entered = false;
               this.clear();
            } else {
               this.last = at;
               if (this.ticks % 2 == 0) {
                  this.trail.step(at);
                  int layer = layer(at.y);
                  this.mark(layer, BlockPos.containing(at).getX(), BlockPos.containing(at).getZ(), (byte)1);
                  if (this.map.on()) {
                     this.look(mc);
                  }
               }
            }
         }
      }
   }

   static int layer(double y) {
      return Math.floorDiv((int)Math.floor(y), 8);
   }

   private static long key(int x, int z) {
      return (long)x << 32 | z & 4294967295L;
   }

   private void mark(int layer, int x, int z, byte what) {
      Map<Long, Byte> cells = this.layers.computeIfAbsent(layer, k -> new HashMap<>());
      Byte had = cells.get(key(x, z));
      if (had == null || had != 3 && (had != 1 || what != 2)) {
         cells.put(key(x, z), what);
      }
   }

   private void look(Minecraft mc) {
      Vec3 eye = mc.player.getEyePosition();
      int phase = this.ticks / 2 % 4;

      for (int i = -6; i <= 6; i++) {
         for (int j = -3; j <= 3; j++) {
            float yaw = mc.player.getYRot() + i * 8.0F + phase * 2.0F;
            float pitch = Math.clamp(mc.player.getXRot() + j * 9.0F + phase * 1.5F, -89.0F, 89.0F);
            Vec3 dir = Vec3.directionFromRotation(pitch, yaw);
            BlockHitResult hit = mc.level.clip(new ClipContext(eye, eye.add(dir.scale(32.0)), Block.VISUAL, Fluid.NONE, mc.player));
            double reach = hit.getType() == Type.MISS ? 32.0 : hit.getLocation().distanceTo(eye);

            for (double d = 1.0; d < reach - 0.5; d++) {
               Vec3 p = eye.add(dir.scale(d));
               this.mark(layer(p.y), (int)Math.floor(p.x), (int)Math.floor(p.z), (byte)1);
            }

            if (hit.getType() != Type.MISS) {
               BlockPos pos = hit.getBlockPos();
               this.mark(layer(pos.getY()), pos.getX(), pos.getZ(), (byte)(crystal(mc.level.getBlockState(pos)) ? 3 : 2));
            }
         }
      }
   }

   private static boolean crystal(BlockState state) {
      String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
      return id.contains("amethyst") || id.contains("stained_glass");
   }

   private void paint() {
      if (this.active()) {
         for (WormholeExplorer.Flag f : this.flags) {
            Waypoints.mark(Minecraft.getInstance(), f.at(), f.label(), f.kind().color);
         }

         if (this.crumbs.on() && this.trail.points.size() >= 2) {
            boolean[] dead = this.trail.dead();
            Vec3 lift = new Vec3(0.0, 0.15, 0.0);

            for (int[] e : this.trail.edges) {
               int color = !dead[e[0]] && !dead[e[1]] ? -10688932 : -45747;
               World.line(this.trail.points.get(e[0]).add(lift), this.trail.points.get(e[1]).add(lift), color, 3.0F, false);
            }
         }
      }
   }

   void cells(GuiGraphicsExtractor g, int layer, int fromX, int fromZ, int cols, int rows, int z, int left, int top) {
      Map<Long, Byte> here = this.layers.getOrDefault(layer, Map.of());
      Quads q = new Quads();

      for (int row = 0; row < rows; row++) {
         int start = 0;
         byte run = 0;

         for (int col = 0; col <= cols; col++) {
            byte v = col == cols ? 0 : here.getOrDefault(key(fromX + col, fromZ + row), (byte)0);
            if (col >= cols || v != run) {
               if (run != 0) {
                  int color = run == 1 ? -10854288 : (run == 2 ? -3551784 : -1541639);
                  q.add(left + start * z, top + row * z, left + col * z, top + (row + 1) * z, color);
               }

               start = col;
               run = v;
            }
         }
      }

      q.draw(g);
   }

   void dots(GuiGraphicsExtractor g, int layer, DoubleToIntFunction x, DoubleToIntFunction z, int size) {
      boolean[] dead = this.trail.dead();
      Quads q = new Quads();

      for (int i = 0; i < this.trail.points.size(); i++) {
         Vec3 p = this.trail.points.get(i);
         if (layer(p.y) == layer) {
            int px = x.applyAsInt(p.x);
            int pz = z.applyAsInt(p.z);
            q.add(px, pz, px + size, pz + size, dead[i] ? -45747 : -10688932);
         }
      }

      q.draw(g);
   }

   List<Integer> layerList() {
      return new ArrayList<>(this.layers.keySet());
   }

   void flag(WormholeExplorer.Kind kind, String name, Vec3 at) {
      this.flags.add(new WormholeExplorer.Flag(kind, name.trim(), at));
   }

   @Override
   public String id() {
      return "wormholemap";
   }

   @Override
   public String name() {
      return "Wormhole map";
   }

   @Override
   public float defaultX() {
      return 0.8F;
   }

   @Override
   public float defaultY() {
      return 0.25F;
   }

   @Override
   public int[] size(boolean sample) {
      return sample || this.map.on() && this.active() ? new int[]{128, 142} : null;
   }

   @Override
   public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
      if (this.size(sample) != null) {
         Minecraft mc = Minecraft.getInstance();
         HudStyle.panel(g, x, y, 128, 142);
         Vec3 at = mc.player == null ? Vec3.ZERO : mc.player.position();
         int layer = layer(at.y);
         int z = this.zoom.get();
         Draw.text(
            g,
            mc.font,
            "Layer " + layer + (this.layers.containsKey(layer + 1) ? " §a▲" : "") + (this.layers.containsKey(layer - 1) ? " §b▼" : ""),
            x + 6,
            y + 4,
            -1
         );
         int left = x + 4;
         int top = y + 14;
         int span = 120;
         int cells = span / z;
         int fromX = (int)Math.floor(at.x) - cells / 2;
         int fromZ = (int)Math.floor(at.z) - cells / 2;
         this.cells(g, layer, fromX, fromZ, cells, cells, z, left, top);
         g.enableScissor(left, top, left + cells * z, top + cells * z);
         this.dots(g, layer, wx -> left + ((int)Math.floor(wx) - fromX) * z, wz -> top + ((int)Math.floor(wz) - fromZ) * z, 2);

         for (WormholeExplorer.Flag f : this.flags) {
            if (layer(f.at().y) == layer) {
               Draw.circle(g, left + ((int)Math.floor(f.at().x) - fromX) * z, top + ((int)Math.floor(f.at().z) - fromZ) * z, 3, f.kind().color);
            }
         }

         g.disableScissor();
         if (mc.player != null) {
            int cx = left + cells / 2 * z;
            int cy = top + cells / 2 * z;
            Draw.circle(g, cx, cy, 3, -10163);
            Vec3 dir = Vec3.directionFromRotation(0.0F, mc.player.getYRot());
            Draw.rect(g, cx + (int)Math.round(dir.x * 6.0) - 1, cy + (int)Math.round(dir.z * 6.0) - 1, 2, 2, -10163);
         }
      }
   }

   record Flag(WormholeExplorer.Kind kind, String name, Vec3 at) {
      String label() {
         return this.name.isEmpty() ? this.kind.label : this.name;
      }
   }

   static enum Kind {
      FLAG("Flag", -9967367),
      CRYSTAL("Crystal", -1541639),
      EXIT("Exit", -10688932),
      DANGER("Danger", -45747);

      final String label;
      final int color;

      private Kind(String label, int color) {
         this.label = label;
         this.color = color;
      }
   }
}
