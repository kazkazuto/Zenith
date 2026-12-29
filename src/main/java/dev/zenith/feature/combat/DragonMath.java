package dev.zenith.feature.combat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Works out the Golden Dragon's sum and shows the answer. Nothing is sent for you. */
public final class DragonMath extends Feature {
	// From the very start of the line: a player pasting the dragon's words has their own name in front.
	private static final Pattern QUESTION = Pattern.compile("^\\s*\\[BOSS] Golden Dragon: .*?Find the answer to\\s*(-?[\\d.]+)\\s*([-+*/x×÷])\\s*(-?[\\d.]+)\\s*\\?", Pattern.CASE_INSENSITIVE);

	private final BoolSetting clipboard = add(new BoolSetting("clipboard", "Copy the answer", "Also puts the answer on your clipboard, ready to paste.", true));
	private final BoolSetting popup = add(new BoolSetting("popup", "Big answer", "Also shows the answer in the middle of the screen.", true));

	public DragonMath() {
		super("dragonMath", "Golden Dragon Math", "Answers the Golden Dragon's math question.", Category.COMBAT, true);
	}

	/** The answer to the dragon's own question, or null for any other line. */
	static String answer(String line) {
		Matcher m = QUESTION.matcher(line);
		if (!m.find()) return null;
		try {
			BigDecimal a = new BigDecimal(m.group(1)), b = new BigDecimal(m.group(3));
			BigDecimal r = switch (m.group(2)) {
				case "+" -> a.add(b);
				case "-" -> a.subtract(b);
				case "*", "x", "X", "×" -> a.multiply(b);
				default -> a.divide(b, MathContext.DECIMAL64);
			};
			return r.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
		} catch (ArithmeticException | NumberFormatException e) {
			return null;
		}
	}

	@Override
	public void init() {
		Chat.listen(l -> {
			if (!enabled()) return;
			String answer = answer(l.text());
			if (answer == null) return;
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> {
				if (mc.player == null) return;
				if (clipboard.on()) mc.keyboardHandler.setClipboard(answer);
				mc.player.sendSystemMessage(Component.literal("§d» §fAnswer: §a" + answer));
				if (!popup.on()) return;
				mc.gui.setTimes(2, 60, 8);
				mc.gui.setSubtitle(Component.literal("§7the answer"));
				mc.gui.setTitle(Component.literal("§a" + answer));
			});
		});
	}
}
