package dev.zenith.feature.mining;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.feature.Panel;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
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
	private static final Pattern COOLDOWN = Pattern.compile("^Cooldown: ([\\d.]+)s");

	private final BoolSetting fuel = add(new BoolSetting("fuel", "Fuel", "The fuel left in your drill.", true));
	private final BoolSetting ability = add(new BoolSetting("ability", "Ability cooldown", "When the drill's ability is ready again.", true));
	private final BoolSetting alert = add(new BoolSetting("alert", "Ready alert", "A title and a ping when the ability is back.", true));

	private long have = -1, max, readyAt, length = 108_000;
	private boolean holding, told = true;

	public DrillStatus() {
		super("drillStatus", "Drill Status", "Your drill's fuel and ability cooldown.", Category.MINING, true, 0.02f, 0.6f);
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> {
			if (!l.text().startsWith("You used Void Infusion")) return;
			readyAt = System.currentTimeMillis() + length;
			told = false;
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null || !enabled()) return;
			read(mc.player.getMainHandItem());
			if (told || readyAt == 0 || System.currentTimeMillis() < readyAt) return;
			told = true;
			if (!alert.on()) return;
			mc.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1f, 1.2f);
			mc.gui.setTimes(3, 30, 8);
			mc.gui.setSubtitle(Component.literal("§7ability ready"));
			mc.gui.setTitle(Component.literal("§bDRILL"));
		});
	}

	private void read(ItemStack held) {
		String name = Items.name(held).toLowerCase(Locale.ROOT);
		holding = name.contains("drill") && !name.contains("drill motor") && !name.contains("drill engine");
		if (!holding) return;
		var data = held.get(DataComponents.CUSTOM_DATA);
		long stored = data == null ? -1 : data.copyTag().getCompoundOrEmpty("extra").getCompoundOrEmpty("drill").getLongOr("fuel", -1);
		if (stored >= 0) {
			have = stored;
			max = 0;
		} else have = -1;
		var lore = held.get(DataComponents.LORE);
		if (lore == null) return;
		boolean header = false;
		for (Component c : lore.lines()) {
			String line = Text.plain(c).trim();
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
			Matcher cd = COOLDOWN.matcher(line);
			if (cd.find()) length = Math.round(Double.parseDouble(cd.group(1)) * 1000);
		}
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("Fuel", "18,400/20,000", 0xFFFFFFFF), new Row("Ability", "42s", 0xFFFFAA55));
		List<Row> out = new ArrayList<>();
		if (!holding) return out;
		if (fuel.on() && have >= 0) out.add(new Row("Fuel", max > 0 ? String.format(Locale.ROOT, "%,d/%,d", have, max) : String.format(Locale.ROOT, "%,d", have), have * 10 < max ? 0xFFFF5555 : 0xFFFFFFFF));
		if (ability.on()) {
			long left = readyAt - System.currentTimeMillis();
			out.add(left > 0 ? new Row("Ability", time(left), 0xFFFFAA55) : new Row("Ability", "ready", 0xFF55FF55));
		}
		return out;
	}
}
