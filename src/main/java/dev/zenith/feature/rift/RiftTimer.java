package dev.zenith.feature.rift;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.BossEvent.BossBarColor;
import org.joml.Matrix3x2fStack;

public final class RiftTimer extends Feature implements Hud.Element {
   private static RiftTimer instance;
   private final BoolSetting hideBar = this.add(new BoolSetting("hideBar", "Hide the boss bar", "The timer takes the rift boss bar's place.", true));

   public RiftTimer() {
      super("riftTimer", "Rift Timer", "Your time left in the rift, on a panel you can move in the HUD editor.", Category.RIFT, true);
      instance = this;
   }

   static boolean replacesBar() {
      return instance != null && instance.enabled() && instance.hideBar.on();
   }

   @Override
   public void init() {
      Hud.register(this);
   }

   @Override
   public String id() {
      return "rifttimer";
   }

   @Override
   public String name() {
      return "Rift timer";
   }

   @Override
   public float defaultX() {
      return 0.5F;
   }

   @Override
   public float defaultY() {
      return Rift.otherBars() ? 0.13F : 0.02F;
   }

   @Override
   public int[] size(boolean sample) {
      return sample || this.enabled() && Rift.clock() != null ? new int[]{104, 33} : null;
   }

   @Override
   public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
      Rift.Clock c = Rift.clock();
      if (c == null) {
         if (!sample) {
            return;
         }

         c = new Rift.Clock(2393, 0.95F, BossBarColor.PURPLE, false);
      }
      int color = switch (c.color()) {
         case PINK -> -37177;
         case BLUE -> -12601089;
         case RED -> -45747;
         case GREEN -> -10688932;
         case YELLOW -> -10163;
         case PURPLE -> -5153537;
         case WHITE -> -855310;
         default -> throw new MatchException(null, null);
      };
      Font font = Minecraft.getInstance().font;
      HudStyle.panel(g, x, y, 104, 33);
      String label = c.getOut() ? "GET OUT" : "THE RIFT";
      Draw.text(g, font, label, x + 52 - font.width(label) / 2, y + 4, color);
      String time = String.format(Locale.ROOT, "%d:%02d", c.seconds() / 60, c.seconds() % 60);
      Matrix3x2fStack pose = g.pose();
      pose.pushMatrix();
      pose.translate(x + 52, y + 14);
      pose.scale(1.5F, 1.5F);
      Draw.text(g, font, time, -font.width(time) / 2, 0, -1);
      pose.popMatrix();
      Draw.rect(g, x + 7, y + 28, 90, 2, 1358954495);
      Draw.rect(g, x + 7, y + 28, Math.round(90.0F * Math.clamp(c.progress(), 0.0F, 1.0F)), 2, color);
   }
}
