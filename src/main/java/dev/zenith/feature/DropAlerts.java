package dev.zenith.feature;

import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.DropColours;
import dev.zenith.core.Drops;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.LootFeed;
import dev.zenith.core.Text;
import dev.zenith.ui.Toasts;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.setting.TextSetting;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * A sound, a flash over the screen and a toast when a drop you get is one you name, or
 * the server announces it at a tier you choose. The flash takes the drop's rarity colour, and an RNGESUS drop
 * (the server's word for cores, scrolls and the like) flashes rainbow for a few seconds. Announced drops can
 * also pop up the way the server pops up its biggest ones: the item big in the middle of the screen on the
 * totem animation, with "✦ RARE DROP ✦" and its name above. Items you list never alert. A Preview button runs
 * through the rarities for anyone yet to see one.
 */
public final class DropAlerts extends Feature {
	public static DropAlerts INSTANCE;

	/** The sound played, or none. */
	public enum Sound {LEVEL_UP, PLING, BELL, CHIME, MEOW, NONE}

	/** The lowest announcement tier that counts, or never. */
	public enum From {NEVER, RARE, EPIC, LEGENDARY, RNGESUS}

	/** How the pop-up's words look: Zenith's outlined text, or Lines (the title in a shifting rainbow between two fading lines). */
	public enum PopStyle {ZENITH, LINES}

	/** How close together the server's pop-up and the drop's chat line land, either way round. */
	private static final long SERVER_MS = 3000;

	/** How long a flash fades over; a rainbow flash stays longer. The pop-up's words last as long as the totem animation. */
	private static final long FLASH_MS = 700, RAINBOW_MS = 3000, POPUP_MS = 2000;
	/** The rarities the preview runs through: the item colour, then the rainbow of an RNGESUS drop. */
	private static final List<String[]> PREVIEWS = List.of(new String[]{"Common", "§f"}, new String[]{"Uncommon", "§a"}, new String[]{"Rare", "§9"},
			new String[]{"Epic", "§5"}, new String[]{"Legendary", "§6"}, new String[]{"Mythic", "§d"}, new String[]{"Divine", "§b"}, new String[]{"RNGesus", "§6"});

	private final ChoiceSetting<From> from = add(new ChoiceSetting<>("from", "Alert from", "The lowest rarity that triggers an alert. RNGESUS covers the rarest drops, like cores and scrolls.", From.EPIC));
	private final TextSetting names = add(new TextSetting("names", "Other items to alert for", "For anything without a pill below: names separated by commas. Part of a name works: \"core\" matches every core.", "", 200));
	private final TextSetting ignore = add(new TextSetting("ignore", "Never alert for", "Items you don't want an alert for: names separated by commas. Part of a name works, and a green pill below wins over it.", "", 200));
	private final ChoiceSetting<Sound> sound = add(new ChoiceSetting<>("sound", "Sound", "The sound that plays with the alert.", Sound.LEVEL_UP));
	private final IntSetting meowVolume = add(new IntSetting("meowVolume", "Meow volume", "Volume of the Meow sound. Above 100% is louder than Minecraft normally goes.", 100, 10, 300, "%"));
	private final BoolSetting flash = add(new BoolSetting("flash", "Flash", "Flashes the screen in the drop's rarity color (rainbow for RNGESUS drops).", true));
	private final BoolSetting price = add(new BoolSetting("price", "Show price", "Shows what the drop is worth (your own price for it, else the auction house or bazaar's) under its name in the pop-up and the scenes.", true));
	private final BoolSetting toast = add(new BoolSetting("toast", "Toast", "Shows the drop's name in a small notification at the top of the screen.", true));
	private final BoolSetting popup = add(new BoolSetting("popup", "Pop-up", "Shows the item large in the middle of the screen with a totem-style animation, plus its rarity and name, in place of the server's own pop-up. Drops that go straight to sacks show too.", true));
	private final ChoiceSetting<From> popupFrom = add(new ChoiceSetting<>("popupFrom", "Pop up from", "The lowest rarity that gets the big pop-up. Void Fragments always do.", From.RARE));
	private final ChoiceSetting<PopStyle> popStyle = add(new ChoiceSetting<>("popStyle", "Pop-up style", "Zenith: the outlined words. Lines: the tier in a shifting rainbow between two fading lines with the item's name under it.", PopStyle.ZENITH));
	private final ActionSetting preview = add(new ActionSetting("preview", "Preview", "Try out the flash and pop-up in game. Left-click to replay, right-click for the next rarity, Esc to return.", "Preview",
			() -> net.minecraft.client.Minecraft.getInstance().setScreen(new dev.zenith.ui.DropPreviewScreen(net.minecraft.client.Minecraft.getInstance().screen, dev.zenith.ui.DropPreviewScreen.Kind.POPUP))));

	/** The flash: when it began (-1 for none), its colour, and whether it cycles the rainbow. */
	private long flashedAt = -1;
	private int flashColour = Theme.HALO;
	private boolean rainbow;
	/** The pop-up's words: when they began (-1 for none) and end, the tier line, the name, their colour, and whether it cycles the rainbow. */
	private long poppedAt = -1, popUntil;
	private String popTier = "", popName = "", popItem = "";
	private int popCount = 1;
	private int popColour = Theme.TEXT;
	private boolean popRainbow;
	private int previewed = -1;
	/** When the server last showed its own pop-up, -1 for never; and whether the totem animation now starting is ours. */
	private long serverAt = -1;
	private boolean own;
	/** The last drop's pop-up, kept a moment so it can show when the server's own arrives after the chat line. */
	private Runnable lastPopUp;
	private long lastDropAt = -1;
	private boolean lastPopped;
	/** The pop-up's drop, looked for in your inventory until it lands there for the totem animation. */
	private final Landing landing = new Landing();

	public DropAlerts() {
		super("dropAlerts", "Drop Alerts", "Get a sound, a screen flash and a pop-up whenever you get a good drop. Pick the lowest rarity that counts, then turn single drops on or off.", Category.GENERAL, true);
		INSTANCE = this;
		sound.preview(this::playSound);
	}

	@Override
	public void init() {
		instance = this;
		lootListener = loot -> {
			if (!enabled()) return;
			Drops.Drop drop = loot.drop();
			// A drop with a scene always plays it, whatever the pop-up settings, and the server's own pop-up for it is
			// stopped, so nothing shows the item before the scene does. No sound or flash of ours either: the scene has its own.
			if (dev.zenith.feature.scene.DropScenes.has(drop.item())) {
				if (dev.zenith.feature.scene.DropScenes.showing()) dev.zenith.feature.scene.DropScenes.retitle(loot.tier());
				else {
					landing.expect(drop.item(), Util.getMillis());
					sceneStack = shownStack(drop.item());
					dev.zenith.feature.scene.DropScenes.start(loot.tier(), drop.item(), this::sceneItem);
				}
				stopServerPopUp();
				lastPopUp = null;
				return;
			}
			if (neverAlerts(drop.item())) {
				// Nothing of ours. Zenith's pop-up still hides the server's pop-up, which often comes before the line naming the drop.
				lastPopUp = null;
				return;
			}
			int colour = colour(DropColours.of(drop.item()));
			boolean big = Drops.tierRank(loot.tier()) == Drops.tierRank("RNGESUS");
			boolean named = Boolean.TRUE.equals(pick(drop.item())) || named(drop.item(), names.get());
			boolean alerts = forced || named || tiered(loot.tier(), from.get());
			if (alerts) alert(drop, colour, big);
			boolean wanted = popup.on() && (forced || named || alerts && !loot.tier().isEmpty() || tiered(loot.tier(), popupFrom.get())
					// Only announced as rare, but worth seeing: it pops up whatever "Pop up from" says.
					|| drop.item().equalsIgnoreCase("Void Fragment"));
			long now = Util.getMillis();
			boolean server = serverAt >= 0 && now - serverAt < SERVER_MS;
			lastPopUp = () -> popUp(loot.tier(), drop, colour, big);
			lastDropAt = now;
			// The server's own pop-up for this drop was already stopped: ours shows in its place.
			lastPopped = server ? popup.on() : wanted;
			if (lastPopped) lastPopUp.run();
		};
		LootFeed.listen(lootListener);
		// A drop announced before it reaches your inventory plays its animation on the tick it lands.
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!landing.waiting(Util.getMillis())) return;
			if (!enabled() || !popup.on() && !dev.zenith.feature.scene.DropScenes.showing()) {
				landing.cancel();
				return;
			}
			ItemStack stack = landed();
			if (stack.isEmpty()) return;
			// A scene shows the item itself once it lands, instead of the totem animation.
			if (dev.zenith.feature.scene.DropScenes.showing()) {
				sceneStack = stack;
				landing.cancel();
				return;
			}
			totem(stack);
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Zenith.ID, "drop_flash"), (g, delta) -> drawFlash(g));
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Zenith.ID, "drop_popup"), (g, delta) -> drawPopup(g));
	}

	private static DropAlerts instance;
	private LootFeed.Listener lootListener;
	/** Set while a Most Wanted drop goes through the listener: it alerts whatever tier the server gave it (none). */
	private boolean forced;

	/** A drop the Most Wanted mayor's roll gave. The server's line for it names no tier, so it is alerted for here, unless it's one you never alert for. */
	public static void mostWanted(String item) {
		DropAlerts d = instance;
		if (d == null || d.lootListener == null) return;
		Drops.Drop drop = new Drops.Drop(item, 1);
		d.forced = true;
		try {
			// Its pop-up says what any drop of that colour says: the tier isn't announced, so it's read from the name's colour.
			String tier = switch (String.valueOf(DropColours.of(item))) {
				case "§9" -> "RARE";
				case "§5" -> "EPIC";
				case "§6" -> "LEGENDARY";
				default -> "";
			};
			d.lootListener.loot(new LootFeed.Loot(drop, null, System.currentTimeMillis(), tier));
		} finally {
			d.forced = false;
		}
	}

	/** Whether this drop's pill is red, or it has no pill and you've typed it under "Never alert for". */
	/** Whether the pop-up and the scenes say what the drop is worth. */
	public static boolean priceShown() {
		return INSTANCE != null && INSTANCE.price.on();
	}

	public static boolean neverAlerts(String item) {
		Boolean pill = pick(item);
		if (pill != null) return !pill;
		return instance != null && named(Text.plain(item), Text.plain(instance.ignore.get()));
	}

	/** A drop's pill: true for green (always alert), false for red (never), null for gray (go by rarity). */
	public static Boolean pick(String item) {
		String plain = Text.plain(item);
		for (var e : dev.zenith.Config.get().dropPicks.entrySet()) if (dev.zenith.core.ChatPicks.key(e.getKey()).equals(dev.zenith.core.ChatPicks.key(plain))) return e.getValue();
		return null;
	}

	/** Gray to green to red and back to gray. */
	public static void cyclePick(String item) {
		Boolean now = pick(item);
		var picks = dev.zenith.Config.get().dropPicks;
		picks.keySet().removeIf(k -> dev.zenith.core.ChatPicks.key(k).equals(dev.zenith.core.ChatPicks.key(item)));
		if (now == null) picks.put(item, true);
		else if (now) picks.put(item, false);
		dev.zenith.Config.save();
	}

	/** Every item with a green or red pill, so it keeps one to switch back. */
	public static java.util.List<String> pickedList() {
		return new java.util.ArrayList<>(dev.zenith.Config.get().dropPicks.keySet());
	}

	/**
	 * Whether {@code item} is one of {@code list}, names separated by commas: each entry matches any item whose name
	 * holds it, case and surrounding spaces aside, so "core" matches Frozen Core and Judgement Core. Empty entries
	 * match nothing.
	 */
	static boolean named(String item, String list) {
		String name = item.toLowerCase(Locale.ROOT);
		for (String entry : list.split(",")) {
			String e = entry.trim().toLowerCase(Locale.ROOT);
			if (!e.isEmpty() && name.contains(e)) return true;
		}
		return false;
	}

	/** Whether a drop announced at {@code tier} reaches {@code from}: never for NEVER, and never for a line with no tier. */
	static boolean tiered(String tier, From from) {
		if (from == From.NEVER) return false;
		int rank = Drops.tierRank(tier);
		return rank >= 0 && rank >= Drops.tierRank(from.name());
	}

	/** The colour an item's name was written in ("§6") as a colour to draw with; Halo when it hasn't been seen. */
	static int colour(String code) {
		if (code == null || code.length() != 2) return Theme.HALO;
		ChatFormatting f = ChatFormatting.getByCode(code.charAt(1));
		return f == null || f.getColor() == null ? Theme.HALO : 0xFF000000 | f.getColor();
	}

	/** The rainbow at this moment: round the hue wheel every second and a half. */
	static int rainbow(long millis) {
		return 0xFF000000 | Mth.hsvToRgb(millis % 1500 / 1500f, 0.75f, 1f);
	}

	/** Says, sounds and flashes for a drop that alerts. */
	private void alert(Drops.Drop drop, int colour, boolean big) {
		Minecraft mc = Minecraft.getInstance();
		if (toast.on()) Toasts.show("§6✦ §f" + (drop.count() > 1 ? drop.count() + "x " : "") + drop.item(), colour);
		// Hidden from chat as useless: no ding either.
		if (!dev.zenith.feature.chat.HideDrops.hidden(drop.item())) playSound();
		if (flash.on()) flash(colour, big);
	}

	/** The chosen alert sound, also what changing the choice in the menu plays. */
	private void playSound() {
		Minecraft mc = Minecraft.getInstance();
		SoundEvent s = switch (sound.get()) {
			case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
			case PLING -> SoundEvents.NOTE_BLOCK_PLING.value();
			case BELL -> SoundEvents.NOTE_BLOCK_BELL.value();
			case CHIME -> SoundEvents.NOTE_BLOCK_CHIME.value();
			case MEOW -> dev.zenith.core.Meow.SOUND;
			case NONE -> null;
		};
		if (sound.get() == Sound.MEOW) dev.zenith.core.Meow.play(meowVolume.get() / 100f);
		else if (s != null && mc.player != null) mc.player.playSound(s, 1f, 1f);
	}

	private void flash(int colour, boolean big) {
		flashedAt = Util.getMillis();
		flashColour = colour;
		rainbow = big;
	}

	/**
	 * The pop-up for a drop: its tier and name, over the item from your inventory on the totem animation. A drop you
	 * already carry plays at once; one still on its way plays as it lands ({@link Landing}).
	 */
	private void popUp(String tier, Drops.Drop drop, int colour, boolean big) {
		landing.expect(drop.item(), Util.getMillis());
		// A few special drops play a full scene instead of the plain pop-up.
		if (dev.zenith.feature.scene.DropScenes.has(drop.item())) {
			sceneStack = shownStack(drop.item());
			dev.zenith.feature.scene.DropScenes.start(tier, drop.item(), this::sceneItem);
			return;
		}
		popUp((tier.isEmpty() ? "" : tier.toUpperCase(Locale.ROOT) + " ") + "DROP", (drop.count() > 1 ? "§7" + drop.count() + "x §r" : "") + drop.item(), colour, big, ItemStack.EMPTY);
		popItem = drop.item();
		popCount = drop.count();
		ItemStack stack = shownStack(drop.item());
		if (stack.isEmpty()) return; // Nothing known about it: it plays when it lands.
		landing.cancel();
		totem(stack);
	}

	/**
	 * The item to show for a drop: yours from the inventory when it's there, else one made from the item data, since
	 * a drop that goes straight to a sack never reaches the inventory.
	 */
	private ItemStack shownStack(String item) {
		// The Goop pet in your inventory matches the item's name too, so neither goes by what's held.
		if (item.equalsIgnoreCase("Goop")) {
			ItemStack goop = LootFeed.pet() ? dev.zenith.profile.ProfileItems.icon(item) : dev.zenith.feature.price.Tracker.itemFor(item);
			return goop == null ? ItemStack.EMPTY : goop;
		}
		ItemStack held = landed();
		if (!held.isEmpty()) return held;
		ItemStack made = dev.zenith.feature.price.Tracker.itemFor(item);
		return made == null ? ItemStack.EMPTY : made;
	}

	private ItemStack sceneStack = ItemStack.EMPTY;

	/** Stops the server's pop-up if it's already playing: its totem animation and its words. */
	private static void stopServerPopUp() {
		Minecraft mc = Minecraft.getInstance();
		((dev.zenith.mixin.GameRendererAccess) mc.gameRenderer).zenith$screenEffects().resetItemActivation();
		mc.gui.clearTitles();
	}

	/** The scene's item: the drop once it's in your inventory, kept from then on. */
	private ItemStack sceneItem() {
		return sceneStack;
	}

	/** The pop-up's drop from your inventory once it has landed there, or an empty stack while it hasn't. */
	private ItemStack landed() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return ItemStack.EMPTY;
		List<ItemStack> held = mc.player.getInventory().getNonEquipmentItems();
		int i = landing.find(held.stream().map(Items::name).toList(), Util.getMillis());
		return i < 0 ? ItemStack.EMPTY : held.get(i).copy();
	}

	/** Puts the words up and plays the totem animation with {@code stack} under them (none for an empty one). */
	private void popUp(String tier, String name, int colour, boolean big, ItemStack stack) {
		poppedAt = Util.getMillis();
		popUntil = poppedAt + POPUP_MS;
		popTier = "✦ " + tier + " ✦";
		popName = name;
		popColour = colour;
		popRainbow = big;
		if (!stack.isEmpty()) totem(stack);
	}

	/** Plays the totem animation with {@code stack}, keeping the words up until it ends, or bringing them back for a drop that landed late. */
	private void totem(ItemStack stack) {
		own = true; // our own animation, which the server-pop-up check must let through
		try {
			Minecraft.getInstance().gameRenderer.displayItemActivation(stack);
		} finally {
			own = false;
		}
		long now = Util.getMillis();
		if (poppedAt < 0) poppedAt = now;
		popUntil = now + POPUP_MS;
	}

	/** The preview: the next rarity's flash and pop-up, the last being an RNGESUS drop's rainbow. Returns its name. */
	public static String previewNext() {
		if (INSTANCE == null) return "";
		INSTANCE.previewed = (INSTANCE.previewed + 1) % PREVIEWS.size();
		INSTANCE.preview();
		return PREVIEWS.get(INSTANCE.previewed)[0];
	}

	/** The same rarity's preview again. */
	public static String previewAgain() {
		if (INSTANCE == null) return "";
		if (INSTANCE.previewed < 0) INSTANCE.previewed = 0;
		INSTANCE.preview();
		return PREVIEWS.get(INSTANCE.previewed)[0];
	}

	/** For tests: the Lines style showing an RNGESUS drop. */
	public static void testLines() {
		if (INSTANCE == null) return;
		INSTANCE.popStyle.set(PopStyle.LINES);
		INSTANCE.popUp("RNGESUS DROP", "Magical Scroll", 0xFFF2E8C0, true, ItemStack.EMPTY);
	}

	/** Leaving the preview: the flash and words come down, and the next preview starts from the first rarity. */
	public static void stopPreview() {
		if (INSTANCE == null) return;
		INSTANCE.previewed = -1;
		INSTANCE.flashedAt = -1;
		INSTANCE.poppedAt = -1;
	}

	private void preview() {
		String[] p = PREVIEWS.get(previewed);
		boolean big = previewed == PREVIEWS.size() - 1;
		int colour = colour(p[1]);
		flash(colour, big);
		landing.cancel(); // a drop still on its way would take the preview's animation over
		popUp(big ? "RNGESUS DROP" : p[0].toUpperCase(Locale.ROOT) + " DROP", big ? "A core, a scroll" : "A " + p[0] + " drop", colour, big,
				new ItemStack(big ? net.minecraft.world.item.Items.NETHER_STAR : net.minecraft.world.item.Items.DIAMOND));
	}

	/**
	 * The game is about to play the totem animation with {@code stack}; true to stop it. One the server starts with
	 * anything but a plain totem is its drop pop-up: with Zenith's pop-up on, ours shows in its place. A real totem
	 * of undying, and our own animation, always play.
	 */
	public static boolean itemPopUp(ItemStack stack) {
		DropAlerts d = INSTANCE;
		if (d == null || d.own) return false;
		// The server's pop-up for a drop with a scene starts the scene instead (it often comes before the chat line).
		if (d.enabled() && !stack.is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING)) {
			String name = dev.zenith.core.Items.name(stack);
			if (dev.zenith.feature.scene.DropScenes.has(name)) {
				if (!dev.zenith.feature.scene.DropScenes.showing()) {
					d.sceneStack = stack.copy();
					dev.zenith.feature.scene.DropScenes.start("", name, d::sceneItem);
				}
				return true;
			}
		}
		if (dev.zenith.feature.scene.DropScenes.showing() && !stack.is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING)) return true;
		if (!d.enabled() || !d.popup.on()) return false;
		if (stack.is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING) && stack.getComponentsPatch().isEmpty()) return false;
		return d.server();
	}

	/**
	 * A title, subtitle or action bar line is about to show; true to stop it. One in the server's drop fonts
	 * (dragsim:rare_drop, dragsim:rare_drop_banner) is its pop-up's words, stopped as its totem is.
	 */
	public static boolean textPopUp(Component text) {
		DropAlerts d = INSTANCE;
		if (d == null || text == null || !serverFont(text)) return false;
		// While a scene plays, the server's pop-up words never show over it.
		if (dev.zenith.feature.scene.DropScenes.showing()) return true;
		if (!d.enabled() || !d.popup.on()) return false;
		return d.server();
	}

	private int nameColour = 0xFFF2E8C0;

	/** Whether any part of {@code text} is drawn in one of the server's drop fonts. */
	static boolean serverFont(Component text) {
		return text.visit((style, part) -> style.getFont() instanceof FontDescription.Resource r && isDropFont(r.id().toString())
				? Optional.of(true) : Optional.empty(), Style.EMPTY).orElse(false);
	}

	/** Whether a font id ("dragsim:rare_drop") is one the server's drop pop-up is written in. */
	static boolean isDropFont(String id) {
		return id.equals("dragsim:rare_drop") || id.equals("dragsim:rare_drop_banner");
	}

	/** The server's pop-up is showing: notes when, shows ours in its place, and says to stop it. */
	private boolean server() {
		long now = Util.getMillis();
		serverAt = now;
		// The drop's line came first and ours wasn't shown for it, so it shows now.
		if (!lastPopped && lastPopUp != null && now - lastDropAt < SERVER_MS) {
			lastPopped = true;
			lastPopUp.run();
		}
		return true;
	}

	/** Draws the flash and the pop-up's words over a screen, for the preview to show through the menu. */
	public static void drawOver(GuiGraphicsExtractor g) {
		if (INSTANCE == null || INSTANCE.previewed < 0) return;
		INSTANCE.drawFlash(g);
		INSTANCE.drawPopup(g);
	}

	/** The flash fading over the whole screen, or cycling the rainbow for a big drop. */
	private void drawFlash(GuiGraphicsExtractor g) {
		if (flashedAt < 0) return;
		long now = Util.getMillis();
		long length = rainbow ? RAINBOW_MS : FLASH_MS;
		float t = (now - flashedAt) / (float) length;
		if (t >= 1f || !enabled()) {
			flashedAt = -1;
			return;
		}
		// A plain flash fades from the start; the rainbow holds, then fades over its last quarter.
		float a = rainbow ? 0.3f * Math.min(1f, (1f - t) * 4f) : 0.35f * (1f - t);
		int colour = rainbow ? rainbow(now) : flashColour;
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), Anim.withAlpha(colour, a));
	}

	/** The pink the server writes its "✦ CRAZY RARE DROP ✦" in, and the near-black outline round its letters. */
	private static final int LABEL = 0xFFFF55FF, OUTLINE = 0xFF1A1A1A;

	/**
	 * The pop-up's words above the item the totem animation holds in the middle of the screen, in the server's
	 * style: the tier in bold pink at one and a half times the size, the name under it a quarter larger than
	 * chat, in the drop's rarity colour, with any count in grey.
	 */
	private void drawPopup(GuiGraphicsExtractor g) {
		if (poppedAt < 0) return;
		long now = Util.getMillis();
		if (now > popUntil || !enabled()) {
			poppedAt = -1;
			return;
		}
		if (popStyle.get() == PopStyle.LINES) {
			drawLines(g, now);
			return;
		}
		float in = Anim.out((now - poppedAt) / 200f);
		float out = Math.min(1f, (popUntil - now) / 400f);
		int colour = popRainbow ? rainbow(now) : popColour;
		var font = Minecraft.getInstance().font;
		int cx = g.guiWidth() / 2, top = g.guiHeight() / 2 - 70 + Math.round((1f - in) * 6);
		Draw.alpha = Math.min(in, out);
		try {
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(cx, top);
			// The tier as the server sets it: bold italic, half as big again, a two-pixel drop shadow under an outline.
			pose.scale(1.5f, 1.5f);
			Draw.outlinedCentered(g, font, "§l§o" + popTier, 0, 0, LABEL, OUTLINE, 2);
			pose.popMatrix();
			pose.pushMatrix();
			pose.translate(cx, top + 20);
			pose.scale(1.25f, 1.25f);
			Draw.outlinedCentered(g, font, popName, 0, 0, colour, OUTLINE, 1);
			pose.popMatrix();
			String worth = price.on() ? dev.zenith.feature.price.Tracker.worth(popItem, popCount) : "";
			if (!worth.isEmpty()) {
				pose.pushMatrix();
				pose.translate(cx, top + 38);
				pose.scale(1.1f, 1.1f);
				Draw.outlinedCentered(g, font, worth, 0, 0, 0xFFFFFFFF, OUTLINE, 1);
				pose.popMatrix();
			}
		} finally {
			Draw.alpha = 1f;
		}
	}

	/**
	 * The Lines pop-up: the tier ("RNGESUS DROP") a third of the way down, each letter its own colour in a rainbow that
	 * slides along, a thin line fading out to each side of it, and the item's name under it.
	 */
	private void drawLines(GuiGraphicsExtractor g, long now) {
		var font = Minecraft.getInstance().font;
		float in = Math.min(1f, (now - poppedAt) / 120f), out = Math.min(1f, (popUntil - now) / 300f);
		float a = Math.min(in, out);
		String tier = popTier.replaceAll("[✦★]", "").trim();
		int cx = g.guiWidth() / 2, ty = Math.round(g.guiHeight() * 0.33f);
		float ts = 1.6f;
		var pose = g.pose();
		if (!tier.isEmpty()) {
			int tw = Math.round(font.width(tier) * ts);
			// the lines, fading out away from the words
			int gap = 10, len = Math.max(40, Math.round(tw * 0.75f)), ly = ty + Math.round(4 * ts);
			for (int i = 0; i < len; i++) {
				float k = i / (float) len;
				int lc = popRainbow ? Theme.hsv(now / 2600f + 0.82f - k * 0.08f, 0.55f, 1f) : popColour;
				int rc = popRainbow ? Theme.hsv(now / 2600f + 0.72f + k * 0.08f, 0.55f, 1f) : popColour;
				float fade = (1 - k) * (1 - k);
				Draw.rect(g, cx - tw / 2 - gap - i, ly, 1, 1, Anim.withAlpha(lc, a * fade));
				Draw.rect(g, cx + tw / 2 + gap + i, ly, 1, 1, Anim.withAlpha(rc, a * fade));
			}
			pose.pushMatrix();
			pose.translate(cx - tw / 2f, ty);
			pose.scale(ts, ts);
			int x = 0;
			for (int i = 0; i < tier.length(); i++) {
				String ch = tier.substring(i, i + 1);
				int c = popRainbow ? Theme.hsv(now / 2600f + i * 0.045f, 0.62f, 1f) : popColour;
				g.text(font, ch, x + 1, 1, Anim.withAlpha(0xFF2A2A2A, a * 0.8f), false);
				g.text(font, ch, x, 0, Anim.withAlpha(c, a), false);
				x += font.width(ch);
			}
			pose.popMatrix();
		}
		if (!popName.isEmpty()) {
			String name = popName;
			float ns = 1.35f;
			int nw = Math.round(font.width(name) * ns);
			int nc = popRainbow ? nameColour : (popColour == 0 ? nameColour : popColour);
			pose.pushMatrix();
			pose.translate(cx - nw / 2f, ty + 16 * ts / 1.6f + 4);
			pose.scale(ns, ns);
			g.text(font, name, 1, 1, Anim.withAlpha(0xFF2A2A2A, a * 0.8f), false);
			g.text(font, name, 0, 0, Anim.withAlpha(nc, a), false);
			pose.popMatrix();
			String worth = price.on() ? dev.zenith.feature.price.Tracker.worth(popItem, popCount) : "";
			if (!worth.isEmpty()) {
				int ww = font.width(worth.replaceAll("§.", ""));
				g.text(font, worth.replaceAll("§.", ""), cx - ww / 2 + 1, Math.round(ty + 16 * ts / 1.6f + 22), Anim.withAlpha(0xFF2A2A2A, a * 0.8f), false);
				g.text(font, worth, cx - ww / 2, Math.round(ty + 16 * ts / 1.6f + 21), Anim.withAlpha(0xFFFFFFFF, a), false);
			}
		}
	}
}
