package dev.zenith.feature.mining;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.feature.Waypoints;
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
   private final BoolSetting mark = this.add(new BoolSetting("mark", "Star waypoint", "A box, a beam and the distance on your next fallen star.", true));
   private final BoolSetting path = this.add(new BoolSetting("path", "Path", "A line along the ground to the star, round what's in the way.", true));
   private final BoolSetting tracer = this.add(new BoolSetting("tracer", "Tracer", "A straight line from your crosshair to the star.", false));
   private final ColorSetting colour = this.add(new ColorSetting("colour", "Color", "The color of the waypoint and its lines.", -10133));
   private Vec3 star;
   private String which = "";
   private List<Vec3> way = List.of();
   private BlockPos walkedFrom;
   private BlockPos walkedTo;
   private int ticks;

   public StarfallTrail() {
      super("starfallTrail", "Orion Star Waypoints", "Marks your next fallen star in Orion's Starfall and draws the way to it.", Category.MINING, true);
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);
      World.paint(this::paint);
   }

   private void tick(Minecraft mc) {
      if (this.enabled() && mc.level != null && mc.player != null && Area.inEnd()) {
         if (++this.ticks % 5 == 0) {
            this.star = null;

            for (Entity entity : mc.level.entitiesForRendering()) {
               if (entity instanceof TextDisplay) {
                  Matcher label = STAR.matcher(Entities.name(entity));
                  if (label.find()) {
                     this.star = entity.position().add(0.0, -2.2, 0.0);
                     this.which = label.group(1);
                     break;
                  }
               }
            }

            if (this.star != null && this.path.on()) {
               this.walk(mc);
            }
         }
      } else {
         this.star = null;
      }
   }

   private void walk(Minecraft mc) {
      BlockPos from = BlockPos.containing(mc.player.getX(), mc.player.getY() + 0.2, mc.player.getZ());
      BlockPos to = BlockPos.containing(this.star);
      if (!from.equals(this.walkedFrom) || !to.equals(this.walkedTo)) {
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
         this.way = found.path().stream().map(s -> new Vec3(s.x() + 0.5, s.y() + 0.3, s.z() + 0.5)).toList();
      }
   }

   private void paint() {
      Minecraft mc = Minecraft.getInstance();
      if (this.enabled() && this.star != null && mc.player != null) {
         int argb = this.colour.argb();
         if (this.mark.on()) {
            Waypoints.mark(mc, this.star, "Star " + this.which, argb);
         }

         if (this.tracer.on()) {
            World.tracer(this.star.add(0.0, 0.5, 0.0), argb);
         }

         if (this.path.on()) {
            Vec3 from = mc.player.position().add(0.0, 0.3, 0.0);

            for (int i = 1; i < this.way.size(); i++) {
               World.ribbon(from, this.way.get(i), argb, 0.25, true);
               from = this.way.get(i);
            }

            World.ribbon(from, this.star.add(0.0, 1.0, 0.0), argb, 0.25, true);
         }
      }
   }
}
