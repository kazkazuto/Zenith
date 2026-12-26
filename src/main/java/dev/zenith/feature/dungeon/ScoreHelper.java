package dev.zenith.feature.dungeon;

import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Outbox;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.TextSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import dev.zenith.ui.Theme;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

public final class ScoreHelper extends Feature implements Hud.Element {
   private static final int NEW_RUN = 200;
   private final BoolSetting panel = this.add(
      new BoolSetting("panel", "Score panel", "Your score, what's missing to 300 and the rooms left. Move it in Edit HUD.", true)
   );
   private final BoolSetting message = this.add(
      new BoolSetting("message", "300 score message", "Big text and a sound on your screen the moment the score reaches 300.", true)
   );
   private final BoolSetting party = this.add(new BoolSetting("party", "Tell your party", "Also says it in party chat, once a run.", false));
   private final TextSetting words = this.add(new TextSetting("words", "Party message", "What party chat gets.", "300 score reached!", 100));
   private RunScore told;
   private RunScore now;
   private boolean reached;
   private int ticks;

   public ScoreHelper() {
      super("dungeonScore", "Dungeon Score", "A score panel with the rooms left, and a message at 300 score.", Category.DUNGEONS, true);
   }

   @Override
   public void init() {
      Dungeon.init();
      ZenithChannel.listen("dungeon", run -> this.told = new RunScore(run.count("score"), run.count("cleared"), run.count("rooms")));
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);
      Hud.register(this);
   }

   private void tick(Minecraft mc) {
      if (mc.level != null && Area.inDungeon()) {
         if (++this.ticks % 10 == 0) {
            this.now = ZenithChannel.dungeon() && this.told != null ? this.told : Dungeon.score();
            if (this.now != null) {
               if (this.now.score() < 200) {
                  this.reached = false;
               } else if (this.now.score() >= 300 && !this.reached) {
                  this.reached = true;
                  if (this.enabled()) {
                     this.announce(mc);
                  }
               }
            }
         }
      } else {
         this.told = this.now = null;
      }
   }

   private void announce(Minecraft mc) {
      if (this.message.on()) {
         mc.gui.setTimes(5, 60, 15);
         mc.gui
            .setSubtitle(
               Component.literal(
                  this.now.left() == 0 ? "§aEvery room is cleared" : "§7" + this.now.left() + (this.now.left() == 1 ? " room left" : " rooms left")
               )
            );
         mc.gui.setTitle(Component.literal("§6§l300 SCORE"));
         mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0F, 1.3F);
      }

      if (this.party.on() && !this.words.get().isBlank()) {
         Outbox.send("/pc " + this.words.get().strip());
      }
   }

   private static List<String[]> rows(RunScore run) {
      return List.of(
         new String[]{"§7Score", "§f" + run.score() + " " + run.grade()},
         new String[]{"§7To 300", run.missing() == 0 ? "§a✔" : "§e" + run.missing()},
         new String[]{"§7Rooms left", run.left() == 0 && run.rooms() > 0 ? "§a✔" : "§e" + run.left() + "§8/" + run.rooms()}
      );
   }

   @Override
   public String id() {
      return "dungeonScore";
   }

   @Override
   public String name() {
      return "Dungeon score";
   }

   @Override
   public float defaultX() {
      return 0.005F;
   }

   @Override
   public float defaultY() {
      return 0.04F;
   }

   @Override
   public boolean switchedOn() {
      return this.enabled() && this.panel.on();
   }

   @Override
   public int[] size(boolean sample) {
      return sample || this.switchedOn() && this.now != null && !Minecraft.getInstance().options.hideGui ? new int[]{100, 39} : null;
   }

   @Override
   public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
      RunScore run = !sample && this.now != null ? this.now : new RunScore(256, 14, 19);
      Font font = Minecraft.getInstance().font;
      HudStyle.panel(g, x, y, 100, 39);
      int row = y + 5;

      for (String[] text : rows(run)) {
         Draw.text(g, font, text[0], x + 6, row, Theme.TEXT);
         Draw.text(g, font, text[1], x + 94 - font.width(text[1]), row, Theme.TEXT);
         row += 11;
      }
   }
}
