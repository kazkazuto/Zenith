package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Hud;
import dev.zenith.ui.Quads;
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

	public enum Look { APEC, ZENITH, SKYSOFT }

	private final ChoiceSetting<Look> look = add(new ChoiceSetting<>("look", "Style", "Zenith pairs animated bars with exact numbers. Move and resize each bar in Edit HUD.", Look.APEC));
	private final BoolSetting attached = add(new BoolSetting("attached", "Numbers on the bars", "Each number stays on its bar and moves with it. Off: move the numbers on their own.", true));
	private final BoolSetting manaLost = add(new BoolSetting("manaLost", "Mana used", "Zenith's own count of what your mana just dropped by. Movable in Edit HUD.", true));
	private final BoolSetting healthLost = add(new BoolSetting("healthLost", "Health lost", "What your health just dropped by. Movable in Edit HUD.", true));
	private final BoolSetting gained = add(new BoolSetting("gained", "Show what you get back", "Show how much health and mana you recover. Zenith uses each bar's color for gains and losses.", false));
	private final BoolSetting serverUsed = add(new BoolSetting("serverUsed", "Server's mana used line", "The server's own \"-200 Mana (Wither Impact)\". Off: it's hidden.", false));
	private final BoolSetting abilityName = add(new BoolSetting("abilityName", "Ability name", "On the server's line, say which ability it was. Off: just the mana.", true));
	private final BoolSetting level = add(new BoolSetting("level", "XP bar", "Your XP level and its bar as their own piece, beside the hotbar to start with. Off: no XP bar.", true));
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
			if (showing() && (!experience || player != null && player.jumpableVehicle() == null)) return;
			original.extractRenderState(g, delta);
		};
	}

	static boolean showing() {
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
				instance.maxMana = number(m.group(2));
				// There's no extra mana: after swapping to less intelligence the server is briefly over.
				instance.mana = Math.min(number(m.group(1)), instance.maxMana);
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
	private static final String[] HEART = {".###.###.", "#o#######", "#########", ".#######.", "..#####..", "...###...", "....#...."};
	private static final String[] DROP = {"....#....", "...###...", "..#####..", ".##o####.", ".#o#####.", ".#######.", "..#####.."};

	/** A number on its way to what the server said, and the fading trail of what was just lost. */
	private static final class Gauge {
		double shown = -1, trail;
		private double last;
		private long held, gainedAt, maximum;

		float gain(long now) {
			return gainedAt == 0 ? 0 : Math.clamp(1f - (now - gainedAt) / 480f, 0f, 1f);
		}

		void step(double target, long max, float dt, long now) {
			if (shown < 0 || dt > 1 || dt < 0 || maximum != max) {
				shown = trail = last = target;
				maximum = max;
				held = gainedAt = 0;
			}
			if (target < last) {
				held = now;
				gainedAt = 0;
			} else if (target > last) gainedAt = now;
			last = target;
			shown += (target - shown) * (1 - Math.exp(-dt * 14));
			if (Math.abs(target - shown) < 0.5) shown = target;
			if (trail < shown) trail = shown;
			else if (now - held > 250) trail += (shown - trail) * (1 - Math.exp(-dt * 6));
		}
	}

	private final Gauge healthGauge = new Gauge(), manaGauge = new Gauge();
	private long stepped;

	/** Moves the shown numbers on, once however many pieces ask in the same moment. */
	private void animate() {
		long now = System.currentTimeMillis();
		if (now == stepped) return;
		float dt = (now - stepped) / 1000f;
		stepped = now;
		if (maxHealth > 0) healthGauge.step(health, maxHealth, dt, now);
		if (maxMana > 0) manaGauge.step(mana, maxMana, dt, now);
	}

	private static final Identifier APEC = texture("apec/status_bar");
	private static final int APEC_HEALTH = 0xFFD10808, APEC_MANA = 0xFF1966AD, APEC_OVER = 0xFFFFC21A;
	private static final int SKY_HEALTH = 0xFFFF5555, SKY_MANA = 0xFF55FFFF, SKY_OVER = 0xFFFFB42B, SKY_TRACK = 0xC0101010;

	private static Identifier texture(String path) {
		return Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "textures/gui/" + path + ".png");
	}

	/** The editor's switch for keeping numbers on their bars; null while there are no such bars to speak of. */
	public static Boolean numbersOnBars() {
		return instance != null && instance.enabled() ? instance.attached.on() : null;
	}

	public static void toggleNumbersOnBars() {
		if (instance != null) instance.attached.set(!instance.attached.on());
	}

	/** The separately movable pieces. */
	private enum Part {
		HEALTH_BAR("healthBar", "Health bar"), MANA_BAR("manaBar", "Mana bar"), HEALTH_TEXT("healthNumber", "Health number"),
		MANA_TEXT("manaNumber", "Mana number"), MANA_USE("manaSpent", "Server's mana used"),
		HEALTH_CHANGE("healthChange", "Health lost"), MANA_CHANGE("manaChange", "Mana used"), XP_BAR("xpBar", "XP bar");

		final String id, name;

		Part(String id, String name) {
			this.id = id;
			this.name = name;
		}
	}

	/** Each style's bar {width, height} to start with. */
	private int[] barSize() {
		return switch (look.get()) {
			case APEC -> new int[]{WIDTH, 5};
			case ZENITH -> new int[]{WIDTH, TALL};
			case SKYSOFT -> new int[]{89, 7};
		};
	}

	/** Whether the style puts health and mana next to each other rather than one over the other. */
	private boolean sideBySide() {
		return look.get() == Look.SKYSOFT;
	}

	/** The room a number on a bar takes above it. */
	private int textRoom() {
		if (look.get() == Look.ZENITH) return attached.on() ? 10 : 0;
		return !attached.on() ? 0 : sideBySide() ? 10 : 5;
	}

	private static boolean ofHealth(Part part) {
		return part == Part.HEALTH_BAR || part == Part.HEALTH_TEXT || part == Part.HEALTH_CHANGE;
	}

	/** How far above the screen's bottom a bar's top starts, numbers aside. */
	private int barUp(Part part) {
		if (look.get() == Look.ZENITH) return ofHealth(part) ? 48 : 29;
		if (sideBySide()) return 24 + barSize()[1];
		return ofHealth(part) ? 44 : 30;
	}

	/** Where a bar starts, measured from the screen's middle. */
	private int barLeft(Part part) {
		return switch (look.get()) {
			case SKYSOFT -> ofHealth(part) ? -91 : 2;
			default -> -WIDTH / 2;
		};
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
		public boolean fades() {
			return false;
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
			if (part == Part.XP_BAR) return instance.level.on();
			return isBar() || !instance.attached.on();
		}

		@Override
		public boolean switchedOn() {
			return instance.enabled() && available();
		}

		/** The side-by-side styles keep a layout of their own, so moving another style's bars leaves theirs alone. */
		@Override
		public String layoutKey() {
			return instance.sideBySide() ? sizeKey() : part.id;
		}

		/** Each style keeps its own sizes. */
		private String sizeKey() {
			return part.id + "." + instance.look.get().name().toLowerCase(Locale.ROOT);
		}

		@Override
		public int[] stretch() {
			if (!isBar() && part != Part.XP_BAR) return null;
			int[] s = dev.zenith.Config.get().hudSize.get(sizeKey());
			if (s != null && s.length >= 2) return new int[]{s[0], s[1]};
			return part == Part.XP_BAR ? new int[]{40, 4} : instance.barSize();
		}

		@Override
		public void stretch(int w, int h) {
			dev.zenith.Config.get().hudSize.put(sizeKey(), new int[]{Math.clamp(w, 30, 500), Math.clamp(h, 3, 40)});
		}

		@Override
		public void unstretch() {
			dev.zenith.Config.get().hudSize.remove(sizeKey());
		}

		/** A number's box is as wide as the number, and no wider. */
		private int width() {
			Font font = Minecraft.getInstance().font;
			if (isBar()) return stretch()[0];
			if (part == Part.XP_BAR) return Math.max(stretch()[0], font.width(instance.levelText()));
			if (part == Part.MANA_USE) return font.width(instance.shownUse()) + 2;
			if (isChange()) {
				int width = font.width(instance.shownChange(part));
				return instance.look.get()==Look.ZENITH ? Math.max(40,width+8) : width+2;
			}
			return font.width(instance.number(part == Part.HEALTH_TEXT)) + (instance.look.get() == Look.ZENITH ? 20 : 2);
		}

		@Override
		public boolean centered() {
			return !isBar() && part != Part.XP_BAR;
		}

		@Override
		public boolean ridesHotbar() {
			return true;
		}

		@Override
		public boolean removable() {
			return part == Part.MANA_USE || part == Part.XP_BAR || isChange();
		}

		@Override
		public void turnOff() {
			if (part == Part.MANA_USE) instance.serverUsed.set(false);
			else if (part == Part.HEALTH_CHANGE) instance.healthLost.set(false);
			else if (part == Part.MANA_CHANGE) instance.manaLost.set(false);
			else if (part == Part.XP_BAR) instance.level.set(false);
		}

		@Override
		public boolean keepInEditor() {
			return part == Part.MANA_USE || isChange();
		}

		@Override
		public float defaultX() {
			float wide = Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledWidth());
			float middle = wide / 2f;
			if (part == Part.XP_BAR) return (middle + 97) / wide;
			if (part == Part.MANA_USE) return 0.5f;
			int left = instance.barLeft(part), bar = instance.barSize()[0];
			if (isBar()) return (middle + left) / wide;
			// The changes sit just off the outer end of their bars.
			if (isChange()) {
				boolean before = part == Part.HEALTH_CHANGE && instance.sideBySide();
				if (instance.look.get()==Look.ZENITH) return (middle+left+bar+3+width()/2f)/wide;
				return (middle + (before ? left - 18 : left + bar + 18)) / wide;
			}
			return (middle + left + bar / 2f) / wide;
		}

		@Override
		public float defaultY() {
			int screen = Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledHeight());
			int up = switch (part) {
				case XP_BAR -> 17;
				case MANA_USE -> instance.look.get()==Look.ZENITH ? 69 : 60;
				case HEALTH_CHANGE, MANA_CHANGE -> instance.barUp(part) + (instance.look.get()==Look.ZENITH ? 1 : 0);
				case HEALTH_TEXT, MANA_TEXT -> instance.barUp(part) + (instance.sideBySide() || instance.look.get()==Look.ZENITH ? 10 : 5);
				default -> instance.barUp(part) + instance.textRoom();
			};
			return (screen - up) / (float) screen;
		}

		@Override
		public int[] size(boolean sample) {
			if (!sample && !(switchedOn() && showing())) return null;
			var player = Minecraft.getInstance().player;
			if (!sample && part == Part.XP_BAR && (player == null || player.jumpableVehicle() != null)) return null;
			if (!sample && part == Part.MANA_USE && instance.usedText() == null) return null;
			if (!sample && isChange() && instance.change(part).text(instance.gained.on()) == null) return null;
			int height = isBar() ? stretch()[1] + instance.textRoom() : part == Part.XP_BAR ? stretch()[1] + 10 : 9;
			return new int[]{width(), height};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			if (size(sample) == null) return;
			instance.piece(g, this, x, y, sample);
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

	private String levelText() {
		var player = Minecraft.getInstance().player;
		return "Lvl " + (player == null ? 30 : player.experienceLevel);
	}

	/** What a bar stands for this frame: the animated number, or an example while there's nothing to read. */
	private record Reading(long value, long max, double share, double trail, double over) {
	}

	private Reading reading(boolean isHealth) {
		if (!showing()) {
			long sample = isHealth ? 3836 : 664;
			return new Reading(sample, sample, 1, 1, 0);
		}
		animate();
		Gauge gauge = isHealth ? healthGauge : manaGauge;
		long max = isHealth ? maxHealth : maxMana, real = isHealth ? health : mana;
		// Only health really over the maximum counts as extra, not a number still easing down after a gear swap.
		double shown = Math.max(0, gauge.shown);
		if (real <= max) shown = Math.min(shown, max);
		double most = Math.max(1, max);
		return new Reading(Math.round(shown), max, Math.clamp(shown / most, 0, 1), Math.clamp(gauge.trail / most, 0, 1), Math.max(0, shown - max) / most);
	}

	/** A bar's number, the way the style writes it. */
	private String number(boolean isHealth) {
		Reading r = reading(isHealth);
		return switch (look.get()) {
			case ZENITH, SKYSOFT -> String.format(Locale.ROOT, "%,d/%,d", r.value(), r.max());
			default -> r.value() + "/" + r.max() + (isHealth ? " HP" : " MP");
		};
	}

	private int numberColor(boolean isHealth) {
		boolean over = isHealth && reading(true).over() > 0;
		return switch (look.get()) {
			case APEC -> !isHealth ? APEC_MANA : over ? APEC_OVER : APEC_HEALTH;
			case ZENITH -> Anim.lerpColor(over ? GOLD : (isHealth ? healthColor.get() : manaColor.get()) | BLACK, WHITE, 0.65f);
			case SKYSOFT -> !isHealth ? SKY_MANA : over ? SKY_OVER : SKY_HEALTH;
		};
	}

	/** A bar's number, centered on {@code middle}; the Zenith style gives it its icon. */
	private void drawNumber(GuiGraphicsExtractor g, Font font, boolean isHealth, int middle, int y, int space) {
		String text = number(isHealth);
		int color = numberColor(isHealth), left = middle - font.width(text) / 2;
		if (look.get() == Look.ZENITH) {
			var r = reading(isHealth);
			int w = font.width(text)+14;
			int tint = accent(isHealth,r);
			float glow = (isHealth ? healthGauge : manaGauge).gain(stepped);
			float scale = Math.min(1f,space/(float)w);
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(middle-Math.round(w*scale/2),y+8*(1-scale));
			pose.scale(scale,scale);
			icon(g,isHealth ? HEART : DROP,0,0,Anim.lerpColor(tint,WHITE,glow*.65f));
			int slash = text.indexOf('/');
			String value = text.substring(0,slash), limit = text.substring(slash+1);
			int at = 12+font.width(value);
			g.text(font,value,12,0,Anim.lerpColor(WHITE,color,.15f+glow*.85f),true);
			g.text(font,"/",at+1,0,0xFFB4BFCF,true);
			g.text(font,limit,at+font.width("/")+2,0,r.over()>0 ? 0xFFFFCA60 : color,true);
			pose.popMatrix();
			return;
		}
		outlined(g, font, text, left, y, color);
	}

	private void piece(GuiGraphicsExtractor g, Piece piece, int x, int y, boolean sample) {
		Part part = piece.part;
		Font font = Minecraft.getInstance().font;
		if (part == Part.MANA_USE) {
			g.text(font, shownUse(), x + 1, y, 0xFF55FFFF);
			return;
		}
		if (part == Part.HEALTH_CHANGE || part == Part.MANA_CHANGE) {
			String text = shownChange(part);
			if (look.get()==Look.ZENITH) {
				long age = Math.max(0,System.currentTimeMillis()-change(part).at);
				float alpha = sample ? 1f : Math.clamp((USED_FOR-age)/320f,0f,1f);
				if (alpha<.03f) return;
				int slide = sample ? 0 : (int)Math.round(3*Math.exp(-age/65.0));
				int color = Anim.lerpColor(accent(ofHealth(part),reading(ofHealth(part))),WHITE,.28f);
				int width = piece.width();
				g.text(font,text,x+slide+(width-font.width(text))/2,y,Anim.withAlpha(color,alpha),true);
				return;
			}
			outlined(g, font, text, x + 1, y, text.startsWith("+") ? 0xFF55FF55 : part == Part.HEALTH_CHANGE ? 0xFFFF5555 : 0xFF55FFFF);
			return;
		}
		if (part == Part.HEALTH_TEXT || part == Part.MANA_TEXT) {
			boolean isHealth = part == Part.HEALTH_TEXT;
			drawNumber(g, font, isHealth, x + piece.width() / 2, y, piece.width());
			return;
		}
		int[] size = piece.stretch();
		if (part == Part.XP_BAR) {
			var player = Minecraft.getInstance().player;
			outlined(g, font, levelText(), x, y, 0xFF9CFF3A);
			cells(g, x, y + 10, size[0], size[1], 0xFF80E020, 0, player == null ? 0.6f : Math.clamp(player.experienceProgress, 0f, 1f), 0, 1);
			return;
		}
		boolean isHealth = part == Part.HEALTH_BAR;
		Reading r = reading(isHealth);
		// Drawn in screen pixels, so a fill moves a pixel at a time rather than a whole GUI pixel.
		int f = Math.max(1, (int) Minecraft.getInstance().getWindow().getGuiScale());
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y + textRoom());
		pose.scale(1f / f, 1f / f);
		int w = size[0] * f, h = size[1] * f;
		switch (look.get()) {
			case APEC -> apec(g, isHealth, r, w, h);
			case ZENITH -> zenith(g, isHealth, r, w, h, f);
			case SKYSOFT -> skysoft(g, isHealth, r, w, h, f);
		}
		pose.popMatrix();
		if (attached.on()) drawNumber(g, font, isHealth, x + size[0] / 2, y, size[0]);
	}

	/** How many of {@code w} pixels a share fills: nothing left shows nothing, anything left shows something. */
	private static int part(double share, int w) {
		return share <= 0 ? 0 : Math.max(1, (int) Math.round(w * share));
	}

	/**
	 * A strip of texture stretched to w by h with its two ends left in proportion, showing only {@code from} to
	 * {@code to} across.
	 */
	private static void slice(GuiGraphicsExtractor g, Identifier texture, int w, int h, int u, int v, int su, int sv, int cap,
			int texW, int texH, int from, int to, int color) {
		if (to <= from) return;
		int end = Math.min(w / 2, Math.round(cap * h / (float) sv));
		g.enableScissor(from, 0, to, h);
		g.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, u, v, end, h, cap, sv, texW, texH, color);
		g.blit(RenderPipelines.GUI_TEXTURED, texture, end, 0, u + cap, v, w - 2 * end, h, su - 2 * cap, sv, texW, texH, color);
		g.blit(RenderPipelines.GUI_TEXTURED, texture, w - end, 0, u + su - cap, v, end, h, cap, sv, texW, texH, color);
		g.disableScissor();
	}

	/** What was just lost: a pale piece that waits a moment, then slides down to where the bar now ends. */
	private static void chip(GuiGraphicsExtractor g, int from, int to, int h) {
		int edge = Math.max(1, h / 6);
		if (to > from) g.fill(from, edge, to, h - edge, 0x99FFFFFF);
	}

	/** A piece of Apec's texture sheet. Health over the maximum lays a gold share over the full bar, from the left. */
	private static void apec(GuiGraphicsExtractor g, boolean isHealth, Reading r, int w, int h) {
		int empty = isHealth ? 0 : 10, full = isHealth ? 5 : 15;
		slice(g, APEC, w, h, 0, empty, WIDTH, 5, 3, 256, 256, 0, w, WHITE);
		int filled = part(r.share(), w), trail = part(r.trail(), w);
		slice(g, APEC, w, h, 0, full, WIDTH, 5, 3, 256, 256, 0, Math.max(filled, trail), WHITE);
		chip(g, filled, trail, h);
		// The sheet's gold is only as long as this.
		int gold = isHealth ? part(Math.min(1, r.over()), w) : 0;
		if (gold > 0) slice(g, APEC, gold, h, 0, 65, 47, 5, 3, 256, 256, 0, gold, WHITE);
	}

	private int accent(boolean hp, Reading r) {
		int tint = (hp ? healthColor.get() : manaColor.get()) | BLACK;
		// Lift dark swatches while retaining their hue against the charcoal track.
		float[] hsv = java.awt.Color.RGBtoHSB(tint >> 16 & 255,tint >> 8 & 255,tint & 255,null);
		int bright = java.awt.Color.HSBtoRGB(hsv[0],hsv[1]*.81f,Math.max(.94f,hsv[2]));
		if (hp && r.share()>0 && r.share()<.25)
			bright = Anim.lerpColor(bright,WHITE,.13f+.13f*(float)Math.sin(stepped/128.0));
		return bright;
	}

	/** Faceted fill, clipped to the two tapered ends. The lost portion lingers as a pale afterimage. */
	private void zenith(GuiGraphicsExtractor g, boolean hp, Reading r, int w, int h, int f) {
		int tint = accent(hp,r);
		float shine = (hp ? healthGauge : manaGauge).gain(stepped);
		int fill = part(r.over()>0 ? 1/(1+r.over()) : r.share(),w);
		int tail = part(r.trail(),w);
		int trail = Anim.lerpColor(tint, WHITE, .59f);
		int empty = Anim.lerpColor(0xFF0C1020,tint,.17f);
		int tip = Anim.lerpColor(tint, WHITE, .24f+shine*.44f);
		int root = Anim.lerpColor(tint, BLACK, .28f);
		int cap = Math.min(w/5,Math.min(4*f,h/2));
		int step = Math.max(1,w/80);
		// Three strips per slice, with up to two extra splits at the fill and trail.
		int slices = 2 * cap + (w - 2 * cap + step - 1) / step + 2;
		var q = new Quads(3 * slices + 7 + (shine > 0 ? 2 * h : 0));
		for (int i=0;i<w;) {
			int edge = Math.min(i,w-1-i);
			int pad = Math.max(0,cap-edge);
			int next = edge<cap ? i+1 : Math.min(w-cap,i+step);
			if (i<fill) next=Math.min(next,fill);
			else if (i<tail) next=Math.min(next,tail);
			float t = i/(float)Math.max(1,fill);
			int base = Anim.lerpColor(Anim.lerpColor(root,tint,t*1.8f),tip,t*t);
			if (i>=fill) base = r.over()>0 ? 0xFFFFB735 : i<tail ? trail : empty;
			int top = Math.min(pad,(h-1)/2);
			int bottom = h-top;
			int bevel = Math.min(f,(bottom-top)/2);
			q.add(i,top,next,top+bevel,Anim.lerpColor(base,WHITE,i<fill ? .34f : .10f));
			q.add(i,top+bevel,next,bottom-bevel,base);
			q.add(i,bottom-bevel,next,bottom,Anim.lerpColor(base,BLACK,.32f));
			i = next;
		}
		// Inset measuring marks. A slanted reflection traverses the restored bar once.
		for (int i=1;i<4;i++) {
			int at = w*i/4;
			q.add(at,0,at+f,Math.min(2*f,h/2),0x72050916);
			q.add(at,h-f,at+f,h,0x77050916);
		}
		if (shine>0 && fill>2*cap) {
			int x = Math.round((1-shine)*(fill+h+8*f))-4*f;
			for (int y=0;y<h;y++) {
				int a = x-y/2;
				q.add(Math.max(cap,a),y,Math.min(fill-cap,a+4*f),y+1,0x62FFFFFF);
				q.add(Math.max(cap,a-3*f),y,Math.min(fill-cap,a-2*f),y+1,0x47FFFFFF);
			}
		}
		if (fill>cap && fill<w-cap) q.add(fill-f,0,fill,h,0xADFFFFFF);
		q.draw(g);
	}

	/** Skysoft's rounded, glossy bar. Health over the maximum takes its own gold share. */
	private static void skysoft(GuiGraphicsExtractor g, boolean isHealth, Reading r, int w, int h, int f) {
		rounded(g, 0, 0, w, h, f, SKY_TRACK);
		int color = isHealth ? SKY_HEALTH : SKY_MANA;
		int inner = w - 2 * f, tall = h - 2 * f;
		if (inner <= 0 || tall <= 0) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(f, f);
		if (isHealth && r.over() > 0) {
			// Full: red for the maximum's share, gold for what's on top of it.
			int base = part(1 / (1 + r.over()), inner);
			glossy(g, inner, tall, f, SKY_OVER);
			g.enableScissor(0, 0, base, tall);
			glossy(g, inner, tall, f, color);
			g.disableScissor();
		} else {
			int filled = part(r.share(), inner), trail = part(r.trail(), inner);
			if (trail > filled) rounded(g, 0, 0, trail, tall, f, Anim.lerpColor(color, WHITE, 0.55f));
			if (filled > 0) glossy(g, filled, tall, f, color);
		}
		pose.popMatrix();
	}

	private static void glossy(GuiGraphicsExtractor g, int w, int h, int f, int color) {
		rounded(g, 0, 0, w, h, f, color);
		if (w <= 4 * f || h <= 4 * f) return;
		g.fill(2 * f, f, w - 2 * f, 2 * f, shade(color, 0x2A));
		g.fill(2 * f, h - 2 * f, w - 2 * f, h - f, shade(color, -0x30));
	}

	private static int shade(int color, int by) {
		int out = color & 0xFF000000;
		for (int shift = 0; shift <= 16; shift += 8) out |= Math.clamp((color >> shift & 0xFF) + by, 0, 255) << shift;
		return out;
	}

	/** A rectangle with stepped corners, {@code f} screen pixels to a step. */
	private static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int f, int color) {
		if (w <= 4 * f || h <= 4 * f) {
			g.fill(x, y, x + w, y + h, color);
			return;
		}
		g.fill(x + 2 * f, y, x + w - 2 * f, y + f, color);
		g.fill(x + f, y + f, x + w - f, y + 2 * f, color);
		g.fill(x, y + 2 * f, x + w, y + h - 2 * f, color);
		g.fill(x + f, y + h - 2 * f, x + w - f, y + h - f, color);
		g.fill(x + 2 * f, y + h - f, x + w - 2 * f, y + h, color);
	}

	/**
	 * The bar itself: a dark frame with its corners cut, and glossy segments lit from above. {@code from} to {@code fill}
	 * of it is filled, on to {@code trail} shows pale. Its lines are {@code u} thick.
	 */
	private static void cells(GuiGraphicsExtractor g, int x, int y, int w, int tall, int color, float from, float fill, float trail, int u) {
		g.fill(x, y - u, x + w, y + tall + u, 0xE0050608);
		g.fill(x - u, y, x, y + tall, 0xE0050608);
		g.fill(x + w, y, x + w + u, y + tall, 0xE0050608);
		int filled = x + Math.round(w * fill), trailing = x + Math.round(w * Math.max(fill, trail));
		int count = Math.max(1, Math.round(CELLS * w / (float) (WIDTH * u)));
		for (int i = 0; i < count; i++) {
			int a = x + i * w / count, b = x + (i + 1) * w / count - (i == count - 1 ? 0 : u);
			g.fill(a, y, b, y + tall, Anim.lerpColor(BLACK, color, 0.22f));
			g.fill(a, y, b, y + u, Anim.lerpColor(BLACK, color, 0.12f));
			int t = Math.min(b, trailing), f = Math.min(b, filled);
			if (t > a) g.fill(a, y, t, y + tall, Anim.lerpColor(color, WHITE, 0.4f));
			if (f > a) {
				g.fillGradient(a, y, f, y + tall, color, Anim.lerpColor(BLACK, color, 0.55f));
				g.fill(a + u, y + u, Math.max(a + u, f - u), y + 2 * u, Anim.lerpColor(color, WHITE, 0.2f));
			}
		}
		// A bright edge where the fill ends.
		if (fill > 0 && fill < 1) g.fill(filled - u, y, filled, y + tall, Anim.lerpColor(color, WHITE, 0.4f));
	}

	private static void icon(GuiGraphicsExtractor g, String[] rows, int x, int y, int color) {
		var pixels = new Quads();
		for (int r=0;r<rows.length;r++) {
			int tint = Anim.lerpColor(color,BLACK,.18f*r/rows.length);
			for (int i=0;i<rows[r].length();i++) {
				char c = rows[r].charAt(i);
				if (c=='.') continue;
				pixels.add(x+i+1,y+r+1,x+i+2,y+r+2,0xAB000000);
				pixels.add(x+i,y+r,x+i+1,y+r+1,c=='o' ? Anim.lerpColor(tint,WHITE,.6f) : tint);
			}
		}
		pixels.draw(g);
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
