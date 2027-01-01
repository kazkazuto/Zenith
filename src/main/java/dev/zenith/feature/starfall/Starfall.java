package dev.zenith.feature.starfall;

import com.google.gson.Gson;
import dev.zenith.Zenith;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.feature.price.OrionProfit;
import dev.zenith.feature.price.Tracker;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.feature.PopupEditor;
import dev.zenith.ui.Hud;
import dev.zenith.ui.StarfallArt;
import dev.zenith.ui.StarfallScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;

/** Orion's Starfall: the constellation panel, the tags over your stars, the "sky ready" cue and the journal's numbers. */
public final class Starfall extends Feature implements Hud.Element {
	public enum Shown {
		WHILE_HUNTING, ALWAYS, JOURNAL_ONLY
	}

	/** The server's own words over a star. */
	private static final Pattern LABEL = Pattern.compile("^✦ Fallen Star (\\d{1,2})/(\\d{1,2})");
	private static final Pattern INSTRUCTION = Pattern.compile("^Mine it with your Orion pick[.!]?$");
	/** How high over its star the server's label floats. */
	private static final double LABEL_ABOVE = 2.2;
	private static final Gson GSON = new Gson();

	private record Tag(int number, int of, Vec3 at) {
	}

	private static Starfall instance;

	private final ChoiceSetting<Shown> shown = add(new ChoiceSetting<>("shown", "Panel", "When the constellation panel is on screen.", Shown.WHILE_HUNTING));
	private final BoolSetting details = add(new BoolSetting("details", "Panel details", "Adds full constellations, your best time and runs per hour.", true));
	private final BoolSetting tags = add(new BoolSetting("tags", "Star tags", "A Zenith tag with the number and distance over each fallen star, in place of the server's label.", true));
	private final IntSetting tagSize = add(new IntSetting("tagSize", "Tag size", "How big the star tags are.", 100, 60, 180, "%").under(tags));
	public enum Crack { CRYSTAL, SHATTER, DEEP, TWINKLE, OFF }

	private final ChoiceSetting<Crack> crack = add(new ChoiceSetting<>("crack", "Star crack", "The sound when you break a fallen star. Switch sounds to preview.", Crack.CRYSTAL));
	private final IntSetting volume = add(new IntSetting("crackVolume", "Crack volume", "Volume of the star break sound.", 65, 0, 100, "%"));
	private final BoolSetting cue = add(new BoolSetting("cue", "Constellation popup", "One banner after the last star and its creature. Customize it in /z popups.", true));
	private final BoolSetting sound = add(new BoolSetting("sound", "Cue sound", "A chime with the banner.", true).under(cue));

	private final Path file = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("starfall.json");
	private StarfallBook book = new StarfallBook();
	/** The real book, held aside while test mode plays with a blank one. */
	private StarfallBook kept;
	private List<Tag> stars = List.of();
	private boolean dirty;
	private long savedAt;
	private int ticks;

	public Starfall() {
		super("starfall", "Starfall Panel", "Your constellation, Dragonfall time and next guaranteed drop for Orion's Starfall, with tags on your stars and a journal. Also /z starfall.",
				Category.MINING, true);
		crack.preview(() -> playCrack(0));
		add(new ActionSetting("popups", "Edit popups", "Change the wording and size of spawn, phase and completion banners.", "Open", dev.zenith.ui.PopupScreen::open));
		add(new ActionSetting("journal", "Starfall journal", "Creatures, guaranteed drops, loot and runs.", "Open", StarfallScreen::open));
		add(new ActionSetting("resetSession", "Reset session", "Start this session's Starfall counts again.", "Reset", () -> book().resetSession()));
		instance = this;
	}

	public static Starfall get() {
		return instance;
	}

	public StarfallBook book() {
		if (Tracker.trial() && kept == null) {
			kept = book;
			book = new StarfallBook();
		} else if (!Tracker.trial() && kept != null) {
			book = kept;
			kept = null;
		}
		return book;
	}

	/** Something was changed from the journal. */
	public void changed() {
		dirty = true;
	}

	@Override
	public void init() {
		load();
		Hud.register(this);
		Chat.listen(line -> {
			if (!enabled()) return;
			StarfallBook active = book();
			int before = active.tally(false).stars;
			var event = active.line(line.text(), System.currentTimeMillis());
			// Only a confirmed break counts. Victory lines and hints also change the panel.
			if (active.tally(false).stars > before) playCrack(active.mined());
			if (event != StarfallBook.Event.NONE && !active.ready()) PopupEditor.clearCompletion();
			heard(event);
		});
		ZenithChannel.listen("kill", kill -> {
			String name = kill.text("name");
			if (enabled() && OrionProfit.MOBS.contains(name)) heard(book().killed(name, true, System.currentTimeMillis()));
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> save());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			stars = List.of();
			book.leaveRun();
			PopupEditor.clearCompletion();
			save();
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Zenith.ID, "starfall_tags"), (g, delta) -> {
			drawTags(g);
		});
	}

	private void heard(StarfallBook.Event event) {
		if (event == StarfallBook.Event.NONE) return;
		dirty = true;
		if (event == StarfallBook.Event.SKY_READY && cue.on()) cueNow();
	}

	private void playCrack(int step) {
		if (crack.get() == Crack.OFF || volume.get() == 0) return;
		float pitch = 1f + Math.min(step, 12) * .025f;
		switch (crack.get()) {
			case CRYSTAL -> {
				play(SoundEvents.AMETHYST_BLOCK_BREAK, pitch, .9f);
				play(SoundEvents.AMETHYST_BLOCK_CHIME, pitch * 1.2f, .65f);
			}
			case SHATTER -> {
				play(SoundEvents.GLASS_BREAK, pitch * 1.12f, .6f);
				play(SoundEvents.AMETHYST_BLOCK_BREAK, .8f, .8f);
			}
			case DEEP -> {
				play(SoundEvents.CALCITE_BREAK, .72f, .9f);
				play(SoundEvents.AMETHYST_BLOCK_CHIME, pitch * .56f, 1f);
			}
			case TWINKLE -> {
				play(SoundEvents.AMETHYST_BLOCK_BREAK, 1.65f, .45f);
				play(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch * 1.45f, .65f);
			}
			case OFF -> {}
		}
	}

	private void play(net.minecraft.sounds.SoundEvent sound, float pitch, float gain) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, gain * volume.get() / 100f));
	}

	public void cueNow() {
		if (!PopupEditor.complete()) return;
		if (!sound.on()) return;
		var sounds = Minecraft.getInstance().getSoundManager();
		sounds.play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.1f, 1f));
		sounds.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6f, .7f));
	}

	private void load() {
		try {
			if (Files.exists(file)) {
				StarfallBook.Saved saved = GSON.fromJson(Tracker.readSaved(file), StarfallBook.Saved.class);
				if (saved != null) book = new StarfallBook(saved);
			}
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Could not read {}", file, e);
		}
	}

	private void save() {
		if (!dirty || Tracker.trial()) return;
		try {
			Tracker.writeSaved(file, GSON.toJson(book().saved()));
			dirty = false;
		} catch (IOException e) {
			Zenith.LOG.warn("Could not save {}", file, e);
		}
	}

	private void tick(Minecraft mc) {
		long now = System.currentTimeMillis();
		if (now - savedAt >= 20_000) {
			savedAt = now;
			save();
		}
		if (!enabled() || mc.level == null || mc.player == null) {
			stars = List.of();
			return;
		}
		ticks++;
		if (ticks % 20 == 0 && mc.screen instanceof AbstractContainerScreen<?> menu) readGuide(mc, menu);
		if (ticks % 5 != 0) return;
		if (!tags.on() || !Area.inEnd()) {
			stars = List.of();
			return;
		}
		List<Tag> found = new ArrayList<>();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof TextDisplay)) continue;
			Matcher label = LABEL.matcher(Entities.name(entity));
			if (label.find()) found.add(new Tag(Integer.parseInt(label.group(1)), Integer.parseInt(label.group(2)), entity.position()));
		}
		stars = found;
		// Only one labeled star means it's the one to mine.
		if (found.size() == 1) book().seen(found.getFirst().number, found.getFirst().of);
	}

	private void readGuide(Minecraft mc, AbstractContainerScreen<?> menu) {
		if (!plain(menu.getTitle().getString()).equals("Orion's Starfall")) return;
		for (Slot slot : menu.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			ItemLore lore = stack.isEmpty() ? null : stack.get(DataComponents.LORE);
			if (lore == null) continue;
			if (book().guide(plain(stack.getHoverName().getString()), lore.lines().stream().map(l -> plain(l.getString())).toList())) dirty = true;
		}
	}

	private static String plain(String text) {
		return text.replaceAll("§.", "").strip();
	}

	/** Whether this is one of the server's own star labels that a Zenith tag stands in for. */
	public static boolean hides(Entity entity) {
		Starfall it = instance;
		if (it == null || !(entity instanceof TextDisplay) || !it.showsTags()) return false;
		// Asked for every text display on every frame, so each label is only matched once.
		var label = ((TextDisplay) entity).getText();
		Boolean hidden = LABELS.get(label);
		if (hidden == null) {
			String name = Entities.name(entity);
			LABELS.put(label, hidden = LABEL.matcher(name).find() || INSTRUCTION.matcher(name).find());
		}
		return hidden;
	}

	private static final java.util.Map<net.minecraft.network.chat.Component, Boolean> LABELS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

	/** Whether stars are being tagged, so the waypoint leaves its own words off. */
	public static boolean tagging() {
		return instance != null && instance.showsTags();
	}

	private boolean showsTags() {
		return enabled() && tags.on() && Area.inEnd();
	}

	private Tag target() {
		if (stars.isEmpty()) return null;
		var active = book();
		Tag first = stars.getFirst();
		for (Tag tag : stars) {
			if (tag.of == active.chain() && tag.number == active.mined() + 1) return tag;
			if (tag.number < first.number) first = tag;
		}
		return first;
	}

	/** Share the label scan and the selected star with the path renderer. */
	public Vec3 waypoint() {
		Tag next = target();
		return next == null ? null : next.at.add(0, -LABEL_ABOVE, 0);
	}

	/** Where a place in the world is on the screen, or null when it's behind you or out of view. */
	static float[] onScreen(GuiGraphicsExtractor g, Vec3 at) {
		var game = Minecraft.getInstance().gameRenderer;
		var forward = game.getMainCamera().forwardVector();
		Vec3 to = at.subtract(game.getMainCamera().position());
		if (to.x * forward.x() + to.y * forward.y() + to.z * forward.z() <= 0) return null;
		Vec3 screen = game.projectPointToScreen(at);
		if (Math.abs(screen.x) > 1.1 || Math.abs(screen.y) > 1.1) return null;
		return new float[]{(float) ((screen.x + 1) / 2 * g.guiWidth()), (float) ((1 - screen.y) / 2 * g.guiHeight())};
	}

	private void drawTags(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (stars.isEmpty() || mc.player == null || mc.options.hideGui || !showsTags()) return;
		Tag target = target();
		for (Tag tag : stars) {
			float[] at = onScreen(g, tag.at);
			if (at == null) continue;
			float x = at[0], y = at[1];
			double away = mc.player.position().distanceTo(tag.at.add(0, -LABEL_ABOVE, 0));
			boolean next = tag == target;
			StarfallArt.tag(g, mc.font, x, y, tag.number, tag.of, away, next, tagSize.get() / 100f);
		}
	}

	static void fallen(String name) {
		if (instance != null && instance.enabled() && name != null)
			instance.heard(instance.book().fallen(name, System.currentTimeMillis()));
	}

	// The panel.

	@Override
	public String id() {
		return id;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public float defaultX() {
		return .01f;
	}

	@Override
	public float defaultY() {
		return Minecraft.getInstance().getWindow().getGuiScaledWidth() < 520 ? .5f : .38f;
	}

	private boolean showing(StarfallBook now, long time) {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || mc.player == null || !Area.inEnd() || shown.get() == Shown.JOURNAL_ONLY) return false;
		if (shown.get() == Shown.ALWAYS) return true;
		return now.quiet(time) < (now.waiting().isEmpty() ? 60_000 : 180_000) || now.boostLeft(time) > 0 || !stars.isEmpty();
	}

	/** The example the HUD editor shows. */
	public static StarfallBook sample(long now) {
		StarfallBook book = new StarfallBook();
		book.guide("Talos, the Bronze Sentinel", List.of("Drops: Talos Ichor x2-4", "Rare: Talos' Nail (2%)", "Guaranteed within 60 kills", "Kills: 41"));
		book.pin("Talos, the Bronze Sentinel", "Talos' Nail");
		book.line("✦ You read the night sky. A constellation of 7 stars falls around you.", now - 40_000);
		for (int i = 0; i < 3; i++) book.line("✦ The star held 2x Talos Ichor and 9x Stardust.", now - 20_000 + i);
		book.line("✦ DRAGONFALL! The dragon's star shatters over the island: +25 ✯ Magic Find on Starfall drops for 5 minutes.", now - 80_000);
		return book;
	}

	@Override
	public int[] size(boolean sample) {
		long time = System.currentTimeMillis();
		StarfallBook now = book();
		if (!showing(now, time)) {
			if (!sample) return null;
			now = sample(time);
		}
		return StarfallArt.size(now, time, details.on());
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		long time = System.currentTimeMillis();
		StarfallBook now = book();
		if (!showing(now, time)) {
			if (!sample) return;
			now = sample(time);
		}
		StarfallArt.panel(g, Minecraft.getInstance().font, x, y, now, time, details.on());
	}
}
