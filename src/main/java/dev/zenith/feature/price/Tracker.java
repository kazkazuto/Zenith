package dev.zenith.feature.price;

import dev.zenith.Config;

import com.google.gson.Gson;
import dev.zenith.core.Category;
import dev.zenith.core.DropColours;
import dev.zenith.core.Feature;
import dev.zenith.feature.RgbEverything;
import dev.zenith.profile.Catalog;
import dev.zenith.profile.ProfileItems;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A profit panel: counts and drops for one activity, this session and all time, at today's market prices. Drops show as
 * names or as their in-game icons, in colors of your choosing, and the panel is only up while you're doing the activity.
 */
public abstract class Tracker extends Feature implements Hud.Element {
	/** What the panel counts, kept for the session and for all time. */
	static final class Stats {
		Map<String, Integer> counts = new LinkedHashMap<>(), drops = new LinkedHashMap<>();
		long activeMs;

		int count(String key) {
			return counts.getOrDefault(key, 0);
		}
	}

	/** One line: a label (or, for a drop, its item), a value and the value's color. */
	record Row(String label, String value, int color, String item, int count) {
		Row(String label, String value, int color) {
			this(label, value, color, null, 0);
		}

		static Row divider() {
			return new Row(null, "", 0);
		}
	}

	enum View {
		SESSION("This session"), TOTAL("All time");

		final String label;

		View(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	enum Look {
		TEXT("Text"), ICONS("Icons");

		final String label;

		Look(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	static final int WHITE = 0xFFFFFFFF, GREEN = 0xFF5CE65C, RED = 0xFFFF6B6B, GOLD = 0xFFFFD84D;
	private static final long PAUSE_AFTER = 180_000;
	private static final Gson GSON = new Gson();

	final ChoiceSetting<View> view = add(new ChoiceSetting<>("view", "Show", "This session, or everything tracked.", View.SESSION));
	private final ChoiceSetting<Look> look = add(new ChoiceSetting<>("look", "Drops as", "Item names, or their icons from the game to keep the panel small.", Look.TEXT));
	private final ColorSetting titleColor = add(new ColorSetting("titleColor", "Title color", "The panel's heading.", 0xFF55FF55));
	private final ColorSetting textColor = add(new ColorSetting("textColor", "Text color", "The labels down the left.", 0xFFAAAAAA));
	private final BoolSetting rgb = add(new BoolSetting("rgb", "RGB text", "Flowing rainbow text instead of the colors above.", false));
	private final BoolSetting outline = add(new BoolSetting("outline", "Outline", "A thin ring round the panel, like the music player's.", false));
	private final ColorSetting outlineColor = add(new ColorSetting("outlineColor", "Outline color", "The ring's color.", 0xFF55FF55));
	private final BoolSetting outlineRgb = add(new BoolSetting("outlineRgb", "RGB outline", "A flowing rainbow ring instead of that color.", false));
	private final BoolSetting activityRate = add(new BoolSetting("activityRate", "Kills per hour",
			"Show kills, fights, or cache opens per hour for the selected tracker view.", false));
	final BoolSetting offer = add(new BoolSetting("offer", "Price as sell offers", "Value bazaar items at the sell offer price, not instant sell.", false));
	private final IntSetting listed = add(new IntSetting("listed", "Drops listed", "How many of your best drops the panel names.", 6, 0, 12, ""));
	final IntSetting idle = add(new IntSetting("idle", "Hide when idle", "Minutes without any of this before the panel hides. 0 keeps it up.", 5, 0, 60, "m"));

	private final BoolSetting inventory = add(new BoolSetting("inventory", "Count inventory drops", "Also counts items that land in your inventory right after a kill, fight or cache, for drops with no chat line. Ones that go straight to sacks are what Check sacks is for.", true));

	private final BoolSetting sacks = add(new BoolSetting("sacks", "Check sacks", "After a drop that goes to a sack, reads the sack in the background to count how many really came. You won't see or hear it.", true));

	Stats session = new Stats(), total = new Stats();
	private long expectUntil;
	private final java.util.Map<String, ItemStack> heads = new java.util.HashMap<>();
	/** When the activity was last seen; 0 until it has been this session. */
	long lastEvent;
	private final Path file;
	/** Counts or time have changed since the file was written. */
	private boolean dirty;
	private long savedAt;

	private static Tracker any;

	/** What one of this item is worth now (your own price, else the market's), for the drop pop-ups; 0 when unknown. */
	public static double each(String item) {
		return any == null || item == null ? 0 : Math.max(0, any.price(item));
	}

	/** "+1.2B" for a drop's pop-up, or empty when nothing is known about its price. */
	public static String worth(String item, int count) {
		double each = each(item);
		if (each <= 0) return "";
		return "§a+" + PriceMath.coins(each * Math.max(1, count)) + (count > 1 ? " §7(" + PriceMath.coins(each) + " each)" : "");
	}

	Tracker(String id, String name, String description, String fileName) {
		super(id, name, description, Category.TRACKERS, true);
		any = this;
		file = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve(fileName);
	}

	/** The two reset buttons, added after a tracker's own settings. */
	final void resets(Runnable more) {
		add(new ActionSetting("resetSession", "Reset session", "Start this session's count again.", "Reset", () -> {
			session = new Stats();
			lastEvent = 0;
		}));
		add(new ActionSetting("resetAll", "Reset all time", "Forget everything tracked.", "Reset", () -> {
			session = new Stats();
			total = new Stats();
			lastEvent = 0;
			more.run();
			save();
		}));
	}

	@Override
	public void init() {
		try {
			if (Files.exists(file)) {
				Stats saved = GSON.fromJson(readSaved(file), Stats.class);
				if (saved != null && saved.drops != null && saved.counts != null) total = saved;
			}
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Could not read {}", file, e);
		}
		Hud.register(this);
		InventoryDrops.watch(this);
		SackCheck.watch(this);
		// All-time totals are written as they change, not only when the game closes: a crash or a killed game keeps them.
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> flush());
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> flush());
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			long now = System.currentTimeMillis();
			if (now - savedAt >= AUTOSAVE_MS) {
				savedAt = now;
				flush();
			}
		});
	}

	private static final long AUTOSAVE_MS = 20_000;

	/** Writes what's changed since the last save. */
	void flush() {
		if (dirty) save();
	}

	/** Marks the totals as changed, to be written with the next autosave. */
	final void changed() {
		dirty = true;
	}

	/**
	 * A tracker file's text: the file itself if it reads as JSON, else the copy kept from before the last save, so a file
	 * cut short by a crash doesn't wipe the all-time count.
	 */
	static String readSaved(Path file) throws IOException {
		try {
			String text = Files.readString(file);
			com.google.gson.JsonParser.parseString(text);
			return text;
		} catch (IOException | RuntimeException e) {
			Path backup = file.resolveSibling(file.getFileName() + ".bak");
			if (!Files.exists(backup)) throw e;
			dev.zenith.Zenith.LOG.warn("{} was unreadable; using the backup", file);
			return Files.readString(backup);
		}
	}

	/** Writes a file whole or not at all, keeping the one before it as a backup. */
	static void writeSaved(Path file, String text) throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temp, text);
		if (Files.exists(file)) Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		try {
			Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
		} catch (java.nio.file.AtomicMoveNotSupportedException e) {
			Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/** Adds totals brought over from another mod to the all-time count. */
	final void addTotals(Map<String, Integer> counts, Map<String, Integer> drops, long activeMs) {
		counts.forEach((k, v) -> total.counts.merge(k, v, Integer::sum));
		drops.forEach((k, v) -> total.drops.merge(k, v, Integer::sum));
		total.activeMs += activeMs;
		save();
	}

	void save() {
		try {
			writeSaved(file, GSON.toJson(total));
			dirty = false;
		} catch (IOException e) {
			dev.zenith.Zenith.LOG.warn("Could not save {}", file, e);
		}
	}

	/** Marks the activity as happening now, adding the time since the last thing unless that was a break. */
	final void touch(long now) {
		if (lastEvent > 0 && now - lastEvent < PAUSE_AFTER) for (Stats s : both()) s.activeMs += now - lastEvent;
		lastEvent = now;
		dirty = true;
	}

	final List<Stats> both() {
		return List.of(session, total);
	}

	final void count(String key, int by) {
		for (Stats s : both()) s.counts.merge(key, by, Integer::sum);
		dirty = true;
	}

	/** Drops may land in the inventory for this long from now. */
	final void expect(long now, long ms) {
		expectUntil = Math.max(expectUntil, now + ms);
	}

	final boolean expecting(long now) {
		return now < expectUntil && enabled() && inventory.on();
	}

	/** What this activity drops, as the game names it. */
	abstract List<String> known();

	/** Whether a drop chat lists for this activity counts even when it isn't one we know: true for reward lists. */
	boolean countsUnknown() {
		return false;
	}

	/** The same drop under the name its switch and count use: caches are called presents for the time being. */
	static String canonical(String item) {
		return item.matches("(?i)porier['\u2019]?s? present") ? "Crypt Cache" : item.replaceFirst("(?i)^\\[Lvl\\s+\\d+]\\s*", "").replace("\u2122", "");
	}

	/** Whether the switch under this heading is on. */
	public boolean counted(String group, String item) {
		return counted(item);
	}

	public void setCounted(String group, String item, boolean on) {
		setCounted(item, on);
	}

	/** Whether this drop is part of the count: your choice, else what the activity is known to drop. */
	public boolean counted(String item) {
		Boolean chosen = Config.get().trackerDrops.getOrDefault(id, Map.of()).get(item.toLowerCase(Locale.ROOT));
		return chosen != null ? chosen : countsUnknown() || listedDrop(item);
	}

	private boolean listedDrop(String item) {
		return known().stream().anyMatch(item::equalsIgnoreCase);
	}

	public final void setCounted(String item, boolean on) {
		Config.get().trackerDrops.computeIfAbsent(id, k -> new java.util.LinkedHashMap<>()).put(item.toLowerCase(Locale.ROOT), on);
	}

	/** Every drop there's a switch for: the known ones, then any others chat has named for this activity. */
	public List<String> choices() {
		List<String> out = new ArrayList<>(known());
		for (String item : seen()) if (out.stream().noneMatch(item::equalsIgnoreCase)) out.add(item);
		return out;
	}

	/** The switches under their headings; one unnamed group unless the tracker covers more than one thing. */
	public java.util.Map<String, List<String>> groups() {
		return java.util.Map.of("", choices());
	}

	java.util.Set<String> seen() {
		java.util.Set<String> out = new java.util.TreeSet<>(total.drops.keySet());
		out.addAll(session.drops.keySet());
		return out;
	}

	/**
	 * An item that reached the inventory without chat saying so. Anything can land there, so only what this activity
	 * is known to drop is taken.
	 */
	void arrived(String item, int count, long now) {
		item = canonical(item);
		if (listedDrop(item) && counted(item)) drop(item, count, now);
	}

	final void drop(String item, int count, long now) {
		item = canonical(item);
		InventoryDrops.said(item, count, now);
		SackCheck.counted(this, item, count);
		touch(now);
		for (Stats s : both()) s.drops.merge(item, count, Integer::sum);
		save();
	}

	final boolean checksSacks() {
		return sacks.on();
	}

	/** More of a drop than chat counted, found in a sack. */
	void fromSack(String item, int count) {
		item = canonical(item);
		for (Stats s : both()) s.drops.merge(item, count, Integer::sum);
		save();
	}

	final Stats shown() {
		return view.get() == View.SESSION ? session : total;
	}

	/** What one of this item is worth now: your own price for it, else the market's. */
	final double price(String item) {
		if (IronmanPrices.on()) return marketPrice(item);
		double mine = DropPrices.of(item);
		return mine >= 0 ? mine : marketPrice(item);
	}

	/** The market's price for one; 0 while none is known. */
	public final double marketPrice(String item) {
		return ItemValue.of(item, offer.on());
	}

	/** The coins all these drops are worth. */
	final double worth(Map<String, Integer> drops) {
		double sum = 0;
		for (Map.Entry<String, Integer> d : drops.entrySet()) if (counted(d.getKey())) sum += price(d.getKey()) * d.getValue();
		return sum;
	}

	/** The best drops, dearest first. */
	final List<Row> dropRows(Map<String, Integer> drops) {
		List<Map.Entry<String, Double>> order = new ArrayList<>();
		for (Map.Entry<String, Integer> d : drops.entrySet()) if (counted(d.getKey())) order.add(Map.entry(d.getKey(), price(d.getKey()) * d.getValue()));
		order.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
		List<Row> out = new ArrayList<>();
		for (int i = 0; i < Math.min(listed.get(), order.size()); i++) {
			String item = order.get(i).getKey();
			double value = order.get(i).getValue();
			out.add(new Row(item, value > 0 ? PriceMath.coins(value) : "?", GOLD, item, drops.get(item)));
		}
		return out;
	}

	/** An amount an hour, or dots until there's a minute of play to go by. */
	static String hourly(double amount, long activeMs) {
		return activeMs < 60_000 ? "..." : signed(amount * 3_600_000 / activeMs);
	}

	/** The activity rate uses the same timer as the profit rate. */
	final void addActivityRate(List<Row> rows, String label, int count, long activeMs) {
		if (!activityRate.on()) return;
		String value = activeMs < 60_000 ? "..." : String.format(Locale.ROOT, "%,d", Math.round(count * 3_600_000d / activeMs));
		rows.add(new Row(label, value, WHITE));
	}

	static String signed(double coins) {
		if (Math.abs(coins) < 1) return "0";
		return (coins < 0 ? "-" : "+") + PriceMath.coins(Math.abs(coins));
	}

	static String time(long ms) {
		long s = ms / 1000;
		return s >= 3600 ? s / 3600 + "h " + s % 3600 / 60 + "m" : s >= 60 ? s / 60 + "m " + s % 60 + "s" : s + "s";
	}

	/** Seen lately enough to still be at it. */
	final boolean recent() {
		return lastEvent > 0 && (idle.get() == 0 || System.currentTimeMillis() - lastEvent < idle.get() * 60_000L);
	}

	/** Whether you're doing this activity, somewhere it's done. */
	abstract boolean active();

	abstract String title();

	abstract List<Row> rows();

	/** Made-up rows for the HUD editor, before there is anything real. */
	abstract List<Row> sample();

	/** Whether nothing has been tracked yet, so the editor needs made-up rows. */
	boolean empty() {
		return session.drops.isEmpty() && session.counts.isEmpty();
	}

	private List<Row> rows(boolean sample) {
		return sample && empty() ? sample() : rows();
	}

	@Override
	public float defaultX() {
		return .76f;
	}

	@Override
	public float defaultY() {
		return .5f;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public String id() {
		return id;
	}

	private boolean showing(boolean sample) {
		return sample || enabled() && active();
	}

	private ItemStack icon(Row r) {
		if (r.item == null || look.get() != Look.ICONS) return null;
		ItemStack made = heads.get(r.item);
		if (made != null) return made;
		made = itemFor(r.item);
		if (made != null) heads.put(r.item, made);
		return made;
	}

	/**
	 * An item made from the catalog's data, by its name; null when there's none to show: an unknown name, or a head
	 * the catalog has no texture for, not yet seen in game, and the market none either.
	 */
	public static ItemStack itemFor(String item) {
		// Goop the item and Goop the pet share a name: everything that lists drops means the slime ball.
		if (item.equalsIgnoreCase("Goop")) {
			ItemStack goop = new ItemStack(Items.SLIME_BALL);
			goop.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Goop"));
			return goop;
		}
		ItemStack found = ProfileItems.icon(item);
		if (found == null || !found.is(Items.PLAYER_HEAD) || found.has(DataComponents.PROFILE)) return found;
		String id = Catalog.id(item), texture = id == null ? null : Market.head(id);
		if (texture == null) return null;
		ItemStack made = found.copy();
		ProfileItems.skin(made, texture);
		return made;
	}

	/** A drop's name in its game color, with how many. */
	private static String dropLabel(Row r) {
		String color = DropColours.of(r.item);
		return (color == null || color.isEmpty() ? "§7" : color) + r.item + " §8x§7" + r.count;
	}

	private int[] measure(List<Row> rows) {
		Font font = Minecraft.getInstance().font;
		int w = Math.max(look.get() == Look.ICONS ? 100 : 130, font.width(title()) + 16), h = 22;
		for (Row r : rows) {
			if (r.label == null) {
				h += 5;
				continue;
			}
			ItemStack stack = icon(r);
			int left = stack != null ? 12 + font.width("x" + r.count) : font.width(r.item != null ? dropLabel(r) : r.label);
			w = Math.max(w, left + font.width(r.value) + 24);
			h += 11;
		}
		return new int[]{w, h};
	}

	@Override
	public int[] size(boolean sample) {
		return showing(sample) ? measure(rows(sample)) : null;
	}

	/** Text in one color, or letter by letter through the rainbow. */
	private void write(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
		if (!rgb.on()) {
			Draw.text(g, font, s, x, y, color);
			return;
		}
		for (String letter : s.replaceAll("§.", "").split("")) {
			Draw.text(g, font, letter, x, y, RgbEverything.color(x, y) | 0xFF000000);
			x += font.width(letter);
		}
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		if (!showing(sample)) return;
		List<Row> rows = rows(sample);
		int[] size = measure(rows);
		Font font = Minecraft.getInstance().font;
		HudStyle.panel(g, x, y, size[0], size[1]);
		if (outline.on()) HudStyle.ring(g, x, y, size[0], size[1], (px, py) -> outlineRgb.on() ? RgbEverything.color(px, py) | 0xFF000000 : outlineColor.argb() | 0xFF000000);
		write(g, font, title(), x + 8, y + 5, titleColor.argb());
		if (Hud.boxed()) Draw.rect(g, x + 8, y + 16, size[0] - 16, 1, 0x40FFFFFF);
		int ry = y + 20;
		for (Row r : rows) {
			if (r.label == null) {
				if (Hud.boxed()) Draw.rect(g, x + 8, ry + 1, size[0] - 16, 1, 0x40FFFFFF);
				ry += 5;
				continue;
			}
			ItemStack stack = icon(r);
			if (stack != null) {
				g.pose().pushMatrix();
				g.pose().translate(x + 8, ry - 1);
				g.pose().scale(0.625f, 0.625f);
				g.item(stack, 0, 0);
				g.pose().popMatrix();
				write(g, font, "x" + r.count, x + 20, ry, textColor.argb());
			} else {
				write(g, font, r.item != null ? dropLabel(r) : r.label, x + 8, ry, textColor.argb());
			}
			int width = font.width(rgb.on() ? r.value.replaceAll("§.", "") : r.value);
			write(g, font, r.value, x + size[0] - 8 - width, ry, r.color);
			ry += 11;
		}
	}
}
