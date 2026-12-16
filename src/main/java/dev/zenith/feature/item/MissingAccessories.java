package dev.zenith.feature.item;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.profile.Catalog;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.HudStyle;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A tab beside the Accessory Bag (/acc) listing the accessories you don't have, with each one's crafting grid and what
 * you've got of the ingredients. What you own is read from the bag's pages as you open them.
 */
public final class MissingAccessories extends Feature {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("accessories.json");
	private static final Pattern BAG = Pattern.compile("^Accessory Bag(?: \\((\\d+)/(\\d+)\\))?$");
	private static final Pattern TIER = Pattern.compile("^(.+) (Talisman|Ring|Artifact|Relic)$");
	private static final List<String> TIERS = List.of("Talisman", "Ring", "Artifact", "Relic");
	private static final Pattern CELL = Pattern.compile("^(\\d+)\\*(.+)$");

	private record Recipe(String name, int count, String[] cells) {
	}

	private final BoolSetting next = add(new BoolSetting("next", "Next upgrade only", "For a family like Zombie, lists only the next one you can make.", true));
	private final BoolSetting uncraftable = add(new BoolSetting("uncraftable", "List ones with no recipe", "Also shows accessories that can't be crafted (yet), greyed out.", false));

	private final Map<String, Recipe> recipes = new LinkedHashMap<>();
	/** What each page of your bag held, by page number. */
	private final Map<String, List<String>> pages = new HashMap<>();
	private String open;
	/** The item under the mouse in the panel, as of the last frame. */
	private String hovered;
	private final Map<String, String> sources = new HashMap<>();
	private int scroll;
	private int[] box;
	private List<String> listed = List.of();
	/** While the grip is held: where in the panel it was taken. */
	private boolean dragging;
	private int grabX, grabY;

	public MissingAccessories() {
		super("missingAccessories", "Missing Accessories", "A tab in /acc with the accessories you're missing and how to craft them.", Category.INVENTORY, true);
		add(new ActionSetting("forget", "Forget my bag", "Read it again from scratch.", "Clear", () -> {
			pages.clear();
			save();
		}));
	}

	@Override
	public void init() {
		readRecipes();
		readSources();
		load();
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu) || !enabled()) return;
			Matcher bag = BAG.matcher(Text.plain(screen.getTitle()).trim());
			if (!bag.matches()) return;
			String page = bag.group(1) == null ? "1" : bag.group(1);
			scroll = 0;
			box = null;
			dragging = false;
			int[] age = {0};
			ScreenEvents.afterTick(screen).register(s -> {
				// The items come in a moment after the window.
				if (++age[0] == 10 || age[0] % 40 == 0) read(menu, page);
			});
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (enabled()) draw(g, menu, mx, my, w, h);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> !(enabled() && click(click.x(), click.y())));
			ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> {
				if (!dragging) return true;
				dragging = false;
				dev.zenith.Config.save();
				return false;
			});
			ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, dx, dy) -> {
				if (box == null || x < box[0] || x >= box[0] + box[2]) return true;
				scroll = Math.max(0, scroll - (int) Math.signum(dy) * 2);
				return false;
			});
		});
	}

	private void read(AbstractContainerScreen<?> menu, String page) {
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		List<String> names = new ArrayList<>();
		for (Slot slot : menu.getMenu().slots) {
			if (slot.container == player.getInventory()) continue;
			String n = Items.name(slot.getItem()).strip();
			if (!n.isEmpty()) names.add(n);
		}
		if (!names.isEmpty() && !names.equals(pages.get(page))) {
			pages.put(page, names);
			save();
		}
	}

	/** Every item in the bag and your inventory, by name, with how many the inventory has. */
	private static Map<String, Integer> carried() {
		Map<String, Integer> out = new HashMap<>();
		var player = Minecraft.getInstance().player;
		if (player == null) return out;
		var inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			var stack = inv.getItem(i);
			if (!stack.isEmpty()) out.merge(Items.name(stack).strip(), stack.getCount(), Integer::sum);
		}
		return out;
	}

	private List<String> missing() {
		Set<String> have = new HashSet<>(carried().keySet());
		pages.values().forEach(have::addAll);
		// A reforged accessory keeps its own name at the end.
		Set<String> owned = new HashSet<>();
		Map<String, Integer> tier = new HashMap<>();
		List<String> all = new ArrayList<>(recipes.keySet().stream().filter(n -> TIER.matcher(n).matches()).toList());
		for (String id : Catalog.accessories()) {
			var item = Catalog.item(id);
			if (item != null && !all.contains(item.name())) all.add(item.name());
		}
		for (String name : all) {
			if (have.stream().noneMatch(h -> h.equals(name) || h.endsWith(" " + name))) continue;
			owned.add(name);
			Matcher m = TIER.matcher(name);
			if (m.matches()) tier.merge(m.group(1), TIERS.indexOf(m.group(2)), Math::max);
		}
		// What went into one you have is covered by it, whatever it was called: High Greed means no Low Greed.
		Set<String> accessories = new HashSet<>(all);
		java.util.Deque<String> covering = new java.util.ArrayDeque<>(owned);
		while (!covering.isEmpty())
			for (String part : parts(covering.pop(), accessories))
				if (owned.add(part)) covering.push(part);
		List<String> out = new ArrayList<>();
		Map<String, Integer> nextTier = new HashMap<>();
		all.sort(Comparator.comparing((String n) -> !recipes.containsKey(n)).thenComparing(n -> {
			Matcher m = TIER.matcher(n);
			return m.matches() ? m.group(1) + TIERS.indexOf(m.group(2)) : n;
		}));
		for (String name : all) {
			if (owned.contains(name) || !uncraftable.on() && !recipes.containsKey(name)) continue;
			Matcher m = TIER.matcher(name);
			if (m.matches()) {
				int t = TIERS.indexOf(m.group(2));
				// Below one you already have: the higher one does its job.
				if (t <= tier.getOrDefault(m.group(1), -1)) continue;
				if (next.on() && nextTier.putIfAbsent(m.group(1), t) != null) continue;
			}
			// The same for chains that change name: not until the one it's made from is yours.
			if (next.on() && parts(name, accessories).stream().anyMatch(p -> !owned.contains(p) && recipes.containsKey(p))) continue;
			out.add(name);
		}
		return out;
	}

	/** The accessories in this one's recipe. */
	private List<String> parts(String name, Set<String> accessories) {
		Recipe r = recipes.get(name);
		return r == null ? List.of() : needs(r).keySet().stream().filter(accessories::contains).toList();
	}

	private boolean click(double mx, double my) {
		if (box == null || mx < box[0] || mx >= box[0] + box[2] || my < box[1] || my >= box[1] + box[3]) return false;
		// The grip in the corner moves the panel.
		if (mx >= box[0] + box[2] - 14 && my < box[1] + 14) {
			dragging = true;
			grabX = (int) mx - box[0];
			grabY = (int) my - box[1];
			return true;
		}
		if (open != null) {
			if (my < box[1] + 16) open = null;
			// An ingredient that's crafted itself opens its own recipe.
			else if (hovered != null && recipes.containsKey(hovered)) open = hovered;
			return true;
		}
		int row = (int) Math.floor((my - box[1] - 18) / 11) + scroll;
		if (row >= 0 && row < listed.size() && recipes.containsKey(listed.get(row))) open = listed.get(row);
		return true;
	}

	private void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int mx, int my, int screenW, int screenH) {
		Font font = Minecraft.getInstance().font;
		ContainerScreenAccess a = (ContainerScreenAccess) menu;
		var c = dev.zenith.Config.get();
		// Level with the bag and just right of it, unless you've moved it.
		int homeX = a.zenith$leftPos() + 182, homeY = a.zenith$topPos();
		if (dragging) {
			c.accessoryPanelX = mx - grabX - homeX;
			c.accessoryPanelY = my - grabY - homeY;
		}
		int w = Math.max(90, Math.min(150, screenW - homeX - 4));
		// Only as tall as what's in it.
		if (open == null) listed = missing();
		int wanted = open != null ? recipeHeight(font, w) : 24 + 11 * Math.max(listed.size(), pages.isEmpty() ? 0 : 1);
		int x = Math.clamp(homeX + c.accessoryPanelX, 2, Math.max(2, screenW - w - 2));
		// It starts where you put it and a long list scrolls inside the screen, rather than pushing the panel up.
		int least = open != null ? wanted : Math.min(wanted, 90);
		int y = Math.clamp(homeY + c.accessoryPanelY, 2, Math.max(2, screenH - least - 2));
		int h = Math.min(wanted, screenH - y - 2);
		box = new int[]{x, y, w, h};
		HudStyle.panel(g, x, y, w, h);
		// The grip: two rows of dots.
		boolean onGrip = dragging || mx >= x + w - 14 && mx < x + w && my >= y && my < y + 14;
		for (int i = 0; i < 6; i++) Draw.rect(g, x + w - 11 + i % 3 * 3, y + 6 + i / 3 * 3, 2, 2, onGrip ? 0xFFFFFFFF : 0xFF8A8A96);
		hovered = null;
		if (open != null) {
			recipe(g, font, x, y, w, mx, my);
			tooltip(g, font, mx, my, screenW, screenH);
			return;
		}
		Draw.text(g, font, pages.isEmpty() ? "Missing (open every page)" : "Missing (" + listed.size() + ")", x + 7, y + 5, HudStyle.accent(x, y));
		int fit = Math.max(1, (h - 24) / 11);
		scroll = Math.max(0, Math.min(scroll, listed.size() - fit));
		Map<String, Integer> have = carried();
		for (int i = 0; i < fit && i + scroll < listed.size(); i++) {
			String name = listed.get(i + scroll);
			Recipe r = recipes.get(name);
			int at = y + 18 + i * 11;
			boolean over = mx >= x && mx < x + w && my >= at - 1 && my < at + 10;
			int color = r == null ? 0xFF6E6E78 : craftable(r, have) ? 0xFF55FF55 : over ? 0xFFFFFFFF : 0xFFC9C9D4;
			Draw.text(g, font, Draw.fit(font, name, w - 14), x + 7, at, color);
			// One with no grid to open says where it comes from instead.
			if (over && r == null) hovered = name;
		}
		if (listed.isEmpty() && !pages.isEmpty()) Draw.text(g, font, "You have them all!", x + 7, y + 18, 0xFF55FF55);
		tooltip(g, font, mx, my, screenW, screenH);
	}

	/** The hovered item's name and where you get it, drawn over everything. */
	private void tooltip(GuiGraphicsExtractor g, Font font, int mx, int my, int screenW, int screenH) {
		if (hovered == null || dragging) return;
		List<String> lines = new ArrayList<>(Draw.wrap(font, hovered, 160));
		int title = lines.size();
		String from = sources.get(plain(hovered));
		if (from != null) lines.addAll(Draw.wrap(font, "Drops from: " + from, 160));
		if (recipes.containsKey(hovered)) lines.add(hovered.equals(open) ? "Crafted" : "Crafted: click for the recipe");
		if (lines.size() == title) lines.add("Source not known yet");
		int w = 0;
		for (String line : lines) w = Math.max(w, font.width(line));
		w += 12;
		int h = lines.size() * 10 + 8;
		int x = mx + 10 + w > screenW ? mx - w - 6 : mx + 10, y = Math.clamp(my - 6, 2, Math.max(2, screenH - h - 2));
		g.nextStratum();
		Draw.round(g, x, y, w, h, 3, 0xF0101018);
		for (int i = 0; i < lines.size(); i++) Draw.text(g, font, lines.get(i), x + 6, y + 5 + i * 10, i < title ? 0xFFFFFFFF : 0xFFB8B8C8);
	}

	/** A name without marks such as a trailing trademark sign, for looking it up. */
	private static String plain(String name) {
		return name.replaceAll("[^A-Za-z0-9' -]", "").trim();
	}

	/** The grid, then each ingredient's name and how many you have. */
	private int recipeHeight(Font font, int w) {
		Recipe r = recipes.get(open);
		if (r == null) return 24;
		int h = 108;
		for (String name : needs(r).keySet()) h += Math.max(20, Draw.wrap(font, name, w - 34).size() * 10 + 10) + 2;
		return h;
	}

	private static final Map<String, net.minecraft.world.item.ItemStack> ICONS = new HashMap<>();

	/** The picture for an ingredient: the server's look for it, or the plain game item of that name. */
	private static net.minecraft.world.item.ItemStack icon(String name) {
		return ICONS.computeIfAbsent(name, n -> {
			var known = dev.zenith.profile.ProfileItems.icon(n);
			if (known != null) return known;
			boolean enchanted = n.startsWith("Enchanted ");
			String path = (enchanted ? n.substring(10) : n).toLowerCase(java.util.Locale.ROOT).replace("'", "").replace(' ', '_');
			var id = net.minecraft.resources.Identifier.tryParse(path);
			var item = id == null ? net.minecraft.world.item.Items.AIR : net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id);
			var made = new net.minecraft.world.item.ItemStack(item == net.minecraft.world.item.Items.AIR ? net.minecraft.world.item.Items.PAPER : item);
			if (enchanted && item != net.minecraft.world.item.Items.AIR) made.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			return made;
		});
	}

	/** Each ingredient and how many the whole grid takes. */
	private static Map<String, Integer> needs(Recipe r) {
		Map<String, Integer> out = new LinkedHashMap<>();
		for (String cell : r.cells()) {
			Matcher m = CELL.matcher(cell);
			if (m.matches()) out.merge(m.group(2), Integer.parseInt(m.group(1)), Integer::sum);
		}
		return out;
	}

	private static boolean craftable(Recipe r, Map<String, Integer> have) {
		return needs(r).entrySet().stream().allMatch(e -> have.getOrDefault(e.getKey(), 0) >= e.getValue());
	}

	private void recipe(GuiGraphicsExtractor g, Font font, int x, int y, int w, int mx, int my) {
		Recipe r = recipes.get(open);
		if (r == null) {
			open = null;
			return;
		}
		Draw.text(g, font, "‹ " + Draw.fit(font, open, w - 36), x + 7, y + 5, HudStyle.accent(x, y));
		// The grid as it's crafted, then the same pictures named with how many you have.
		Map<String, Integer> needs = needs(r);
		int cell = 24, gx = x + (w - cell * 3 - 4) / 2;
		for (int i = 0; i < 9; i++) {
			int cx = gx + i % 3 * (cell + 2), cy = y + 20 + i / 3 * (cell + 2);
			Draw.round(g, cx, cy, cell, cell, 3, 0x30FFFFFF);
			Matcher m = i < r.cells().length ? CELL.matcher(r.cells()[i]) : null;
			if (m == null || !m.matches()) continue;
			if (mx >= cx && mx < cx + cell && my >= cy && my < cy + cell) hovered = m.group(2);
			g.item(icon(m.group(2)), cx + 4, cy + 4);
			g.itemDecorations(font, icon(m.group(2)), cx + 4, cy + 4, m.group(1).equals("1") ? "" : m.group(1));
		}
		Map<String, Integer> have = carried();
		int at = y + 104;
		for (var e : needs.entrySet()) {
			String name = e.getKey();
			int need = e.getValue(), got = have.getOrDefault(name, 0), top = at;
			g.item(icon(name), x + 7, at);
			for (String line : Draw.wrap(font, name, w - 34)) {
				Draw.text(g, font, line, x + 27, at, 0xFFFFFFFF);
				at += 10;
			}
			Draw.text(g, font, Math.min(got, need) + "/" + need + " in inventory", x + 27, at, got >= need ? 0xFF55FF55 : 0xFFFF7777);
			at = Math.max(at + 10, top + 20) + 2;
			if (mx >= x && mx < x + w && my >= top && my < at - 2) hovered = name;
		}
	}

	private void readSources() {
		try (InputStream in = MissingAccessories.class.getResourceAsStream("/assets/zenith/drop_sources.txt")) {
			if (in == null) return;
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
				String[] p = line.replace("\r", "").split("\t");
				if (p.length == 2 && !line.startsWith("#")) sources.put(p[0], p[1]);
			}
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read the drop sources", e);
		}
	}

	private void readRecipes() {
		try (InputStream in = MissingAccessories.class.getResourceAsStream("/assets/zenith/recipes.txt")) {
			if (in == null) return;
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
				// "@" lines are the source's item categories, not recipes.
				if (line.isBlank() || line.startsWith("#") || line.startsWith("@")) continue;
				String[] p = line.replace("\r", "").split("\t", -1);
				if (p.length < 3) continue;
				recipes.put(p[0], new Recipe(p[0], Integer.parseInt(p[1]), java.util.Arrays.copyOfRange(p, 2, p.length)));
			}
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read the recipes", e);
		}
	}

	private void load() {
		if (!Files.exists(FILE)) return;
		try {
			Map<String, List<String>> saved = new Gson().fromJson(Files.readString(FILE), new TypeToken<Map<String, List<String>>>() {
			}.getType());
			if (saved != null) pages.putAll(saved);
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read {}", FILE, e);
		}
	}

	private void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, new Gson().toJson(pages));
		} catch (IOException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't save {}", FILE, e);
		}
	}
}
