package dev.zenith.feature.mining;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Text;
import dev.zenith.feature.Panel;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The drill in your hand: its fuel, and when its ability is ready again. */
public final class DrillStatus extends Panel {
	private static final Pattern FUEL = Pattern.compile("(?i)fuel\\s*:\\s*([0-9,]+)\\s*/\\s*([0-9,]+)");
	private static final Pattern FUEL_HEADER = Pattern.compile("(?i)^(?:drill\\s+)?fuel\\s*:?$");
	private static final Pattern VALUES = Pattern.compile("^([0-9,]+)\\s*/\\s*([0-9,]+)");
	private static final Pattern CAPACITY = Pattern.compile("([0-9][0-9,]*) Fuel Capacity");
	private static final Pattern HEADER = Pattern.compile("(?i)^(?:(?:pickaxe |drill )?ability:\\s*)?(.+?)\\s*(?:\\(?right click\\)?|\\[right click\\])$");
	private static final Pattern DECORATION = Pattern.compile("dragsim:tooltip(?:_label|_value)?\\]|[\\uE000-\\uF8FF]");

	private final BoolSetting fuel = add(new BoolSetting("fuel", "Fuel", "The fuel left in your drill.", true));
	private final BoolSetting ability = add(new BoolSetting("ability", "Ability cooldown", "When the drill's ability is ready again.", true));
	private final BoolSetting alert = add(new BoolSetting("alert", "Ready alert", "A title and a ping when the ability is back.", true));

	private long have = -1, max, length;
	private boolean holding;
	private String toolAbility = "";
	private DrillAbility timer = new DrillAbility();
	private ItemStack previous;
	private Object previousLore, previousData;
	private Component previousName;

	public DrillStatus() {
		super("drillStatus", "Drill Status", "Your drill's fuel and ability cooldown.", Category.MINING, true, 0.02f, 0.6f);
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return;
			read(mc.player.getMainHandItem());
			timer.chat(l.text(), System.currentTimeMillis(), holding, toolAbility, length);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			timer = new DrillAbility();
			previous = null;
			previousLore = previousData = previousName = null;
			holding = false;
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null || !enabled()) return;
			read(mc.player.getMainHandItem());
			if (!timer.takeAlert(System.currentTimeMillis())) return;
			if (!alert.on()) return;
			mc.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1f, 1.2f);
			mc.gui.setTimes(3, 30, 8);
			mc.gui.setSubtitle(Component.literal("§7ability ready"));
			mc.gui.setTitle(Component.literal("§bDRILL"));
		});
	}

	private void read(ItemStack held) {
		var lore = held.get(DataComponents.LORE);
		var data = held.get(DataComponents.CUSTOM_DATA);
		var hover = held.getHoverName();
		if (previous == held && previousLore == lore && previousData == data && previousName == hover) return;
		previous = held;
		previousLore = lore;
		previousData = data;
		previousName = hover;
		toolAbility = "";
		length = 0;
		String name = Text.plain(hover).toLowerCase(Locale.ROOT);
		boolean drill = name.contains("drill") && !name.contains("drill motor") && !name.contains("drill engine");
		holding = drill;
		if (!drill && !held.is(ItemTags.PICKAXES) && !name.contains("pickaxe") && !name.contains("gauntlet")) return;
		long stored = data == null ? -1 : data.copyTag().getCompoundOrEmpty("extra").getCompoundOrEmpty("drill").getLongOr("fuel", -1);
		if (stored >= 0) {
			have = stored;
			max = 0;
		} else have = -1;
		if (lore == null) return;
		String headerName = "";
		boolean header = false;
		for (Component c : lore.lines()) {
			String line = DECORATION.matcher(Text.plain(c)).replaceAll("").strip();
			Matcher abilityHeader = HEADER.matcher(line);
			if (abilityHeader.matches()) headerName = abilityHeader.group(1).strip();
			else if (line.startsWith("Ability: ")) headerName = line.substring(9).strip();
			else if (line.startsWith("Pickaxe Ability: ")) headerName = line.substring(17).strip();
			Matcher m = FUEL.matcher(line);
			boolean found = m.find();
			if (!found && header) {
				m = VALUES.matcher(line);
				found = m.find();
			}
			header = FUEL_HEADER.matcher(line).matches();
			if (found) {
				have = Long.parseLong(m.group(1).replace(",", ""));
				max = Long.parseLong(m.group(2).replace(",", ""));
			}
			Matcher size = CAPACITY.matcher(line);
			if (stored >= 0 && size.find()) max = Long.parseLong(size.group(1).replace(",", ""));
			long cd = DrillAbility.loreCooldown(line);
			if (cd > 0 && !headerName.equalsIgnoreCase("Refuel") && !headerName.endsWith("SNEAK")) {
				length = cd;
				toolAbility = headerName;
			}
		}
		// Mining gauntlets and pickaxes can share the selected drill ability.
		holding = drill || length > 0 && (!toolAbility.isEmpty() || have >= 0);
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("Fuel", "18,400/20,000", 0xFFFFFFFF), new Row("Ability", "42s", 0xFFFFAA55));
		List<Row> out = new ArrayList<>();
		if (!holding) return out;
		if (fuel.on() && have >= 0) out.add(new Row("Fuel", max > 0 ? String.format(Locale.ROOT, "%,d/%,d", have, max) : String.format(Locale.ROOT, "%,d", have), have * 10 < max ? 0xFFFF5555 : 0xFFFFFFFF));
		if (ability.on()) {
			long left = timer.left(System.currentTimeMillis());
			out.add(left > 0 ? new Row("Ability", (timer.estimated() ? "~" : "") + time(left), 0xFFFFAA55) : new Row("Ability", "ready", 0xFF55FF55));
		}
		return out;
	}
}
