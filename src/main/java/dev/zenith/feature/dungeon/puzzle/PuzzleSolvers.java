package dev.zenith.feature.dungeon.puzzle;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/** Answers and routes for the dungeon puzzle rooms. They only show you; nothing is clicked for you. */
public final class PuzzleSolvers extends Feature {
	private final BoolSetting ticTacToe = add(new BoolSetting("ticTacToe", "Tic Tac Toe", "Your best move every turn, numbered through to the tie.", true));
	private final BoolSetting weirdos = add(new BoolSetting("weirdos", "Three Weirdos", "Names and marks the chest with the reward.", true));
	private final BoolSetting quiz = add(new BoolSetting("quiz", "Quiz", "Names Oruo's answer and marks where to click.", true));
	private final BoolSetting creeper = add(new BoolSetting("creeper", "Creeper Beams", "Joins the lantern pairs whose beam crosses the creeper.", true));
	private final BoolSetting iceFill = add(new BoolSetting("iceFill", "Ice Fill", "A path over every ice block once.", true));
	private final BoolSetting icePath = add(new BoolSetting("icePath", "Ice Path", "The silverfish's slides to the chest.", true));

	private final TicTacToeSolver board = new TicTacToeSolver();
	private final TalkSolvers talk = new TalkSolvers();
	private final BuiltSolvers built = new BuiltSolvers();
	private Object level;

	public PuzzleSolvers() {
		super("puzzleSolvers", "Puzzle Solvers", "Dungeon puzzles: Tic Tac Toe, Three Weirdos, Quiz, Creeper Beams, Ice Fill and Ice Path.",
				Category.DUNGEONS, true);
	}

	@Override
	public void init() {
		TalkSolvers.load();
		Chat.listen(l -> {
			if (!enabled()) return;
			for (String raw : l.text().split("\\R")) {
				String line = raw.trim();
				if (Chat.fromPlayer(line) && !line.startsWith("[NPC]") && !line.startsWith("[STATUE]")) continue;
				if (weirdos.on()) talk.weirdos(line);
				if (quiz.on()) talk.quiz(line);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		World.paint(() -> {
			if (!active()) return;
			if (ticTacToe.on()) board.paint();
			talk.paint();
			built.paint(Minecraft.getInstance());
		});
	}

	private boolean active() {
		return enabled() && Area.inDungeon() && Minecraft.getInstance().level != null;
	}

	private void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			board.reset();
			talk.reset();
			built.reset();
		}
		if (mc.player == null || !active()) return;
		if (ticTacToe.on()) board.tick(mc);
		else board.reset();
		talk.tick(mc);
		built.advance();
		if (creeper.on()) built.creeper(mc);
		if (iceFill.on()) built.iceFill(mc);
		if (icePath.on()) built.icePath(mc);
		if (!creeper.on() && !iceFill.on() && !icePath.on()) built.reset();
	}

	/** For the game test: the best line through a tic tac toe board (0 empty, 1 X, 2 O). */
	public static java.util.List<Integer> test(int[] cells) {
		return TicTacToeSolver.line(cells);
	}
}
