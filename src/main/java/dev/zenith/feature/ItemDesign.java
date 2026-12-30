package dev.zenith.feature;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.zenith.Config;
import dev.zenith.profile.ItemData;
import dev.zenith.mixin.TooltipAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringDecomposer;
import net.minecraft.world.item.ItemStack;

import org.joml.Vector2i;
import org.joml.Vector2ic;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Item tooltips laid out again from the server's own lore. "Classic" is the plain list Hypixel uses; "Cards" has a
 * header with the item and its rarity, stats joined to their values by dots, and ruled sections. Anything without a
 * rarity (menu buttons and the like) is left as the server sent it.
 */
public final class ItemDesign {
	private ItemDesign() {
	}

	/** One character and how the server styled it. */
	private record Ch(int cp, Style style) {
	}

	private enum Kind {BLANK, DIVIDER, RARITY, TYPE, HEADER, STAT, GEMS, METER, TEXT}

	private record Line(Kind kind, List<Ch> text, List<Ch> value, Component original) {
	}

	private static final Pattern RARITY_LINE = Pattern.compile(
			"^(?:\\S )?(VERY SPECIAL|SPECIAL|SUPREME|DIVINE|MYTHIC|LEGENDARY|EPIC|UNCOMMON|RARE|COMMON)(?: \\S(?= |$))?\\s*([A-Z][A-Z ]*)?$");
	private static final Pattern TYPES = Pattern.compile("(?:DUNGEON )?(?:SWORD|LONGSWORD|BOW|WAND)");
	private static final Pattern STAT = Pattern.compile("^\\s*(?:[^A-Za-z0-9\\s\\-]\\s*)?([A-Z][A-Za-z' ]{1,28}): [+\\-]?[\\d]");
	/** The words the server's badge pictures stand for, from U+F100. */
	private static final String[] BADGES = {"RIGHT CLICK", "MYTHIC", "SWORD", "LEGENDARY", "EPIC", "SNEAK", "SNEAK RIGHT CLICK",
			"DUNGEON SWORD", "OFFHAND KEY", "LEFT CLICK", "UNCOMMON", "RARE", "PASSIVE", "LONGSWORD", "DIVINE", "BOW", "DUNGEON BOW",
			"DUNGEON WAND", "WAND"};

	public static boolean on() {
		return Config.get().itemDesign != Config.ItemDesign.SERVER;
	}

	/** Shows the item's tooltip in the chosen design. False leaves it to the game. */
	public static boolean show(GuiGraphicsExtractor g, Font font, ItemStack stack, List<Component> lines, int mouseX, int mouseY) {
		if (stack.isEmpty() || lines.isEmpty()) return false;
		int badge = RarityMarks.badge(lines.subList(1, lines.size()));
		if (!on()) {
			if (badge == 0) return false;
			// Keep the server text, wrapping, image and placement. Only replace the frame.
			g.setTooltipForNextFrame(font, lines, stack.getTooltipImage(), mouseX, mouseY,
					Identifier.fromNamespaceAndPath("zenith-rarity", Integer.toHexString(badge)));
			return true;
		}
		if (stack.getTooltipImage().isPresent()) return false;
		JsonObject data = ItemData.data(stack);
		JsonObject item = data != null && data.get("item_data") instanceof JsonObject o ? o : null;
		List<Line> body = new ArrayList<>();
		String rarity = "", type = "";
		for (int i = 1; i < lines.size(); i++) {
			// The game's own "Dyed" note says nothing about a server item.
			if (lines.get(i).getString().equals("Dyed")) continue;
			Line line = read(lines.get(i));
			if (line.kind() == Kind.RARITY) {
				Matcher m = RARITY_LINE.matcher(plain(line.text()));
				if (m.matches()) {
					rarity = m.group(1);
					if (m.group(2) != null) type = m.group(2).trim();
				}
			}
			if (line.kind() == Kind.TYPE) type = plain(line.text());
			body.add(line);
		}
		if (rarity.isEmpty()) rarity = string(item, "rarity").toUpperCase(Locale.ROOT).replace('_', ' ');
		if (rarity.isEmpty()) return false;
		if (type.isEmpty()) {
			type = string(item, "item_type").toUpperCase(Locale.ROOT).replace('_', ' ');
			if (type.equals("NONE")) type = "";
		}
		boolean recombobulated = data != null && data.get("item_modifiers") instanceof JsonObject mods && ItemData.recombobulated(mods);
		int rgb = badge != 0 ? badge : color(rarity);
		boolean cards = Config.get().itemDesign == Config.ItemDesign.CARDS;
		List<ClientTooltipComponent> out = cards
				? cards(stack, lines.get(0), body, rarity, type, rgb, recombobulated)
				: classic(lines.get(0), body, rarity, type, rgb, recombobulated);
		// Cards draws its own frame: the style only says which color it is.
		Identifier frame = cards ? Identifier.fromNamespaceAndPath(FRAME, Integer.toHexString(rgb)) : null;
		((TooltipAccess) g).zenith$tooltipNext(font, out, mouseX, mouseY, cards ? ItemDesign::place : DefaultTooltipPositioner.INSTANCE, frame, false);
		return true;
	}

	/** The same, for places that only have the stack. */
	public static boolean show(GuiGraphicsExtractor g, Font font, ItemStack stack, int mouseX, int mouseY) {
		if (stack.isEmpty()) return false;
		return show(g, font, stack, Screen.getTooltipFromItem(Minecraft.getInstance(), stack), mouseX, mouseY);
	}

	// ---- the frame ----

	private static final String FRAME = "zenith-cards";
	/** The top left corner, as x and y steps in from the corner; the other three mirror it. */
	private static final int[][] CORNER = {{0, 0}, {2, 1}, {4, 1}, {1, 2}, {2, 2}, {4, 2}, {5, 2}, {6, 2}, {8, 2}, {1, 4}, {2, 4}, {2, 5}, {2, 6}, {2, 8}};

	/** Where the game would put it, then pulled in far enough for the wider frame to stay on screen. */
	private static Vector2ic place(int screenWidth, int screenHeight, int mouseX, int mouseY, int width, int height) {
		Vector2ic at = DefaultTooltipPositioner.INSTANCE.positionTooltip(screenWidth, screenHeight, mouseX, mouseY, width, height);
		return new Vector2i(Math.max(9, Math.min(at.x(), screenWidth - width - 9)), Math.max(10, Math.min(at.y(), screenHeight - height - 11)));
	}

	/** Draws the Cards frame round the text area. False for any other tooltip. */
	public static boolean frame(GuiGraphicsExtractor g, int x, int y, int width, int height, Identifier style) {
		if (style != null && style.getNamespace().equals("zenith-rarity")) {
			int rgb = Integer.parseInt(style.getPath(), 16);
			int l = x - 4, t = y - 4, r = x + width + 4, b = y + height + 4;
			int edge = argb(rgb, 0xDF);
			g.fill(l, t, r, b, argb(mix(0, rgb, .16f), 0xED));
			g.fill(l, t, r, t + 1, edge);
			g.fill(l, b - 1, r, b, edge);
			g.fill(l, t + 1, l + 1, b - 1, edge);
			g.fill(r - 1, t + 1, r, b - 1, edge);
			return true;
		}
		if (style == null || !style.getNamespace().equals(FRAME)) return false;
		int rgb = Integer.parseInt(style.getPath(), 16);
		int left = x - 7, top = y - 8, right = x + width + 7, bottom = y + height + 9;
		int black = Math.round(Math.clamp(Config.get().cardsBlackOpacity, 0, 100) * 2.55f);
		g.fillGradient(left - 1, top - 1, right + 1, bottom + 1, argb(0x030201, black), argb(mix(0, rgb, 0.25f), 0xF8));
		int line = argb(mix(rgb, 0xC0A080, 0.2f), 0xFF), shade = argb(mix(rgb, 0, 0.72f), 0xC0);
		// A dark edge on both sides of the line, so it stands off whatever is behind.
		for (int in : new int[]{-1, 1}) {
			g.fill(left + in, top + in, right - in, top + in + 1, shade);
			g.fill(left + in, bottom - 1 - in, right - in, bottom - in, shade);
			g.fill(left + in, top + in + 1, left + in + 1, bottom - 1 - in, shade);
			g.fill(right - 1 - in, top + in + 1, right - in, bottom - 1 - in, shade);
		}
		g.fill(left + 2, top, right - 2, top + 1, line);
		g.fill(left + 2, bottom - 1, right - 2, bottom, line);
		g.fill(left, top + 2, left + 1, bottom - 2, line);
		g.fill(right - 1, top + 2, right, bottom - 2, line);
		for (int[] p : CORNER) {
			for (int corner = 0; corner < 4; corner++) {
				int px = (corner & 1) == 0 ? left + p[0] : right - 1 - p[0];
				int py = (corner & 2) == 0 ? top + p[1] : bottom - 1 - p[1];
				g.fill(px, py, px + 1, py + 1, line);
			}
		}
		return true;
	}

	// ---- reading the lore ----

	private static List<Ch> chars(Component c) {
		List<Ch> out = new ArrayList<>();
		StringDecomposer.iterateFormatted(c, Style.EMPTY, (index, style, cp) -> out.add(new Ch(cp, style)));
		return out;
	}

	private static boolean glyph(int cp) {
		return cp >= 0xE000 && cp <= 0xF8FF;
	}

	private static String font(Style s) {
		return s.getFont() instanceof FontDescription.Resource r ? r.id().getPath() : "";
	}

	private static Line read(Component original) {
		List<Ch> all = chars(original);
		boolean meter = false, rule = false;
		// The line as words: rules and spacing glyphs cut it into parts, badge pictures become their words.
		List<List<Ch>> parts = new ArrayList<>();
		List<Ch> part = new ArrayList<>();
		for (Ch ch : all) {
			int cp = ch.cp();
			String f = font(ch.style());
			if (f.equals("tooltip_label") || f.equals("tooltip_value") || cp >= 0xE600 && cp <= 0xE7FF) meter = true;
			// Glyphs in the tooltip font are rules and spacing; in the normal font they are stat icons.
			boolean cut = ch.style().isStrikethrough() && Character.isWhitespace(cp) || glyph(cp) && f.equals("tooltip");
			if (cp >= 0xF100 && cp < 0xF100 + BADGES.length) {
				rule = true;
				flush(parts, part);
				part = new ArrayList<>();
				for (char c : BADGES[cp - 0xF100].toCharArray()) part.add(new Ch(c, ch.style().withFont(FontDescription.DEFAULT)));
				flush(parts, part);
				part = new ArrayList<>();
			} else if (cut) {
				rule = true;
				flush(parts, part);
				part = new ArrayList<>();
			} else if (!ch.style().isObfuscated()) {
				part.add(ch);
			}
		}
		flush(parts, part);
		List<Ch> joined = new ArrayList<>();
		for (List<Ch> p : parts) {
			if (!joined.isEmpty()) joined.add(new Ch(' ', Style.EMPTY));
			joined.addAll(p);
		}
		String text = plain(joined);
		if (RARITY_LINE.matcher(text).matches()) return new Line(Kind.RARITY, joined, null, original);
		// A badge on its own naming what the item is ("SWORD"), on the line under its rarity.
		if (rule && TYPES.matcher(text).matches()) return new Line(Kind.TYPE, joined, null, original);
		if (meter) return new Line(Kind.METER, joined, null, original);
		if (parts.isEmpty()) return new Line(rule ? Kind.DIVIDER : Kind.BLANK, joined, null, original);
		if (rule) {
			List<Ch> rest = new ArrayList<>();
			for (int i = 1; i < parts.size(); i++) rest.addAll(parts.get(i));
			return new Line(Kind.HEADER, parts.get(0), rest, original);
		}
		// Ordinary words keep their spacing.
		List<Ch> words = new ArrayList<>();
		for (Ch ch : all) if (!glyph(ch.cp()) || !font(ch.style()).equals("tooltip")) words.add(ch);
		String s = string(words);
		int colon = s.indexOf(": ");
		if (colon > 0) {
			int at = s.codePointCount(0, colon);
			if (s.startsWith("Gemstones: ") && s.contains("[")) return new Line(Kind.GEMS, words.subList(0, at), words.subList(at + 2, words.size()), original);
			Matcher m = STAT.matcher(s);
			if (m.find() && !m.group(1).equals("Mana Cost") && !m.group(1).equals("Cooldown")) {
				return new Line(Kind.STAT, words.subList(0, at), words.subList(at + 2, words.size()), original);
			}
		}
		return new Line(s.isBlank() ? Kind.BLANK : Kind.TEXT, words, null, original);
	}

	private static void flush(List<List<Ch>> parts, List<Ch> part) {
		int from = 0, to = part.size();
		while (from < to && Character.isWhitespace(part.get(from).cp())) from++;
		while (to > from && Character.isWhitespace(part.get(to - 1).cp())) to--;
		if (to > from) parts.add(new ArrayList<>(part.subList(from, to)));
	}

	private static String string(List<Ch> list) {
		StringBuilder b = new StringBuilder();
		for (Ch c : list) b.appendCodePoint(c.cp());
		return b.toString();
	}

	private static String plain(List<Ch> list) {
		return string(list).replaceAll("\\s+", " ").trim();
	}

	private static MutableComponent component(List<Ch> list) {
		MutableComponent out = Component.empty();
		StringBuilder run = new StringBuilder();
		Style style = Style.EMPTY;
		for (Ch c : list) {
			if (!c.style().equals(style) && !run.isEmpty()) {
				out.append(Component.literal(run.toString()).setStyle(style));
				run.setLength(0);
			}
			style = c.style();
			run.appendCodePoint(c.cp());
		}
		if (!run.isEmpty()) out.append(Component.literal(run.toString()).setStyle(style));
		return out;
	}

	private static String string(JsonObject o, String key) {
		return o != null && o.get(key) instanceof JsonPrimitive p ? p.getAsString() : "";
	}

	private static int color(String rarity) {
		return switch (rarity) {
			case "UNCOMMON" -> 0x55FF55;
			case "RARE" -> 0x5555FF;
			case "EPIC" -> 0xAA00AA;
			case "LEGENDARY" -> 0xFFAA00;
			case "MYTHIC" -> 0xFF55FF;
			case "DIVINE" -> 0x55FFFF;
			case "SPECIAL", "VERY SPECIAL" -> 0xFF5555;
			case "SUPREME" -> 0xAA0000;
			default -> 0xFFFFFF;
		};
	}

	private static int colorOf(List<Ch> list, int fallback) {
		for (Ch c : list) if (!Character.isWhitespace(c.cp()) && c.style().getColor() != null) return c.style().getColor().getValue() & 0xFFFFFF;
		return fallback;
	}

	// ---- classic ----

	public static Component recombLabel() {
		return Component.literal("✦ RECOMBOBULATED").setStyle(Style.EMPTY.withBold(true).withColor(0xFFDA65));
	}

	private static List<ClientTooltipComponent> classic(Component name, List<Line> body, String rarity, String type, int rgb, boolean recombobulated) {
		List<Component> out = new ArrayList<>();
		out.add(name);
		if (recombobulated) out.add(recombLabel());
		boolean marked = false;
		Component bottom = rarityLine(rarity, type, rgb, recombobulated);
		for (Line l : body) {
			switch (l.kind()) {
				case BLANK, DIVIDER -> blank(out);
				case TYPE -> {
				}
				case RARITY -> {
					if (!marked) out.add(bottom);
					marked = true;
				}
				case HEADER -> {
					String tag = plain(l.value());
					MutableComponent head = Component.empty().withStyle(Style.EMPTY.withColor(0xFFAA00));
					if (tag.contains("CLICK") || tag.contains("SNEAK") || tag.contains("KEY")) head.append("Ability: ");
					head.append(component(l.text()));
					if (!tag.isEmpty()) head.append(Component.literal(" " + tag).withStyle(Style.EMPTY.withColor(0xFFFF55).withBold(true)));
					out.add(head);
				}
				case STAT -> {
					List<Ch> label = l.text();
					int from = 0;
					while (from < label.size() && !Character.isLetter(label.get(from).cp())) from++;
					out.add(component(label.subList(from, label.size())).append(Component.literal(": ").withStyle(Style.EMPTY.withColor(0xAAAAAA))).append(component(l.value())));
				}
				case GEMS -> out.add(component(l.text()).append(": ").append(component(l.value())));
				case METER -> {
					if (!l.text().isEmpty()) {
						List<Ch> flat = new ArrayList<>();
						for (Ch c : l.text()) flat.add(new Ch(c.cp(), c.style().withFont(FontDescription.DEFAULT)));
						out.add(component(flat));
					}
				}
				case TEXT -> out.add(component(l.text()));
			}
		}
		while (out.size() > 1 && out.get(out.size() - 1).getString().isEmpty()) out.remove(out.size() - 1);
		List<ClientTooltipComponent> parts = new ArrayList<>();
		for (Component c : out) parts.add(ClientTooltipComponent.create(c.getVisualOrderText()));
		return parts;
	}

	private static void blank(List<Component> out) {
		if (out.size() > 1 && !out.get(out.size() - 1).getString().isEmpty()) out.add(Component.empty());
	}

	private static Component rarityLine(String rarity, String type, int rgb, boolean recombobulated) {
		Style bold = Style.EMPTY.withColor(rgb).withBold(true);
		MutableComponent out = Component.empty().setStyle(bold);
		if (recombobulated) out.append(Component.literal("a").setStyle(bold.withObfuscated(true))).append(" ");
		out.append(type.isEmpty() ? rarity : rarity + " " + type);
		if (recombobulated) out.append(" ").append(Component.literal("a").setStyle(bold.withObfuscated(true)));
		return out;
	}

	// ---- cards ----

	private static List<ClientTooltipComponent> cards(ItemStack stack, Component name, List<Line> body, String rarity, String type, int rgb, boolean recombobulated) {
		List<ClientTooltipComponent> out = new ArrayList<>();
		boolean stats = body.stream().anyMatch(l -> l.kind() == Kind.STAT);
		out.add(new Header(stack, name, rarity, type, rgb, recombobulated, stats ? 200 : 0));
		// Blank lines are held back so that rules don't sit next to empty space.
		boolean gap = false, inStats = false, last = false;
		for (Line l : body) {
			if (l.kind() == Kind.RARITY || l.kind() == Kind.TYPE) continue;
			if (l.kind() == Kind.BLANK) {
				gap = true;
				continue;
			}
			if (l.kind() == Kind.DIVIDER) {
				gap = true;
				continue;
			}
			boolean stat = l.kind() == Kind.STAT || l.kind() == Kind.GEMS;
			if (inStats && !stat) {
				out.add(new Divider(rgb));
				gap = false;
			} else if (gap && out.size() > 1) {
				out.add(new Space(4));
			}
			gap = false;
			inStats = stat;
			switch (l.kind()) {
				case STAT -> out.add(new Stat(component(l.text()), component(l.value()), colorOf(l.value(), 0xAAAAAA)));
				case GEMS -> out.add(new Gems(component(l.text()).append(":"), l.value()));
				case HEADER -> out.add(new Section(component(l.text()), plain(l.value()), colorOf(l.value(), 0xFFFF55), colorOf(l.text(), 0xFFAA00)));
				case METER -> out.add(ClientTooltipComponent.create(l.original().getVisualOrderText()));
				default -> out.add(ClientTooltipComponent.create(component(l.text()).getVisualOrderText()));
			}
		}
		return out;
	}

	private static int argb(int rgb, int a) {
		return a << 24 | rgb & 0xFFFFFF;
	}

	private static int mix(int rgb, int with, float t) {
		int r = (int) ((rgb >> 16 & 255) * (1 - t) + (with >> 16 & 255) * t);
		int gr = (int) ((rgb >> 8 & 255) * (1 - t) + (with >> 8 & 255) * t);
		int b = (int) ((rgb & 255) * (1 - t) + (with & 255) * t);
		return r << 16 | gr << 8 | b;
	}

	/** A box with its corners cut: a fill and a one pixel edge. */
	private static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge, int fill) {
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
		g.fill(x + 1, y, x + w - 1, y + 1, edge);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, edge);
		g.fill(x, y + 1, x + 1, y + h - 1, edge);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, edge);
	}

	private record Header(ItemStack stack, Component name, String rarity, String type, int rgb, boolean recombobulated, int least) implements ClientTooltipComponent {
		private static final Component RECOMB = recombLabel();

		private int labelWidth() {
			return Pill.width(rarity) + (type.isEmpty() ? 0 : 3 + Pill.width(type));
		}

		@Override
		public int getHeight(Font font) {
			return recombobulated ? 44 : 30;
		}

		@Override
		public int getWidth(Font font) {
			int pills = Math.max(labelWidth(), recombobulated ? font.width(RECOMB) + 8 : 0);
			return Math.max(least, 31 + Math.max(font.width(name), pills));
		}

		@Override
		public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
			box(g, x, y, 26, 26, argb(rgb, 0xFF), argb(mix(rgb, 0, 0.6f), 0xD0));
			g.item(stack, x + 5, y + 5);
			g.text(font, name, x + 31, y + 3, 0xFFFFFFFF, true);
			Pill.draw(g, x + 31, y + 15, rarity, rgb);
			if (!type.isEmpty()) Pill.draw(g, x + 34 + Pill.width(rarity), y + 15, type, 0xAAAAAA);
			if (recombobulated) {
				g.fill(x, y+28, x+w, y+41, 0x683D2604);
				g.fill(x, y+28, x+2, y+41, 0xFFFFCC47);
				g.text(font, RECOMB, x+6, y+30, -1, true);
			}
		}
	}

	private record Stat(Component label, Component value, int rgb) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font font) {
			return 11;
		}

		@Override
		public int getWidth(Font font) {
			return font.width(label) + font.width(value) + 24;
		}

		@Override
		public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
			g.text(font, label, x, y + 1, 0xFFAAAAAA, true);
			int at = x + w - font.width(value);
			for (int dot = x + font.width(label) + 4; dot < at - 3; dot += 3) g.fill(dot, y + 8, dot + 1, y + 9, argb(rgb, 0x70));
			g.text(font, value, at, y + 1, 0xFFFFFFFF, true);
		}
	}

	private record Gems(Component label, List<Ch> slots) implements ClientTooltipComponent {
		private List<List<Ch>> gems() {
			List<List<Ch>> out = new ArrayList<>();
			int open = -1;
			for (int i = 0; i < slots.size(); i++) {
				if (slots.get(i).cp() == '[') open = i;
				else if (slots.get(i).cp() == ']' && open >= 0) {
					out.add(slots.subList(open + 1, i));
					open = -1;
				}
			}
			return out;
		}

		@Override
		public int getHeight(Font font) {
			return 14;
		}

		@Override
		public int getWidth(Font font) {
			return font.width(label) + 4 + gems().size() * 15;
		}

		@Override
		public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
			g.text(font, label, x, y + 3, 0xFFAAAAAA, true);
			int at = x + font.width(label) + 4;
			for (List<Ch> gem : gems()) {
				int rgb = colorOf(gem, 0x555555);
				box(g, at, y + 1, 12, 12, argb(rgb, 0xFF), argb(mix(rgb, 0, 0.7f), 0xC0));
				Component mark = component(gem);
				g.text(font, mark, at + (12 - font.width(mark) + 1) / 2, y + 3, 0xFFFFFFFF, false);
				at += 15;
			}
		}
	}

	private record Section(Component title, String tag, int tagColor, int rgb) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font font) {
			return 12;
		}

		@Override
		public int getWidth(Font font) {
			return font.width(title) + (tag.isEmpty() ? 0 : 5 + Pill.width(tag)) + 14;
		}

		@Override
		public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
			g.text(font, title, x, y + 2, 0xFFFFAA00, true);
			int at = x + font.width(title) + 5;
			if (!tag.isEmpty()) {
				Pill.draw(g, at, y + 1, tag, tagColor);
				at += Pill.width(tag) + 4;
			}
			if (at < x + w) g.fill(at, y + 5, x + w, y + 6, argb(rgb, 0x55));
		}
	}

	private record Divider(int rgb) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font font) {
			return 11;
		}

		@Override
		public int getWidth(Font font) {
			return 20;
		}

		@Override
		public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
			int middle = x + w / 2;
			g.fill(x, y + 5, middle - 4, y + 6, argb(rgb, 0x90));
			g.fill(middle + 5, y + 5, x + w, y + 6, argb(rgb, 0x90));
			for (int i = -2; i <= 2; i++) g.fill(middle - 2 + Math.abs(i), y + 5 + i, middle + 3 - Math.abs(i), y + 6 + i, argb(rgb, 0xFF));
		}
	}

	private record Space(int height) implements ClientTooltipComponent {
		@Override
		public int getHeight(Font font) {
			return height;
		}

		@Override
		public int getWidth(Font font) {
			return 0;
		}
	}

	/** The small labels, in five pixel capitals of their own so they stay sharp. */
	private static final class Pill {
		private static final String[] FONT = {
				".##.#..##..######..##..#", "###.#..####.#..##..####.", ".####...#...#....###", "###.#..##..##..##..####.", "#####...###.#...####",
				"#####...###.#...#...", ".####...#.###..#.###", "#..##..######..##..#", "###.#..#..#.###", "..##...#...##..#.##.",
				"#..##.#.##..#.#.#..#", "#...#...#...#...####", "#...###.###.#.##...##...#", "#..###.###.##.###..#", ".##.#..##..##..#.##.",
				"###.#..####.#...#...", ".##.#..##..##.#..#.#", "###.#..####.#.#.#..#", ".####....##....####.", "###.#..#..#..#.",
				"#..##..##..##..#.##.", "#..##..##..##.#..#..", "#...##...##.#.###.###...#", "#..##..#.##.#..##..#", "#.##.#.#..#..#.",
				"####...#.##.#...####"};

		private static int glyphWidth(char c) {
			return c >= 'A' && c <= 'Z' ? FONT[c - 'A'].length() / 5 : 3;
		}

		static int width(String text) {
			int w = 5;
			for (char c : text.toCharArray()) w += glyphWidth(c) + 1;
			return w;
		}

		static void draw(GuiGraphicsExtractor g, int x, int y, String text, int rgb) {
			box(g, x, y, width(text), 9, argb(rgb, 0xFF), argb(mix(rgb, 0, 0.65f), 0xD0));
			int at = x + 3, color = argb(mix(rgb, 0xFFFFFF, 0.55f), 0xFF);
			for (char c : text.toCharArray()) {
				int w = glyphWidth(c);
				if (c >= 'A' && c <= 'Z') {
					String bits = FONT[c - 'A'];
					for (int i = 0; i < bits.length(); i++) if (bits.charAt(i) == '#') g.fill(at + i % w, y + 2 + i / w, at + i % w + 1, y + 3 + i / w, color);
				}
				at += w + 1;
			}
		}
	}
}
