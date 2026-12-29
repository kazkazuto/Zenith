package dev.zenith.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.mixin.ChatScreenAccess;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.Identifier;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Discord-style emojis in chat. Type ":so" and a list of matching emojis pops up above the chat box, each with a
 * small preview: arrows or the mouse pick one, Tab or Enter puts it in. Typing a whole name (":sob:") turns it into
 * the emoji right there in the box. Whatever you send goes out as ":sob:", which the server turns into the emoji
 * for everyone, so the box can show emojis without the server ever seeing anything it doesn't expect.
 */
public final class Emojis {
	/** Name to emoji, sorted by name. */
	private static final TreeMap<String, String> BY_NAME = new TreeMap<>();
	/** Emoji to the name it's sent as: the first (shortest) name that points to it. */
	private static final Map<String, String> BY_EMOJI = new HashMap<>();

	/** The word being typed when it starts with a colon: ":so". */
	private static final Pattern TYPING = Pattern.compile("(?:^|\\s)(:[a-z0-9_+-]{2,32})$");
	/** A finished name anywhere in the box: ":sob:". */
	private static final Pattern WHOLE = Pattern.compile(":([a-z0-9_+-]{1,32}):");
	private static final int SHOW = 7, ROW = 12, WIDTH = 150;

	private static ChatScreen screen;
	private static List<String> matches = List.of();
	private static int selected;
	/** The word whose list was dismissed with Escape, so it stays closed until the word changes. */
	private static String dismissed;

	private Emojis() {
	}

	public static void init() {
		loadBundled();
		ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
			if (!(s instanceof ChatScreen chat)) return;
			screen = chat;
			matches = List.of();
			EditBox box = input();
			if (box != null) box.addFormatter((text, at) -> EmojiArt.typed(text));
			ScreenEvents.afterTick(s).register(x -> tick());
			ScreenEvents.afterExtract(s).register((x, g, mx, my, delta) -> draw(g, mx, my));
			ScreenKeyboardEvents.allowKeyPress(s).register((x, key) -> !key(key.key()));
			ScreenMouseEvents.allowMouseClick(s).register((x, click) -> !click(click.x(), click.y()));
			ScreenEvents.remove(s).register(x -> {
				if (screen == x) screen = null;
			});
		});
		// Emojis typed or picked are sent as their names, as the server expects.
		ClientSendMessageEvents.MODIFY_CHAT.register(Emojis::toNames);
		ClientSendMessageEvents.MODIFY_COMMAND.register(Emojis::toNames);
		// Last, once everything else has read and changed the line.
		Identifier last = Identifier.fromNamespaceAndPath(Zenith.ID, "emojis");
		ClientReceiveMessageEvents.MODIFY_GAME.addPhaseOrdering(Event.DEFAULT_PHASE, last);
		ClientReceiveMessageEvents.MODIFY_GAME.register(last, (line, overlay) -> overlay ? line : EmojiArt.chat(line));
	}

	public static String lookup(String name) { return BY_NAME.get(name); }

	private static void loadBundled() {
		try (InputStream in = Emojis.class.getResourceAsStream("/assets/zenith/emojis.json")) {
			if (in == null) return;
			JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			add(o);
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read the emoji list", e);
		}
	}

	/** Adds emojis from a JSON object of name to emoji (the bundled list, or the "emojis" part of the shared data). */
	public static void add(JsonObject names) {
		for (Map.Entry<String, JsonElement> e : names.entrySet()) {
			if (!e.getValue().isJsonPrimitive()) continue;
			String name = e.getKey().toLowerCase(Locale.ROOT).replace(":", "");
			String emoji = e.getValue().getAsString();
			if (name.isEmpty() || emoji.isEmpty()) continue;
			BY_NAME.put(name, emoji);
			String had = BY_EMOJI.get(emoji);
			if (had == null || name.length() < had.length()) BY_EMOJI.put(emoji, name);
		}
	}

	public static int count() {
		return BY_NAME.size();
	}

	private static EditBox input() {
		return screen == null ? null : ((ChatScreenAccess) screen).zenith$input();
	}

	/** Each tick: finished names become emojis, and the list follows what's being typed. */
	private static void tick() {
		EditBox box = input();
		if (box == null || !Config.get().emojiEnabled) {
			matches = List.of();
			return;
		}
		convertFinished(box);
		String word = typing(box);
		if (word == null || word.equals(dismissed)) {
			matches = List.of();
			if (word == null) dismissed = null;
			return;
		}
		String prefix = word.substring(1);
		List<String> found = new ArrayList<>();
		// Names that start with what's typed first, then names that merely contain it.
		for (String n : BY_NAME.tailMap(prefix).keySet()) {
			if (!n.startsWith(prefix) || found.size() >= 40) break;
			found.add(n);
		}
		if (found.size() < 40) {
			for (String n : BY_NAME.keySet()) {
				if (found.size() >= 40) break;
				if (!n.startsWith(prefix) && n.contains(prefix)) found.add(n);
			}
		}
		if (!found.equals(matches)) selected = 0;
		matches = found;
	}

	/** ":sob:" already typed in full becomes 😭, keeping the cursor where it was relative to the text. */
	private static void convertFinished(EditBox box) {
		String value = box.getValue();
		if (value.indexOf(':') < 0) return;
		Matcher m = WHOLE.matcher(value);
		StringBuilder out = new StringBuilder();
		int cursor = box.getCursorPosition(), last = 0;
		boolean changed = false;
		while (m.find()) {
			String emoji = BY_NAME.get(m.group(1).toLowerCase(Locale.ROOT));
			if (emoji == null) continue;
			out.append(value, last, m.start()).append(emoji);
			if (cursor >= m.end()) cursor -= m.group().length() - emoji.length();
			last = m.end();
			changed = true;
		}
		if (!changed) return;
		out.append(value.substring(last));
		box.setValue(out.toString());
		box.setCursorPosition(Math.min(cursor, out.length()));
	}

	/** The colon word right before the cursor (":so"), or null. Commands are left alone until their first space. */
	private static String typing(EditBox box) {
		String before = box.getValue().substring(0, Math.min(box.getCursorPosition(), box.getValue().length()));
		if (before.startsWith("/") && !before.contains(" ")) return null;
		Matcher m = TYPING.matcher(before.toLowerCase(Locale.ROOT));
		return m.find() ? m.group(1) : null;
	}

	private static boolean showing() {
		return screen != null && !matches.isEmpty() && Config.get().emojiEnabled;
	}

	/** True when the key was ours (moving through or picking from the list). */
	private static boolean key(int key) {
		if (!showing()) return false;
		switch (key) {
			case GLFW.GLFW_KEY_UP -> selected = Math.floorMod(selected - 1, matches.size());
			case GLFW.GLFW_KEY_DOWN -> selected = Math.floorMod(selected + 1, matches.size());
			case GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> pick(matches.get(selected));
			case GLFW.GLFW_KEY_ESCAPE -> {
				dismissed = typing(input());
				matches = List.of();
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private static boolean click(double mx, double my) {
		if (!showing()) return false;
		int[] at = listBox();
		int first = firstShown();
		for (int i = 0; i < Math.min(SHOW, matches.size() - first); i++) {
			if (Draw.inside(mx, my, at[0], at[1] + 4 + i * ROW, WIDTH, ROW)) {
				pick(matches.get(first + i));
				return true;
			}
		}
		return false;
	}

	/** Swaps the typed ":so" for the chosen emoji. */
	private static void pick(String name) {
		EditBox box = input();
		String word = box == null ? null : typing(box);
		if (word == null) return;
		String value = box.getValue();
		int cursor = Math.min(box.getCursorPosition(), value.length());
		int start = cursor - word.length();
		String emoji = BY_NAME.get(name);
		box.setValue(value.substring(0, start) + emoji + value.substring(cursor));
		box.setCursorPosition(start + emoji.length());
		matches = List.of();
	}

	private static int firstShown() {
		return Math.max(0, Math.min(selected - SHOW / 2, matches.size() - SHOW));
	}

	/** Where the list sits: just above the chat box, under the start of the word being typed. */
	private static int[] listBox() {
		EditBox box = input();
		Font font = Minecraft.getInstance().font;
		int rows = Math.min(SHOW, matches.size());
		int h = rows * ROW + 8;
		int x = box.getX();
		String word = typing(box);
		if (word != null) {
			String before = box.getValue().substring(0, Math.max(0, Math.min(box.getCursorPosition(), box.getValue().length()) - word.length()));
			x += Math.min(font.width(before), Math.max(0, screen.width - WIDTH - 8 - x));
		}
		return new int[]{x, box.getY() - h - 4, h};
	}

	private static void draw(GuiGraphicsExtractor g, int mx, int my) {
		if (!showing()) return;
		Font font = Minecraft.getInstance().font;
		int[] at = listBox();
		int x = at[0], y = at[1], h = at[2];
		Draw.round(g, x, y, WIDTH, h, 5, 0xF00E1016);
		Draw.roundOutline(g, x, y, WIDTH, h, 5, Anim.withAlpha(Theme.accent(x, y), 0.6f));
		int first = firstShown();
		for (int i = 0; i < Math.min(SHOW, matches.size() - first); i++) {
			int index = first + i;
			int ry = y + 4 + i * ROW;
			boolean sel = index == selected;
			boolean hover = Draw.inside(mx, my, x, ry, WIDTH, ROW);
			if (sel || hover) Draw.round(g, x + 2, ry, WIDTH - 4, ROW, 3, sel ? Anim.withAlpha(Theme.accent(x, ry), 0.35f) : 0x22FFFFFF);
			String name = matches.get(index);
			EmojiArt.draw(g, font, BY_NAME.get(name), x + 6, ry + 2);
			Draw.text(g, font, Draw.fit(font, ":" + name + ":", WIDTH - 30), x + 20, ry + 2, sel ? Theme.TEXT : Theme.MUTED);
		}
		if (matches.size() > SHOW) Draw.textRight(g, font, (selected + 1) + "/" + matches.size(), x + WIDTH - 5, y - 10, Theme.FAINT);
	}

	/** Every emoji in a message as its name: "hi 😭" goes out as "hi :sob:". */
	static String toNames(String message) {
		if (message == null || BY_EMOJI.isEmpty()) return message;
		StringBuilder out = new StringBuilder();
		boolean changed = false;
		for (int i = 0; i < message.length(); ) {
			int cp = message.codePointAt(i);
			String ch = new String(Character.toChars(cp));
			String name = cp > 0x2000 ? BY_EMOJI.get(ch) : null;
			if (name != null) {
				out.append(':').append(name).append(':');
				changed = true;
			} else {
				out.append(ch);
			}
			i += Character.charCount(cp);
		}
		return changed ? out.toString() : message;
	}
}
