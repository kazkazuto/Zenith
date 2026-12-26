package dev.zenith.feature.dungeon.puzzle;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.setting.BoolSetting;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

public final class PuzzleSolvers extends Feature {
   private final BoolSetting ticTacToe = this.add(new BoolSetting("ticTacToe", "Tic Tac Toe", "Your best move every turn, numbered through to the tie.", true));
   private final BoolSetting weirdos = this.add(new BoolSetting("weirdos", "Three Weirdos", "Names and marks the chest with the reward.", true));
   private final BoolSetting quiz = this.add(new BoolSetting("quiz", "Quiz", "Names Oruo's answer and marks where to click.", true));
   private final BoolSetting creeper = this.add(new BoolSetting("creeper", "Creeper Beams", "Joins the lantern pairs whose beam crosses the creeper.", true));
   private final BoolSetting iceFill = this.add(new BoolSetting("iceFill", "Ice Fill", "A path over every ice block once.", true));
   private final BoolSetting icePath = this.add(new BoolSetting("icePath", "Ice Path", "The silverfish's slides to the chest.", true));
   private final BoolSetting blaze = this.add(
      new BoolSetting("blaze", "Higher Or Lower", "Numbers the blazes in the order to shoot them, the next one in green.", true)
   );
   private final BlazeSolver blazes = new BlazeSolver();
   private final TicTacToeSolver board = new TicTacToeSolver();
   private final TalkSolvers talk = new TalkSolvers();
   private final BuiltSolvers built = new BuiltSolvers();
   private Object level;

   public PuzzleSolvers() {
      super(
         "puzzleSolvers",
         "Puzzle Solvers",
         "Dungeon puzzles: Tic Tac Toe, Three Weirdos, Quiz, Creeper Beams, Ice Fill, Ice Path and the blazes.",
         Category.DUNGEONS,
         true
      );
   }

   @Override
   public void init() {
      TalkSolvers.load();
      Chat.listen(l -> {
         if (this.enabled()) {
            for (String raw : l.text().split("\\R")) {
               String line = raw.trim();
               if (!Chat.fromPlayer(line) || line.startsWith("[NPC]") || line.startsWith("[STATUE]")) {
                  if (this.weirdos.on()) {
                     this.talk.weirdos(line);
                  }

                  if (this.quiz.on()) {
                     this.talk.quiz(line);
                  }
               }
            }
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);
      World.paint(() -> {
         if (this.active()) {
            if (this.ticTacToe.on()) {
               this.board.paint();
            }

            this.talk.paint();
            this.built.paint(Minecraft.getInstance());
            this.blazes.paint(Minecraft.getInstance());
         }
      });
   }

   private boolean active() {
      return this.enabled() && Area.inDungeon() && Minecraft.getInstance().level != null;
   }

   private void tick(Minecraft mc) {
      if (mc.level != this.level) {
         this.level = mc.level;
         this.board.reset();
         this.talk.reset();
         this.built.reset();
         this.blazes.reset();
      }

      if (mc.player != null && this.active()) {
         if (this.ticTacToe.on()) {
            this.board.tick(mc);
         } else {
            this.board.reset();
         }

         this.talk.tick(mc);
         if (this.blaze.on()) {
            this.blazes.tick(mc);
         } else {
            this.blazes.reset();
         }

         this.built.advance();
         if (this.creeper.on()) {
            this.built.creeper(mc);
         }

         if (this.iceFill.on()) {
            this.built.iceFill(mc);
         }

         if (this.icePath.on()) {
            this.built.icePath(mc);
         }

         if (!this.creeper.on() && !this.iceFill.on() && !this.icePath.on()) {
            this.built.reset();
         }
      }
   }

   public static List<Integer> test(int[] cells) {
      return TicTacToeSolver.line(cells);
   }
}
