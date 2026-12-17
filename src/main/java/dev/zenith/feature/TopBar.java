package dev.zenith.feature;

import dev.zenith.ui.BarLayout;
import dev.zenith.Config;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.Text;
import dev.zenith.mixin.TabTextAccess;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The sidebar laid out as a bar along the top of the screen: your head and name, purse and pet on the left, carrot
 * buff and booster on the right, and in the middle the slayer quest or dungeon run you're on. During a dragon fight
 * a line under the boss bar shows the dragon's health and your damage, and each dragon gets its own animated boss bar.
 * Everything shown is read from the server's sidebar and tab list. The carrot buff and boosters are remembered and
 * counted down where the server leaves them out, such as in dungeons.
 */
public final class TopBar extends Feature {
	public static final int HEIGHT = 16;
	private static final int PAD = 4, GAP = 6, ICON = 12, ICON_GAP = 3, TEXT_Y = 4;
	private static final int WHITE = 0xFFFFFFFF, GOLD = 0xFFFFAA00, PINK = 0xFFFF55FF, GRAY = 0xFFAAAAAA, DIM = 0xFF777777,
			BLUE = 0xFF8FA8FF, RED = 0xFFFF5555, GREEN = 0xFF55FF55, YELLOW = 0xFFFFFF55, BADGE = 0xFFFFD54F;

	private static final Pattern SLAYER = Pattern.compile("^(Revenant Horror|Atoned Horror|Voidgloom Seraph|Riftborn Seraph|Voidbound(?: Dragon)?|Umbral Wyrmling|Dreadfang Drake|Abyssal Harbinger|Endermauler|Nihil,? the Eclipsed One)(?:\\s+(I{1,3}|IV|V))?$");
	private static final Pattern BOOSTER = Pattern.compile("([A-Za-z0-9_\\- ]+?Booster)\\s+((?:\\d+\\s*[dhms]\\s*)+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern TIME = Pattern.compile("(\\d+)\\s*([dhms])");

	private record Booster(Component name, String time) {
	}

	/** What the sidebar and tab list said last; a null part isn't on them. */
	private record Shown(String purse, String gems, String carrot, List<Booster> boosters, Component keys, Component time, Component cleared,
			String slayer, String slayerXp, String dragonHp, String dragonDamage) {
	}

	private static TopBar instance;

	public enum Position { TOP, BOTTOM }

	public enum BarStyle { PLAIN, DETAILED }

	private static final Pattern PLACE = Pattern.compile("^\\s*[^\\p{L}\\p{N}\\s]\\s+(\\p{Lu}.+?)\\s*$");
	private static final java.time.format.DateTimeFormatter DATE = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
	private static final int LINE = 0x28FFFFFF, FAINT = 0xFF7A8091;

	private final dev.zenith.setting.ChoiceSetting<Position> position = add(new dev.zenith.setting.ChoiceSetting<>("position", "Position", "Along the top of the screen, or along the bottom with the hotbar moved up.", Position.TOP));
	private final dev.zenith.setting.ChoiceSetting<BarStyle> style = add(new dev.zenith.setting.ChoiceSetting<>("style", "Style", "Plain: see-through. Detailed: solid, with a lit edge, dividers and labels.", BarStyle.PLAIN));
	private final BoolSetting yourName = add(new BoolSetting("yourName", "Your head and name", "On the left of the bar.", true));
	private final BoolSetting purseOn = add(new BoolSetting("purse", "Purse", "Your coins.", true));
	private final BoolSetting gemsOn = add(new BoolSetting("gems", "Gems", "Your gems.", true));
	private final BoolSetting areaOn = add(new BoolSetting("area", "Area", "Where you are.", true));
	private final BoolSetting arrowsOn = add(new BoolSetting("arrows", "Arrows", "The arrows you're carrying, while you have some.", true));
	private final BoolSetting carrotOn = add(new BoolSetting("carrot", "Carrot buff", "How long your carrot buff lasts.", true));
	private final BoolSetting boosterOn = add(new BoolSetting("booster", "Booster", "Your booster and its time.", true));
	private final BoolSetting dateOn = add(new BoolSetting("date", "Date", "Today's date.", false));
	private final BoolSetting timeOn = add(new BoolSetting("time", "Time", "Your computer's clock. The separate Clock on your screen is hidden while this shows.", false));

	private final BoolSetting hideSidebar = add(new BoolSetting("hideSidebar", "Hide the scoreboard", "Takes the sidebar away while the bar is showing. Anything on it that the bar doesn't list goes with it.", true));
	private final BoolSetting shortPurse = add(new BoolSetting("shortPurse", "Short purse", "1.2M instead of 1,234,567.", true));
	private final BoolSetting slayer = add(new BoolSetting("slayer", "Slayer in the middle", "Your slayer quest and its XP while you're on one.", true));
	private final BoolSetting dungeon = add(new BoolSetting("dungeon", "Dungeon in the middle", "Keys, time and cleared during a dungeon run.", true));
	private final BoolSetting dragon = add(new BoolSetting("dragon", "Dragon health and damage", "A line under the boss bar during a dragon fight.", true));
	private final BoolSetting dragonColors = add(new BoolSetting("dragonColors", "Themed dragon bars", "Each dragon gets its own animated boss bar and name color.", true));
	private final BoolSetting hookPet = add(new BoolSetting("hookPet", "Hook your pet onto the bar", "On: your active pet is part of the bar. Off: it stays in its own panel, wherever you put it in Edit HUD.", true));
	private final IntSetting barSize = add(new IntSetting("size", "Bar size", "How big the bar is. It already keeps the same size at GUI scale 3 and up as at 2.", 100, 50, 150, "%"));
	private final IntSetting nameSpeed = add(new IntSetting("nameSpeed", "Name gradient speed", "How fast your name's colors flow on the bar, if it has a gradient, rainbow or gold. 0 holds them still.", 3, 0, 10, ""));

	private Shown shown;
	private int ticks;
	/** Since when the carrot buff, or any booster, has been missing from a loaded sidebar outside a dungeon; 0 while listed. */
	private long carrotGone, boosterGone;

	public TopBar() {
		super("topBar", "Top / Bottom Bar", "The scoreboard as a bar along the top or bottom of your screen: purse, gems, area, pet, arrows, booster, carrot buff, slayer or dungeon, and dragon fights. Made by Madison.", Category.DISPLAY, false);
		instance = this;
	}

	/** Whether the bar is on screen, so other things can move out of its way. */
	public static boolean showing() {
		return instance != null && instance.enabled() && instance.shown != null;
	}

	/** How much the bar is scaled: big GUI scales are held to the size of 2, then your own setting. */
	private static float size() {
		double gui = Minecraft.getInstance().getWindow().getGuiScale();
		return (float) (gui > 2 ? 2 / gui : 1) * (instance == null ? 1f : instance.barSize.get() / 100f);
	}

	/** The bar's height on screen. */
	public static int height() {
		return Math.round(HEIGHT * size());
	}

	/** Whether the bar is up along the top. */
	public static boolean atTop() {
		return showing() && instance.position.get() == Position.TOP;
	}

	/** Whether the bar is up along the bottom, so whatever sits there moves up. */
	public static boolean atBottom() {
		var mc = Minecraft.getInstance();
		return showing() && instance.position.get() == Position.BOTTOM && mc.player != null && !mc.options.hideGui;
	}

	/** Whether the bar is showing the time, so the Clock doesn't say it twice. */
	public static boolean showsTime() {
		return showing() && instance.timeOn.on();
	}

	/** Draws something that belongs to the hotbar, moved up while the bar is under it. */
	static void raised(GuiGraphicsExtractor g, Runnable draw) {
		g.pose().pushMatrix();
		if (atBottom()) g.pose().translate(0f, (float) -height());
		draw.run();
		g.pose().popMatrix();
	}

	/** Whether the pet is drawn as part of the bar rather than in its own panel. */
	static boolean holdsPet() {
		// Active Pet's own switch decides whether the pet shows at all, on the bar or in its panel.
		ActivePet pets = pets();
		return showing() && instance.hookPet.on() && pets != null && pets.enabled();
	}

	@Override
	public void init() {
		for (String[] part : PARTS) dev.zenith.ui.Hud.register(new Loose(part[0], part[1]));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!enabled() || mc.level == null || mc.player == null) shown = null;
			else if (shown == null || ++ticks % 5 == 0) shown = remembered(read(mc));
		});
		HudElementRegistry.attachElementBefore(VanillaHudElements.BOSS_BAR, Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "top_bar"), (g, delta) -> draw(g));
		// The boss bars and effect icons move down under the bar; the sidebar goes while the bar stands in for it.
		for (Identifier element : new Identifier[]{VanillaHudElements.BOSS_BAR, VanillaHudElements.MOB_EFFECTS}) {
			HudElementRegistry.replaceElement(element, original -> lowered(original));
		}
		for (Identifier element : new Identifier[]{VanillaHudElements.HOTBAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR,
				VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR,
				VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.SPECTATOR_TOOLTIP,
				VanillaHudElements.OVERLAY_MESSAGE}) {
			HudElementRegistry.replaceElement(element, original -> (g, delta) -> raised(g, () -> original.extractRenderState(g, delta)));
		}
		HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, original -> (g, delta) -> {
			if (!(showing() && hideSidebar.on())) original.extractRenderState(g, delta);
		});
	}

	private static HudElement lowered(HudElement original) {
		return (g, delta) -> {
			g.pose().pushMatrix();
			if (atTop()) g.pose().translate(0f, (float) height());
			original.extractRenderState(g, delta);
			g.pose().popMatrix();
		};
	}

	// ------------------------------------------------------------------ reading

	private static Shown read(Minecraft mc) {
		Scoreboard board = mc.level.getScoreboard();
		Objective side = board.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (side == null) return null;
		List<PlayerScoreEntry> entries = new ArrayList<>(board.listPlayerScores(side));
		entries.removeIf(PlayerScoreEntry::isHidden);
		entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER));
		List<Component> styled = entries.stream().<Component>map(e -> PlayerTeam.formatNameForTeam(board.getPlayersTeam(e.owner()), e.ownerName())).toList();
		List<String> lines = styled.stream().map(c -> Text.plain(c).strip()).toList();

		String purse = null, gems = null, carrot = null, slayer = null, slayerXp = null, dragonHp = null, dragonDamage = null, sideBooster = null, sideLeft = null;
		Component keys = null, time = null, cleared = null;
		for (int i = 0; i < lines.size(); i++) {
			String line = lines.get(i), value;
			if ((value = after(line, "Purse:")) != null) purse = value;
			else if ((value = gemsOf(line)) != null) gems = value;
			else if ((value = after(line, "Carrot Buff:")) != null) carrot = value;
			else if ((value = after(line, "Booster:")) != null) {
				if (value.equalsIgnoreCase("None")) continue;
				sideBooster = value;
				if (i + 1 < lines.size() && lines.get(i + 1).endsWith(" left")) sideLeft = lines.get(i + 1).substring(0, lines.get(i + 1).length() - 5).strip();
			} else if (after(line, "Keys:") != null) keys = styledAfter(styled.get(i), "Keys:");
			else if (after(line, "Time Elapsed:") != null) time = styledAfter(styled.get(i), "Time Elapsed:");
			else if (after(line, "Cleared:") != null) cleared = styledAfter(styled.get(i), "Cleared:");
			else if ((value = after(line, "Dragon HP:")) != null) dragonHp = value;
			else if ((value = after(line, "Your Damage:")) != null) dragonDamage = value;
			else if (i + 1 < lines.size() && lines.get(i + 1).startsWith("XP:")) {
				Matcher m = SLAYER.matcher(line);
				if (!m.matches()) continue;
				slayer = label(m.group(1), m.group(2));
				slayerXp = lines.get(i + 1).substring(3).strip();
			}
		}
		// The tab list says more about boosters (colors, several at once); the sidebar is the fallback.
		Map<String, Booster> boosters = new LinkedHashMap<>();
		if (mc.getConnection() != null) {
			for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
				Component name = info.getTabListDisplayName();
				if (name == null) name = Component.literal(info.getProfile().name());
				PlayerTeam team = board.getPlayersTeam(info.getProfile().name());
				boosters(team == null ? name : PlayerTeam.formatNameForTeam(team, name), boosters);
			}
		}
		TabTextAccess tab = (TabTextAccess) mc.gui.getTabList();
		boosters(tab.zenith$header(), boosters);
		boosters(tab.zenith$footer(), boosters);
		if (boosters.isEmpty() && sideBooster != null) boosters.put(sideBooster, new Booster(Component.literal(sideBooster), sideLeft == null ? null : duration(sideLeft)));
		if (slayer == null && mc.getConnection() != null) {
			String[] found = tabSlayer(mc, board, tab);
			if (found != null) {
				slayer = found[0];
				slayerXp = found[1];
			}
		}
		return new Shown(purse, gems, carrot, List.copyOf(boosters.values()), keys, time, cleared, slayer, slayerXp, dragonHp, dragonDamage);
	}

	private static final Pattern TAB_SLAYER = Pattern.compile("(Revenant Horror|Atoned Horror|Voidgloom Seraph|Riftborn Seraph|Voidbound(?: Dragon)?|Umbral Wyrmling|Dreadfang Drake|Abyssal Harbinger|Endermauler|Nihil,? the Eclipsed One)(?:\\s+(IV|III|II|I|V)\\b)?");
	/** "(0/13.8k) Combat XP", or "XP: 1.2k/5k". */
	private static final Pattern TAB_XP = Pattern.compile("(?i)([\\d,.]+[kmb]?\\s*/\\s*[\\d,.]+[kmb]?)\\)?\\s*(?:Combat\\s+)?XP\\b|\\bXP\\b\\s*:?\\s*([\\d,.]+[kmb]?(?:\\s*/\\s*[\\d,.]+[kmb]?)?)");

	/** The slayer quest as the tab list has it, {boss, XP}, for when the sidebar leaves it out. The XP can be null. */
	private static String[] tabSlayer(Minecraft mc, Scoreboard board, TabTextAccess tab) {
		List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
		infos.sort(Comparator.<PlayerInfo>comparingInt(i -> -i.getTabListOrder())
				.thenComparing(i -> i.getTeam() == null ? "" : i.getTeam().getName())
				.thenComparing(i -> i.getProfile().name(), String.CASE_INSENSITIVE_ORDER));
		List<String> lines = new ArrayList<>();
		for (PlayerInfo info : infos) {
			Component name = info.getTabListDisplayName();
			PlayerTeam team = board.getPlayersTeam(info.getProfile().name());
			if (name == null) name = Component.literal(info.getProfile().name());
			lines.add(Text.plain(team == null ? name : PlayerTeam.formatNameForTeam(team, name)).strip());
		}
		for (Component c : new Component[]{tab.zenith$header(), tab.zenith$footer()}) {
			if (c != null) for (String line : Text.plain(c).split("\n")) lines.add(line.strip());
		}
		// Only under a heading that says it's a quest: a player or an advertisement can name a boss too.
		for (int i = 0; i < lines.size(); i++) {
			if (!lines.get(i).toLowerCase(Locale.ROOT).contains("slayer")) continue;
			for (int j = i; j < Math.min(lines.size(), i + 4); j++) {
				Matcher boss = TAB_SLAYER.matcher(lines.get(j));
				if (!boss.find()) continue;
				for (int k = j; k < Math.min(lines.size(), j + 3); k++) {
					Matcher xp = TAB_XP.matcher(lines.get(k));
					if (xp.find()) return new String[]{label(boss.group(1), boss.group(2)), xp.group(1) != null ? xp.group(1) : xp.group(2)};
				}
				return new String[]{label(boss.group(1), boss.group(2)), null};
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ remembering

	/**
	 * Saves the carrot buff and boosters while the server lists them, and fills them back in while it doesn't. Outside
	 * a dungeon, one that stays unlisted for a few seconds has ended (or been replaced) and is forgotten.
	 */
	private Shown remembered(Shown s) {
		if (s == null) return null;
		Config c = Config.get();
		long now = System.currentTimeMillis();
		boolean dungeonRun = s.time() != null || s.cleared() != null;
		boolean loaded = !dungeonRun && s.purse() != null;
		boolean changed = false;

		String carrot = s.carrot();
		if (carrot != null) {
			carrotGone = 0;
			long until = seconds(carrot) < 0 ? 0 : now + seconds(carrot) * 1000;
			// The server's clock is only as fine as its text, so small drifts aren't worth a write.
			if (until == 0 ? !carrot.equals(c.topBarCarrot) || c.topBarCarrotUntil != 0 : Math.abs(until - c.topBarCarrotUntil) > 90_000) {
				c.topBarCarrot = carrot;
				c.topBarCarrotUntil = until;
				changed = true;
			}
			carrot = seconds(carrot) < 0 ? carrot : duration(seconds(carrot));
		} else {
			if (!loaded) carrotGone = 0;
			else if (carrotGone == 0) carrotGone = now;
			// Some areas (the dungeon hub, dungeons) never list the carrot buff: one with a clock of its own runs out on
			// that clock instead of being forgotten for not being listed.
			boolean ranOut = c.topBarCarrotUntil != 0 && c.topBarCarrotUntil <= now;
			if (!c.topBarCarrot.isEmpty() && (ranOut || c.topBarCarrotUntil == 0 && carrotGone != 0 && now - carrotGone > 5_000)) {
				c.topBarCarrot = "";
				c.topBarCarrotUntil = 0;
				changed = true;
			}
			if (c.topBarCarrotUntil > now) carrot = duration((c.topBarCarrotUntil - now) / 1000);
			else if (c.topBarCarrotUntil == 0 && !c.topBarCarrot.isEmpty()) carrot = c.topBarCarrot;
		}

		List<Booster> boosters = s.boosters();
		if (!boosters.isEmpty()) {
			boosterGone = 0;
			List<Config.SavedBooster> seen = new ArrayList<>();
			for (Booster b : boosters) {
				StringBuilder name = new StringBuilder();
				List<Integer> colors = new ArrayList<>();
				flatten(b.name(), name, colors);
				Config.SavedBooster saved = new Config.SavedBooster();
				saved.name = name.toString();
				saved.colors = colors.stream().map(v -> v == null ? -1 : v).toList();
				long left = b.time() == null ? -1 : seconds(b.time());
				saved.until = left < 0 ? 0 : now + left * 1000;
				seen.add(saved);
			}
			boolean same = seen.size() == c.topBarBoosters.size();
			for (int i = 0; same && i < seen.size(); i++) {
				same = seen.get(i).name.equals(c.topBarBoosters.get(i).name) && Math.abs(seen.get(i).until - c.topBarBoosters.get(i).until) <= 90_000;
			}
			if (!same) {
				c.topBarBoosters = seen;
				changed = true;
			}
		} else {
			if (!loaded) boosterGone = 0;
			else if (boosterGone == 0) boosterGone = now;
			if (boosterGone != 0 && now - boosterGone > 5_000 && !c.topBarBoosters.isEmpty()) {
				c.topBarBoosters = new ArrayList<>();
				changed = true;
			}
			boosters = new ArrayList<>();
			for (Config.SavedBooster saved : c.topBarBoosters) {
				if (saved.until != 0 && saved.until <= now) continue;
				List<Integer> colors = saved.colors.stream().map(v -> v == null || v < 0 ? null : v).toList();
				Component name = slice(new StringBuilder(saved.name), colors, 0, Math.min(saved.name.length(), colors.size()));
				if (name != null) boosters.add(new Booster(name, saved.until == 0 ? null : duration((saved.until - now) / 1000)));
			}
		}
		if (changed) Config.save();
		return new Shown(s.purse(), s.gems(), carrot, boosters, s.keys(), s.time(), s.cleared(), s.slayer(), s.slayerXp(), s.dragonHp(), s.dragonDamage());
	}

	/** "Revenant Horror IV" becomes "Rev T4"; the renamed top tiers carry no numeral. */
	private static String label(String boss, String numeral) {
		String type = boss.endsWith("Horror") ? "Rev" : boss.endsWith("Seraph") ? "Eman" : "Vbound Drag";
		// The tab list names the top two Voidbound bosses on their own, and the rest "Voidbound III".
		int tier = boss.startsWith("Nihil") ? 5 : switch (boss) {
			case "Atoned Horror", "Riftborn Seraph" -> 5;
			case "Endermauler" -> 4;
			case "Umbral Wyrmling" -> 1;
			case "Dreadfang Drake" -> 2;
			case "Abyssal Harbinger" -> 3;
			default -> numeral == null ? 0 : List.of("I", "II", "III", "IV", "V").indexOf(numeral) + 1;
		};
		return tier == 0 ? type : type + " T" + tier;
	}

	private static final Pattern GEMS = Pattern.compile("(?i)^\\W{0,3}gems\\b\\s*[:»]?\\s*([\\d,.]+\\s?[kmbt]?)\\b");

	/** The gems on a scoreboard line like "Gems: 1,234", or null. */
	private static String gemsOf(String line) {
		Matcher m = GEMS.matcher(line);
		return m.find() ? m.group(1).trim() : null;
	}

	private static String after(String line, String prefix) {
		if (!line.startsWith(prefix)) return null;
		String value = line.substring(prefix.length()).strip();
		return value.isEmpty() ? null : value;
	}

	/** A line's characters and the color of each, whether it came as a style or a § code. */
	static void flatten(Component component, StringBuilder text, List<Integer> colors) {
		component.visit((style, segment) -> {
			Integer base = style.getColor() == null ? null : style.getColor().getValue(), legacy = null;
			for (int i = 0; i < segment.length(); i++) {
				char c = segment.charAt(i);
				if (c == '§' && i + 1 < segment.length()) {
					var code = net.minecraft.ChatFormatting.getByCode(segment.charAt(++i));
					if (code == net.minecraft.ChatFormatting.RESET) legacy = null;
					else if (code != null) {
						var color = net.minecraft.network.chat.TextColor.fromLegacyFormat(code);
						if (color != null) legacy = color.getValue();
					}
					continue;
				}
				text.append(c == '\u00A0' ? ' ' : c);
				colors.add(legacy != null ? legacy : base);
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
	}

	/** Part of a flattened line, keeping every letter's color. */
	static Component slice(StringBuilder text, List<Integer> colors, int start, int end) {
		while (start < end && Character.isWhitespace(text.charAt(start))) start++;
		while (end > start && Character.isWhitespace(text.charAt(end - 1))) end--;
		if (start >= end) return null;
		MutableComponent out = Component.empty();
		for (int i = start + 1, from = start; i <= end; i++) {
			if (i < end && java.util.Objects.equals(colors.get(i), colors.get(from))) continue;
			MutableComponent run = Component.literal(text.substring(from, i));
			if (colors.get(from) != null) run.withStyle(Style.EMPTY.withColor(colors.get(from)));
			out.append(run);
			from = i;
		}
		return out;
	}

	private static Component styledAfter(Component line, String prefix) {
		StringBuilder text = new StringBuilder();
		List<Integer> colors = new ArrayList<>();
		flatten(line, text, colors);
		int at = text.indexOf(prefix);
		return at < 0 ? null : slice(text, colors, at + prefix.length(), text.length());
	}

	private static void boosters(Component component, Map<String, Booster> out) {
		if (component == null || !component.getString().contains("ooster")) return;
		StringBuilder text = new StringBuilder();
		List<Integer> colors = new ArrayList<>();
		flatten(component, text, colors);
		int start = 0;
		for (String line : text.toString().split("\n", -1)) {
			Matcher m = BOOSTER.matcher(line);
			if (m.find()) {
				Component name = slice(text, colors, start + m.start(1), start + m.end(1));
				if (name != null) out.putIfAbsent(name.getString().toLowerCase(Locale.ROOT), new Booster(name, duration(m.group(2))));
			}
			start += line.length() + 1;
		}
	}

	/** How long "3d 3h" or "95m 14s" is, or -1 for text with no time in it. */
	private static long seconds(String text) {
		long seconds = 0;
		boolean any = false;
		for (Matcher m = TIME.matcher(text); m.find(); any = true) {
			seconds += Long.parseLong(m.group(1)) * switch (m.group(2)) {
				case "d" -> 86_400;
				case "h" -> 3_600;
				case "m" -> 60;
				default -> 1;
			};
		}
		return any ? seconds : -1;
	}

	/** "95m 14s" becomes "1h 35m" from an hour up, and days from a day up. */
	private static String duration(long seconds) {
		if (seconds >= 86_400) return seconds / 86_400 + "d " + seconds % 86_400 / 3_600 + "h";
		return seconds >= 3600 ? seconds / 3600 + "h " + seconds % 3600 / 60 + "m" : seconds / 60 + "m " + seconds % 60 + "s";
	}

	private static String duration(String raw) {
		long seconds = seconds(raw);
		return seconds < 0 ? raw.strip() : duration(seconds);
	}

	/** 1,234,567 as "1.2M", never rounded up; anything that isn't a number stays as it is. */
	static String shorten(String raw, long smallest) {
		String digits = raw.replaceAll("[^0-9]", "");
		if (digits.isEmpty() || digits.length() > 18) return raw;
		long value = Long.parseLong(digits);
		long[] sizes = {1_000_000_000_000_000L, 1_000_000_000_000L, 1_000_000_000L, 1_000_000L, 1_000L};
		String[] letters = {"Q", "T", "B", "M", "K"};
		for (int i = 0; i < sizes.length; i++) {
			if (value >= sizes[i] && sizes[i] >= smallest) return value / sizes[i] + "." + value % sizes[i] / (sizes[i] / 10) + letters[i];
		}
		return raw;
	}

	// ------------------------------------------------------------------ drawing

	private void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		Shown s = shown;
		if (s == null || !enabled() || mc.player == null || mc.options.hideGui) return;
		boolean low = position.get() == Position.BOTTOM;
		// Along the bottom it gets out of the way of what you're typing.
		if (low && mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen) {
			BarLayout.keep("bar");
			return;
		}
		drawBar(g, mc, s, low, style.get() == BarStyle.DETAILED);
		if (dragon.on() && s.dragonHp() != null) dragonLine(g, mc.font, s, low);
	}

	private void drawBar(GuiGraphicsExtractor g, Minecraft mc, Shown s, boolean low, boolean labels) {
		Font font = mc.font;
		boolean detailed = style.get() == BarStyle.DETAILED;
		int screen = g.guiWidth(), y = TEXT_Y;
		float size = size();
		List<BarLayout.Segment> mine = new ArrayList<>(), theirs = new ArrayList<>();
		parts(g, mc, s, labels, mine, theirs);
		mine.removeIf(p -> Config.get().barLoose.contains(p.id()));
		theirs.removeIf(p -> Config.get().barLoose.contains(p.id()));

		List<List<BarLayout.Segment>> sides = BarLayout.arrange("bar", mine, theirs, g, 0, HEIGHT);
		int gap = detailed ? 16 : GAP + 1;
		int leftWidth = width(sides.get(0), gap), rightWidth = width(sides.get(1), gap);
		Middle middle = middle(s);
		int middleWidth = middle == null ? 0 : (middle.parts().size() - 1) * font.width(" | ") + (middle.mark() == null ? 0 : ICON + ICON_GAP)
				+ middle.parts().stream().mapToInt(font::width).sum();

		// Too much for the window: the labels go first, then the whole bar shrinks, so nothing overlaps or gets left out.
		int needed = PAD * 2 + leftWidth + rightWidth + (middle == null ? gap : middleWidth + gap * 4);
		if (needed * size > screen && labels && detailed) {
			drawBar(g, mc, s, low, false);
			return;
		}
		float fit = Math.min(size, screen / (float) needed);
		int width = (int) Math.ceil(screen / fit);
		BarLayout.begin("bar", low ? g.guiHeight() - Math.round(HEIGHT * fit) : 0, Math.round(HEIGHT * fit), this::draw);
		g.pose().pushMatrix();
		g.pose().translate(0f, low ? g.guiHeight() - HEIGHT * fit : 0f);
		g.pose().scale(fit, fit);
		background(g, width, low, detailed);

		int x = PAD;
		for (BarLayout.Segment part : sides.get(0)) {
			part.paint().accept(x);
			BarLayout.place(part.id(), false, x * fit, part.width() * fit);
			x += part.width() + gap;
			if (detailed && part != sides.get(0).getLast()) divider(g, x - gap / 2);
		}
		if (!sides.get(0).isEmpty()) x -= gap;
		int right = width - PAD - rightWidth, at = right;
		for (BarLayout.Segment part : sides.get(1)) {
			if (detailed && part != sides.get(1).getFirst()) divider(g, at - gap / 2);
			part.paint().accept(at);
			BarLayout.place(part.id(), true, at * fit, part.width() * fit);
			at += part.width() + gap;
		}

		if (middle != null) {
			int mx = Math.max(x + gap, Math.min((width - middleWidth) / 2, right - gap - middleWidth));
			if (middle.mark() != null) {
				icon(g, middle.mark(), mx, (HEIGHT - ICON) / 2);
				mx += ICON + ICON_GAP;
			}
			for (int i = 0; i < middle.parts().size(); i++) {
				if (i > 0) mx = text(g, font, " | ", mx, y, DIM);
				g.text(font, middle.parts().get(i), mx, y, WHITE);
				mx += font.width(middle.parts().get(i));
			}
		}
		g.pose().popMatrix();
	}

	/** The bar's own parts, left and right, before anything is moved or taken off. */
	private void parts(GuiGraphicsExtractor g, Minecraft mc, Shown s, boolean labels, List<BarLayout.Segment> mine, List<BarLayout.Segment> theirs) {
		Font font = mc.font;
		boolean detailed = style.get() == BarStyle.DETAILED;
		int y = TEXT_Y;
		boolean dungeonRun = s.time() != null || s.cleared() != null;
		String purse = !purseOn.on() || dungeonRun || s.purse() == null ? null : shortPurse.on() ? shorten(s.purse(), 1_000) : s.purse();
		String gems = !gemsOn.on() || dungeonRun || s.gems() == null ? null : shortPurse.on() ? shorten(s.gems(), 1_000) : s.gems();
		String area = null;
		if (areaOn.on()) for (String line : dev.zenith.core.Area.sidebar()) {
			Matcher m = PLACE.matcher(line);
			if (m.find()) area = m.group(1);
		}
		String pet = Config.get().activePet;
		String petText = !holdsPet() ? null : pet.isEmpty() ? "None" : petLabel(pet);
		boolean goop = petText != null && Config.get().goopOut && !pet.equals("Goop") && dev.zenith.core.Area.place() == dev.zenith.core.Area.Place.RIFT;

		if (yourName.on()) {
			Component me = myName(mc);
			mine.add(new BarLayout.Segment("bar.me", 14 + font.width(me), x -> {
				PlayerFaceExtractor.extractRenderState(g, mc.player.getSkin(), x, (HEIGHT - 10) / 2, 10);
				g.text(font, me, x + 14, y, WHITE);
			}));
		}
		if (purse != null) mine.add(item(g, font, "bar.purse", new ItemStack(detailed ? Items.GOLD_INGOT : Items.GOLD_BLOCK), labels && detailed ? "PURSE" : null, purse, GOLD));
		if (gems != null) mine.add(item(g, font, "bar.gems", new ItemStack(Items.EMERALD), labels && detailed ? "GEMS" : null, gems, 0xFF55FFAA));
		if (area != null) mine.add(item(g, font, "bar.area", new ItemStack(Items.COMPASS), labels && detailed ? "AREA" : null, area, BLUE));
		if (petText != null) {
			int petWidth = ICON + ICON_GAP + font.width(petText) + (goop ? font.width(" + ") + ICON + ICON_GAP + font.width("Goop") : 0);
			mine.add(new BarLayout.Segment("bar.pet", petWidth, at -> {
				int x;
				ActivePet pets = pets();
				if (pets == null || pet.isEmpty()) x = value(g, font, new ItemStack(Items.BONE), petText, DIM, at, y);
				else {
					// Drawn with Active Pet's own options: its level color and RGB text.
					icon(g, pets.icon(pet), at, (HEIGHT - ICON) / 2);
					x = pets.drawText(g, font, pet, at + ICON + ICON_GAP, y);
				}
				if (goop) {
					x = text(g, font, " + ", x, y, GRAY);
					ItemStack head = dev.zenith.profile.ProfileItems.icon("Goop");
					value(g, font, head == null ? new ItemStack(Items.SLIME_BALL) : head, "Goop", GOLD, x, y);
				}
			}));
		}
		if (arrowsOn.on()) {
			int count = 0;
			ItemStack first = null;
			for (ItemStack stack : mc.player.getInventory()) {
				if (!(stack.getItem() instanceof net.minecraft.world.item.ArrowItem)) continue;
				if (first == null) first = stack;
				count += stack.getCount();
			}
			// Running low turns it red.
			if (first != null) theirs.add(item(g, font, "bar.arrows", first, labels && detailed ? "ARROWS" : null, String.format(Locale.ROOT, "%,d", count), count < 64 ? RED : PINK));
		}
		if (carrotOn.on()) theirs.add(item(g, font, "bar.carrot", new ItemStack(Items.CARROT), null, s.carrot() == null ? "None" : s.carrot(), s.carrot() == null ? DIM : PINK));
		if (boosterOn.on()) {
			// Several boosters take turns.
			Booster booster = s.boosters().isEmpty() ? null : s.boosters().get((int) (System.currentTimeMillis() / 15_000 % s.boosters().size()));
			String more = s.boosters().size() > 1 ? "+" + (s.boosters().size() - 1) + " " : "";
			int boosterWidth = ICON + ICON_GAP + (booster == null ? font.width("None")
					: font.width(more) + font.width(booster.name()) + (booster.time() == null ? 0 : font.width(" " + booster.time())));
			theirs.add(new BarLayout.Segment("bar.booster", boosterWidth, at -> {
				icon(g, new ItemStack(Items.POTION), at, (HEIGHT - ICON) / 2);
				int x = at + ICON + ICON_GAP;
				if (booster == null) text(g, font, "None", x, y, DIM);
				else {
					x = text(g, font, more, x, y, BADGE);
					g.text(font, booster.name(), x, y, BLUE);
					if (booster.time() != null) text(g, font, " " + booster.time(), x + font.width(booster.name()), y, GRAY);
				}
			}));
		}
		java.time.LocalDateTime now = java.time.LocalDateTime.now();
		if (dateOn.on()) {
			String date = DATE.format(now);
			theirs.add(new BarLayout.Segment("bar.date", font.width(date), x -> g.text(font, date, x, y, WHITE)));
		}
		if (timeOn.on()) {
			String time = dev.zenith.ui.Clock.time(now);
			theirs.add(new BarLayout.Segment("bar.time", font.width(time), x -> g.text(font, time, x, y, WHITE)));
		}
	}

	/** The bar's parts that can come off it, and the name each goes by in Edit HUD. */
	private static final String[][] PARTS = {{"bar.me", "Your head and name"}, {"bar.purse", "Purse"}, {"bar.gems", "Gems"}, {"bar.area", "Area"},
			{"bar.arrows", "Arrows"}, {"bar.carrot", "Carrot buff"}, {"bar.booster", "Booster"}, {"bar.date", "Date"}, {"bar.time", "Time"}};

	private BoolSetting switchOf(String id) {
		return switch (id) {
			case "bar.me" -> yourName;
			case "bar.purse" -> purseOn;
			case "bar.gems" -> gemsOn;
			case "bar.area" -> areaOn;
			case "bar.arrows" -> arrowsOn;
			case "bar.carrot" -> carrotOn;
			case "bar.booster" -> boosterOn;
			case "bar.date" -> dateOn;
			case "bar.time" -> timeOn;
			default -> null;
		};
	}

	/** Takes a part off the bar to stand on its own at the pointer; false for one that can't. */
	public static boolean loosen(String id, int x, int y, int screenW, int screenH) {
		if (instance == null) return false;
		if (id.equals("bar.pet")) {
			ActivePet pets = pets();
			if (pets == null) return false;
			instance.hookPet.set(false);
			dev.zenith.ui.Hud.move(pets, x, y, screenW, screenH);
			return true;
		}
		dev.zenith.ui.Hud.Element e = dev.zenith.ui.Hud.byId(id);
		if (e == null) return false;
		if (!Config.get().barLoose.contains(id)) Config.get().barLoose.add(id);
		dev.zenith.ui.Hud.move(e, x, y, screenW, screenH);
		return true;
	}

	/** A part dropped back onto the bar. */
	public static void rehook(String id) {
		Config.get().barLoose.remove(id);
		Config.get().hud.remove(id);
	}

	/** The trash bin, for a part still on the bar. */
	public static void trash(String id) {
		if (instance == null) return;
		if (id.equals("bar.pet")) {
			ActivePet pets = pets();
			if (pets != null) pets.setEnabled(false);
			return;
		}
		BoolSetting on = instance.switchOf(id);
		if (on != null) on.set(false);
	}

	/** A part of the bar standing on its own. */
	private final class Loose implements dev.zenith.ui.Hud.Element {
		private final String id, label;

		Loose(String id, String label) {
			this.id = id;
			this.label = label;
		}

		@Override
		public String id() {
			return id;
		}

		@Override
		public String name() {
			return label;
		}

		@Override
		public float defaultX() {
			return 0.4f;
		}

		@Override
		public float defaultY() {
			return 0.4f;
		}

		@Override
		public boolean available() {
			return Config.get().barLoose.contains(id);
		}

		@Override
		public boolean switchedOn() {
			return enabled() && available() && switchOf(id).on();
		}

		@Override
		public boolean removable() {
			return true;
		}

		@Override
		public void turnOff() {
			switchOf(id).set(false);
		}

		private BarLayout.Segment part(GuiGraphicsExtractor g) {
			Minecraft mc = Minecraft.getInstance();
			if (!switchedOn() || shown == null || mc.player == null || mc.options.hideGui) return null;
			List<BarLayout.Segment> mine = new ArrayList<>(), theirs = new ArrayList<>();
			parts(g, mc, shown, style.get() == BarStyle.DETAILED, mine, theirs);
			mine.addAll(theirs);
			for (BarLayout.Segment p : mine) if (p.id().equals(id)) return p;
			return null;
		}

		@Override
		public int[] size(boolean sample) {
			BarLayout.Segment p = part(null);
			return p == null ? null : new int[]{p.width() + 10, HEIGHT};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			BarLayout.Segment p = part(g);
			if (p == null) return;
			dev.zenith.ui.HudStyle.panel(g, x, y, p.width() + 10, HEIGHT);
			g.pose().pushMatrix();
			g.pose().translate((float) x, (float) y);
			p.paint().accept(5);
			g.pose().popMatrix();
		}
	}

	private static int width(List<BarLayout.Segment> side, int gap) {
		return side.stream().mapToInt(BarLayout.Segment::width).sum() + gap * Math.max(0, side.size() - 1);
	}

	/** Plain is see-through black. Detailed is solid, its inner edge lit, brightest in the middle. */
	private static void background(GuiGraphicsExtractor g, int width, boolean low, boolean detailed) {
		if (!detailed) {
			g.fill(0, 0, width, HEIGHT, 0x90000000);
			return;
		}
		g.fillGradient(0, 0, width, HEIGHT, low ? 0xE815161C : 0xF2090A0D, low ? 0xF2090A0D : 0xE815161C);
		int accent = dev.zenith.ui.Theme.accent() & 0xFFFFFF, edge = low ? 0 : HEIGHT - 1;
		for (int x = 0; x < width; x += 4) {
			float near = 1 - Math.abs(x + 2 - width / 2f) / (width / 2f);
			g.fill(x, edge, x + 4, edge + 1, Math.round(40 + 190 * Math.max(0, near)) << 24 | accent);
		}
	}

	private static void divider(GuiGraphicsExtractor g, int x) {
		g.fill(x, 4, x + 1, HEIGHT - 3, LINE);
	}

	/** An icon, its label if it has one, and its value. */
	private static BarLayout.Segment item(GuiGraphicsExtractor g, Font font, String id, ItemStack stack, String label, String value, int color) {
		int width = ICON + ICON_GAP + (label == null ? 0 : font.width(label) + 4) + font.width(value);
		return new BarLayout.Segment(id, width, at -> {
			icon(g, stack, at, (HEIGHT - ICON) / 2);
			int x = at + ICON + ICON_GAP;
			if (label != null) {
				g.text(font, label, x, TEXT_Y, FAINT);
				x += font.width(label) + 4;
			}
			g.text(font, value, x, TEXT_Y, color);
		});
	}

	/** The dragon's health and your damage, under the boss bar. */
	private void dragonLine(GuiGraphicsExtractor g, Font font, Shown s, boolean low) {
		String health = shorten(s.dragonHp(), 1_000_000);
		String damage = s.dragonDamage() == null ? "" : shorten(s.dragonDamage(), 1_000_000);
		int below = 12 + (low ? 0 : height()) + 8 + (dragonColors.on() ? 4 : 0);
		int total = ICON + ICON_GAP + font.width(health) + (damage.isEmpty() ? 0 : font.width(" | ") + ICON + ICON_GAP + font.width(damage));
		int dx = (g.guiWidth() - total) / 2;
		g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/heart/full"), dx + 1, below - 1, 9, 9);
		dx = text(g, font, health, dx + ICON + ICON_GAP, below, GREEN);
		if (!damage.isEmpty()) {
			dx = text(g, font, " | ", dx, below, DIM);
			icon(g, new ItemStack(Items.DIAMOND_SWORD), dx, below - 2);
			text(g, font, damage, dx + ICON + ICON_GAP, below, RED);
		}
	}

	/** Your name, letter for letter in the colors it has in the tab list. */
	private static Component myName(Minecraft mc) {
		String name = mc.getUser().getName();
		PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		if (info == null) return Component.literal(name);
		Component listed = info.getTabListDisplayName();
		if (listed == null) listed = Component.literal(info.getProfile().name());
		PlayerTeam team = mc.level.getScoreboard().getPlayersTeam(info.getProfile().name());
		if (team != null) listed = PlayerTeam.formatNameForTeam(team, listed);
		StringBuilder text = new StringBuilder();
		List<Integer> colors = new ArrayList<>();
		flatten(listed, text, colors);
		int at = text.indexOf(name);
		Component colored = at < 0 ? Component.literal(name) : slice(text, colors, at, at + name.length());
		int speed = instance.nameSpeed.get();
		CustomNames.speed = speed;
		Component custom;
		try {
			custom = CustomNames.apply(colored, true);
		} finally {
			CustomNames.speed = null;
		}
		// Custom and gold names bring their own movement; a gradient from the server is made to flow here.
		return custom != colored || at < 0 ? custom : flowing(colored, speed);
	}

	private static Component flowing(Component name, int speed) {
		StringBuilder text = new StringBuilder();
		List<Integer> colors = new ArrayList<>();
		flatten(name, text, colors);
		if (colors.contains(null) || colors.stream().distinct().count() < 3) return name;
		int[] now = GradientNames.flow(colors.stream().mapToInt(Integer::intValue).toArray(), speed);
		return slice(text, java.util.Arrays.stream(now).boxed().toList(), 0, text.length());
	}

	/** What goes in the middle of the bar, with the icon in front of it, if any. */
	private record Middle(ItemStack mark, List<Component> parts) {
	}

	/** The dungeon run or slayer quest, or null. */
	private Middle middle(Shown s) {
		List<Component> parts = new ArrayList<>();
		if (dungeon.on() && (s.time() != null || s.cleared() != null)) {
			if (s.keys() != null) parts.add(part("Keys: ", s.keys()));
			if (s.time() != null) parts.add(part("Time: ", s.time()));
			if (s.cleared() != null) parts.add(part("Cleared: ", s.cleared()));
			return new Middle(null, parts);
		}
		if (!slayer.on() || s.slayer() == null) return null;
		parts.add(Component.literal(s.slayer()).withStyle(Style.EMPTY.withColor(RED & 0xFFFFFF)));
		if (s.slayerXp() != null) parts.add(part("XP: ", Component.literal(s.slayerXp()).withStyle(Style.EMPTY.withColor(YELLOW & 0xFFFFFF))));
		Item mark = s.slayer().startsWith("Rev") ? Items.ROTTEN_FLESH : s.slayer().startsWith("Eman") ? Items.ENDER_PEARL : Items.DRAGON_HEAD;
		return new Middle(new ItemStack(mark), parts);
	}

	private static Component part(String name, Component value) {
		return Component.empty().append(Component.literal(name).withStyle(Style.EMPTY.withColor(GRAY & 0xFFFFFF))).append(value);
	}

	private static ActivePet pets() {
		for (Feature f : Features.all()) if (f instanceof ActivePet p) return p;
		return null;
	}

	private static String petLabel(String pet) {
		int level = Config.get().activePetLevel;
		return level > 0 ? "[Lvl " + level + "] " + pet : pet;
	}

	private static int value(GuiGraphicsExtractor g, Font font, ItemStack stack, String value, int color, int x, int y) {
		icon(g, stack, x, (HEIGHT - ICON) / 2);
		return text(g, font, value, x + ICON + ICON_GAP, y, color);
	}

	private static int text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
		g.text(font, s, x, y, color);
		return x + font.width(s);
	}

	private static void icon(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
		g.pose().pushMatrix();
		g.pose().translate((float) x, y - 0.5f);
		g.pose().scale(0.75f, 0.75f);
		g.item(stack, 0, 0);
		g.pose().popMatrix();
	}

	// ------------------------------------------------------------------ dragon boss bars

	private static DragonBarArt.Dragon dragonOf(Component name) {
		if (instance == null || !instance.enabled() || !instance.dragonColors.on()) return null;
		return DragonBarArt.Dragon.of(name.getString());
	}

	public static Component dragonName(Component name) {
		DragonBarArt.Dragon which = dragonOf(name);
		return which == null ? name : Component.literal(Text.plain(name)).withStyle(Style.EMPTY.withColor(which.color));
	}

	/** Draws a dragon's own bar; false leaves the bar to the game. */
	public static boolean drawDragonBar(GuiGraphicsExtractor g, int x, int y, BossEvent event) {
		DragonBarArt.Dragon which = dragonOf(event.getName());
		if (which == null) return false;
		Drain drain = DRAINS.computeIfAbsent(event.getId(), id -> new Drain());
		drain.step(progress(event));
		DragonBarArt.draw(g, x, y, which, drain.shown, drain.trail);
		return true;
	}

	private static final Map<java.util.UUID, Drain> DRAINS = new java.util.HashMap<>();

	/** A dragon bar on its way to its new length, and the pale piece it just lost, as the health and mana bars do it. */
	private static final class Drain {
		float shown = -1, trail;
		private float last;
		private long at, held;

		void step(float target) {
			long now = System.currentTimeMillis();
			float dt = (now - at) / 1000f;
			at = now;
			if (shown < 0 || dt > 1) shown = trail = last = target;
			if (target < last) held = now;
			last = target;
			shown += (target - shown) * (1 - (float) Math.exp(-dt * 14));
			if (Math.abs(target - shown) < 0.002f) shown = target;
			if (trail < shown) trail = shown;
			else if (now - held > 250) trail += (shown - trail) * (1 - (float) Math.exp(-dt * 6));
		}
	}

	/** Some dragons arrive with a bar that isn't a number, which the game then never recovers from: use what was sent. */
	private static float progress(BossEvent event) {
		float progress = event.getProgress();
		if (!Float.isNaN(progress)) return progress;
		if (event instanceof LerpingBossEvent) {
			for (var field : LerpingBossEvent.class.getDeclaredFields()) {
				if (field.getType() != float.class || java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
				try {
					field.setAccessible(true);
					float target = field.getFloat(event);
					return Float.isNaN(target) ? 0 : target;
				} catch (IllegalAccessException e) {
					return 0;
				}
			}
		}
		return 0;
	}
}
