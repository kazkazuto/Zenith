package dev.zenith.feature.mining;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.feature.Panel;
import dev.zenith.feature.mining.PowderBook.Dust;
import dev.zenith.feature.mining.PowderBook.Stone;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Ender, Void and Rift Powder: what you've earned and how fast. */
public final class PowderTracker extends Panel {
	public enum Period {SESSION, LIFETIME}

	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("powder.json");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Pattern TOLD = Pattern.compile("(?i)^(?:Rift Powder Chest ·|WORMHOLE RUN •|Escape bonus:)?\\s*(\\+[\\d,]+ (?:Ender|Void|Rift) Powder\\b.*)$");
	private static final Pattern AMOUNT = Pattern.compile("(?i)\\+([\\d,]{1,15}) (Ender|Void|Rift) Powder");
	private static final Pattern TOTAL = Pattern.compile("(?i)^(Ender|Void) Powder\\D{1,4}([\\d,]{1,15})$");
	private static final Pattern BUFF = Pattern.compile("(?i)^\\(\\+(\\d{1,4})% more powder\\)$");
	private static final Pattern INFUSED = Pattern.compile("^You used Void Infusion!(?:.*?\\bfor (\\d{1,4})s)?");
	/** Still mining for a while after the last swing; and a powder still being earned after its last gain, as chests come minutes apart. */
	private static final long PAUSE = 30_000, SINCE_GAIN = 180_000, SOONEST_RATE = 60_000;

	private final ChoiceSetting<Period> period = add(new ChoiceSetting<>("period", "Totals", "This session's powder, or everything since Zenith began counting.", Period.SESSION));
	private final BoolSetting rates = add(new BoolSetting("rates", "Per hour", "How much of each you earn an hour, counting only time spent mining.", true));
	private final BoolSetting mining = add(new BoolSetting("mining", "Only while mining", "Puts the panel away a minute after you stop.", true));

	private PowderBook book = new PowderBook().ready();
	private final Map<Dust, Long> gained = new EnumMap<>(Dust.class), active = new EnumMap<>(Dust.class);
	private long lastActive, lastTick, infusedUntil;
	private boolean dirty;
	private int ticks;
	// Counting blocks: the ones near where you mine, as they were a tick ago.
	private final Map<BlockPos, Stone> standing = new HashMap<>();
	private Object world;
	private BlockPos target;
	private long swung;

	public PowderTracker() {
		super("powderTracker", "Powder Tracker", "The Ender, Void and Rift Powder you've earned, and how much an hour. Rift Powder is exact. Ender and Void are counted from the blocks you mine, and corrected each time you open Heart of the Dragon. From Eclipse by StylerWKeys.", Category.MINING, true, .005f, .25f);
		add(new ActionSetting("reset", "Reset session", "Starts this session's powder and rates over. Lifetime stays.", "Reset", this::restart));
	}

	void restart() {
		book.restart();
		active.clear();
		gained.clear();
	}

	@Override
	public void init() {
		super.init();
		load();
		Chat.listen(l -> line(l.text().strip(), System.currentTimeMillis()));
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> save());
	}

	void line(String line, long now) {
		Matcher told = TOLD.matcher(line);
		if (told.matches()) {
			for (Matcher m = AMOUNT.matcher(told.group(1)); m.find(); ) gain(Dust.valueOf(m.group(2).toUpperCase(Locale.ROOT)), number(m.group(1)), now);
			return;
		}
		Matcher infused = INFUSED.matcher(line);
		if (infused.find()) infusedUntil = now + (infused.group(1) == null ? 30 : Long.parseLong(infused.group(1))) * 1000;
		else if (line.startsWith("Your Void Infusion has worn off")) infusedUntil = 0;
	}

	private void gain(Dust dust, long amount, long now) {
		book.told(dust, amount);
		gained.put(dust, now);
		lastActive = now;
		dirty = true;
	}

	private static long number(String digits) {
		String plain = digits.replace(",", "");
		return plain.isEmpty() ? 0 : Long.parseLong(plain);
	}

	private void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !enabled()) return;
		long now = System.currentTimeMillis(), passed = Math.clamp(now - lastTick, 0, 1000);
		lastTick = now;
		for (Stone s : broken(mc, now)) {
			book.mined(s, s.dust == Dust.VOID && now < infusedUntil ? 2 : 1);
			gained.put(s.dust, now);
			lastActive = now;
			dirty = true;
		}
		count(passed, now);
		if (++ticks % 10 == 0 && mc.screen instanceof AbstractContainerScreen<?> menu && Text.plain(menu.getTitle()).contains("Heart of the Dragon")) {
			for (Slot slot : menu.getMenu().slots) {
				if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
				var lore = slot.getItem().get(DataComponents.LORE);
				if (lore != null) menu(lore.lines().stream().map(Text::plain).map(String::strip).toList());
			}
		}
		if (dirty && ticks % 1200 == 0) save();
	}

	void count(long passed, long now) {
		if (now - lastActive < PAUSE) gained.forEach((dust, at) -> {
			if (now - at < SINCE_GAIN) active.merge(dust, passed, Long::sum);
		});
	}

	/** One item of the Heart of the Dragon menu. */
	void menu(List<String> lore) {
		Dust last = null;
		for (String line : lore) {
			Matcher total = TOTAL.matcher(line), buff = BUFF.matcher(line);
			if (total.matches()) dirty |= book.look(last = Dust.valueOf(total.group(1).toUpperCase(Locale.ROOT)), number(total.group(2)));
			else if (last != null && buff.matches()) book.buff(last, Integer.parseInt(buff.group(1)));
		}
	}

	PowderBook book() {
		return book;
	}

	/** Powder blocks that went since the last tick, around the one being mined: Mining Spread takes several. */
	private List<Stone> broken(Minecraft mc, long now) {
		if (world != mc.level) {
			world = mc.level;
			target = null;
			standing.clear();
		}
		boolean tool = mc.screen == null && tool(mc);
		BlockPos aimed = tool && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos().immutable() : null;
		if (tool && mc.options.keyAttack.isDown()) {
			swung = now;
			if (aimed != null) lastActive = now;
		}
		boolean mining = now - swung < 600;
		List<Stone> gone = new ArrayList<>();
		if (mining) standing.forEach((pos, stone) -> {
			if (Stone.of(mc.level.getBlockState(pos)) == null) gone.add(stone);
		});
		standing.clear();
		// That many at once is the mine being filled in or the chunk going.
		if (gone.size() > 40) gone.clear();
		// Noted while only aiming too: a fast drill breaks the first block the moment you swing.
		if (aimed != null) target = aimed;
		if (target != null && (aimed != null || mining)) for (BlockPos pos : BlockPos.betweenClosed(target.offset(-5, -5, -5), target.offset(5, 5, 5))) {
			if (pos.distManhattan(target) > 7) continue;
			Stone stone = Stone.of(mc.level.getBlockState(pos));
			if (stone != null) standing.put(pos.immutable(), stone);
		}
		return gone;
	}

	private static boolean tool(Minecraft mc) {
		var held = mc.player.getMainHandItem();
		String name = Items.name(held).toLowerCase(Locale.ROOT);
		return held.is(ItemTags.PICKAXES) || name.contains("drill") || name.contains("pickaxe");
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(row(Dust.ENDER, "84k", "336k"), row(Dust.VOID, "2.1M", "8.2M"), row(Dust.RIFT, "315k", "1.2M"));
		if (mining.on() && System.currentTimeMillis() - lastActive > 60_000) return List.of();
		List<Row> out = new ArrayList<>();
		for (Dust d : Dust.values()) {
			long total = period.get() == Period.SESSION ? book.session(d) : book.lifetime(d), time = active.getOrDefault(d, 0L);
			if (total <= 0) continue;
			out.add(row(d, Text.compact(total), time < SOONEST_RATE ? "…" : Text.compact(book.session(d) * 3_600_000d / time)));
		}
		return out;
	}

	private Row row(Dust dust, String total, String hourly) {
		int color = switch (dust) {
			case ENDER -> 0xFF7FE8D0;
			case VOID -> 0xFFD58CFF;
			case RIFT -> 0xFF6FD6FF;
		};
		return new Row(dust.label, total + (rates.on() ? "  §7" + hourly + "/h" : ""), color);
	}

	private void load() {
		try {
			if (!Files.exists(FILE)) return;
			PowderBook read = GSON.fromJson(Files.readString(FILE), PowderBook.class);
			if (read != null) book = read.ready();
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read the powder totals", e);
		}
	}

	private void save() {
		if (!dirty) return;
		dirty = false;
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, GSON.toJson(book));
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save the powder totals", e);
		}
	}
}
