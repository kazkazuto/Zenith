package dev.zenith.feature.custom;

import dev.zenith.cape.CapePreview;
import dev.zenith.cape.Capes;
import dev.zenith.feature.rune.Rune;
import dev.zenith.feature.rune.RunePreview;
import dev.zenith.ui.Anim;
import dev.zenith.ui.ColorPicker;
import dev.zenith.ui.Draw;
import dev.zenith.ui.FriendsScreen;
import dev.zenith.ui.FrostedScreen;
import dev.zenith.ui.MenuSounds;
import dev.zenith.ui.MenuTooltip;
import dev.zenith.ui.Scrollbar;
import dev.zenith.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractSkullBlock;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Picks skins, dyes, armor trims, names and glint for one item or several at once. The left side shows them as they will
 * look, by themselves or on you, and whatever the mouse is over is tried on there before you pick it. The slots at the
 * top are the armor you wear and what you hold, to go from one to the next without leaving, and your pets, which have a
 * page of their own.
 */
final class CustomizeScreen extends FrostedScreen {
	enum Tab {
		SKINS("Skins"), DYES("Dyes"), TRIMS("Trims"), RUNES("Runes"), NAME("Name"), LOADOUTS("Loadouts");

		final String label;

		Tab(String label) {
			this.label = label;
		}
	}

	private record Choice(String id, String name, ItemStack icon) {
	}

	/** Something to click; {@code id} is the choice it stands for, or "". */
	record Hit(String id, int x, int y, int w, int h, Runnable press) {
	}

	private static final int CELL = 22;
	private static final String[] SYMBOLS = {"✪", "➊", "➋", "➌", "➍", "➎", "★", "☆", "✦", "✧", "❤", "☠", "⚔", "✿", "❁", "☘", "⚚", "✯", "♆", "☣", "❂", "✎", "❄", "☄", "♫", "✔", "✖", "»", "«", "•"};
	private static final String[] PATTERNS = {"sentry", "dune", "coast", "wild", "ward", "eye", "vex", "tide", "snout", "rib", "spire", "wayfinder", "shaper", "silence", "raiser", "host", "flow", "bolt"};
	/** A trim's material and the item that stands for it. */
	private static final String[][] MATERIALS = {{"quartz", "quartz"}, {"iron", "iron_ingot"}, {"netherite", "netherite_ingot"}, {"redstone", "redstone"}, {"copper", "copper_ingot"}, {"gold", "gold_ingot"},
			{"emerald", "emerald"}, {"diamond", "diamond"}, {"lapis", "lapis_lazuli"}, {"amethyst", "amethyst_shard"}, {"resin", "resin_brick"}};

	private final Screen parent;
	/** The pieces in the slots at the top, and by their keys the ones being edited. */
	private final List<ItemStack> strip = new ArrayList<>();
	private final Set<String> chosen = new LinkedHashSet<>();
	/** Clicking a slot adds or drops it instead of going over to it. */
	private boolean together;
	/** The page for adding pieces from the inventory is up, in place of the tab's. */
	private boolean adding;
	/** The piece the menu is about: the only one, or the one last added. */
	private ItemStack item;
	private String key;
	private EquipmentSlot slot;
	private final List<Hit> hits = new ArrayList<>();
	private final Map<String, ItemStack> icons = new HashMap<>();
	private final Anim anim = new Anim();
	/** DragSim's head and pack skins, read once per opening. */
	private final List<SkinData.Head> dragsim = SkinData.dragsim();
	private final List<SkinData.Colorway> pack = SkinData.packSkins();
	private Tab tab;
	private EditBox search, nameBox, loadoutBox;
	/** The loadout whose name is in the box, the one asked about deleting, and the one under the mouse. */
	private Loadouts.Loadout renaming, deleting, eyed;
	private ColorPicker picker;
	private int scroll, rows, mx, my;
	/** The choices of the tab, kept until what they were made from changes. */
	private List<Choice> choices = List.of();
	private String choicesOf;

	private boolean onYou;
	/** How far you are turned; 180 faces out. */
	private float yaw = 205;
	private boolean turning, comparing, confirmReset, unsaved;
	private int stageX, stageY, stageW, stageH;
	/** What the mouse is over, tried on without keeping it, and the one just clicked, which is left alone until the mouse moves off it. */
	private String over = "", clicked = "", tip;
	/** A note for the button under the mouse, drawn over everything. */
	private String hint;
	private Consumer<ItemCustomizer.Style> tryOn;
	private Predicate<ItemStack> tryOnto;
	/** The name box is being filled in, not typed in. */
	private boolean filling;
	/** What is being tried on now, and a count that goes up with every edit so it's made anew. */
	private String trying = "";
	private int edits;

	/** The pet whose skins are up, in place of the tab's page; null while an item is being edited. */
	private String pet;
	private int petRow;
	private final RunePreview runes = new RunePreview();

	/** The menu opened on a pet's skins, with what you wear a click away. */
	static CustomizeScreen forPet(Screen parent, String pet) {
		return new CustomizeScreen(parent, pet);
	}

	private CustomizeScreen(Screen parent, String pet) {
		super(Component.literal("Customize pet"));
		this.parent = parent;
		this.pet = pet;
		gear();
		item = ItemStack.EMPTY;
		key = "";
		if (!strip.isEmpty()) {
			aim(strip.getFirst());
			chosen.add(key);
		}
		tab = Tab.SKINS;
	}

	CustomizeScreen(Screen parent, ItemStack item, Tab tab) {
		this(parent, item);
		this.tab = tab;
	}

	CustomizeScreen(Screen parent, ItemStack item) {
		super(Component.literal("Customize item"));
		this.parent = parent;
		gear();
		add(item);
		aim(item);
		chosen.add(key);
		// Something with no skins to pick from opens on its dyes.
		this.tab = ItemCustomizer.dyeable(item) && !ItemCustomizer.skull(item) && SkinData.colorways(ItemCustomizer.entry(item)).isEmpty() ? Tab.DYES : Tab.SKINS;
	}

	private void gear() {
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		for (EquipmentSlot at : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) add(player.getItemBySlot(at));
	}

	/** Gives an item a slot at the top, if it can have a look and isn't there yet. */
	private void add(ItemStack stack) {
		String of = ItemCustomizer.key(stack);
		if (!of.isEmpty() && strip.stream().noneMatch(s -> ItemCustomizer.key(s).equals(of))) strip.add(stack.copy());
	}

	private void aim(ItemStack stack) {
		item = stack.copy();
		key = ItemCustomizer.key(item);
		slot = ItemCustomizer.armorSlot(item);
		onYou = slot != null || tab == Tab.RUNES;
		choicesOf = null;
	}

	/** A slot was clicked: go over to it, or with several at once put it in or take it out. */
	private void pick(ItemStack stack, boolean several) {
		String of = ItemCustomizer.key(stack);
		if (pet != null) {
			pet = null;
			scroll = 0;
			boxes();
			if (!several && chosen.contains(of)) {
				aim(stack);
				fillName();
				return;
			}
		}
		if (several) together = true;
		if (!together) {
			chosen.clear();
			chosen.add(of);
			aim(stack);
		} else if (chosen.add(of)) aim(stack);
		else if (chosen.size() > 1) {
			chosen.remove(of);
			if (of.equals(key)) aim(pieces().getFirst());
		}
		fillName();
	}

	private void together(boolean on) {
		together = on;
		if (!on) {
			chosen.clear();
			chosen.add(key);
		} else if (slot != null) {
			// The rest of what you wear comes along, which is what several at once is mostly for.
			for (ItemStack s : strip) if (ItemCustomizer.armorSlot(s) != null) chosen.add(ItemCustomizer.key(s));
		}
	}

	/** Every piece being edited, the one the menu is about first. */
	private List<ItemStack> pieces() {
		List<ItemStack> out = new ArrayList<>();
		for (ItemStack s : strip) {
			String of = ItemCustomizer.key(s);
			if (chosen.contains(of)) out.add(of.equals(key) ? 0 : out.size(), s);
		}
		return out;
	}

	/** The piece a page speaks for: the first being edited that it can do anything to, or null. */
	private ItemStack subject(Predicate<ItemStack> fits) {
		return pieces().stream().filter(fits).findFirst().orElse(null);
	}

	private static ItemCustomizer.Style style(ItemStack stack) {
		return ItemCustomizer.style(ItemCustomizer.key(stack));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int w() {
		return Math.min(440, width - 12);
	}

	private int h() {
		return Math.min(258, height - 10);
	}

	private int left() {
		return (width - w()) / 2;
	}

	private int top() {
		return (height - h()) / 2;
	}

	/** The width of the side that shows the item. */
	private int side() {
		return Math.clamp(w() * 35 / 100, 104, 154);
	}

	private int pageX() {
		return left() + 10 + side() + 10;
	}

	private int pageW() {
		return left() + w() - 10 - pageX();
	}

	@Override
	protected void init() {
		picker = null;
		String old = search == null ? "" : search.getValue();
		search = glassField(pageX(), top() + 38, pageW(), 18, Component.literal("Search"));
		search.setMaxLength(40);
		search.setValue(old);
		search.setResponder(s -> scroll = 0);
		addRenderableWidget(search);
		nameBox = glassField(pageX(), top() + 38, pageW(), 18, Component.literal("Name"));
		nameBox.setMaxLength(120);
		nameBox.setHint(Component.literal("A new name, with & color codes"));
		nameBox.setResponder(s -> {
			if (!filling) edit(e -> e.name = s, false);
		});
		fillName();
		addRenderableWidget(nameBox);
		String typed = loadoutBox == null ? "" : loadoutBox.getValue();
		loadoutBox = glassField(pageX(), top() + 38, pageW() - 62, 18, Component.literal("Loadout name"));
		loadoutBox.setMaxLength(Loadouts.NAME);
		loadoutBox.setHint(Component.literal("Name this look"));
		loadoutBox.setValue(typed);
		addRenderableWidget(loadoutBox);
		if (pet == null) show(tab);
		else boxes();
	}

	private void fillName() {
		if (nameBox == null) return;
		ItemCustomizer.Style style = ItemCustomizer.style(key);
		filling = true;
		nameBox.setValue(style == null ? "" : style.name);
		filling = false;
	}

	private void show(Tab to) {
		if (tab != to || pet != null) scroll = 0;
		tab = to;
		pet = null;
		adding = blending = false;
		renaming = deleting = null;
		// A loadout is a whole outfit, so it's shown on you.
		// So is a rune, which is drawn around you.
		if (to == Tab.LOADOUTS || to == Tab.RUNES) onYou = true;
		boxes();
		setFocused(to == Tab.NAME ? nameBox : null);
	}

	private void boxes() {
		boolean item = !adding && pet == null;
		search.visible = !adding && !blending && (pet != null || tab == Tab.SKINS || tab == Tab.DYES);
		search.setHint(Component.literal(pet != null ? "Search every pet's skins" : tab == Tab.DYES ? "Search dyes, or type #RRGGBB" : "Search skins"));
		nameBox.visible = item && tab == Tab.NAME;
		loadoutBox.visible = item && tab == Tab.LOADOUTS;
	}

	/** Changes the look of every piece being edited. */
	private void edit(Consumer<ItemCustomizer.Style> change, boolean save) {
		edit(s -> true, change, save);
	}

	/** {@code save} writes it now, otherwise that waits for the next save or for the screen to close. */
	private void edit(Predicate<ItemStack> fits, Consumer<ItemCustomizer.Style> change, boolean save) {
		for (ItemStack s : pieces()) if (fits.test(s)) change.accept(ItemCustomizer.edit(ItemCustomizer.key(s)));
		edits++;
		confirmReset = false;
		if (save) save();
		else {
			unsaved = true;
			ItemCustomizer.touch();
		}
	}

	private void save() {
		unsaved = false;
		ItemCustomizer.changed();
	}

	/** A head in its slot. Only the one under the mouse moves: a page full of moving ones flickers all over. */
	private void head(GuiGraphicsExtractor g, SkinData.Head h, int x, int y, boolean moves) {
		var face = moves ? HeadFrames.now(h) : HeadFrames.still(h);
		if (face == null) {
			Draw.textCentered(g, font, "·", x + 8, y + 4, Theme.FAINT);
			return;
		}
		ItemStack s = icons.computeIfAbsent("head:" + h.id(), k -> new ItemStack(Items.PLAYER_HEAD));
		s.set(DataComponents.PROFILE, face);
		g.item(s, x, y);
	}

	/** The piece itself in this dye, for the dye's slot. */
	private ItemStack dyed(ItemStack piece, String dye) {
		String of = "dye:" + dye;
		if (!piece.equals(dyedOf)) {
			dyedOf = piece;
			icons.keySet().removeIf(k -> k.startsWith("dye:"));
		}
		ItemStack plain = icons.computeIfAbsent(of, k -> {
			ItemStack s = piece.copy();
			// Without its data it keeps this dye, whatever is picked for the item.
			s.remove(DataComponents.CUSTOM_DATA);
			return s;
		});
		ItemCustomizer.Style now = style(piece), look = now == null ? new ItemCustomizer.Style() : now.copy();
		look.skin = look.name = "";
		look.rainbow = false;
		look.dye = dye;
		return ItemCustomizer.apply(plain, look);
	}

	/** The piece the dye slots were made for. */
	private ItemStack dyedOf;

	private static String title(String path) {
		StringBuilder out = new StringBuilder();
		for (String word : path.split("_")) out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		return out.toString();
	}

	private List<Choice> choices() {
		String of = tab + "|" + chosen + "|" + search.getValue() + (tab == Tab.DYES ? "|" + ItemCustomizer.blends() : "");
		if (!of.equals(choicesOf)) {
			choices = list();
			choicesOf = of;
		}
		return choices;
	}

	private List<Choice> list() {
		String q = search.getValue().trim().toLowerCase(Locale.ROOT);
		List<Choice> out = new ArrayList<>();
		if (tab == Tab.DYES) {
			if (subject(ItemCustomizer::dyeable) == null) return out;
			if (q.startsWith("#") && SkinData.hex(q) >= 0) out.add(new Choice(q, "Color " + q.toUpperCase(Locale.ROOT), null));
			if ("your animated dye".contains(q)) for (String mine : ItemCustomizer.blends()) out.add(new Choice(mine, "Your animated dye", null));
			if ("rainbow".contains(q)) out.add(new Choice("rainbow", "Rainbow", null));
			for (SkinData.Dye d : SkinData.dyes().values())
				if (d.name().toLowerCase(Locale.ROOT).contains(q)) out.add(new Choice(d.id(), d.name(), null));
			return out;
		}
		for (SkinData.Colorway c : SkinData.colorways(ItemCustomizer.entry(item))) {
			if (!c.name().toLowerCase(Locale.ROOT).contains(q)) continue;
			ItemStack icon = icons.computeIfAbsent(c.id(), k -> {
				ItemStack s = item.copy();
				// Without its data the icon keeps its own skin, whatever is picked for the item.
				s.remove(DataComponents.CUSTOM_DATA);
				s.set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.fromNamespaceAndPath("zenith_skins", c.model()));
				return s;
			});
			out.add(new Choice(c.id(), c.name(), icon));
		}
		// The server pack's skins: the ones made for this item, and the rest once you search.
		String entry = ItemCustomizer.entry(item).toLowerCase(Locale.ROOT);
		for (SkinData.Colorway c : pack) {
			boolean fits = !entry.isEmpty() && c.model().endsWith(entry);
			if (!fits && (q.isEmpty() || !c.name().toLowerCase(Locale.ROOT).contains(q))) continue;
			if (fits && !c.name().toLowerCase(Locale.ROOT).contains(q)) continue;
			ItemStack icon = icons.computeIfAbsent(c.id(), k -> {
				ItemStack s = item.copy();
				s.remove(DataComponents.CUSTOM_DATA);
				s.set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.parse(c.model()));
				return s;
			});
			out.add(new Choice(c.id(), c.name(), icon));
		}
		if (ItemCustomizer.takesHead(item)) {
			// The skins made for this item first.
			String name = item.getHoverName().getString().toLowerCase(Locale.ROOT);
			List<Choice> others = new ArrayList<>();
			List<SkinData.Head> all = new ArrayList<>(dragsim);
			all.addAll(SkinData.heads().values());
			ItemCustomizer.Style now = ItemCustomizer.style(key);
			for (SkinData.Head h : SkinData.distinct(all, pack, now != null && now.skin.startsWith("head:") ? now.skin.substring(5) : "")) {
				if (!h.name().toLowerCase(Locale.ROOT).contains(q) && !h.applies().toLowerCase(Locale.ROOT).contains(q)) continue;
				boolean fits = !h.applies().isEmpty() && name.contains(h.applies().toLowerCase(Locale.ROOT));
				(fits ? out : others).add(new Choice("head:" + h.id(), h.name(), null));
			}
			out.addAll(others);
		}
		// The game's own weapons and tools: the ones of this item's kind first.
		String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
		String kind = path.substring(path.lastIndexOf('_') + 1);
		List<Choice> plain = new ArrayList<>(), rest = new ArrayList<>();
		for (String vanilla : VanillaLooks.ITEMS) {
			String label = "Default " + title(vanilla);
			if (!label.toLowerCase(Locale.ROOT).contains(q)) continue;
			String id = "pack:zenith_skins:vanilla/" + vanilla;
			ItemStack icon = icons.computeIfAbsent(id, k -> {
				ItemStack s = item.copy();
				s.remove(DataComponents.CUSTOM_DATA);
				s.set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.fromNamespaceAndPath("zenith_skins", "vanilla/" + vanilla));
				return s;
			});
			(vanilla.endsWith(kind) ? plain : rest).add(new Choice(id, label, icon));
		}
		out.addAll(plain);
		out.addAll(rest);
		return out;
	}

	private boolean over(int x, int y, int w, int h) {
		return picker == null && Draw.inside(mx, my, x, y, w, h);
	}

	private void hit(String id, int x, int y, int w, int h, Runnable press) {
		hits.add(new Hit(id, x, y, w, h, press));
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String text, boolean primary, Runnable press) {
		button(g, "", x, y, w, text, primary, press);
	}

	private void button(GuiGraphicsExtractor g, String id, int x, int y, int w, String text, boolean primary, Runnable press) {
		boolean hover = over(x, y, w, 18);
		int bg = primary ? FriendsScreen.accent(x, y) : 0x55040916;
		Draw.round(g, x, y, w, 18, 5, hover ? Anim.lerpColor(bg, 0xFFFFFFFF, .16f) : bg);
		Draw.textCentered(g, font, text, x + w / 2, y + 5, primary ? 0xFF080D17 : Theme.TEXT);
		hit(id, x, y, w, 18, press);
	}

	/** A row of options with the picked one lit, the light sliding from one to the next. */
	private void segments(GuiGraphicsExtractor g, String id, int x, int y, int w, int h, String[] names, int picked, java.util.function.IntConsumer pick) {
		Draw.round(g, x, y, w, h, 5, 0x72060915);
		int each = w / names.length, accent = FriendsScreen.accent(x, y);
		Draw.round(g, x + 1 + Math.round(anim.to(id, picked * each, 18f)), y + 1, each - 2 + (w - each * names.length), h - 2, 4, Anim.withAlpha(accent, .22f));
		for (int i = 0; i < names.length; i++) {
			int bx = x + i * each, at = i;
			Draw.textCentered(g, font, names[i], bx + each / 2, y + h / 2 - 4, i == picked ? accent : over(bx, y, each, h) ? Theme.TEXT : Theme.MUTED);
			hit(id + ":" + at, bx, y, each, h, () -> pick.accept(at));
		}
	}

	/**
	 * One thing to pick: its box, its light when it's the picked one, and the try-on while the mouse is over it. Only the
	 * pieces that {@code fits} are changed.
	 */
	private void cell(GuiGraphicsExtractor g, String id, int x, int y, int w, int h, boolean picked, String name, Predicate<ItemStack> fits, Consumer<ItemCustomizer.Style> change) {
		boolean hover = over(x, y, w, h);
		int accent = FriendsScreen.accent(x, y);
		Draw.round(g, x, y, w, h, 5, picked ? Anim.withAlpha(accent, hover ? .34f : .22f) : hover ? 0x3CFFFFFF : 0x60050916);
		if (picked) Draw.roundOutline(g, x, y, w, h, 5, accent);
		if (hover) {
			over = id;
			tip = name;
			if (!picked) {
				tryOn = change;
				tryOnto = fits;
			}
		}
		hit(id, x, y, w, h, () -> {
			edit(fits, change, true);
			clicked = id;
		});
	}

	/** Text made smaller to fit its room, and only cut short when even that isn't enough. */
	private void fitted(GuiGraphicsExtractor g, String text, float x, float y, int w, boolean centered, int color) {
		float scale = Math.clamp(w / (float) Math.max(1, font.width(text)), .7f, 1f);
		String shown = Draw.fit(font, text, Math.round(w / scale) + 1);
		Draw.textScaled(g, font, shown, centered ? x - font.width(shown) * scale / 2 : x, y + (1 - scale) * 4, scale, color);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		Theme.refresh();
		anim.frame();
		hits.clear();
		mx = mouseX;
		my = mouseY;
		over = "";
		tip = hint = null;
		tryOn = null;
		eyed = null;
		int x = left(), y = top(), w = w(), h = h();
		FriendsScreen.panel(g, x, y, w, h);
		tabs(g, x + 10, y + 6, w - 20);
		int py = y + 38, bottom = y + h - 10;
		petTried = null;
		if (adding) adding(g, pageX(), py, pageW(), bottom);
		else if (pet != null) pets(g, pageX(), py + 24, pageW(), bottom);
		else switch (tab) {
			case SKINS, DYES -> {
				if (blending) blend(g, pageX(), py, pageW(), bottom);
				else grid(g, pageX(), py + 24, pageW(), bottom);
			}
			case TRIMS -> trims(g, pageX(), py, pageW(), bottom);
			case RUNES -> runes(g, pageX(), py, pageW(), bottom);
			case NAME -> naming(g, pageX(), py + 24, pageW());
			case LOADOUTS -> loadouts(g, pageX(), py, pageW(), bottom);
		}
		// Before the picture is drawn, so it already wears what the mouse is over.
		tryOn();
		if (pet != null && !adding) petSide(g, x + 10, py, side(), bottom - py);
		else side(g, x + 10, py, side(), bottom - py);
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		if (picker != null) picker.drawEditable(g, font);
		else if (hint != null) MenuTooltip.panel(g, font, hint, mx, my, width, height);
	}

	private void tabs(GuiGraphicsExtractor g, int x, int y, int w) {
		int tx = x, words = 0, count = Tab.values().length, room = w - 27 - 2 * count - (strip.size() + (petSlot() ? 2 : 1)) * 21;
		for (Tab t : Tab.values()) words += font.width(t.label);
		// The tabs move closer together to leave every piece its slot, and get smaller when that isn't enough.
		int pad = Math.clamp((room - words) / count, 5, 22);
		float size = Math.clamp((room - 5f * count) / words, .75f, 1f);
		for (Tab t : Tab.values()) {
			int tw = Math.round(font.width(t.label) * size) + pad, accent = FriendsScreen.accent(tx, y);
			boolean on = t == tab && !adding && pet == null, hover = over(tx, y, tw, 19), none = strip.isEmpty() && t != Tab.LOADOUTS;
			if (on || hover) Draw.round(g, tx, y, tw, 19, 5, on ? Anim.withAlpha(accent, .17f) : 0x18FFFFFF);
			Draw.textScaled(g, font, t.label, tx + (tw - font.width(t.label) * size) / 2, y + 6 + (1 - size) * 4, size, on ? accent : none ? Theme.FAINT : hover ? Theme.TEXT : Theme.MUTED);
			if (hover && none) hint = "Wear or hold a DragSim item first";
			if (on) Draw.round(g, tx + 3, y + 23, tw - 6, 2, 1, accent);
			else if (!none) hit("tab:" + t, tx, y, tw, 19, () -> {
				show(t);
				MenuSounds.tab();
			});
			tx += tw + 2;
		}
		int bx = x + w - 17;
		slots(g, tx + 6, y, bx - 4);
		Draw.textCentered(g, font, "×", bx + 8, y + 6, over(bx, y, 17, 19) ? Theme.BAD : Theme.MUTED);
		hit("", bx, y, 17, 19, this::onClose);
	}

	/** The pieces to edit: yours to go over to, or to put together, and a plus for more from the inventory. */
	private void slots(GuiGraphicsExtractor g, int from, int y, int to) {
		boolean pets = petSlot();
		int step = 21, extra = pets ? 2 : 1, room = Math.max(1, (to - from) / step - extra), n = Math.min(strip.size(), room);
		int x = to - (n + extra) * step;
		// The piece the menu is about always has its slot, however many there are.
		List<ItemStack> shown = new ArrayList<>(strip.subList(0, n));
		if (n > 0 && shown.stream().noneMatch(s -> ItemCustomizer.key(s).equals(key))) shown.set(n - 1, item);
		for (ItemStack s : shown) {
			String of = ItemCustomizer.key(s);
			slot(g, "piece:" + of, s, x, y, pet == null && chosen.contains(of), () -> pick(s, Minecraft.getInstance().hasControlDown()));
			x += step;
		}
		if (pets) {
			String shownPet = pet != null ? pet : PetSkins.pets().getFirst();
			slot(g, "pets", petIcon(shownPet), x, y, pet != null, () -> openPet(shownPet));
			if (over(x, y, 19, 19)) hint = "Skins for your pets";
			x += step;
		}
		boolean hover = over(x, y, 19, 19);
		Draw.round(g, x, y, 19, 19, 5, adding || hover ? 0x3CFFFFFF : 0x60050916);
		Draw.textCentered(g, font, "+", x + 10, y + 6, adding ? FriendsScreen.accent(x, y) : Theme.TEXT);
		if (hover) hint = "Add more items to edit";
		hit("add", x, y, 19, 19, () -> {
			adding = !adding;
			scroll = 0;
			boxes();
		});
	}

	private void slot(GuiGraphicsExtractor g, String id, ItemStack s, int x, int y, boolean on, Runnable press) {
		boolean hover = over(x, y, 19, 19);
		int accent = FriendsScreen.accent(x, y);
		Draw.round(g, x, y, 19, 19, 5, on ? Anim.withAlpha(accent, hover ? .34f : .22f) : hover ? 0x3CFFFFFF : 0x60050916);
		if (on) Draw.roundOutline(g, x, y, 19, 19, 5, accent);
		g.item(s, x + 2, y + 2);
		if (hover && !s.isEmpty()) {
			Component name = ItemCustomizer.renamed(s);
			hint = (name != null ? name : s.getHoverName()).getString() + (together ? on ? "\nClick to leave it out" : "\nClick to edit it too" : "\nCtrl+click to edit several");
		}
		hit(id, x, y, 19, 19, press);
	}

	/** Everything you carry that can have a look, to be edited with the rest. */
	private void adding(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		Draw.text(g, font, "Your items", x, y + 1, Theme.MUTED);
		List<ItemStack> all = new ArrayList<>();
		Set<String> keys = new HashSet<>();
		if (minecraft.player != null) for (int i = 0; i < minecraft.player.getInventory().getContainerSize(); i++) {
			ItemStack s = minecraft.player.getInventory().getItem(i);
			String of = ItemCustomizer.key(s);
			if (!of.isEmpty() && keys.add(of)) all.add(s);
		}
		int cols = Math.max(1, (w - 8) / CELL), visible = Math.max(1, (bottom - 22 - y - 13) / CELL);
		rows = Math.max(0, (all.size() + cols - 1) / cols - visible);
		scroll = Math.clamp(scroll, 0, rows);
		if (all.isEmpty()) Draw.textCentered(g, font, "Nothing here can have a look", x + w / 2, y + 60, Theme.MUTED);
		for (int i = scroll * cols; i < Math.min(all.size(), (scroll + visible) * cols); i++) {
			ItemStack s = all.get(i);
			String of = ItemCustomizer.key(s);
			slot(g, "item:" + of, s, x + i % cols * CELL, y + 13 + (i / cols - scroll) * CELL, chosen.contains(of), () -> {
				add(s);
				pick(s, true);
			});
		}
		Scrollbar.draw(g, x + w - 5, y + 13, visible * CELL - 2, (rows + visible) * CELL - 2, scroll * CELL, v -> scroll = Math.round(v / (float) CELL));
		fitted(g, chosen.size() == 1 ? "Editing 1 item" : "Editing " + chosen.size() + " together", x, bottom - 13, w - 62, false, Theme.MUTED);
		button(g, x + w - 56, bottom - 18, 56, "Done", true, () -> show(tab));
	}

	/** Puts what the mouse is over on the pieces everywhere they're drawn, or their own plain look while comparing. */
	private void tryOn() {
		if (!over.equals(clicked)) clicked = "";
		if (pet != null) PetSkins.trial(pet, comparing ? "" : petTried);
		else PetSkins.trial("", null);
		boolean hovering = tryOn != null && clicked.isEmpty();
		String now = comparing ? "-" + chosen : eyed != null ? edits + "|" + over : hovering ? edits + "|" + over + chosen : "";
		if (now.equals(trying)) return;
		trying = now;
		Map<String, ItemCustomizer.Style> looks = new HashMap<>();
		if (eyed != null && !comparing) looks.putAll(Loadouts.looks(eyed));
		else if (!now.isEmpty()) for (ItemStack s : pieces()) {
			if (!comparing && !tryOnto.test(s)) continue;
			ItemCustomizer.Style saved = style(s), look = comparing || saved == null ? new ItemCustomizer.Style() : saved.copy();
			if (!comparing) tryOn.accept(look);
			looks.put(ItemCustomizer.key(s), look);
		}
		ItemCustomizer.trial(looks);
	}

	/** The item as it looks, with its glint and what goes for the whole look under it. */
	private void side(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		ItemCustomizer.Style style = ItemCustomizer.style(key);
		boolean outfit = tab == Tab.LOADOUTS && !adding;
		List<String> made = comparing ? List.of("Without your changes") : !outfit ? worn(style) : List.of(eyed != null ? "Click to put it on" : "What you have on");
		int cardH = h - 65;
		stageX = x;
		stageY = y;
		stageW = w;
		stageH = cardH;
		FriendsScreen.gradient(g, x, y, w, cardH, 7, 0xAA060A16, Anim.lerpColor(0xAA060A16, Anim.withAlpha(FriendsScreen.accent(x, y + cardH), .67f), .22f));
		int figure = cardH - 21 - 11 * made.size();
		g.enableScissor(x + 1, y + 1, x + w - 1, y + cardH - 1);
		if (onYou) you(g, x, y + 20, w, figure - 20, tab == Tab.RUNES && !adding && !comparing ? shownRune() : null);
		else {
			List<ItemStack> all = pieces();
			int across = (int) Math.ceil(Math.sqrt(all.size())), down = (all.size() + across - 1) / across;
			float cell = Math.min((w - 20f) / across, (figure - 26f) / down), size = Math.min(cell / 18f, 5f);
			float bob = (float) Math.sin(Util.getMillis() / 620.0) * 2;
			var pose = g.pose();
			for (int i = 0; i < all.size(); i++) {
				int row = i / across, inRow = Math.min(across, all.size() - row * across);
				pose.pushMatrix();
				pose.translate(x + w / 2f + (i % across - (inRow - 1) / 2f) * cell, y + 20 + (figure - 20) / 2f + (row - (down - 1) / 2f) * cell + bob);
				pose.scale(size, size);
				g.item(all.get(i), -8, -8);
				pose.popMatrix();
			}
		}
		g.disableScissor();
		g.nextStratum();
		segments(g, "view", x + 6, y + 5, w - 12, 15, new String[]{"Item", slot == null && chosen.size() == 1 ? "In hand" : "On you"}, onYou ? 1 : 0, i -> {
			onYou = i == 1;
			MenuSounds.toggle();
		});
		Component name = comparing ? null : ItemCustomizer.renamed(item);
		if (name == null) name = item.getHoverName();
		if (chosen.size() > 1) name = Component.literal(chosen.size() + " pieces");
		if (outfit) name = Component.literal(eyed != null ? eyed.name : "Your look");
		float fit = Math.min(1f, (w - 12f) / Math.max(1, font.width(name)));
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + w / 2f, y + figure + 6);
		pose.scale(fit, fit);
		g.text(font, name, -font.width(name) / 2, 0, 0xFFFFFFFF);
		pose.popMatrix();
		for (int i = 0; i < made.size(); i++) fitted(g, made.get(i), x + w / 2f, y + figure + 17 + 11 * i, w - 10, true, comparing ? FriendsScreen.accent(x, y) : Theme.MUTED);

		int gy = y + cardH + 6;
		Draw.text(g, font, "Glint", x + 2, gy + 5, Theme.MUTED);
		segments(g, "glint", x + 32, gy, w - 32, 17, new String[]{"Auto", "On", "Off"}, style == null ? 0 : style.glint, i -> edit(s -> s.glint = i, true));
		int half = (w - 4) / 2;
		button(g, x, gy + 22, half, "Compare", comparing, () -> comparing = true);
		button(g, x + half + 4, gy + 22, w - half - 4, confirmReset ? "Confirm" : "Reset", confirmReset, () -> {
			if (!confirmReset) {
				confirmReset = true;
				return;
			}
			confirmReset = false;
			for (ItemStack s : pieces()) ItemCustomizer.reset(ItemCustomizer.key(s));
			edits++;
			unsaved = false;
			fillName();
		});
		segments(g, "together", x, gy + 44, w, 15, w < 130 ? new String[]{"One", "Together"} : new String[]{"One by one", "Together"}, together ? 1 : 0, i -> {
			together(i == 1);
			fillName();
			MenuSounds.toggle();
		});
		if (over(x, gy + 44, w, 15)) hint = mx < x + w / 2 ? "Click a slot at the top to edit that piece" : "Every lit slot at the top is changed at once";
	}

	/** What the saved look is made of, in a line or two. */
	private List<String> worn(ItemCustomizer.Style s) {
		if (chosen.size() > 1) return List.of("Edited together");
		if (s == null) return List.of("No changes yet");
		List<String> out = new ArrayList<>(), lines = new ArrayList<>();
		if (!s.dye.isEmpty()) out.add(s.dye.startsWith("#") ? s.dye.toUpperCase(Locale.ROOT) : s.dye.equals("rainbow") ? "Rainbow" : s.dye.startsWith(SkinData.Blend.START) ? "Your animated dye" : SkinData.pretty(s.dye));
		if (!s.skin.isEmpty()) out.add("Skin");
		if (!s.name.isEmpty() || s.rainbow) out.add("Name");
		if (s.bare) out.add("No padding");
		if (s.glint != 0 && out.isEmpty()) out.add("Glint " + (s.glint == 1 ? "on" : "off"));
		if (!out.isEmpty()) lines.add(String.join(" · ", out));
		Rune rune = Rune.of(s.rune);
		if (rune != null) lines.add(rune.label + " Rune");
		if (s.trimmed()) lines.add(title(s.trim) + " in " + title(s.material).toLowerCase(Locale.ROOT));
		return lines.isEmpty() ? List.of("No changes yet") : lines;
	}

	/** You, in the armor you wear, with this piece in its place; anything else goes in your hand. */
	private void you(GuiGraphicsExtractor g, int x, int y, int w, int h, Rune rune) {
		var state = new AvatarRenderState();
		state.skin = CapePreview.skin();
		state.showHat = state.showJacket = state.showLeftPants = state.showRightPants = state.showLeftSleeve = state.showRightSleeve = true;
		state.id = Capes.PREVIEW_ID;
		state.boundingBoxWidth = 0.6f;
		state.boundingBoxHeight = 1.8f;
		state.eyeHeight = 1.62f;
		state.bodyRot = 180;
		state.ageInTicks = Util.getMillis() % 1_000_000 / 50f;
		state.headEquipment = piece(EquipmentSlot.HEAD);
		state.chestEquipment = piece(EquipmentSlot.CHEST);
		state.legsEquipment = piece(EquipmentSlot.LEGS);
		state.feetEquipment = piece(EquipmentSlot.FEET);
		var models = minecraft.getItemModelResolver();
		boolean outfit = tab == Tab.LOADOUTS && minecraft.player != null;
		ItemStack hand = outfit ? minecraft.player.getMainHandItem() : subject(s -> ItemCustomizer.armorSlot(s) == null);
		if (state.headEquipment.getItem() instanceof BlockItem block && block.getBlock() instanceof AbstractSkullBlock skull) {
			state.wornHeadType = skull.getType();
			state.wornHeadProfile = state.headEquipment.get(DataComponents.PROFILE);
		} else if (!state.headEquipment.isEmpty() && !ItemCustomizer.trimmable(state.headEquipment))
			models.updateForTopItem(state.headItem, state.headEquipment, ItemDisplayContext.HEAD, minecraft.level, minecraft.player, 0);
		ItemCustomizer.wearHead(state, state.headEquipment, models, minecraft.player);
		if (hand != null && !hand.isEmpty()) {
			state.rightHandItemStack = hand;
			state.rightArmPose = HumanoidModel.ArmPose.ITEM;
			models.updateForTopItem(state.rightHandItemState, hand, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, minecraft.level, minecraft.player, 0);
		}
		float scale = Math.min(h / 2.05f, w / 1.3f), shift = 0, turned = yaw;
		runes.advance(rune);
		if (rune != null) {
			// Room around you for it, and for a trail or an arrow the space to go across.
			scale *= rune.on == Rune.On.HELMET ? .64f : .78f;
			if (rune.on == Rune.On.BOOTS || rune.on == Rune.On.BOW) {
				turned = 270;
				shift = w * (rune.on == Rune.On.BOOTS ? .2f : -.24f);
			}
			if (rune.on == Rune.On.BOOTS) {
				state.walkAnimationPos = state.ageInTicks * .55f;
				state.walkAnimationSpeed = .55f;
			}
		}
		float feet = y + h / 2f + scale * (rune == null ? 1 : rune.on == Rune.On.HELMET ? 1.42f : 1.05f), middle = x + w / 2f + shift, around = rune != null && rune.on == Rune.On.WEAPON ? middle + scale * .5f : rune != null && rune.on == Rune.On.BOW ? middle + scale * 1.25f : middle;
		if (rune != null) runes.draw(g, around, feet, scale, turned - 180, false);
		Quaternionf camera = new Quaternionf().rotateX((float) Math.toRadians(-6));
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(camera).rotateY((float) Math.toRadians(-turned - 180));
		// The picture is as wide as the stage, so moving the figure moves what is in it, not the picture.
		g.entity(state, scale, new Vector3f(shift / scale, (feet - y - h / 2f) / scale, 0), rotation, camera, x, y, x + w, y + h);
		if (rune != null) {
			g.nextStratum();
			runes.draw(g, around, feet, scale, turned - 180, true);
		}
		if (Draw.inside(mx, my, x, y, w, h) && !turning && picker == null) Draw.textCentered(g, font, "Drag to turn", x + w / 2, y + h - 4, Theme.FAINT);
	}

	/** The rune under the mouse, or else the one on what is being edited. */
	private Rune shownRune() {
		if (over.startsWith("rune:") && !over.equals(clicked)) return Rune.of(over.substring(5));
		for (ItemStack s : pieces()) {
			Rune rune = ItemCustomizer.rune(s);
			if (rune != null) return rune;
		}
		return null;
	}

	private ItemStack piece(EquipmentSlot at) {
		ItemStack mine = tab == Tab.LOADOUTS ? null : subject(s -> ItemCustomizer.armorSlot(s) == at);
		return mine != null ? mine : minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getItemBySlot(at);
	}

	private void grid(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		boolean dyes = tab == Tab.DYES;
		ItemStack piece = dyes ? subject(ItemCustomizer::dyeable) : item;
		boolean able = piece != null;
		ItemCustomizer.Style style = able ? style(piece) : null;
		String picked = style == null ? "" : dyes ? style.dye : style.skin;
		// A skin goes on the pieces worn in the same place, and one for things you hold on those.
		Predicate<ItemStack> fits = dyes ? ItemCustomizer::dyeable : s -> ItemCustomizer.armorSlot(s) == slot;
		if (dyes && able) {
			boolean bare = style != null && style.bare;
			if (over(x + w - 153, bottom - 18, 76, 18)) hint = "Leaves out the brown leather parts that some texture packs draw on dyed armor";
			if (over(x + w - 218, bottom - 18, 62, 18)) hint = "Make a dye that moves through colors you pick";
			button(g, "blend", x + w - 218, bottom - 18, 62, "Animated...", picked.startsWith(SkinData.Blend.START), () -> {
				if (SkinData.Blend.of(picked) == null) {
					int color = ItemCustomizer.color(picked);
					mix(new SkinData.Blend(5, true, new int[]{color < 0 ? 0x8B6CFF : color, 0x55FFFF}), true);
				}
				blending = true;
				boxes();
			});
			button(g, "bare", x + w - 153, bottom - 18, 76, "Hide padding", bare, () -> edit(fits, s -> s.bare = !bare, true));
			button(g, x + w - 74, bottom - 18, 74, "Any color...", picked.startsWith("#"), () -> {
				int color = ItemCustomizer.color(picked);
				picker = new ColorPicker("Dye", Math.clamp(x + w / 2 - ColorPicker.WIDTH / 2, 4, Math.max(4, width - ColorPicker.WIDTH - 4)),
						Math.clamp(y, 4, Math.max(4, height - ColorPicker.HEIGHT - 4)), color < 0 ? 0xFF8B6CFF : color, c -> edit(fits, s -> s.dye = ColorPicker.hex(c), false));
			});
		}
		int cols = Math.max(1, (w - 8) / CELL), visible = Math.max(1, (bottom - 22 - y) / CELL);
		List<Choice> all = choices();
		rows = Math.max(0, (all.size() + cols - 1) / cols - visible);
		scroll = Math.clamp(scroll, 0, rows);
		if (all.isEmpty()) {
			String why = !dyes ? "No skins by that name" : able ? "No dye by that name" : "Only armor can be dyed";
			Draw.textCentered(g, font, why, x + w / 2, y + 50, Theme.MUTED);
		}
		for (int i = scroll * cols; i < Math.min(all.size(), (scroll + visible) * cols); i++) {
			Choice c = all.get(i);
			int cx = x + i % cols * CELL, cy = y + (i / cols - scroll) * CELL;
			boolean on = c.id().equals(picked);
			// Clicking the picked one again takes it off.
			String to = on ? "" : c.id();
			cell(g, c.id(), cx, cy, CELL - 2, CELL - 2, on, c.name(), fits, s -> {
				if (dyes) s.dye = to;
				else s.skin = to;
			});
			if (dyes || c.icon() != null) g.item(dyes ? dyed(piece, c.id()) : c.icon(), cx + 2, cy + 2);
			else head(g, SkinData.head(c.id().substring(5)), cx + 2, cy + 2, over(cx, cy, CELL - 2, CELL - 2));
		}
		Scrollbar.draw(g, x + w - 5, y, visible * CELL - 2, (rows + visible) * CELL - 2, scroll * CELL, v -> scroll = Math.round(v / (float) CELL));
		int room = dyes ? w - 222 : w;
		String line = tip != null ? tip : !able ? "" : all.size() + (dyes ? " dyes" : " skins");
		// Nothing cut short: the count goes without its word, or not at all.
		if (tip == null && font.width(line) > room) line = font.width(String.valueOf(all.size())) > room ? "" : String.valueOf(all.size());
		fitted(g, line, x, bottom - 13, room, false, tip != null ? Theme.TEXT : Theme.MUTED);
	}

	/** The page for making a dye that moves is up, in place of the dyes. */
	private boolean blending;
	private static final Object[][] BLENDS = {{"Fire", 0xFF2A00, 0xFF8C00, 0xFFD54A}, {"Ice", 0xFFFFFF, 0x7FDBFF, 0x2B6CFF}, {"Galaxy", 0x2B1055, 0x7B2FF7, 0xF107A3}, {"Forest", 0x0B6E4F, 0x6BBF59, 0xD9F99D}, {"Sunset", 0xFF5F6D, 0xFFC371, 0x6A3093}};

	private void mix(SkinData.Blend to, boolean save) {
		edit(ItemCustomizer::dyeable, s -> s.dye = to.text(), save);
	}

	/** Making a dye of your own: its colors in turn, how fast it goes through them and whether they fade into each other. */
	private void blend(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		ItemStack piece = subject(ItemCustomizer::dyeable);
		ItemCustomizer.Style style = piece == null ? null : style(piece);
		SkinData.Blend now = style == null ? null : SkinData.Blend.of(style.dye);
		if (now == null) {
			// Another piece was picked, or its look was reset.
			blending = false;
			boxes();
			return;
		}
		int[] colors = now.colors();
		Draw.text(g, font, "Your animated dye", x, y + 4, Theme.TEXT);
		button(g, "blend:done", x + w - 50, y - 1, 50, "Done", true, () -> {
			blending = false;
			boxes();
		});
		// The whole round, with a mark where it is now.
		int sy = y + 24;
		double round = now.each() * colors.length, at = net.minecraft.util.Util.getMillis() % round;
		for (int i = 0; i < w; i++) Draw.rect(g, x + i, sy, 1, 16, 0xFF000000 | now.at(round * i / w));
		int mark = x + (int) (at / round * (w - 2));
		Draw.rect(g, mark - 1, sy - 2, 4, 20, 0xC0000000);
		Draw.rect(g, mark, sy - 2, 2, 20, 0xFFFFFFFF);

		int cy = sy + 28, step = Math.min(27, w / SkinData.Blend.MOST);
		Draw.text(g, font, "Colors", x, cy, Theme.MUTED);
		fitted(g, "Click to change, × to remove", x + w - Math.min(w - 50, font.width("Click to change, × to remove")), cy, w - 50, false, Theme.FAINT);
		cy += 12;
		for (int i = 0; i < colors.length; i++) {
			int cx = x + i * step, n = i;
			boolean over = over(cx, cy, step - 4, 20);
			Draw.round(g, cx, cy, step - 4, 20, 5, 0xFF000000 | colors[i]);
			Draw.roundOutline(g, cx, cy, step - 4, 20, 5, over ? 0xFFFFFFFF : 0x60FFFFFF);
			hit("blend:" + i, cx, cy, step - 4, 20, () -> picker = new ColorPicker("Dye", Math.clamp(x + w / 2 - ColorPicker.WIDTH / 2, 4, Math.max(4, width - ColorPicker.WIDTH - 4)),
					Math.clamp(y, 4, Math.max(4, height - ColorPicker.HEIGHT - 4)), 0xFF000000 | colors[n], c -> recolor(n, c)));
			if (colors.length > 2) {
				boolean gone = over(cx, cy + 22, step - 4, 12);
				Draw.textCentered(g, font, "×", cx + (step - 4) / 2, cy + 24, gone ? Theme.BAD : Theme.MUTED);
				hit("blend:x" + i, cx, cy + 22, step - 4, 12, () -> {
					int[] less = new int[colors.length - 1];
					for (int k = 0; k < less.length; k++) less[k] = colors[k < n ? k : k + 1];
					mix(new SkinData.Blend(now.speed(), now.smooth(), less), true);
				});
			}
		}
		if (colors.length < SkinData.Blend.MOST) {
			int cx = x + colors.length * step;
			boolean over = over(cx, cy, step - 4, 20);
			Draw.round(g, cx, cy, step - 4, 20, 5, over ? 0x3CFFFFFF : 0x60050916);
			Draw.textCentered(g, font, "+", cx + (step - 4) / 2, cy + 6, over ? Theme.TEXT : Theme.MUTED);
			if (over) hint = "Add a color";
			hit("blend:+", cx, cy, step - 4, 20, () -> {
				int[] more = java.util.Arrays.copyOf(colors, colors.length + 1);
				// A new one starts a step around the color wheel from the last, so it can be seen.
				float[] hsb = java.awt.Color.RGBtoHSB(colors[colors.length - 1] >> 16 & 255, colors[colors.length - 1] >> 8 & 255, colors[colors.length - 1] & 255, null);
				more[colors.length] = java.awt.Color.HSBtoRGB(hsb[0] + .17f, Math.max(.6f, hsb[1]), Math.max(.8f, hsb[2])) & 0xFFFFFF;
				mix(new SkinData.Blend(now.speed(), now.smooth(), more), true);
			});
		}

		int oy = cy + 42;
		Draw.text(g, font, "Speed " + now.speed(), x, oy + 5, Theme.MUTED);
		button(g, "blend:-", x + 50, oy, 18, "-", false, () -> mix(new SkinData.Blend(Math.max(1, now.speed() - 1), now.smooth(), colors), true));
		button(g, "blend:f", x + 71, oy, 18, "+", false, () -> mix(new SkinData.Blend(Math.min(10, now.speed() + 1), now.smooth(), colors), true));
		segments(g, "blendmode", x + 97, oy, w - 97, 18, new String[]{"Fade", "Jump"}, now.smooth() ? 0 : 1, i -> mix(new SkinData.Blend(now.speed(), i == 0, colors), true));

		int by = oy + 27, each = (w - 4 * (BLENDS.length - 1)) / BLENDS.length;
		Draw.text(g, font, "Start from", x, by, Theme.MUTED);
		for (int i = 0; i < BLENDS.length; i++) {
			Object[] of = BLENDS[i];
			button(g, "blend:s" + i, x + i * (each + 4), by + 12, each, (String) of[0], false, () -> {
				int[] set = new int[of.length - 1];
				for (int k = 0; k < set.length; k++) set[k] = (int) of[k + 1];
				mix(new SkinData.Blend(now.speed(), now.smooth(), set), true);
			});
		}
	}

	private void recolor(int n, int color) {
		ItemStack piece = subject(ItemCustomizer::dyeable);
		ItemCustomizer.Style style = piece == null ? null : style(piece);
		SkinData.Blend now = style == null ? null : SkinData.Blend.of(style.dye);
		if (now == null || n >= now.colors().length) return;
		int[] colors = now.colors().clone();
		colors[n] = color & 0xFFFFFF;
		mix(new SkinData.Blend(now.speed(), now.smooth(), colors), false);
	}

	/** The saved outfits: click one to put it on, with the pieces it gives you in front of its name. */
	private void loadouts(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		button(g, "save", x + w - 58, y, 58, renaming != null ? "Rename" : "Save", true, this::saveLoadout);
		List<Loadouts.Loadout> all = Loadouts.all();
		int step = 25, top = y + 24, visible = Math.max(1, (bottom - 20 - top) / step);
		rows = Math.max(0, all.size() - visible);
		scroll = Math.clamp(scroll, 0, rows);
		if (all.isEmpty()) {
			Draw.textCentered(g, font, "No loadouts yet", x + w / 2, top + 40, Theme.TEXT);
			fitted(g, "Save the look you have on to change back to it at once", x + w / 2f, top + 54, w - 8, true, Theme.MUTED);
		}
		int rw = w - 8;
		for (int i = scroll; i < Math.min(all.size(), scroll + visible); i++) {
			Loadouts.Loadout l = all.get(i);
			int ry = top + (i - scroll) * step, accent = FriendsScreen.accent(x, ry), tools = x + rw - 51;
			boolean on = Loadouts.on(l), hover = over(x, ry, rw, step - 2), tooled = mx >= tools;
			Draw.round(g, x, ry, rw, step - 2, 5, on ? Anim.withAlpha(accent, hover ? .34f : .22f) : hover ? 0x3CFFFFFF : 0x60050916);
			if (on) Draw.roundOutline(g, x, ry, rw, step - 2, 5, accent);
			if (hover && !tooled) {
				over = "loadout:" + i;
				if (!on) eyed = l;
			}
			for (int n = 0; n < Loadouts.ARMOR.length; n++) {
				ItemStack shown = outfit(l, Loadouts.ARMOR[n]);
				if (!shown.isEmpty()) g.item(shown, x + 4 + n * 17, ry + 4);
			}
			fitted(g, l.name, x + 76, ry + 8, tools - x - 80, false, on || hover ? Theme.TEXT : Theme.MUTED);
			tool(g, "rename:" + i, tools, ry, "✎", "Rename", () -> {
				renaming = l;
				loadoutBox.setValue(l.name);
				setFocused(loadoutBox);
			});
			tool(g, "update:" + i, tools + 17, ry, "⟳", "Change it to the look you have on", () -> {
				Loadouts.update(l);
				edits++;
				outfits.clear();
				dev.zenith.ui.Toasts.show("Updated " + l.name, true);
			});
			boolean sure = deleting == l;
			tool(g, "delete:" + i, tools + 34, ry, sure ? "✔" : "✖", sure ? "Click again to delete it" : "Delete", () -> {
				if (!sure) {
					deleting = l;
					return;
				}
				deleting = null;
				if (renaming == l) renaming = null;
				Loadouts.delete(l);
				outfits.clear();
			});
			hit("loadout:" + i, x, ry, rw, step - 2, () -> wear(l));
		}
		Scrollbar.draw(g, x + w - 5, top, visible * step - 2, all.size() * step - 2, scroll * step, v -> scroll = Math.round(v / (float) step));
		Loadouts.Loadout last = Loadouts.last();
		if (last != null) {
			button(g, "last", x + w - 96, bottom - 18, 96, "Put back last look", false, () -> wear(last));
			if (over(x + w - 96, bottom - 18, 96, 18)) hint = "The look you had on before a loadout, which you never saved";
		}
		String key = dev.zenith.Zenith.LOADOUT_KEY.isUnbound() ? "No quick key set" : dev.zenith.Keys.name(dev.zenith.Zenith.LOADOUT_KEY) + ": next loadout";
		if (over(x, bottom - 18, last != null ? w - 102 : w, 18)) hint = "A key can change to your next loadout anywhere in the game.\nSet it under Item Customizer in the Items tab, or use /z loadout and a name";
		fitted(g, key, x, bottom - 13, last != null ? w - 102 : w, false, Theme.MUTED);
	}

	/** A small button at the end of a loadout's row. */
	private void tool(GuiGraphicsExtractor g, String id, int x, int y, String symbol, String name, Runnable press) {
		boolean hover = over(x, y + 3, 16, 17);
		if (hover) {
			Draw.round(g, x, y + 3, 16, 17, 4, 0x3CFFFFFF);
			hint = name;
		}
		Draw.textCentered(g, font, symbol, x + 8, y + 8, hover ? id.startsWith("delete") ? Theme.BAD : Theme.TEXT : Theme.MUTED);
		hit(id, x, y + 3, 16, 17, press);
	}

	private void wear(Loadouts.Loadout l) {
		if (unsaved) save();
		if (!Loadouts.wear(l)) return;
		edits++;
		clicked = over;
		fillName();
		MenuSounds.toggle();
	}

	private void saveLoadout() {
		if (renaming != null) Loadouts.rename(renaming, loadoutBox.getValue());
		else {
			if (unsaved) save();
			if (Loadouts.save(loadoutBox.getValue()) == null) return;
			// The new one is at the end.
			scroll = Loadouts.MOST;
		}
		renaming = null;
		loadoutBox.setValue("");
		setFocused(null);
	}

	private final Map<Object, ItemStack> outfits = new HashMap<>();

	/** The piece you wear there as a loadout has it, or leather when you wear none; empty when the loadout leaves it alone. */
	private ItemStack outfit(Loadouts.Loadout l, EquipmentSlot at) {
		ItemCustomizer.Style style = l.armor.get(at.getName());
		if (style == null) return ItemStack.EMPTY;
		ItemStack plain = outfits.computeIfAbsent(List.of(System.identityHashCode(l), at), k -> {
			ItemStack worn = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getItemBySlot(at);
			ItemStack s = worn.isEmpty() ? new ItemStack(ItemCustomizer.leather(at)) : worn.copy();
			// Without its data it keeps this look, whatever the item has on.
			s.remove(DataComponents.CUSTOM_DATA);
			return s;
		});
		return ItemCustomizer.apply(plain, style);
	}

	private static ItemStack icon(String id) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)));
	}

	private void trims(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		rows = 0;
		var known = ItemCustomizer.trims(Registries.TRIM_PATTERN);
		ItemStack piece = subject(ItemCustomizer::trimmable);
		if (piece == null || known == null) {
			Draw.textCentered(g, font, ItemCustomizer.takesHead(item) ? "Heads can't wear a trim" : known == null ? "No trims on this server" : "Only armor can wear a trim", x + w / 2, y + 60, Theme.MUTED);
			return;
		}
		Predicate<ItemStack> fits = ItemCustomizer::trimmable;
		ItemCustomizer.Style style = style(piece);
		boolean on = style != null && style.trimmed();
		Draw.text(g, font, "Pattern", x, y + 1, Theme.MUTED);
		if (on) {
			int bw = font.width("Take off") + 12;
			boolean hover = over(x + w - bw, y - 3, bw, 14);
			Draw.textRight(g, font, "Take off", x + w - 2, y + 1, hover ? Theme.TEXT : FriendsScreen.accent(x, y));
			hit("", x + w - bw, y - 3, bw, 14, () -> edit(fits, s -> s.trim = s.material = "", true));
		}
		int materials = MATERIALS.length, across = Math.max(1, (w + 2) / CELL), materialRows = (materials + across - 1) / across;
		int gy = y + 13, room = bottom - 15 - materialRows * CELL - 16 - gy;
		// With names while there is room for them, or as pictures alone.
		int cols = Math.max(1, w / 76), need = (PATTERNS.length + cols - 1) / cols * 19;
		boolean named = need <= room;
		if (!named) cols = across;
		int ch = named ? 19 : CELL;
		for (int i = 0; i < PATTERNS.length; i++) {
			String id = PATTERNS[i];
			int cw = named ? (w + 2) / cols : CELL, cx = x + i % cols * cw, cy = gy + i / cols * ch;
			boolean picked = on && style.trim.equals(id);
			cell(g, "trim:" + id, cx, cy, cw - 2, ch - 2, picked, title(id) + " trim", fits, s -> {
				// Clicking the picked one again takes the trim off.
				if (picked) s.trim = s.material = "";
				else {
					s.trim = id;
					if (s.material.isEmpty()) s.material = "amethyst";
				}
			});
			g.item(icons.computeIfAbsent("trim:" + id, k -> icon(id + "_armor_trim_smithing_template")), cx + 2, cy + (ch - 17) / 2);
			if (named) fitted(g, title(id), cx + 21, cy + ch / 2 - 5, cw - 25, false, picked ? Theme.TEXT : Theme.MUTED);
		}
		int ly = gy + (PATTERNS.length + cols - 1) / cols * ch + 4;
		Draw.text(g, font, "Material", x, ly, Theme.MUTED);
		for (int i = 0; i < materials; i++) {
			String id = MATERIALS[i][0], shown = MATERIALS[i][1];
			int cx = x + i % across * CELL, cy = ly + 12 + i / across * CELL;
			cell(g, "material:" + id, cx, cy, CELL - 2, CELL - 2, on && style.material.equals(id), title(id), fits, s -> {
				s.material = id;
				if (s.trim.isEmpty()) s.trim = PATTERNS[0];
			});
			g.item(icons.computeIfAbsent("material:" + id, k -> icon(shown)), cx + 2, cy + 2);
		}
		fitted(g, tip != null ? tip : on ? title(style.trim) + " in " + title(style.material).toLowerCase(Locale.ROOT) : "No trim", x, bottom - 9, w, false, tip != null ? Theme.TEXT : Theme.MUTED);
	}

	/** The runes the pieces can have, each played on you while the mouse is over it. */
	private void runes(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		List<Rune> all = pieces().stream().flatMap(s -> Rune.all(s).stream()).distinct().sorted().toList();
		if (all.isEmpty()) {
			rows = 0;
			Draw.textCentered(g, font, "This can't have a rune", x + w / 2, y + 60, Theme.TEXT);
			fitted(g, "Runes go on helmets, chestplates, boots, bows and weapons", x + w / 2f, y + 74, w - 8, true, Theme.MUTED);
			return;
		}
		boolean several = all.getFirst().on != all.getLast().on;
		Draw.text(g, font, several ? "Runes" : "Runes for " + all.getFirst().on.many, x, y + 1, Theme.MUTED);
		if (pieces().stream().anyMatch(s -> style(s) != null && !style(s).rune.isEmpty())) {
			int bw = font.width("Take off") + 12;
			boolean hover = over(x + w - bw, y - 3, bw, 14);
			Draw.textRight(g, font, "Take off", x + w - 2, y + 1, hover ? Theme.TEXT : FriendsScreen.accent(x, y));
			hit("unrune", x + w - bw, y - 3, bw, 14, () -> edit(s -> s.rune = "", true));
		}
		int cols = Math.max(1, (w - 8) / 96), cw = (w - 8 + 2) / cols, ch = 21, top = y + 14, visible = Math.max(1, (bottom - 36 - top) / ch);
		rows = Math.max(0, (all.size() + cols - 1) / cols - visible);
		scroll = Math.clamp(scroll, 0, rows);
		Rune playing = null;
		for (int i = scroll * cols; i < Math.min(all.size(), (scroll + visible) * cols); i++) {
			Rune rune = all.get(i);
			ItemStack piece = subject(rune::fits);
			ItemCustomizer.Style style = piece == null ? null : style(piece);
			boolean on = style != null && style.rune.equals(rune.id());
			int cx = x + i % cols * cw, cy = top + (i / cols - scroll) * ch;
			// Clicking the picked one again takes it off.
			cell(g, "rune:" + rune.id(), cx, cy, cw - 2, ch - 2, on, rune.about, rune::fits, s -> s.rune = on ? "" : rune.id());
			g.item(icons.computeIfAbsent("rune:" + rune.id(), k -> rune.icon()), cx + 2, cy + 1);
			fitted(g, rune.label, cx + 21, cy + 6, cw - 26, false, on || over(cx, cy, cw - 2, ch - 2) ? Theme.TEXT : Theme.MUTED);
			if (on && playing == null) playing = rune;
		}
		Scrollbar.draw(g, x + w - 5, top, visible * ch - 2, (rows + visible) * ch - 2, scroll * ch, v -> scroll = Math.round(v / (float) ch));
		var size = ItemCustomizer.runeSize();
		Draw.text(g, font, "Size", x, bottom - 28, Theme.MUTED);
		segments(g, "runeSize", x + 28, bottom - 33, Math.min(w - 28, 170), 17, new String[]{"Normal", "Large", "Huge"}, size.get() < 138 ? 0 : size.get() < 213 ? 1 : 2, i -> {
			size.set(i == 0 ? 100 : i == 1 ? 175 : 250);
			dev.zenith.Config.save();
		});
		boolean off = minecraft.options.particles().get() == ParticleStatus.MINIMAL;
		fitted(g, tip != null ? tip : off ? "Set Particles to All in Video Settings to see runes" : playing != null ? playing.about : "Point at one to see it", x, bottom - 9, w, false, tip != null || off ? Theme.TEXT : Theme.MUTED);
	}

	private boolean petSlot() {
		return pet != null || !PetSkins.pets().isEmpty();
	}

	private static ItemStack petIcon(String pet) {
		ItemStack icon = PetSkins.styled(pet);
		if (icon == null) icon = PetSkins.plain(pet);
		return icon == null ? new ItemStack(Items.PLAYER_HEAD) : icon;
	}

	private void openPet(String to) {
		if (!to.equals(pet)) scroll = 0;
		pet = to;
		adding = false;
		renaming = deleting = null;
		boxes();
		setFocused(null);
		MenuSounds.tab();
	}

	/** The pet skin under the mouse, tried on. */
	private String petTried;

	/** Your pets in a row, and the skins for the picked one, with every other pet's once you search. */
	private void pets(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		List<String> mine = PetSkins.pets();
		int cols = Math.max(1, (w - 8) / CELL), across = Math.max(1, (w - 8 - 32) / CELL), top = y;
		if (mine.size() > 1) {
			boolean pages = mine.size() > cols;
			if (!pages) across = cols;
			int last = pages ? (mine.size() - 1) / across : 0;
			petRow = Math.clamp(petRow, 0, last);
			for (int i = petRow * across; i < Math.min(mine.size(), (petRow + 1) * across); i++) {
				String one = mine.get(i);
				int cx = x + (i - petRow * across) * CELL;
				boolean on = one.equals(pet), hover = over(cx, y, CELL - 2, CELL - 2);
				int accent = FriendsScreen.accent(cx, y);
				Draw.round(g, cx, y, CELL - 2, CELL - 2, 5, on ? Anim.withAlpha(accent, hover ? .34f : .22f) : hover ? 0x3CFFFFFF : 0x60050916);
				if (on) Draw.roundOutline(g, cx, y, CELL - 2, CELL - 2, 5, accent);
				g.item(petIcon(one), cx + 2, y + 2);
				if (hover) hint = PetSkins.title(one);
				hit("pet:" + one, cx, y, CELL - 2, CELL - 2, () -> openPet(one));
			}
			if (pages) {
				arrow(g, "petsBack", x + w - 34, y, "‹", petRow > 0, () -> petRow--);
				arrow(g, "petsNext", x + w - 17, y, "›", petRow < last, () -> petRow++);
			}
			top += CELL + 4;
		}
		String q = search.getValue().trim().toLowerCase(Locale.ROOT), picked = PetSkins.picked(pet);
		String of = "pet|" + pet + "|" + q;
		if (!of.equals(petSkinsOf)) {
			petSkinsOf = of;
			List<SkinData.Head> own = new ArrayList<>(), others = new ArrayList<>();
			for (SkinData.Head h : PetSkins.all().values()) {
				boolean fits = h.applies().equalsIgnoreCase(PetSkins.kind(pet));
				if (q.isEmpty() ? fits : h.name().toLowerCase(Locale.ROOT).contains(q) || h.applies().toLowerCase(Locale.ROOT).contains(q)) (fits ? own : others).add(h);
			}
			own.addAll(others);
			petSkins = own;
		}
		int visible = Math.max(1, (bottom - 14 - top) / CELL);
		rows = Math.max(0, (petSkins.size() + cols - 1) / cols - visible);
		scroll = Math.clamp(scroll, 0, rows);
		if (petSkins.isEmpty()) {
			Draw.textCentered(g, font, q.isEmpty() ? "No skins made for this pet" : "No skins by that name", x + w / 2, top + 40, Theme.TEXT);
			if (q.isEmpty()) fitted(g, "Search for another pet's to use one of those", x + w / 2f, top + 54, w - 8, true, Theme.MUTED);
		}
		for (int i = scroll * cols; i < Math.min(petSkins.size(), (scroll + visible) * cols); i++) {
			SkinData.Head h = petSkins.get(i);
			String id = "petskin:" + h.id();
			int cx = x + i % cols * CELL, cy = top + (i / cols - scroll) * CELL, accent = FriendsScreen.accent(cx, cy);
			boolean on = h.id().equals(picked), hover = over(cx, cy, CELL - 2, CELL - 2);
			Draw.round(g, cx, cy, CELL - 2, CELL - 2, 5, on ? Anim.withAlpha(accent, hover ? .34f : .22f) : hover ? 0x3CFFFFFF : 0x60050916);
			if (on) Draw.roundOutline(g, cx, cy, CELL - 2, CELL - 2, 5, accent);
			if (hover) {
				over = id;
				tip = h.name();
				if (!clicked.equals(id)) petTried = h.id();
			}
			head(g, h, cx + 2, cy + 2, hover);
			hit(id, cx, cy, CELL - 2, CELL - 2, () -> {
				PetSkins.pick(pet, on ? "" : h.id());
				clicked = id;
			});
		}
		Scrollbar.draw(g, x + w - 5, top, visible * CELL - 2, (rows + visible) * CELL - 2, scroll * CELL, v -> scroll = Math.round(v / (float) CELL));
		fitted(g, tip != null ? tip : petSkins.size() + (petSkins.size() == 1 ? " skin" : " skins"), x, bottom - 9, w, false, tip != null ? Theme.TEXT : Theme.MUTED);
	}

	private String petSkinsOf;
	private List<SkinData.Head> petSkins = List.of();

	private void arrow(GuiGraphicsExtractor g, String id, int x, int y, String symbol, boolean on, Runnable press) {
		if (on && over(x, y, 15, CELL - 2)) Draw.round(g, x, y, 15, CELL - 2, 5, 0x3CFFFFFF);
		Draw.textCentered(g, font, symbol, x + 8, y + 6, on ? Theme.TEXT : Theme.FAINT);
		if (on) hit(id, x, y, 15, CELL - 2, press);
	}

	/** The pet as it will look, with the skin's name under its own. */
	private void petSide(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		String picked = PetSkins.picked(pet);
		SkinData.Head skin = PetSkins.all().get(comparing ? "" : petTried != null ? petTried : picked);
		int cardH = h - 24;
		FriendsScreen.gradient(g, x, y, w, cardH, 7, 0xAA060A16, Anim.lerpColor(0xAA060A16, Anim.withAlpha(FriendsScreen.accent(x, y + cardH), .67f), .22f));
		ItemStack icon = petIcon(pet);
		float size = Math.min((w - 24) / 16f, (cardH - 70) / 16f), bob = (float) Math.sin(Util.getMillis() / 620.0) * 3;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + w / 2f, y + (cardH - 32) / 2f + bob);
		pose.scale(size, size);
		g.item(icon, -8, -8);
		pose.popMatrix();
		fitted(g, PetSkins.title(pet), x + w / 2f, y + cardH - 29, w - 10, true, 0xFFFFFFFF);
		fitted(g, skin == null ? "Its own look" : skin.name(), x + w / 2f, y + cardH - 16, w - 10, true, comparing ? FriendsScreen.accent(x, y) : Theme.MUTED);
		int half = (w - 4) / 2;
		button(g, x, y + h - 18, half, "Compare", comparing, () -> comparing = true);
		button(g, "petOff", x + half + 4, y + h - 18, w - half - 4, "Take off", false, () -> PetSkins.pick(pet, ""));
	}

	/** The color codes and the symbols to click into the name; the name itself reads as it will under the item. */
	private void naming(GuiGraphicsExtractor g, int x, int y, int w) {
		rows = 0;
		ItemCustomizer.Style look = ItemCustomizer.style(key);
		boolean rainbow = look != null && look.rainbow;
		int speed = look == null || look.speed <= 0 ? 4 : look.speed;
		Draw.text(g, font, "Colors and styles", x, y + 2, Theme.MUTED);
		String codes = "0123456789abcdeflmnor";
		int step = 21, cols = Math.max(1, (w + 2) / step);
		int gy = y + 14;
		for (int i = 0; i < codes.length(); i++) {
			char code = codes.charAt(i);
			var format = net.minecraft.ChatFormatting.getByCode(code);
			int cx = x + i % cols * step, cy = gy + i / cols * step;
			key(g, cx, cy, false, () -> type("&" + code));
			if (over(cx, cy, 19, 19)) tip = title(format.getName().toLowerCase(Locale.ROOT)) + "  &" + code;
			if (format.isColor()) Draw.round(g, cx + 5, cy + 5, 9, 9, 2, 0xFF000000 | format.getColor());
			else g.text(font, Component.literal("§" + code + (code == 'r' ? "x" : "A")), cx + 7, cy + 6, 0xFFFFFFFF);
		}
		// The last cell of the codes: rainbow, with its speed beside the heading while it's on.
		int last = codes.length(), rx = x + last % cols * step, ry = gy + last / cols * step;
		key(g, rx, ry, rainbow, () -> edit(s -> {
			s.rainbow = !rainbow;
			if (s.speed <= 0) s.speed = 4;
		}, true));
		if (over(rx, ry, 19, 19)) tip = "Rainbow, always moving";
		for (int i = 0; i < 9; i++) g.fill(rx + 5 + i, ry + 5, rx + 6 + i, ry + 14, 0xFF000000 | net.minecraft.util.Mth.hsvToRgb(i / 9f, 0.8f, 1f));
		sliderShown = rainbow;
		if (rainbow) {
			sliderX = x + w - SLIDER - 2;
			sliderY = y;
			Draw.textRight(g, font, "Speed " + speed, sliderX - 6, y + 2, Theme.MUTED);
			Draw.round(g, sliderX, sliderY + 4, SLIDER, 4, 2, 0x40FFFFFF);
			Draw.round(g, sliderX + (speed - 1) * (SLIDER - 6) / 9, sliderY + 1, 6, 10, 2, FriendsScreen.accent(sliderX, sliderY));
		}
		int sy = gy + (last / cols + 1) * step + 4;
		Draw.text(g, font, "Symbols", x, sy, Theme.MUTED);
		for (int i = 0; i < SYMBOLS.length; i++) {
			String symbol = SYMBOLS[i];
			int cx = x + i % cols * step, cy = sy + 12 + i / cols * step;
			key(g, cx, cy, false, () -> type(symbol));
			Draw.textCentered(g, font, symbol, cx + 10, cy + 6, Theme.TEXT);
		}
		int hy = sy + 12 + (SYMBOLS.length + cols - 1) / cols * step + 4;
		fitted(g, tip != null ? tip : chosen.size() > 1 ? "Names all " + chosen.size() + " pieces the same" : "&#ff8800 gives any color", x, hy, w, false, tip != null ? Theme.TEXT : Theme.MUTED);
	}

	private void key(GuiGraphicsExtractor g, int x, int y, boolean on, Runnable press) {
		Draw.round(g, x, y, 19, 19, 5, over(x, y, 19, 19) ? 0x3CFFFFFF : 0x60050916);
		if (on) Draw.roundOutline(g, x, y, 19, 19, 5, FriendsScreen.accent(x, y));
		hit("", x, y, 19, 19, press);
	}

	private static final int SLIDER = 70;
	private int sliderX, sliderY;
	private boolean sliderShown, sliding;

	private void slide(double mouseX) {
		int speed = 1 + (int) Math.round(Math.clamp((mouseX - sliderX - 3) / (SLIDER - 6), 0, 1) * 9);
		ItemCustomizer.Style s = ItemCustomizer.style(key);
		if (s == null || s.speed != speed) edit(e -> e.speed = speed, false);
	}

	private void type(String text) {
		setFocused(nameBox);
		nameBox.insertText(text);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (picker != null) {
			if (picker.over(event.x(), event.y())) picker.clickEditable(font, event.x(), event.y());
			else closePicker();
			return true;
		}
		boolean resetting = confirmReset;
		if (tab == Tab.NAME && !adding && pet == null && sliderShown && Draw.inside(event.x(), event.y(), sliderX - 2, sliderY - 2, SLIDER + 4, 16)) {
			sliding = true;
			slide(event.x());
			return true;
		}
		if (event.button() == 0) for (Hit b : List.copyOf(hits)) {
			if (!Draw.inside(event.x(), event.y(), b.x, b.y, b.w, b.h)) continue;
			b.press.run();
			// A click anywhere but on the button again calls the reset off, and a delete the same.
			if (resetting) confirmReset = false;
			if (!b.id.startsWith("delete:")) deleting = null;
			return true;
		}
		confirmReset = false;
		if (onYou && pet == null && Draw.inside(event.x(), event.y(), stageX, stageY, stageW, stageH)) {
			turning = true;
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (picker != null) picker.drag(event.x(), event.y());
		else if (sliding) slide(event.x());
		else if (turning) yaw += (float) dx * 1.4f;
		else return super.mouseDragged(event, dx, dy);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (picker != null) picker.release();
		sliding = turning = comparing = false;
		if (unsaved) save();
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (picker == null) scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, rows);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (picker == null && loadoutBox.isFocused() && event.key() == GLFW.GLFW_KEY_ENTER) {
			saveLoadout();
			return true;
		}
		if (picker == null) return super.keyPressed(event);
		if (event.key() == GLFW.GLFW_KEY_ESCAPE || event.key() == GLFW.GLFW_KEY_ENTER) closePicker();
		else picker.key(event);
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (picker == null) return super.charTyped(event);
		picker.input(event.codepointAsString());
		return true;
	}

	private void closePicker() {
		picker = null;
		if (unsaved) save();
	}

	@Override
	public void removed() {
		ItemCustomizer.trial(Map.of());
		PetSkins.trial("", null);
		if (unsaved) save();
		super.removed();
	}

	@Override
	public void onClose() {
		if (minecraft != null) minecraft.setScreen(parent);
	}
}
