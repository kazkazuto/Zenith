package dev.zenith.feature.combat;

import dev.zenith.core.Category;
import dev.zenith.core.Entities;
import dev.zenith.feature.Panel;
import dev.zenith.ui.Draw;
import dev.zenith.ui.HudStyle;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import dev.zenith.core.Chat;
import dev.zenith.core.Text;
import dev.zenith.setting.BoolSetting;

/**
 * Your slayer boss's name tag as a HUD panel: whose it is, its level, health, phase and timer, in the server's colors.
 * The boss is found by the "(your name)'s SLAYER BOSS" the server floats over it.
 */
public final class SlayerBoss extends Panel {
	/** "Voidbound III enters phase 2!". */
	private static final Pattern PHASE = Pattern.compile("(?i)^\\W*(Voidbound [IV]+|Umbral Wyrmling|Dreadfang Drake|Abyssal Harbinger|Endermauler|Nihil[^!]*?) enters phase (\\d+)");
	/** Health on a name tag: "7.5B/15B", or a number by a heart. */
	private static final Pattern HEALTH = Pattern.compile("[\\d.,]+[KMBT]?\\s*/\\s*[\\d.,]+[KMBT]?|[\\d.,]+[KMBT]?\\s*\u2764");

	/** Nihil's fight by health, from the server's own phase guide: the share it starts above, its name, what to do. */
	private record Stage(double above, String name, int seconds, String... tips) {
	}

	private static final Stage[] NIHIL = {
			new Stage(.80, "1 \u00b7 Opening Combat", 0, "Dodge cleaves, lines and rings", "Hit him after each cast"),
			new Stage(.60, "2 \u00b7 Void Hunt & Siphon", 0, "Dodge echoes and 3 dashes", "Exposed: 6 melee hits in 4s"),
			new Stage(.50, "3 \u00b7 The Abyss Remembers", 30, "Kill the Reflection", "Strike when Mirror Guard opens"),
			new Stage(.40, "4 \u00b7 Wraithstorm", 0, "Kill 2 waves of Wraiths", "Then 6 melee hits in 7s"),
			new Stage(.30, "5 \u00b7 Riftblade Ascension", 0, "Bait Riftblade Lock through him", "2 locked passes expose him"),
			new Stage(.20, "6 \u00b7 The Null Dominion", 0, "Avoid the 2 rotating beams", "Dodge the marked attacks"),
			new Stage(.05, "7 \u00b7 Oblivion Incarnate", 0, "Dodge 3 rush strikes", "Event Horizon: get past inner ring"),
			new Stage(-1, "Final Eclipse", 12, "Finish him, or escape the blast")};
	/** "7.5B/40B", a share off a boss bar, or what's left by a heart. */
	private static final Pattern OF = Pattern.compile("([\\d.,]+)\\s*([KMBT]?)\\s*/\\s*([\\d.,]+)\\s*([KMBT]?)");
	private static final Pattern SHARE = Pattern.compile("([\\d.]+)%");
	private static final Pattern LEFT = Pattern.compile("([\\d.,]+)\\s*([KMBT]?)\\s*\u2764");
	private static final double NIHIL_HEALTH = 40e9;

	private final BoolSetting guide = add(new BoolSetting("guide", "Nihil phase tips", "While you fight Nihil, which phase he's in and what to do, under his health.", true));
	private final BoolSetting outline = add(new BoolSetting("outline", "Boss outline", "A box around your boss's body that stays on, for when the server's own glow flickers off. Walls hide it.", true));
	private final BoolSetting tracer = add(new BoolSetting("line", "Line to boss", "A line from you to your boss's body, or to the mini bosses while they are up.", false));
	private final BoolSetting glow = add(new BoolSetting("glow", "Box glow", "A soft glow around the boss outline, in the same color.", false));
	private final BoolSetting voidbound = add(new BoolSetting("forVoidbound", "Voidbound slayer", "Show this for Voidbound bosses (Nihil and the rest).", true));
	private final BoolSetting voidgloom = add(new BoolSetting("forVoidgloom", "Voidgloom slayer", "Show this for the Voidgloom Seraph.", true));
	private final BoolSetting revenant = add(new BoolSetting("forRevenant", "Revenant slayer", "Show this for the Revenant Horror.", true));
	private final BoolSetting sven = add(new BoolSetting("forSven", "Wolf slayer", "Show this for the Sven Packmaster and Fenrir.", true));
	private final dev.zenith.setting.ColorSetting outlineColor = add(new dev.zenith.setting.ColorSetting("outlineColor", "Outline color", "The box's and the line's color.", 0xFFB060FF));
	private int bossId = -1;
	/** The mini bosses a phase spawned, and when one was last seen: between two waves of them there is a moment with none. */
	private java.util.Set<Integer> miniBodies = java.util.Set.of();
	private long miniSeen;
	private Stage stage;
	private long stagedAt;

	private List<FormattedCharSequence> lines = List.of();
	private long seen, phasedAt;
	private int phase;

	public SlayerBoss() {
		super("slayerBoss", "Slayer Boss Info", "Your slayer boss's health, level and timer on screen, as its name tag says them, with Nihil's phases and his mini bosses. Pick which slayers it shows for.", Category.COMBAT, true, 0.02f, 0.58f);
	}

	@Override
	public void init() {
		super.init();
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		dev.zenith.core.World.paintFrame(this::paintBody);
		Chat.listen(l -> {
			String line = l.text().replaceAll("\u00a7.", "").strip();
			if (Chat.fromPlayer(line)) return;
			Matcher m = PHASE.matcher(line);
			if (m.find()) {
				phase = Integer.parseInt(m.group(2));
				phasedAt = System.currentTimeMillis();
			} else if (line.contains("SLAYER BOSS SLAIN") || line.contains("HAS BEEN DEFEATED") || line.startsWith("SLAYER QUEST FAILED")
					|| line.contains("has risen") || line.contains("SLAYER BOSS SPAWNING")) {
				phase = 0;
				stage = null;
				// The boss is gone: take the panel, box and line down now.
				if (!line.contains("SLAYER BOSS SPAWNING") && !line.contains("has risen")) {
					seen = 0;
					lines = List.of();
					bossId = -1;
				}
			}
		});
	}

	private void tick(Minecraft mc) {
		if (!enabled() || mc.level == null || mc.player == null) return;
		String mine = mc.getUser().getName() + "'s SLAYER BOSS";
		Entity tag = null;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (Entities.name(e).contains(mine)) {
				tag = e;
				break;
			}
		}
		// Some bosses carry "Spawned by: <you>" on their tag in place of "<you>'s SLAYER BOSS".
		if (tag == null) {
			String by = "spawned by: " + mc.getUser().getName().toLowerCase(java.util.Locale.ROOT);
			for (Entity e : mc.level.entitiesForRendering()) {
				if (e instanceof Display.TextDisplay || e.isInvisible() && e.getCustomName() != null) {
					if (Entities.name(e).toLowerCase(java.util.Locale.ROOT).contains(by)) {
						tag = e;
						break;
					}
				}
			}
		}
		if (tag == null) {
			bossId = -1;
			return;
		}
		bossId = bodyOf(mc, tag);
		// A dead boss's tag lingers a moment: its body being dead or at no health ends it here.
		if (bossId >= 0 && mc.level.getEntity(bossId) instanceof net.minecraft.world.entity.LivingEntity body && (!body.isAlive() || body.getHealth() <= 0f && body.deathTime > 0)) {
			seen = 0;
			lines = List.of();
			return;
		}
		// The rest of the tag is in the same text, or in others riding the same boss or floating with it.
		List<Entity> parts = new ArrayList<>();
		parts.add(tag);
		AABB around = new AABB(tag.position(), tag.position()).inflate(0.4, 1.5, 0.4);
		for (Entity e : mc.level.getEntities(tag, around)) {
			if (e instanceof Display.TextDisplay || e.isInvisible() && e.getCustomName() != null) parts.add(e);
		}
		parts.sort(Comparator.comparingDouble((Entity e) -> -e.getY()));
		List<FormattedCharSequence> out = new ArrayList<>();
		for (Entity e : parts) {
			Component text = e instanceof Display.TextDisplay d ? d.getText() : e.getCustomName();
			if (text == null) continue;
			for (FormattedCharSequence line : mc.font.split(text, 320)) if (mc.font.width(line) > 0 && !plain(line).strip().equals("Dinnerbone")) out.add(line);
		}
		String bossText = joined(out);
		double bossLeft = health(bossText);
		// A phase's mini boss takes the health's place until it's dead.
		java.util.Set<Integer> bodies = new java.util.HashSet<>();
		var mini = miniBoss(mc, tag, bodies);
		if (!bodies.isEmpty()) {
			miniBodies = bodies;
			miniSeen = System.currentTimeMillis();
		}
		if (mini != null) {
			out.removeIf(l -> HEALTH.matcher(plain(l)).find());
			out.add(0, mini.health());
			out.add(0, Component.literal("\u00a7e\u2694 " + mini.name()).getVisualOrderText());
		}
		show(out, bossText, bossLeft);
	}

	private record Mini(String name, FormattedCharSequence health) {
	}

	/** The mini boss a phase spawns, found by its name (written backwards in the Rift), with its health from the text beside it. */
	private static Mini miniBoss(Minecraft mc, Entity tag, java.util.Set<Integer> bodies) {
		Mini best = null;
		double near = Double.MAX_VALUE;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e == tag || e instanceof net.minecraft.world.entity.player.Player) continue;
			double away = e.distanceToSqr(mc.player);
			if (away > 48 * 48 || away >= near) continue;
			Component own = e instanceof Display.TextDisplay d ? d.getText() : e.getCustomName();
			if (own == null) continue;
			String name = miniName(Text.plain(own));
			if (name == null) continue;
			int body = e instanceof net.minecraft.world.entity.LivingEntity && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand) ? e.getId() : bodyOf(mc, e);
			if (body >= 0) bodies.add(body);
			FormattedCharSequence health = null;
			if (HEALTH.matcher(Text.plain(own)).find()) {
				for (FormattedCharSequence line : mc.font.split(own, 320)) if (HEALTH.matcher(plain(line)).find()) health = line;
			}
			if (health == null) {
				for (Entity o : mc.level.getEntities(e, e.getBoundingBox().inflate(.8, 2.2, .8))) {
					Component text = o instanceof Display.TextDisplay d ? d.getText() : o.getCustomName();
					if (text != null && HEALTH.matcher(Text.plain(text)).find()) {
						health = mc.font.split(text, 320).getFirst();
						break;
					}
				}
			}
			if (health == null) continue;
			best = new Mini(name, health);
			near = away;
		}
		return best;
	}

	/** "Abyssal Reflection" and its kin, from a name tag, forwards or backwards; null for anything else. */
	static String miniName(String tag) {
		for (String text : new String[]{tag, new StringBuilder(tag).reverse().toString()}) {
			String l = text.toLowerCase(java.util.Locale.ROOT);
			if (l.contains("abyssal reflection")) return "Abyssal Reflection";
			if (l.contains("wraith harbinger")) return "Wraith Harbinger";
			if (l.contains("abyssal wraith")) return "Abyssal Wraith";
		}
		return null;
	}

	private static String plain(FormattedCharSequence line) {
		StringBuilder out = new StringBuilder();
		line.accept((i, style, point) -> {
			out.appendCodePoint(point);
			return true;
		});
		return out.toString();
	}

	private static String joined(List<FormattedCharSequence> lines) {
		StringBuilder out = new StringBuilder();
		for (FormattedCharSequence line : lines) out.append(plain(line)).append('\n');
		return out.toString();
	}

	/** The mob itself, which the tag floats over: the nearest living thing under or in it that isn't a stand or a player. */
	private static int bodyOf(Minecraft mc, Entity tag) {
		Entity best = null;
		double near = Double.MAX_VALUE;
		for (Entity e : mc.level.getEntities(tag, tag.getBoundingBox().inflate(2.5, 4.5, 2.5).move(0, -2.5, 0))) {
			if (!(e instanceof net.minecraft.world.entity.LivingEntity) || e instanceof net.minecraft.world.entity.decoration.ArmorStand
					|| e instanceof net.minecraft.world.entity.player.Player) continue;
			double away = e.distanceToSqr(tag.getX(), tag.getY() - 1.5, tag.getZ());
			if (away < near) {
				near = away;
				best = e;
			}
		}
		return best == null ? -1 : best.getId();
	}

	/** Every frame, so the box and the line keep up with the boss, which the server's own glow doesn't always. */
	private void paintBody() {
		if (!enabled() || !outline.on() && !tracer.on()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || System.currentTimeMillis() - seen > FRESH) return;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		int colour = 0xFF000000 | outlineColor.get() & 0xFFFFFF;
		// While a phase's mini bosses are up the box and the line are on them; a moment after the last one is gone, back on the boss.
		List<Entity> marked = new java.util.ArrayList<>();
		if (System.currentTimeMillis() - miniSeen < 4_000) {
			for (int id : miniBodies) {
				Entity mini = mc.level.getEntity(id);
				if (mini != null && mini.isAlive()) marked.add(mini);
			}
		}
		if (marked.isEmpty() && bossId >= 0) {
			Entity boss = mc.level.getEntity(bossId);
			if (boss != null && boss.isAlive()) marked.add(boss);
		}
		for (Entity e : marked) {
			AABB box = e.getBoundingBox().move(e.getPosition(pt).subtract(e.position())).inflate(.05);
			// Both are drawn in the world like anything else, so a wall in the way hides them.
			if (outline.on()) dev.zenith.core.World.box(box, colour, true, true, false);
			if (outline.on() && glow.on()) {
				// Wider boxes, fainter each time, for a soft edge.
				for (int i = 1; i <= 4; i++) {
					int faint = (colour & 0xFFFFFF) | ((0x50 - i * 0x12) << 24);
					dev.zenith.core.World.tint(box.inflate(i * .07), faint, false);
				}
			}
			if (tracer.on()) dev.zenith.core.World.line(mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(0.5)), box.getCenter(), colour, 1.5f, false);
		}
	}

	private void show(List<FormattedCharSequence> out, String bossText, double bossLeft) {
		// A phase call is only good for the fight it was made in.
		if (guide.on() && bossText.toLowerCase(java.util.Locale.ROOT).contains("nihil")) nihil(out, bossLeft);
		else if (phase > 0 && System.currentTimeMillis() - phasedAt < 600_000) out.add(Component.literal("\u00a7dPhase " + phase).getVisualOrderText());
		String l = bossText.toLowerCase(java.util.Locale.ROOT);
		title = l.contains("nihil") || l.contains("endermauler") || l.contains("harbinger") || l.contains("drake") || l.contains("wyrmling") ? "Voidbound Slayer"
				: l.contains("voidgloom") || l.contains("seraph") ? "Voidgloom Slayer" : l.contains("revenant") || l.contains("horror") ? "Revenant Slayer" : l.contains("sven") || l.contains("fenrir") ? "Wolf Slayer" : "Slayer Boss";
		boolean wanted = switch (title) {
			case "Voidbound Slayer" -> voidbound.on();
			case "Voidgloom Slayer" -> voidgloom.on();
			case "Revenant Slayer" -> revenant.on();
			case "Wolf Slayer" -> sven.on();
			default -> true;
		};
		if (!wanted) {
			lines = List.of();
			seen = 0;
			return;
		}
		lines = out;
		seen = System.currentTimeMillis();
	}

	private String title = "Slayer Boss";

	/** How much of the boss is left, 0 to 1, or -1 when its tag doesn't say. */
	static double health(String text) {
		Matcher m = OF.matcher(text);
		if (m.find()) return amount(m.group(1), m.group(2)) / amount(m.group(3), m.group(4));
		m = SHARE.matcher(text);
		if (m.find()) return Double.parseDouble(m.group(1)) / 100;
		m = LEFT.matcher(text);
		return m.find() ? amount(m.group(1), m.group(2)) / NIHIL_HEALTH : -1;
	}

	private static double amount(String number, String unit) {
		double value;
		try {
			value = Double.parseDouble(number.replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
		return value * switch (unit) {
			case "K" -> 1e3;
			case "M" -> 1e6;
			case "B" -> 1e9;
			case "T" -> 1e12;
			default -> 1;
		};
	}

	private void nihil(List<FormattedCharSequence> out, double left) {
		if (left < 0) return;
		Stage now = NIHIL[NIHIL.length - 1];
		for (Stage s : NIHIL) {
			if (left > s.above()) {
				now = s;
				break;
			}
		}
		if (now != stage) {
			stage = now;
			stagedAt = System.currentTimeMillis();
		}
		long counted = now.seconds() == 0 ? 0 : Math.max(0, now.seconds() - (System.currentTimeMillis() - stagedAt) / 1000);
		out.add(Component.literal("\u00a7d" + now.name() + (now.seconds() == 0 ? "" : " \u00a7e" + counted + "s")).getVisualOrderText());
		for (String tip : now.tips()) out.add(Component.literal("\u00a77" + tip).getVisualOrderText());
		// The towers come partway through the second phase.
		if (now == NIHIL[1] && left <= .70) out.add(Component.literal("\u00a7bTowers: shoot 3 crystals, 2 hits each").getVisualOrderText());
	}

	private List<FormattedCharSequence> current(boolean sample) {
		if (enabled() && System.currentTimeMillis() - seen < FRESH) return lines;
		if (!sample) return List.of();
		List<FormattedCharSequence> out = new ArrayList<>();
		for (String line : new String[]{"§f4:28", "§cYour SLAYER BOSS", "§7[Lv140] §cEndermauler", "§a7.5B§f/§a15B§c❤"})
			out.add(Component.literal(line).getVisualOrderText());
		return out;
	}

	@Override
	protected List<Row> rows(boolean sample) {
		return List.of();
	}

	/** Which line is the health, or -1. */
	private static int healthLine(List<FormattedCharSequence> show) {
		for (int i = 0; i < show.size(); i++) {
			StringBuilder plain = new StringBuilder();
			show.get(i).accept((n, style, point) -> {
				plain.appendCodePoint(point);
				return true;
			});
			if (HEALTH.matcher(plain).find()) return i;
		}
		return -1;
	}

	private static double fraction(FormattedCharSequence line) {
		StringBuilder plain = new StringBuilder();
		line.accept((n, style, point) -> {
			plain.appendCodePoint(point);
			return true;
		});
		return health(plain.toString());
	}

	private static final float BIG = 1.7f;
	/** How long what was last read stays up: short, so the panel is gone almost as soon as the boss is. */
	private static final long FRESH = 350;

	@Override
	public int[] size(boolean sample) {
		List<FormattedCharSequence> show = current(sample);
		if (show.isEmpty()) return null;
		Font font = Minecraft.getInstance().font;
		int hp = healthLine(show), w = font.width(title) + 16, h = 17;
		for (int i = 0; i < show.size(); i++) {
			if (i == hp) {
				w = Math.max(w, Math.round(font.width(show.get(i)) * BIG) + 14);
				h += Math.round(9 * BIG) + 10;
			} else {
				w = Math.max(w, font.width(show.get(i)) + 14);
				h += 10;
			}
		}
		return new int[]{Math.max(w, 120), h};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		int[] size = size(sample);
		if (size == null) return;
		Font font = Minecraft.getInstance().font;
		HudStyle.panel(g, x, y, size[0], size[1]);
		Draw.text(g, font, title, x + 7, y + 4, HudStyle.accent(x, y));
		List<FormattedCharSequence> show = current(sample);
		int hp = healthLine(show), at = y + 15;
		// The health first and big, with a bar under it, then the rest of the tag.
		if (hp >= 0) {
			FormattedCharSequence line = show.get(hp);
			float width = font.width(line) * BIG;
			g.pose().pushMatrix();
			g.pose().translate(x + (size[0] - width) / 2, at);
			g.pose().scale(BIG, BIG);
			g.text(font, line, 0, 0, 0xFFFFFFFF);
			g.pose().popMatrix();
			at += Math.round(9 * BIG) + 2;
			double left = Math.clamp(sample ? .5 : fraction(line), 0, 1);
			int bar = size[0] - 16;
			Draw.rect(g, x + 8, at, bar, 5, 0xA0000000);
			Draw.rect(g, x + 8, at, (int) Math.round(bar * left), 5, left > .5 ? 0xFF55DD55 : left > .25 ? 0xFFEEBB33 : 0xFFEE4444);
			at += 8;
		}
		for (int i = 0; i < show.size(); i++) {
			if (i == hp) continue;
			g.text(font, show.get(i), x + (size[0] - font.width(show.get(i))) / 2, at, 0xFFFFFFFF);
			at += 10;
		}
	}
}
