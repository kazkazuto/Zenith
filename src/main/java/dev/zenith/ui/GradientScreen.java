package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.core.DragSimOnly;
import dev.zenith.core.ServerCommand;
import dev.zenith.core.Text;
import dev.zenith.feature.Status;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The server still handles /gradient and permissions. Only replace its populated editor. */
public final class GradientScreen extends Screen {
	private static final Pattern HEX = Pattern.compile("(?i)^(Start|End)\\s*:\\s*#?([\\da-f]{6})$");
	private record Pair(int start, int end) {
		String colors() { return ColorPicker.hex(start) + " " + ColorPicker.hex(end); }
		static Pair read(String s) {
			if (s == null || !s.matches("(?i)#[a-f0-9]{6} #[a-f0-9]{6}")) return null;
			return new Pair(Integer.parseInt(s.substring(1, 7), 16), Integer.parseInt(s.substring(9), 16));
		}
	}
	private record Hit(int x, int y, int w, int h, Runnable run) {}
	private final List<Hit> hits = new ArrayList<>();
	private final String label;
	private final Pair original;
	private Pair draft;
	private int mx, my, confirm = -1;
	private ColorPicker picker;
	private boolean animated;
	private String tip;

	private static GradientScreen pending;
	private static int wait;
	private int closedId = -1;
	private java.util.UUID owner;

	private static String cacheKey(Minecraft mc) {
		var server = mc.getCurrentServer();
		return mc.player.getUUID()+"@"+(server == null ? "local" : server.ip.toLowerCase(java.util.Locale.ROOT));
	}

	private void remember(Minecraft mc, Pair colors) {
		Config.get().currentGradients.put(cacheKey(mc), label+"\n"+(colors == null ? "-" : colors.colors()));
		Config.save();
	}

	public static boolean closing(int id) {
		return Minecraft.getInstance().screen instanceof GradientScreen editor && editor.closedId == id;
	}

	public static void initMenu() {
		ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
			Minecraft mc = Minecraft.getInstance();
			if (DragSimOnly.hidden() || mc.player == null || !command.strip().equalsIgnoreCase("gradient")) return true;
			String saved = Config.get().currentGradients.get(cacheKey(mc));
			if (saved == null) return true;
			String[] parts = saved.split("\n", 2);
			if (parts.length != 2 || parts[0].isBlank()) return true;
			Pair colors = Pair.read(parts[1]);
			if (colors == null && !parts[1].equals("-")) return true;
			// Wait for the chat screen (or inventory shortcut) to finish closing.
			pending = new GradientScreen(parts[0], colors);
			pending.owner = mc.player.getUUID();
			wait = 0;
			return false;
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (pending != null) {
				if (mc.player == null || !mc.player.getUUID().equals(pending.owner) || DragSimOnly.hidden()) pending = null;
				else if (mc.screen == null && mc.player.containerMenu == mc.player.inventoryMenu) {
					if (wait-- > 0) return;
					var editor = pending;
					pending = null;
					mc.setScreen(editor);
					return;
				} else pending = null;
			}
			if (!(mc.screen instanceof AbstractContainerScreen<?> screen) || !(screen.getMenu() instanceof ChestMenu chest)
					|| chest.getRowCount() != 6 || !Text.plain(screen.getTitle()).equalsIgnoreCase("Gradient")
					|| DragSimOnly.hidden() || mc.player == null || mc.player.containerMenu != chest || !chest.getCarried().isEmpty()) return;
			var editor = fromTag(chest.getSlot(4).getItem());
			if (editor != null) {
				editor.remember(mc, editor.original);
				editor.closedId = chest.containerId;
				editor.owner = mc.player.getUUID();
				mc.player.closeContainer();
				pending = editor;
				wait = 3;
			}
		});
	}

	public static GradientScreen fromTag(ItemStack stack) {
		var lore = stack.get(DataComponents.LORE);
		if (!stack.is(Items.NAME_TAG) || lore == null) return null;
		int start = -1, end = -1;
		boolean unset = false;
		for (var line : lore.lines()) {
			String text = Text.plain(line);
			var m = HEX.matcher(text);
			if (m.matches()) {
				int rgb = Integer.parseInt(m.group(2), 16);
				if (m.group(1).equalsIgnoreCase("Start")) start = rgb;
				else end = rgb;
			}
			if (text.matches("(?i)(?:no gradient(?: set)?[.!]?|start: (?:none|not set|default))")) unset = true;
		}
		if (start >= 0 && end >= 0) return new GradientScreen(Text.plain(stack.getHoverName()), new Pair(start, end));
		return unset && start < 0 && end < 0 ? new GradientScreen(Text.plain(stack.getHoverName()), null) : null;
	}

	private GradientScreen(String label, Pair current) {
		super(Component.literal("Gradient"));
		this.label = label;
		var config = Config.get();
		animated = config.gradientPreviewAnimated == null ? config.gradientNames : config.gradientPreviewAnimated;
		original = current;
		draft = current == null ? new Pair(0x68DCFF, 0xBD85FF) : current;
	}

	@Override public boolean isPauseScreen() { return false; }
	@Override public void extractBackground(GuiGraphicsExtractor g, int x, int y, float tick) {}
	@Override public void removed() { FriendsScreen.unfrost(); super.removed(); }
	@Override protected void init() { picker = null; }

	private boolean over(int x, int y, int w, int h) {
		return picker == null && Draw.inside(mx, my, x, y, w, h);
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String title, boolean primary, Runnable run) {
		boolean hover = over(x, y, w, 18);
		int bg = primary ? FriendsScreen.accent(x, y) : 0x55040916;
		Draw.round(g, x, y, w, 18, 5, hover ? Anim.lerpColor(bg, 0xFFFFFFFF, .16f) : bg);
		Draw.textCentered(g, font, title, x + w / 2, y + 5, primary ? 0xFF080D17 : Theme.TEXT);
		hits.add(new Hit(x, y, w, 18, run));
	}

	private void color(GuiGraphicsExtractor g, int x, int y, int w, boolean first) {
		int rgb = first ? draft.start : draft.end;
		String name = first ? "Start" : "End";
		Draw.round(g, x, y, w, 22, 6, 0x72060915);
		Draw.round(g, x + 5, y + 5, 12, 12, 3, rgb | 0xFF000000);
		Draw.text(g, font, name, x + 23, y + 7, Theme.MUTED);
		Draw.textRight(g, font, ColorPicker.hex(rgb), x + w - 7, y + 7, Theme.TEXT);
		if (over(x, y, w, 22)) Draw.roundOutline(g, x, y, w, 22, 6, FriendsScreen.accent(x, y));
		hits.add(new Hit(x, y, w, 22, () -> picker = new ColorPicker(name,
				Math.clamp(x + w / 2 - ColorPicker.WIDTH / 2, 4, width - ColorPicker.WIDTH - 4),
				Math.min(y, height - ColorPicker.HEIGHT - 4), rgb, c ->
				draft = first ? new Pair(c & 0xFFFFFF, draft.end) : new Pair(draft.start, c & 0xFFFFFF))));
	}

	private static void strip(GuiGraphicsExtractor g, Pair p, int x, int y, int w, int h) {
		for (int i = 0; i < w; i += 2) {
			int d = i == 0 || i + 2 >= w ? 2 : 0;
			Draw.rect(g, x + i, y + d, Math.min(2, w - i), h - d * 2,
					Anim.lerpColor(p.start | 0xFF000000, p.end | 0xFF000000, i / (float)(w - 1)));
		}
	}

	private void previewMode(boolean animate) {
		animated = animate;
		Config.get().gradientPreviewAnimated = animate;
		Config.save();
	}

	String command() { return "gradient " + draft.colors(); }

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
		super.extractRenderState(g, mouseX, mouseY, tick);
		Theme.refresh();
		hits.clear();
		tip = null;
		mx = mouseX;
		my = mouseY;
		int w = Math.min(420, width - 14), h = Math.min(267, height - 12);
		int x = (width - w) / 2, y = (height - h) / 2, left = x + 11, inner = w - 22, right = left + inner;
		Draw.rect(g, 0, 0, width, height, 0x62030712);
		FriendsScreen.panel(g, x, y, w, h);
		Draw.textScaled(g, font, "Name gradient", left, y + 10, 1.25f, Theme.TEXT);
		button(g, right-141, y+6, 49, "Sync", false, () -> {
			onClose();
			ServerCommand.send("gradient");
		});
		if (over(right-141,y+6,49,18)) tip = "Read your current colors from the server";
		if (original != null) {
			button(g, right - 88, y + 6, 88, "Restore current", false, () -> draft = original);
			if (over(right - 88, y + 6, 88, 18)) tip = original.colors();
		}
		int bottom = y + h - 10, cy = bottom - 127, top = y + 38;
		Draw.round(g, left, top, inner, cy - top - 7, 7, 0xAA060A16);
		Draw.text(g,font,"Preview",left+8,top+9,Theme.MUTED);
		button(g,right-123,top+4,53,"Static",!animated,() -> previewMode(false));
		button(g,right-67,top+4,62,"Animated",animated,() -> previewMode(true));
		var preview = new Status.Shown(label, draft.start, draft.end, false, true).component().getVisualOrderText();
		if (animated) preview = dev.zenith.feature.GradientNames.preview(preview);
		float scale = Math.min(1.55f, (inner - 16f) / Math.max(1, font.width(preview)));
		g.pose().pushMatrix();
		g.pose().translate(x + (w - font.width(preview) * scale) / 2, (top + 22 + cy - 14 - 8 * scale) / 2);
		g.pose().scale(scale, scale);
		g.text(font, preview, 0, 0, 0xFFFFFFFF);
		g.pose().popMatrix();
		strip(g, draft, left + 5, cy - 14, inner - 10, 5);
		int half = (inner - 30) / 2;
		color(g, left, cy, half, true);
		button(g, left + half + 4, cy + 2, 22, "↔", false, () -> draft = new Pair(draft.end, draft.start));
		color(g, right - half, cy, half, false);
		Draw.text(g, font, "Saved gradients", left + 1, cy + 31, Theme.MUTED);
		var slots = Config.get().savedGradients;
		for (int i = 0; i < 5; ++i) {
			int bx = left + i * (inner + 5) / 5, by = cy + 45, bw = (inner + 5) / 5 - 5;
			Pair pair = Pair.read(slots[i]);
			int index = i;
			Draw.round(g, bx, by, bw, 21, 5, 0x60050916);
			if (pair != null) {
				strip(g, pair, bx + 4, by + 4, bw - 8, 13);
				if (over(bx, by, bw, 21)) tip = "Load " + pair.colors();
				if (pair.equals(draft) || over(bx, by, bw, 21)) Draw.roundOutline(g, bx, by, bw, 21, 5, Theme.TEXT);
				hits.add(new Hit(bx, by, bw, 21, () -> draft = pair));
			} else Draw.textCentered(g, font, "Slot " + (i + 1), bx + bw / 2, by + 7, Theme.MUTED);
			boolean overwrite = confirm == i;
			button(g, bx, by + 23, bw, overwrite ? "Confirm" : pair == null ? "Save" : "Replace", overwrite, () -> {
				if (pair != null && !overwrite) { confirm = index; return; }
				slots[index] = draft.colors();
				Config.save();
			});
		}
		Draw.rect(g, left, bottom - 31, inner, 1, 0x22FFFFFF);
		Draw.text(g, font, "/" + command(), left, bottom - 13, Theme.MUTED);
		button(g, right - 115, bottom - 18, 54, "Cancel", false, this::onClose);
		button(g, right - 57, bottom - 18, 57, "Apply", true, () -> {
			onClose();
			if (!draft.equals(original) && minecraft.player != null) {
				ServerCommand.send(command());
				remember(minecraft,draft);
			}
		});
		if (picker != null) picker.drawEditable(g, font);
		else if (tip != null) MenuTooltip.panel(g, font, tip, mx, my, width, height);
	}

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		confirm = -1;
		if (picker != null) {
			if (picker.over(e.x(), e.y())) picker.clickEditable(font, e.x(), e.y());
			else picker = null;
			return true;
		}
		if (e.button() == 0) for (Hit hit : hits) if (Draw.inside(e.x(), e.y(), hit.x, hit.y, hit.w, hit.h)) {
			hit.run.run();
			break;
		}
		return true;
	}
	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (picker != null) picker.drag(e.x(), e.y());
		return true;
	}
	@Override public boolean mouseReleased(MouseButtonEvent e) {
		if (picker != null) picker.release();
		return true;
	}
	@Override public boolean keyPressed(KeyEvent e) {
		if (picker == null) return super.keyPressed(e);
		if (e.key() == GLFW.GLFW_KEY_ESCAPE || e.key() == GLFW.GLFW_KEY_ENTER) picker = null;
		else picker.key(e);
		return true;
	}
	@Override public boolean charTyped(CharacterEvent e) {
		if (picker != null) picker.input(e.codepointAsString());
		return true;
	}
}
