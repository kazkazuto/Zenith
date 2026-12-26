package dev.zenith.feature.dungeon;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.joml.Matrix3x2fStack;

public final class DungeonMap extends Feature {
   private final BoolSetting clean = this.add(
      new BoolSetting("clean", "Clean rooms", "Draws the rooms as neat colored squares. Off: shows the map exactly as the server draws it.", true)
   );
   private final BoolSetting heads = this.add(new BoolSetting("heads", "Player heads", "Shows each player as their head, turned the way they're facing.", true));
   private final BoolSetting names = this.add(new BoolSetting("names", "Puzzle names", "Writes each puzzle's name on its room once it's known.", true));
   private final BoolSetting marks = this.add(
      new BoolSetting(
         "marks",
         "Room ticks",
         "A green tick on cleared rooms (every starred mob or the mini boss is dead), a cross on failed ones and a ? on rooms nobody has seen into.",
         true
      )
   );
   public static DungeonMap INSTANCE;
   private static final Identifier RAW = Identifier.fromNamespaceAndPath("zenith", "dungeon_map");
   private DynamicTexture raw;
   private int rawHash;
   private static final int SIZE = 128;
   private static final int PAD = 4;
   private static final int WHITE_TICK = 34;
   private static final int GREEN_TICK = 30;
   private static final int DOOR = -10733026;
   private static final int WITHER = -15066598;
   private static final int BLOOD = -2090213;
   private static final int UNKNOWN = -12698042;

   public DungeonMap() {
      super(
         "dungeonmap",
         "Dungeon Map",
         "The dungeon map on your HUD: clean rooms, doors, ticks, puzzle names and everyone's head, with your own marker moving the moment you do.",
         Category.DUNGEONS,
         true
      );
      INSTANCE = this;
   }

   @Override
   public void init() {
      Dungeon.init();
      Hud.register(new DungeonMap.Widget());
   }

   private void drawClean(GuiGraphicsExtractor g, int mx, int my, DungeonLayout l) {
      int rs = l.roomSize;
      int gap = l.pitch - l.roomSize;

      for (DungeonLayout.Room r : l.rooms) {
         int color = r.state() == DungeonLayout.State.UNSEEN ? hinted(l, r) : l.kindOf(r).colour;

         for (int[] c : r.cells()) {
            int px = mx + l.originX + c[0] * l.pitch;
            int py = my + l.originY + c[1] * l.pitch;
            g.fill(px, py, px + rs, py + rs, color);

            for (int[] o : r.cells()) {
               if (o[0] == c[0] + 1 && o[1] == c[1]) {
                  g.fill(px + rs, py, px + rs + gap, py + rs, color);
               }

               if (o[1] == c[1] + 1 && o[0] == c[0]) {
                  g.fill(px, py + rs, px + rs, py + rs + gap, color);
               }
            }

            if (has(r, c[0] + 1, c[1]) && has(r, c[0], c[1] + 1) && has(r, c[0] + 1, c[1] + 1)) {
               g.fill(px + rs, py + rs, px + rs + gap, py + rs + gap, color);
            }
         }
      }

      int dw = Math.max(2, rs / 4);

      for (DungeonLayout.Door d : l.doors) {
         int color = switch (d.lock()) {
            case WITHER -> -15066598;
            case BLOOD -> -2090213;
            default -> d.hint() != null ? d.hint().colour : -10733026;
         };
         int cx = mx + (int)Math.round(d.x());
         int cy = my + (int)Math.round(d.y());
         g.fill(cx - dw / 2, cy - dw / 2, cx + dw / 2 + 1, cy + dw / 2 + 1, color);
      }

      Font font = Minecraft.getInstance().font;

      for (DungeonLayout.Room r : l.rooms) {
         double[] c = labelSpot(l, r);
         float cx = mx + (float)c[0];
         float cy = my + (float)c[1];
         DungeonLayout.State state = r.state() == DungeonLayout.State.OPEN && Dungeon.clearedHere(r) ? DungeonLayout.State.CLEARED : r.state();
         boolean done = state == DungeonLayout.State.CLEARED || state == DungeonLayout.State.FAILED;
         String puzzle = !this.names.on() || done && this.marks.on() ? null : Dungeon.puzzle(r);
         if (puzzle != null) {
            Matrix3x2fStack pose = g.pose();
            pose.pushMatrix();
            pose.translate(cx, cy);
            pose.scale(0.5F, 0.5F);
            List<String> lines = Draw.wrap(font, puzzle, (int)(rs * 2.2F));

            for (int i = 0; i < lines.size(); i++) {
               g.text(font, lines.get(i), -font.width(lines.get(i)) / 2, i * 9 - lines.size() * 9 / 2, -1, true);
            }

            pose.popMatrix();
         } else if (this.marks.on()) {
            String m = switch (state) {
               case CLEARED -> "§a✔";
               case FAILED -> "§c✖";
               case UNSEEN -> "§7?";
               default -> "";
            };
            if (!m.isEmpty()) {
               g.text(font, m, (int)cx - font.width(m) / 2, (int)cy - 4, -1, true);
            }
         }
      }
   }

   private static int hinted(DungeonLayout l, DungeonLayout.Room r) {
      for (DungeonLayout.Door d : l.doors) {
         if ((d.a() == r.id() || d.b() == r.id()) && d.hint() != null) {
            DungeonLayout.Room other = l.room(d.a() == r.id() ? d.b() : d.a());
            if (other == null || other.state() != DungeonLayout.State.UNSEEN) {
               return d.hint().colour;
            }
         }
      }

      return -12698042;
   }

   private static double[] labelSpot(DungeonLayout l, DungeonLayout.Room r) {
      double[] c = r.centre(l);
      if (r.cells().size() != 3) {
         return c;
      } else {
         int x0 = Integer.MAX_VALUE;
         int x1 = Integer.MIN_VALUE;
         int y0 = Integer.MAX_VALUE;
         int y1 = Integer.MIN_VALUE;

         for (int[] k : r.cells()) {
            x0 = Math.min(x0, k[0]);
            x1 = Math.max(x1, k[0]);
            y0 = Math.min(y0, k[1]);
            y1 = Math.max(y1, k[1]);
         }

         if (x0 != x1 && y0 != y1) {
            for (int[] k : r.cells()) {
               boolean across = false;
               boolean down = false;

               for (int[] o : r.cells()) {
                  if (o[1] == k[1] && Math.abs(o[0] - k[0]) == 1) {
                     across = true;
                  }

                  if (o[0] == k[0] && Math.abs(o[1] - k[1]) == 1) {
                     down = true;
                  }
               }

               if (across && down) {
                  return new double[]{l.originX + k[0] * l.pitch + l.roomSize / 2.0, l.originY + k[1] * l.pitch + l.roomSize / 2.0};
               }
            }

            return c;
         } else {
            return c;
         }
      }
   }

   private static boolean has(DungeonLayout.Room r, int x, int y) {
      for (int[] c : r.cells()) {
         if (c[0] == x && c[1] == y) {
            return true;
         }
      }

      return false;
   }

   private void drawRaw(GuiGraphicsExtractor g, int mx, int my, MapItemSavedData data) {
      int hash = Arrays.hashCode(data.colors);
      if (this.raw == null || hash != this.rawHash) {
         this.rawHash = hash;
         if (this.raw == null) {
            this.raw = new DynamicTexture(() -> "Zenith dungeon map", 128, 128, false);
            Minecraft.getInstance().getTextureManager().register(RAW, this.raw);
         }

         NativeImage img = this.raw.getPixels();

         for (int i = 0; i < 16384 && i < data.colors.length; i++) {
            int packed = data.colors[i] & 255;
            if (packed == 34) {
               packed = 30;
            }

            img.setPixel(i % 128, i / 128, packed / 4 == 0 ? 0 : MapColor.getColorFromPackedId(packed) | 0xFF000000);
         }

         this.raw.upload();
      }

      g.blit(RenderPipelines.GUI_TEXTURED, RAW, mx, my, 0.0F, 0.0F, 128, 128, 128, 128, 128, 128);
   }

   private void drawPlayers(GuiGraphicsExtractor g, Minecraft mc, int mx, int my, MapItemSavedData data, DungeonLayout layout) {
      MapFit fit = Dungeon.fit();
      float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
      if (fit.ready() && mc.level != null) {
         List<AbstractClientPlayer> players = mc.level.players();
         Set<Long> drawn = new HashSet<>();

         for (AbstractClientPlayer p : players) {
            if (p != mc.player && !p.isInvisible() && p.getUUID().version() == 4) {
               drawn.add(mark(fit, p, pt));
               this.head(g, mx, my, fit, p, pt, -13750730);
            }
         }

         for (MapDecoration d : data.getDecorations()) {
            double px = Dungeon.pixel(d.x());
            double py = Dungeon.pixel(d.y());
            boolean near = Math.hypot(px - fit.mapX(mc.player.getX()), py - fit.mapY(mc.player.getZ())) < 3.0;
            if (!near && !drawn.stream().anyMatch(k -> Math.hypot((k >> 32) / 10.0 - px, (int)k.longValue() / 10.0 - py) < 4.0)) {
               arrow(g, mx + (float)px, my + (float)py, d.rot() * 22.5F, -11557889);
            }
         }

         this.head(g, mx, my, fit, mc.player, pt, -11141291);
      } else {
         for (MapDecoration dx : data.getDecorations()) {
            arrow(g, mx + (float)Dungeon.pixel(dx.x()), my + (float)Dungeon.pixel(dx.y()), dx.rot() * 22.5F, -1);
         }
      }
   }

   private static long mark(MapFit fit, Player p, float pt) {
      double x = fit.mapX(Mth.lerp(pt, p.xo, p.getX()));
      double y = fit.mapY(Mth.lerp(pt, p.zo, p.getZ()));
      return Math.round(x * 10.0) << 32 | Math.round(y * 10.0) & 4294967295L;
   }

   private void head(GuiGraphicsExtractor g, int mx, int my, MapFit fit, AbstractClientPlayer p, float pt, int ring) {
      double x = fit.mapX(Mth.lerp(pt, p.xo, p.getX()));
      double y = fit.mapY(Mth.lerp(pt, p.zo, p.getZ()));
      if (!(x < -4.0) && !(y < -4.0) && !(x > 132.0) && !(y > 132.0)) {
         float yaw = Mth.lerp(pt, p.yRotO, p.getYRot());
         float cx = mx + (float)x;
         float cy = my + (float)y;
         if (!this.heads.on()) {
            arrow(g, cx, cy, yaw + 180.0F, ring);
         } else {
            Matrix3x2fStack pose = g.pose();
            pose.pushMatrix();
            pose.translate(cx, cy);
            pose.rotate((float)Math.toRadians(yaw + 180.0F));
            g.fill(-5, -5, 5, 5, ring);
            PlayerFaceExtractor.extractRenderState(g, p.getSkin(), -4, -4, 8);
            g.fill(-1, -7, 1, -5, ring);
            pose.popMatrix();
         }
      }
   }

   private static void arrow(GuiGraphicsExtractor g, float cx, float cy, float deg, int color) {
      Matrix3x2fStack pose = g.pose();
      pose.pushMatrix();
      pose.translate(cx, cy);
      pose.rotate((float)Math.toRadians(deg));

      for (int i = 0; i < 5; i++) {
         g.fill(-i / 2 - 1, -3 + i, i / 2 + 1, -2 + i, color);
      }

      g.fill(-1, 2, 1, 4, color);
      pose.popMatrix();
   }

   private final class Widget implements Hud.Element {
      private Widget() {
         Objects.requireNonNull(DungeonMap.this);
         super();
      }

      @Override
      public boolean switchedOn() {
         return DungeonMap.this.enabled();
      }

      @Override
      public String id() {
         return "dungeonmap";
      }

      @Override
      public String name() {
         return "Dungeon map";
      }

      @Override
      public float defaultX() {
         return 0.005F;
      }

      @Override
      public float defaultY() {
         return 0.25F;
      }

      @Override
      public int[] size(boolean sample) {
         if (sample) {
            return new int[]{136, 136};
         } else {
            Minecraft mc = Minecraft.getInstance();
            return DungeonMap.this.enabled() && !mc.options.hideGui && Area.inDungeon() && Dungeon.data(mc) != null ? new int[]{136, 136} : null;
         }
      }

      @Override
      public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
         Minecraft mc = Minecraft.getInstance();
         HudStyle.panel(g, x, y, 136, 136);
         int mx = x + 4;
         int my = y + 4;
         MapItemSavedData data = sample ? null : Dungeon.data(mc);
         DungeonLayout layout = Dungeon.layout();
         if (!sample && data != null) {
            if (DungeonMap.this.clean.on() && layout != null) {
               DungeonMap.this.drawClean(g, mx, my, layout);
            } else {
               DungeonMap.this.drawRaw(g, mx, my, data);
            }

            DungeonMap.this.drawPlayers(g, mc, mx, my, data, layout);
         } else {
            Draw.textCentered(g, mc.font, "Dungeon map", x + 4 + 64, y + 4 + 64 - 4, -6645082);
         }
      }
   }
}
