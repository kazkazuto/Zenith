package dev.zenith.feature.mining;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.feature.starfall.Starfall;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Hud;
import dev.zenith.ui.Draw;
import net.minecraft.world.phys.AABB;
import dev.zenith.feature.dungeon.TrailFinder;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.phys.Vec3;

public final class StarfallTrail extends Feature {
   private static final Pattern STAR = Pattern.compile("^✦ Fallen Star (\\d+/\\d+)");
   private static final double LABEL_ABOVE = 2.2;
   private static final int BAND = 24;
   private static final int BUDGET = 4000;
   private final BoolSetting mark = this.add(new BoolSetting("mark", "Star waypoint", "Glowing corners and a beacon mark the next star on your path.", true));
   private final BoolSetting path = this.add(new BoolSetting("path", "Path", "A line along the ground to the star, round what's in the way.", true));
   private final BoolSetting direction = this.add(new BoolSetting("direction", "Star direction", "A rotating arrow and the shortest turn to the next star. Move it in Edit HUD.", true));
   private final ColorSetting colour = this.add(new ColorSetting("colour", "Color", "The color of the waypoint and its lines.", -10133));
   private Vec3 star;
   private String which = "";
   private List<Vec3> way = List.of();
   private BlockPos walkedFrom;
   private BlockPos walkedTo;
   private int walkedAt;
   private boolean arrives;
   private int ticks;

   public StarfallTrail() {
      super("starfallTrail", "Orion Star Waypoints", "Marks your next fallen star in Orion's Starfall and draws the way to it.", Category.MINING, true);
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);
      World.paint(this::paint);
      Hud.register(new Bearing());
   }

   private void tick(Minecraft mc) {
      if (this.enabled() && mc.level != null && mc.player != null && Area.inEnd()) {
         boolean tagging = Starfall.tagging();
         if (tagging) this.star = Starfall.get().waypoint();
         if (++this.ticks % 5 == 0) {
            if (!tagging) this.star = findStar(mc);

            if (this.star != null && this.path.on()) {
               this.walk(mc);
            }
         }
      } else {
         this.star = null;
         this.walkedFrom = null;
      }
   }

   // Keep the waypoint usable when the separate Starfall panel or its tags are switched off.
   private Vec3 findStar(Minecraft mc) {
      for (Entity entity : mc.level.entitiesForRendering()) {
         if (!(entity instanceof TextDisplay)) continue;
         Matcher label = STAR.matcher(Entities.name(entity));
         if (label.find()) {
            this.which = label.group(1);
            return entity.position().add(0, -LABEL_ABOVE, 0);
         }
      }
      return null;
   }

   private void walk(Minecraft mc) {
      BlockPos from = BlockPos.containing(mc.player.getX(), mc.player.getY() + 0.2, mc.player.getZ());
      BlockPos to = BlockPos.containing(this.star);
      // The way is kept while you follow it, or it would flip between ways as good as each other with every step.
      // One that couldn't reach the star is looked for again once you're some way closer.
      boolean astray = this.walkedFrom != null && away(mc.player.position(), this.way) > 4;
      boolean closer = this.walkedFrom != null && !this.arrives && from.distSqr(this.walkedFrom) > 64;
      if (!to.equals(this.walkedTo) || this.walkedFrom == null || (astray || closer) && this.ticks - this.walkedAt >= 20) {
         this.walkedAt = this.ticks;
         this.walkedFrom = from;
         this.walkedTo = to;
         MutableBlockPos at = new MutableBlockPos();
         TrailFinder.Found found = TrailFinder.walk(
            (x, y, z) -> !mc.level.getBlockState(at.set(x, y, z)).getCollisionShape(mc.level, at).isEmpty(),
            new TrailFinder.Spot(from.getX(), from.getY(), from.getZ()),
            new TrailFinder.Spot(to.getX(), to.getY() + 1, to.getZ()),
            1.5,
            24,
            4000
         );
         this.arrives = found.reached();
         this.way = found.path().stream().map(s -> new Vec3(s.x() + 0.5, s.y() + 0.3, s.z() + 0.5)).toList();
      }
   }

   /** How far a place is from the nearest point of a way, and which of its lines that point is on. */
   private static double away(Vec3 at, List<Vec3> way) {
      int line = along(at, way);
      return way.isEmpty() ? 0 : Math.sqrt(line + 1 < way.size() ? nearest(at, way.get(line), way.get(line + 1)).distanceToSqr(at) : way.get(line).distanceToSqr(at));
   }

   /** The line of a way that's nearest to a place, by where it starts; of two as near, the one further along. */
   public static int along(Vec3 at, List<Vec3> way) {
      int best = 0;
      double least = Double.MAX_VALUE;
      for (int i = 0; i + 1 < way.size(); i++) {
         double far = nearest(at, way.get(i), way.get(i + 1)).distanceToSqr(at);
         if (far <= least + 1e-6) {
            least = far;
            best = i;
         }
      }
      return best;
   }

   private static Vec3 nearest(Vec3 at, Vec3 a, Vec3 b) {
      Vec3 line = b.subtract(a);
      double length = line.lengthSqr();
      return length < 1e-9 ? a : a.add(line.scale(Math.clamp(at.subtract(a).dot(line) / length, 0, 1)));
   }

   public static void beacon(Vec3 star, int color) {
      float pulse = .5f + .5f * (float) Math.sin(System.currentTimeMillis() % 1800 * Math.PI / 900);
      World.tint(new AABB(star.x - .51, star.y, star.z - .51, star.x + .51, star.y + 1.01, star.z + .51),
            Anim.withAlpha(color, .09f + .06f * pulse), true);
      for (int dx = -1; dx <= 1; dx += 2) {
         for (int dz = -1; dz <= 1; dz += 2) {
            Vec3 corner = star.add(dx * .55, 1.04, dz * .55);
            World.line(corner, corner.add(-dx * .31, 0, 0), color, 3, true);
            World.line(corner, corner.add(0, 0, -dz * .31), color, 3, true);
            World.line(corner, corner.add(0, -.34, 0), color, 3, true);
         }
      }
      Vec3 base = star.add(0, 1, 0), top = star.add(0, 2.15, 0);
      World.line(base, top, Anim.withAlpha(color, .22f), 8, true);
      World.line(base, top, color, 2, true);
      World.line(top, star.add(0, 12, 0), Anim.withAlpha(color, .5f), 1.5f, true);
      World.line(star.add(0, 12, 0), star.add(0, 60, 0), Anim.withAlpha(color, .22f), 1, true);
   }

   public static double turn(Vec3 delta, float yaw) {
      return net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(-delta.x, delta.z)) - yaw);
   }

   private final class Bearing implements Hud.PreparedElement {
      public String id() { return "starDirection"; }
      public String name() { return "Star Direction"; }
      public float defaultX() { return .5f; }
      public float defaultY() { return .36f; }
      public boolean centered() { return true; }
      public boolean switchedOn() { return enabled() && direction.on(); }

      public Hud.Layout prepare(boolean sample) {
         if (!sample && (!switchedOn() || star == null)) return null;
         var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
         Vec3 delta = sample ? new Vec3(6, -2, -12) : star.add(0, .5, 0).subtract(camera.position());
         return arrow(this, delta, sample ? 0 : camera.yRot(), "Next star", colour.argb());
      }
   }

   /** The arrow card: which way to turn for something this far from the camera, its name and how far it is. */
   public static Hud.Layout arrow(Hud.Element card, Vec3 delta, float yaw, String what, int color) {
      var font = Minecraft.getInstance().font;
      boolean vertical = delta.horizontalDistance() < .8;
      double angle = vertical ? 0 : turn(delta, yaw);
      long degrees = Math.round(Math.abs(angle));
      String side = angle < 0 ? "Left" : "Right";
      String aim = vertical ? (delta.y < 0 ? "Look down" : "Look up")
            : degrees <= 5 ? "Ahead" : (degrees >= 120 ? "Behind · " : "") + side + " " + degrees + "°";
      String distance = what + " · " + Math.round(delta.length()) + "m";
      int w = 34 + Math.max(font.width(aim), font.width(distance));
      return new Hud.Layout(new int[]{w, 28}, (g, x, y) -> {
         if (Hud.boxed()) {
            Draw.round(g, x, y, w, 28, 9, Anim.withAlpha(0xFF121322, .88f * Hud.opacity(card)));
            Draw.roundOutline(g, x, y, w, 28, 9, Anim.withAlpha(color, .48f * Hud.opacity(card)));
         }
         var pose = g.pose();
         pose.pushMatrix();
         pose.translate(x + 14, y + 14);
         pose.rotate((float) Math.toRadians(vertical && delta.y < 0 ? 180 : angle));
         pointer(g, color);
         pose.popMatrix();
         Draw.text(g, font, aim, x + 27, y + 5, color);
         Draw.text(g, font, distance, x + 27, y + 16, 0xFFEBE8F7);
      });
   }

   /** An arrow pointing up, about 22 tall around the origin: swept barbs, a shaft, a white tip and a dark edge. */
   private static void pointer(net.minecraft.client.gui.GuiGraphicsExtractor g, int color) {
      var pose = g.pose();
      pose.pushMatrix();
      // Drawn at half size from twice the rows, so the slopes stay smooth at any angle.
      pose.scale(.5f, .5f);
      var quads = new dev.zenith.ui.Quads(512);
      int edge = 0xE6101018;
      for (int dx = -2; dx <= 2; dx += 2)
         for (int dy = -2; dy <= 2; dy += 2)
            if (dx != 0 || dy != 0) shape(quads, dx, dy, edge, edge, edge);
      shape(quads, 0, 0, color, 0xFFFFFFFF, edge);
      quads.draw(g);
      pose.popMatrix();
   }

   private static void shape(dev.zenith.ui.Quads q, int dx, int dy, int body, int tip, int band) {
      for (int y = -22; y <= 21; y++) {
         int argb = y < -11 ? tip : y < -9 ? band : body;
         int wide = y <= 1 ? Math.round((y + 23) * .66f) : 4;
         // Past the barbs' back edge only the two barbs and the shaft are left.
         int gap = y > -7 && y <= 1 ? 4 + Math.round((y + 7) * 1.5f) : 0;
         if (gap > 4 && gap < wide) {
            q.add(dx - wide, dy + y, dx - gap, dy + y + 1, argb).add(dx + gap, dy + y, dx + wide, dy + y + 1, argb);
            q.add(dx - 4, dy + y, dx + 4, dy + y + 1, argb);
         } else if (gap >= wide && gap > 4) {
            q.add(dx - 4, dy + y, dx + 4, dy + y + 1, argb);
         } else {
            q.add(dx - wide, dy + y, dx + wide, dy + y + 1, argb);
         }
      }
   }

   private void paint() {
      Minecraft mc = Minecraft.getInstance();
      if (this.enabled() && this.star != null && mc.player != null) {
         int argb = this.colour.argb();
         if (this.mark.on()) {
            beacon(this.star, argb);
            if (!Starfall.tagging()) {
               long distance = Math.round(mc.player.position().distanceTo(this.star));
               World.text(this.star.add(0, LABEL_ABOVE, 0), "Star " + this.which + " §7" + distance + "m", 0xFFFFFFFF);
            }
         }

         if (this.path.on()) {
            // Where you are this very frame: your place only moves on with each tick, which made the line shake.
            Vec3 from = mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true)).add(0.0, 0.3, 0.0);

            for (int i = along(from, this.way) + 1; i < this.way.size(); i++) {
               World.ribbon(from, this.way.get(i), argb, 0.14, true);
               from = this.way.get(i);
            }

            World.ribbon(from, this.star.add(0.0, 1.0, 0.0), argb, 0.14, true);
         }
      }
   }
}
