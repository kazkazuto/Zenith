package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Hud;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Health and mana as two bars above the hotbar with the server's own numbers, in place of the hearts, armor and hunger.
 * The numbers are read from the action bar ("2,621/2,621❤ ... ✎ Mana 1,349/1,349") the moment it arrives, and taken
 * off it so they aren't written twice. Until the server has sent them, the game's own hearts stay.
 */
public final class StatBars extends Feature {
	private static final Pattern HEALTH = Pattern.compile("([\\d,]+)\\s*/\\s*([\\d,]+)\\s*❤");
	private static final Pattern MANA = Pattern.compile("✎\\s*(?:Mana:?\\s*)?([\\d,]+)\\s*/\\s*([\\d,]+)(?:\\s*Mana)?");
	private static final Pattern FIND = Pattern.compile("\\+?([\\d,]+)\\s*[✯✮★⭐]?\\s*Magic Find");
	/** The server repeats its action bar every second or so; this long without it and the bars step aside. */
	private static final long STALE = 8_000;
	private static final Pattern SKILL = Pattern.compile("\\+[\\d,.]+\\s+(?:Combat|Mining|Farming|Foraging|Fishing|Enchanting|Alchemy|Taming|Carpentry|Runecrafting|Social|Catacombs)(?:\\s+XP)?\\s*\\([^)]*\\)");
	private static final int WIDTH = 182;

	private static StatBars instance;

	public enum Look { APEC, ZENITH }

	private final ChoiceSetting<Look> look = add(new ChoiceSetting<>("look", "Style", "Apec: the Apec mod's bars above the hotbar, each movable in Edit HUD. Zenith: our own bars, fixed in place.", Look.APEC));
	private final BoolSetting attached = add(new BoolSetting("attached", "Numbers on the bars", "Apec style: each number stays on its bar and moves with it. Off: move the numbers on their own.", true));
	private final BoolSetting manaLost = add(new BoolSetting("manaLost", "Mana used", "Zenith's own count of what your mana just dropped by. Movable in Edit HUD.", true));
	private final BoolSetting healthLost = add(new BoolSetting("healthLost", "Health lost", "What your health just dropped by. Movable in Edit HUD.", true));
	private final BoolSetting gained = add(new BoolSetting("gained", "Show what you get back", "Also count health and mana coming back, in green.", false));
	private final BoolSetting serverUsed = add(new BoolSetting("serverUsed", "Server's mana used line", "The server's own \"-200 Mana (Wither Impact)\". Off: it's hidden.", false));
	private final BoolSetting abilityName = add(new BoolSetting("abilityName", "Ability name", "On the server's line, say which ability it was. Off: just the mana.", true));
	private final BoolSetting level = add(new BoolSetting("level", "Level beside the hotbar", "Your XP level and its bar move to the right of the hotbar.", true));
	private final ColorSetting healthColor = add(new ColorSetting("healthColor", "Health color", "The health bar and its numbers, in the Zenith style.", 0xFFA81E28));
	private final ColorSetting manaColor = add(new ColorSetting("manaColor", "Mana color", "The mana bar and its numbers, in the Zenith style.", 0xFF1F4E9E));

	private long health, maxHealth, mana, maxMana, seen;
	/** The server's "-200 Mana (Wither Impact)", as it colored it: the mana and the whole of it, and when it last said it. */
	private Component used, usedMana;
	private long usedAt;
	private static final long USED_FOR = 2_500;
	private final Change healthChange = new Change(), manaChange = new Change();
	private static final Pattern AMOUNT = Pattern.compile("[\\d,]+");

	/** What a number just moved by. Moves close together, the same way, add up. */
	private static final class Change {
		long sum, at;

		void add(long by, long now) {
			sum = now - at < 1_500 && sum < 0 == by < 0 ? sum + by : by;
			at = now;
		}

		/** The text while it's fresh, or null. */
		String text(boolean gains) {
			if (sum == 0 || System.currentTimeMillis() - at >= USED_FOR || sum > 0 && !gains) return null;
			return (sum > 0 ? "+" : "-") + String.format(Locale.ROOT, "%,d", Math.abs(sum));
		}
	}
	private static final Pattern USED = Pattern.compile("-\\s*[\\d,]+\\s*✎?\\s*Mana(?:\\s*\\([^)]*\\))?");

	public StatBars() {
		super("statBars", "Health and Mana Bars", "Health and mana as bars with exact numbers, in place of hearts and hunger.", Category.DISPLAY, false);
		instance = this;
	}

	@Override
	public void init() {
		for (Part part : Part.values()) Hud.register(new Piece(part));
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "stat_bars"), (g, delta) -> TopBar.raised(g, () -> draw(g)));
		for (Identifier element : new Identifier[]{VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.FOOD_BAR}) {
			HudElementRegistry.replaceElement(element, original -> unless(original, false));
		}
		for (Identifier element : new Identifier[]{VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL}) {
			HudElementRegistry.replaceElement(element, original -> unless(original, true));
		}
	}

	/** The game's element, unless the bars stand in for it. */
	private static HudElement unless(HudElement original, boolean experience) {
		return (g, delta) -> {
			var player = Minecraft.getInstance().player;
			// On a horse the info bar is its jump bar, which stays.
			if (showing() && (!experience || instance.level.on() && player != null && player.jumpableVehicle() == null)) return;
			original.extractRenderState(g, delta);
		};
	}

	private static boolean showing() {
		var mc = Minecraft.getInstance();
		return instance != null && instance.enabled() && mc.player != null && mc.gameMode != null && mc.gameMode.canHurtPlayer()
				&& System.currentTimeMillis() - instance.seen < STALE;
	}

	/** The action bar on its way to the screen: read, and handed back without what's shown elsewhere. */
	public static Component actionBar(Component message) {
		if (instance == null || message == null) return message;
		StringBuilder text = new StringBuilder();
		List<Integer> colors = new ArrayList<>();
		TopBar.flatten(message, text, colors);
		List<int[]> cut = new ArrayList<>();
		if (instance.enabled()) {
			Matcher h = HEALTH.matcher(text), m = MANA.matcher(text);
			boolean hasHealth = h.find(), hasMana = m.find();
			long manaBefore = instance.mana, maxBefore = instance.maxMana, healthBefore = instance.health, maxHealthBefore = instance.maxHealth;
			// Only against a reading that's still fresh, and not when the maximum itself moved (gear swapped).
			boolean known = System.currentTimeMillis() - instance.seen < STALE;
			if (hasHealth) {
				instance.health = number(h.group(1));
				instance.maxHealth = number(h.group(2));
				instance.seen = System.currentTimeMillis();
			}
			if (hasMana) {
				instance.mana = number(m.group(1));
				instance.maxMana = number(m.group(2));
			}
			long now = System.currentTimeMillis();
			Matcher named = USED.matcher(text);
			boolean hasNamed = named.find();
			if (known && hasHealth && instance.maxHealth == maxHealthBefore && instance.health != healthBefore) {
				if (instance.health < healthBefore || instance.gained.on()) instance.healthChange.add(instance.health - healthBefore, now);
			}
			if (known && hasMana && instance.maxMana == maxBefore && instance.mana != manaBefore) {
				long by = instance.mana - manaBefore;
				// What the server says it cost covers for mana that came back in the same second.
				if (by < 0 && hasNamed) {
					Matcher n = AMOUNT.matcher(named.group());
					if (n.find()) by = Math.min(by, -number(n.group()));
				}
				if (by < 0 || instance.gained.on()) instance.manaChange.add(by, now);
			}
			// Off the line only while the bars are really up.
			if (showing()) {
				Matcher u = USED.matcher(text);
				if (u.find()) {
					int name = u.group().indexOf('(');
					instance.used = TopBar.slice(text, colors, u.start(), u.end());
					instance.usedMana = name < 0 ? instance.used : TopBar.slice(text, colors, u.start(), u.start() + name);
					instance.usedAt = System.currentTimeMillis();
					cut.add(new int[]{u.start(), u.end()});
				}
				if (hasHealth) cut.add(new int[]{h.start(), h.end()});
				if (hasMana) cut.add(new int[]{m.start(), m.end()});
			}
		}
		Matcher find = FIND.matcher(text);
		if (find.find() && MagicFind.take(find.group(1))) cut.add(new int[]{find.start(), find.end()});
		Matcher skill = SKILL.matcher(text);
		if (skill.find() && SkillXp.take(TopBar.slice(text, colors, skill.start(), skill.end()))) cut.add(new int[]{skill.start(), skill.end()});
		if (cut.isEmpty()) return message;
		cut.sort((a, b) -> b[0] - a[0]);
		for (int[] c : cut) {
			text.delete(c[0], c[1]);
			colors.subList(c[0], c[1]).clear();
		}
		// What's left closes up, rather than keeping the holes.
		for (int i = text.length() - 1; i > 0; i--) {
			if (text.charAt(i) == ' ' && text.charAt(i - 1) == ' ' && i > 2 && text.charAt(i - 2) == ' ') {
				text.deleteCharAt(i);
				colors.remove(i);
			}
		}
		Component left = TopBar.slice(text, colors, 0, text.length());
		return left == null ? Component.literal("").setStyle(Style.EMPTY) : left;
	}

	private static long number(String s) {
		try {
			return Long.parseLong(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static final int CELLS = 18, TALL = 6, WHITE = 0xFFFFFFFF, BLACK = 0xFF000000, GOLD = 0xFFB9861A;
	/** 7 by 6 pixel icons, a row per string. */
	private static final String[] HEART = {".##.##.", "#o#####", "#######", ".#####.", "..###..", "...#..."};
	private static final String[] DROP = {"...#...", "..###..", ".#o###.", "#o#####", "#######", ".#####."};

	/** What a bar draws between frames: where its fill is, and the fading trail of what was just lost. */
	private static final class Gauge {
		float fill = -1, trail;
		long held;

		void step(float target, float dt, long now) {
			if (fill < 0) fill = trail = target;
			if (target < fill - 0.001f) held = now;
			fill += (target - fill) * (1 - (float) Math.exp(-dt * 22));
			if (trail < fill) trail = fill;
			else if (now - held > 250) trail += (fill - trail) * (1 - (float) Math.exp(-dt * 7));
		}
	}

	private final Gauge healthGauge = new Gauge(), manaGauge = new Gauge();
	private long drawn;

	private void draw(GuiGraphicsExtractor g) {
		if (!showing()) return;
		var mc = Minecraft.getInstance();
		Font font = mc.font;
		int w = g.guiWidth(), h = g.guiHeight(), x = (w - WIDTH) / 2;
		long now = System.currentTimeMillis();
		float dt = Math.min(0.1f, (now - drawn) / 1000f);
		drawn = now;
		if (look.get() == Look.ZENITH && maxHealth > 0) bar(g, font, x, h - 44, healthGauge, health, maxHealth, healthColor.get() | BLACK, HEART, "HP", dt, now, w);
		if (look.get() == Look.ZENITH && maxMana > 0) bar(g, font, x, h - 30, manaGauge, mana, maxMana, manaColor.get() | BLACK, DROP, "MP", dt, now, w);
		if (level.on() && mc.player.jumpableVehicle() == null) {
			int lx = w / 2 + 97;
			outlined(g, font, "Lvl " + mc.player.experienceLevel, lx, h - 17, 0xFF9CFF3A);
			cells(g, lx, h - 7, 40, 4, 0xFF80E020, 0, Math.clamp(mc.player.experienceProgress, 0f, 1f), 0);
		}
	}

	private static final Identifier APEC = Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "textures/gui/apec/status_bar.png");
	private static final int APEC_HEALTH = 0xFFD10808, APEC_MANA = 0xFF1966AD, APEC_OVER = 0xFFFFC21A;

	/** The editor's switch for keeping numbers on their bars; null while there are no such bars to speak of. */
	public static Boolean numbersOnBars() {
		return instance != null && instance.enabled() && instance.look.get() == Look.APEC ? instance.attached.on() : null;
	}

	public static void toggleNumbersOnBars() {
		if (instance != null) instance.attached.set(!instance.attached.on());
	}

	/** The separately movable pieces. {@code up} is how far above the screen's bottom each starts. */
	private enum Part {
		HEALTH_BAR("healthBar", "Health bar", 44), MANA_BAR("manaBar", "Mana bar", 30), HEALTH_TEXT("healthNumber", "Health number", 49),
		MANA_TEXT("manaNumber", "Mana number", 35), MANA_USE("manaSpent", "Server's mana used", 60),
		HEALTH_CHANGE("healthChange", "Health lost", 44), MANA_CHANGE("manaChange", "Mana used", 30);

		final String id, name;
		final int up;

		Part(String id, String name, int up) {
			this.id = id;
			this.name = name;
			this.up = up;
		}
	}

	private static final class Piece implements Hud.Element {
		private final Part part;

		Piece(Part part) {
			this.part = part;
		}

		@Override
		public String id() {
			return part.id;
		}

		@Override
		public String name() {
			return part.name;
		}

		private boolean isBar() {
			return part == Part.HEALTH_BAR || part == Part.MANA_BAR;
		}

		private boolean isChange() {
			return part == Part.HEALTH_CHANGE || part == Part.MANA_CHANGE;
		}

		@Override
		public boolean available() {
			if (part == Part.MANA_USE) return instance.serverUsed.on();
			if (part == Part.HEALTH_CHANGE) return instance.healthLost.on();
			if (part == Part.MANA_CHANGE) return instance.manaLost.on();
			return instance.look.get() == Look.APEC && (isBar() || !instance.attached.on());
		}

		@Override
		public boolean switchedOn() {
			return instance.enabled() && available();
		}

		/** A bar with its number on it starts where the number does. */
		private int up() {
			return isBar() && instance.attached.on() ? part.up + 5 : part.up;
		}

		/** A number's box is as wide as the number, and no wider. */
		private int width() {
			if (isBar()) return WIDTH;
			Font font = Minecraft.getInstance().font;
			if (part == Part.MANA_USE) return font.width(instance.shownUse()) + 2;
			if (isChange()) return font.width(instance.shownChange(part)) + 2;
			boolean live = showing();
			if (part == Part.MANA_TEXT) return font.width(manaLine(live ? instance.mana : 664, live ? instance.maxMana : 664)) + 2;
			long hp = live ? instance.health : 3836, max = live ? instance.maxHealth : 3836;
			return font.width(healthLine(hp, max)) + 2;
		}

		@Override
		public boolean centered() {
			return !isBar();
		}

		@Override
		public boolean ridesHotbar() {
			return true;
		}

		@Override
		public boolean removable() {
			return part == Part.MANA_USE || isChange();
		}

		@Override
		public void turnOff() {
			if (part == Part.MANA_USE) instance.serverUsed.set(false);
			else if (part == Part.HEALTH_CHANGE) instance.healthLost.set(false);
			else if (part == Part.MANA_CHANGE) instance.manaLost.set(false);
		}

		@Override
		public boolean keepInEditor() {
			return part == Part.MANA_USE || isChange();
		}

		@Override
		public float defaultX() {
			// The changes sit just off the right end of their bars.
			if (isChange()) {
				int wide = Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledWidth());
				return (wide / 2f + WIDTH / 2f + 18) / wide;
			}
			if (!isBar()) return 0.5f;
			int screen = Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledWidth());
			return (screen - WIDTH) / 2f / screen;
		}

		@Override
		public float defaultY() {
			int screen = Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledHeight());
			return (screen - up()) / (float) screen;
		}

		@Override
		public int[] size(boolean sample) {
			if (!sample && !(switchedOn() && showing())) return null;
			if (!sample && part == Part.MANA_USE && instance.usedText() == null) return null;
			if (!sample && isChange() && instance.change(part).text(instance.gained.on()) == null) return null;
			int height = !isBar() ? 9 : instance.attached.on() ? 10 : 5;
			return new int[]{width(), height};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			if (size(sample) == null) return;
			instance.piece(g, part, x, y, sample);
		}
	}

	private Component usedText() {
		if (used == null || System.currentTimeMillis() - usedAt >= USED_FOR) return null;
		return abilityName.on() ? used : usedMana;
	}

	private Change change(Part part) {
		return part == Part.HEALTH_CHANGE ? healthChange : manaChange;
	}

	private String shownChange(Part part) {
		String text = change(part).text(gained.on());
		return text != null ? text : part == Part.HEALTH_CHANGE ? "-350" : "-200";
	}

	/** What the mana-used piece says: the real thing, or a sample for the editor. */
	private Component shownUse() {
		Component text = usedText();
		return text != null ? text : Component.literal(abilityName.on() ? "§b-200 Mana §8(§6Wither Impact§8)" : "§b-200 Mana");
	}

	private static String healthLine(long hp, long max) {
		return hp + "/" + max + " HP";
	}

	private static String manaLine(long mp, long max) {
		return mp + "/" + max + " MP";
	}

	private void piece(GuiGraphicsExtractor g, Part part, int x, int y, boolean sample) {
		Font font = Minecraft.getInstance().font;
		if (part == Part.MANA_USE) {
			g.text(font, shownUse(), x + 1, y, 0xFF55FFFF);
			return;
		}
		if (part == Part.HEALTH_CHANGE || part == Part.MANA_CHANGE) {
			String text = shownChange(part);
			outlined(g, font, text, x + 1, y, text.startsWith("+") ? 0xFF55FF55 : part == Part.HEALTH_CHANGE ? 0xFFFF5555 : 0xFF55FFFF);
			return;
		}
		boolean live = showing();
		long hp = live ? health : 3836, maxHp = live ? maxHealth : 3836, mp = live ? mana : 664, maxMp = live ? maxMana : 664;
		long over = Math.max(0, hp - maxHp);
		switch (part) {
			case HEALTH_TEXT -> healthNumber(g, font, x + (font.width(healthLine(hp, maxHp)) + 2) / 2, y, hp, maxHp);
			case MANA_TEXT -> manaNumber(g, font, x + (font.width(manaLine(mp, maxMp)) + 2) / 2, y, mp, maxMp);
			case HEALTH_BAR -> {
				int top = attached.on() ? y + 5 : y;
				float share = maxHp <= 0 ? 0 : (float) Math.clamp(hp / (double) maxHp, 0, 1);
				if (over > 0) {
					// Over the maximum, the whole bar turns gold.
					strip(g, x, top, 0, 60, WIDTH);
					strip(g, x, top, 0, 65, WIDTH);
				} else {
					strip(g, x, top, 0, 0, WIDTH);
					strip(g, x, top, 0, 5, (int) (share * WIDTH));
				}
				if (attached.on()) healthNumber(g, font, x + WIDTH / 2, y, hp, maxHp);
			}
			case MANA_BAR -> {
				int top = attached.on() ? y + 5 : y;
				strip(g, x, top, 0, 10, WIDTH);
				strip(g, x, top, 0, 15, (int) (Math.clamp(maxMp <= 0 ? 0 : mp / (double) maxMp, 0, 1) * WIDTH));
				if (attached.on()) manaNumber(g, font, x + WIDTH / 2, y, mp, maxMp);
			}
			default -> {
			}
		}
	}

	/** One number, extra health and all; gold for as long as there is some. */
	private static void healthNumber(GuiGraphicsExtractor g, Font font, int middle, int y, long hp, long maxHp) {
		String health = healthLine(hp, maxHp);
		outlined(g, font, health, middle - font.width(health) / 2, y, hp > maxHp ? APEC_OVER : APEC_HEALTH);
	}

	private static void manaNumber(GuiGraphicsExtractor g, Font font, int middle, int y, long mp, long maxMp) {
		String mana = manaLine(mp, maxMp);
		outlined(g, font, mana, middle - font.width(mana) / 2, y, APEC_MANA);
	}

	/** A piece of Apec's texture sheet, 5 tall. */
	private static void strip(GuiGraphicsExtractor g, int x, int y, int u, int v, int width) {
		if (width > 0) g.blit(RenderPipelines.GUI_TEXTURED, APEC, x, y, u, v, width, 5, 256, 256);
	}

	/** A segmented bar with its icon and numbers on its top edge. Anything over the maximum takes a gold share. */
	private void bar(GuiGraphicsExtractor g, Font font, int x, int y, Gauge gauge, long value, long max, int color, String[] icon, String unit,
			float dt, long now, int screen) {
		long over = Math.max(0, value - max);
		float share = (float) Math.clamp(value / (double) max, 0, 1);
		gauge.step(share, dt, now);
		// Under a quarter of your health, the bar beats.
		if (icon == HEART && share < 0.25f && share > 0) {
			float beat = 0.5f + 0.5f * (float) Math.sin(now / 110.0);
			color = Anim.lerpColor(color, WHITE, beat * 0.45f);
		}
		if (over > 0) color = GOLD;
		cells(g, x, y, WIDTH, TALL, color, 0, gauge.fill, gauge.trail);

		String numbers = String.format(Locale.ROOT, "%,d/%,d", value, max);
		int total = 10 + font.width(numbers) + font.width(" " + unit), left = (screen - total) / 2, ty = y - 5;
		icon(g, icon, left, ty + 1, Anim.lerpColor(color, WHITE, 0.3f));
		outlined(g, font, numbers, left + 10, ty, Anim.lerpColor(color, WHITE, 0.65f));
		outlined(g, font, " " + unit, left + 10 + font.width(numbers), ty, Anim.lerpColor(color, WHITE, 0.3f));
	}

	/**
	 * The bar itself: a dark frame with its corners cut, and glossy segments lit from above. {@code from} to {@code fill}
	 * of it is filled, on to {@code trail} shows pale.
	 */
	private static void cells(GuiGraphicsExtractor g, int x, int y, int w, int tall, int color, float from, float fill, float trail) {
		g.fill(x, y - 1, x + w, y + tall + 1, 0xE0050608);
		g.fill(x - 1, y, x, y + tall, 0xE0050608);
		g.fill(x + w, y, x + w + 1, y + tall, 0xE0050608);
		int filled = x + Math.round(w * fill), trailing = x + Math.round(w * Math.max(fill, trail));
		int count = Math.max(1, Math.round(CELLS * w / (float) WIDTH));
		for (int i = 0; i < count; i++) {
			int a = x + i * w / count, b = x + (i + 1) * w / count - (i == count - 1 ? 0 : 1);
			g.fill(a, y, b, y + tall, Anim.lerpColor(BLACK, color, 0.22f));
			g.fill(a, y, b, y + 1, Anim.lerpColor(BLACK, color, 0.12f));
			int t = Math.min(b, trailing), f = Math.min(b, filled);
			if (t > a) g.fill(a, y, t, y + tall, Anim.lerpColor(color, WHITE, 0.4f));
			if (f > a) {
				g.fillGradient(a, y, f, y + tall, color, Anim.lerpColor(BLACK, color, 0.55f));
				g.fill(a + 1, y + 1, Math.max(a + 1, f - 1), y + 2, Anim.lerpColor(color, WHITE, 0.2f));
			}
		}
		// A bright edge where the fill ends.
		if (fill > 0 && fill < 1) g.fill(filled - 1, y, filled, y + tall, Anim.lerpColor(color, WHITE, 0.4f));
	}

	private static void icon(GuiGraphicsExtractor g, String[] rows, int x, int y, int color) {
		for (int pass = 0; pass < 2; pass++) {
			for (int r = 0; r < rows.length; r++) {
				for (int i = 0; i < rows[r].length(); i++) {
					char c = rows[r].charAt(i);
					if (c == '.') continue;
					if (pass == 0) g.fill(x + i - 1, y + r - 1, x + i + 2, y + r + 2, BLACK);
					else g.fill(x + i, y + r, x + i + 1, y + r + 1, c == 'o' ? Anim.lerpColor(color, WHITE, 0.7f) : color);
				}
			}
		}
	}

	/** Text with a black ring round it, readable over anything. */
	private static void outlined(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
		g.text(font, text, x - 1, y, BLACK, false);
		g.text(font, text, x + 1, y, BLACK, false);
		g.text(font, text, x, y - 1, BLACK, false);
		g.text(font, text, x, y + 1, BLACK, false);
		g.text(font, text, x, y, color, false);
	}
}
