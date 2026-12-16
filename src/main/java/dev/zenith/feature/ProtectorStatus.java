package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Endstone Protector's stage and the kills left until it spawns. Both are the server's own numbers, read from its
 * "Protector: ..." line in the tab list (or sidebar), so nothing is counted or guessed here. When it spawns you get an
 * alert (ProtectorAlert), and a waypoint (ProtectorWaypoint), each switched on its own.
 */
public final class ProtectorStatus extends Feature implements Hud.Element {
	private static final Pattern RISING = Pattern.compile("(?i)^\\W*Protector:\\s*Rising\\s*\\(Tier\\s*(\\d+)\\s*/\\s*(\\d+)(?:\\s*,\\s*([\\d,]+)[^)]*)?\\)");
	private static final Pattern RESTING = Pattern.compile("(?i)^\\W*Protector:\\s*Resting(?:\\s*\\(([^)]*)\\))?");
	private static final Pattern UP = Pattern.compile("(?i)^\\W*Protector:\\s*(?:Spawned|Alive)");

	/** What to show: the stage line and, when the server gives it, the number after it. */
	record Status(String stage, String left) {
	}

	/** The server's own announcements; a player's chat line starts with their name, so it can't match. */
	private static final Pattern SPAWNED = Pattern.compile("(?i)^\\W*the endstone protector has emerged from the ground!");
	private static final Pattern DEFEATED = Pattern.compile("(?i)^\\W*(?:the )?endstone protector (?:has been defeated|down)");

	private Status status;
	private Object level;

	public ProtectorStatus() {
		super("protectorStatus", "Protector Tracker", "Counts down to the Endstone Protector: its stage and the kills left in this lobby.", Category.TRACKERS, true);
	}

	@Override
	public void init() {
		Hud.register(this);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != level) {
				level = mc.level;
				status = null;
			}
			if (mc.player == null || mc.level == null) return;
			if (mc.player.tickCount % 10 == 0) look(mc);
		});
	}

	/** For the tests: whether a server line announces the spawn. */
	public static boolean spawnLine(String line) {
		return SPAWNED.matcher(line).find();
	}

	private void look(Minecraft mc) {
		status = enabled() ? read(mc) : null;
	}

	static boolean defeatedLine(String line) {
		return DEFEATED.matcher(line).find();
	}

	/** For the tests: what a server line reads as. */
	public static String describe(String line) {
		return String.valueOf(parse(line));
	}

	static Status parse(String line) {
		Matcher m = RISING.matcher(line);
		if (m.find()) return new Status("Stage " + m.group(1) + "/" + m.group(2), m.group(3) == null ? "" : m.group(3) + " kills left");
		m = RESTING.matcher(line);
		if (m.find()) return new Status("Resting", m.group(1) == null ? "" : m.group(1));
		if (UP.matcher(line).find()) return new Status("Spawned!", "");
		return null;
	}

	static Status read(Minecraft mc) {
		if (mc.getConnection() != null) {
			for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
				if (info.getTabListDisplayName() == null) continue;
				Status s = parse(Text.plain(info.getTabListDisplayName()).trim());
				if (s != null) return s;
			}
		}
		Scoreboard board = mc.level.getScoreboard();
		Objective side = board.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (side == null) return null;
		for (PlayerScoreEntry e : board.listPlayerScores(side)) {
			PlayerTeam team = board.getPlayersTeam(e.owner());
			Status s = parse(Text.plain(PlayerTeam.formatNameForTeam(team, e.ownerName())).trim());
			if (s != null) return s;
		}
		return null;
	}

	@Override
	public String id() {
		return "protector";
	}

	@Override
	public String name() {
		return "Protector tracker";
	}

	@Override
	public float defaultX() {
		return 0.005f;
	}

	@Override
	public float defaultY() {
		return 0.22f;
	}

	private String line(boolean sample) {
		Status s = status;
		if (s == null) {
			if (!sample) return null;
			s = new Status("Stage 3/5", "120 kills left");
		}
		return "§7Protector §f" + s.stage() + (s.left().isEmpty() ? "" : "  §e" + s.left());
	}

	@Override
	public int[] size(boolean sample) {
		Minecraft mc = Minecraft.getInstance();
		if (!sample && (!enabled() || mc.options.hideGui)) return null;
		String line = line(sample);
		return line == null ? null : new int[]{mc.font.width(line) + 13, 13};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		int[] size = size(sample);
		if (size == null) return;
		Font font = Minecraft.getInstance().font;
		HudStyle.panel(g, x, y, size[0], size[1]);
		Draw.text(g, font, HudStyle.plain(line(sample)), x + 7, y + 3, HudStyle.text());
	}
}
