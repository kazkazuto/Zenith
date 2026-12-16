package dev.zenith.feature.dungeon.puzzle;

import dev.zenith.core.World;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The two puzzles that are talked rather than built: Oruo's quiz and the Three Weirdos. */
final class TalkSolvers {
	private static final Pattern NPC = Pattern.compile("^\\[NPC] (\\w[\\w -]{0,31}): (.+)$");
	/** The statements only the weirdo with the reward ever says. */
	private static final List<Pattern> HOLDS_IT = List.of(
			Pattern.compile("the reward is not in my chest"),
			Pattern.compile("at least one of them(?:'s| is) lying, and the reward is not in .+'s chest"),
			Pattern.compile("my chest doesn't have the reward\\. we are all telling the truth"),
			Pattern.compile("my chest has the reward and i'm telling the truth"),
			Pattern.compile("the reward isn't in any of our chests"),
			Pattern.compile("both of them are telling the truth\\. also, .+ has the reward in their chest"));
	private static final Pattern HEADER = Pattern.compile("^Question #\\d+$");
	private static final Pattern OPTION = Pattern.compile("^([\\u24B6-\\u24E9])\\s*(.+)$");
	private static final Map<String, List<String>> ANSWERS = new HashMap<>();

	private String weirdo, question, answer;
	private boolean asking;
	private final List<String> options = new ArrayList<>(), letters = new ArrayList<>();
	private Vec3 chest;
	private BlockPos pad;
	private int ticks;

	static void load() {
		try (InputStream in = TalkSolvers.class.getResourceAsStream("/assets/zenith/quiz-answers.txt")) {
			BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			for (String line = r.readLine(); line != null; line = r.readLine()) {
				int eq = line.indexOf('=');
				if (line.startsWith("#") || eq < 0) continue;
				ANSWERS.put(normal(line.substring(0, eq)), List.of(line.substring(eq + 1).trim().split("\\|")));
			}
		} catch (Exception e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read the quiz answers", e);
		}
	}

	private static String normal(String s) {
		return s.replace('\u2019', '\'').replaceAll("\\s+", " ").trim().replaceAll("[.?!]+$", "").toLowerCase(Locale.ROOT);
	}

	void reset() {
		weirdo = question = answer = null;
		asking = false;
		chest = null;
		pad = null;
		options.clear();
		letters.clear();
	}

	void weirdos(String line) {
		if (line.startsWith("PUZZLE SOLVED!") || line.startsWith("PUZZLE FAIL!") || line.startsWith("Three Weirdos has reset")) {
			weirdo = null;
			chest = null;
			return;
		}
		Matcher m = NPC.matcher(line);
		if (!m.matches()) return;
		String said = normal(m.group(2));
		if (HOLDS_IT.stream().noneMatch(p -> p.matcher(said).matches()) || m.group(1).equals(weirdo)) return;
		weirdo = m.group(1);
		chest = null;
		tell("§dThree Weirdos: §a" + weirdo + "§7's chest has the reward.");
	}

	void quiz(String line) {
		if (line.isEmpty()) return;
		if (HEADER.matcher(line).matches()) {
			asking = true;
			question = answer = null;
			pad = null;
			options.clear();
			letters.clear();
			return;
		}
		if (line.startsWith("[STATUE] Oruo") && line.contains("answered")) {
			answer = null;
			pad = null;
			return;
		}
		if (!asking) return;
		Matcher m = OPTION.matcher(line);
		if (!m.matches()) {
			if (question == null) question = normal(line);
			return;
		}
		letters.add(m.group(1));
		options.add(m.group(2).trim());
		if (options.size() < 3 || question == null) return;
		asking = false;
		for (int i = 0; i < options.size(); i++) {
			if (right(question, options.get(i))) {
				answer = options.get(i);
				tell("§dQuiz: §a" + letters.get(i) + " " + answer);
				return;
			}
		}
		tell("§dQuiz: §7I don't know this one.");
	}

	private static boolean right(String question, String option) {
		if (question.startsWith("what skyblock year is it")) {
			long year = (System.currentTimeMillis() - 1_560_275_700_000L) / 446_400_000L + 1;
			return option.matches("(?i)(?:year )?" + year);
		}
		List<String> known = ANSWERS.get(question);
		return known != null && known.stream().anyMatch(k -> normal(k).equals(normal(option)));
	}

	private static void tell(String text) {
		var player = Minecraft.getInstance().player;
		if (player != null) player.sendSystemMessage(Component.literal(text));
	}

	private static String label(Entity e) {
		String s = e instanceof Display.TextDisplay t ? t.getText().getString() : e.getCustomName() != null ? e.getCustomName().getString() : "";
		return s.replaceAll("§.", "").trim();
	}

	/** Finds where to click for whatever has been worked out. */
	void tick(Minecraft mc) {
		if (++ticks % 10 != 0 || weirdo == null && answer == null) return;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.distanceToSqr(mc.player) > 900) continue;
			String name = label(e);
			if (weirdo != null && (name.equals(weirdo) || name.endsWith("] " + weirdo))) {
				BlockPos at = e.blockPosition();
				double best = 17;
				for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -4, -4), at.offset(4, 4, 4))) {
					if (!mc.level.getBlockState(p).is(Blocks.CHEST) && !mc.level.getBlockState(p).is(Blocks.TRAPPED_CHEST)) continue;
					double d = Vec3.atCenterOf(p).distanceToSqr(e.position());
					if (d < best) {
						best = d;
						chest = Vec3.atCenterOf(p);
					}
				}
			}
			if (answer != null && normal(name.replaceFirst("^[\\u24B6-\\u24E9]\\s*", "")).equals(normal(answer))) {
				BlockPos p = e.blockPosition();
				for (int down = 0; down <= 3; down++, p = p.below()) {
					if (!mc.level.getBlockState(p).getCollisionShape(mc.level, p).isEmpty()) {
						pad = p;
						break;
					}
				}
			}
		}
	}

	void paint() {
		if (chest != null) World.box(new AABB(chest, chest).inflate(0.5), 0xFF5CE65C, true, true, true);
		if (pad != null) World.block(pad, 0xFF5CE65C, true, true);
	}
}
