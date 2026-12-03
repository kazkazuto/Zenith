package dev.zenith.feature;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.zenith.Config;
import dev.zenith.ui.FakeScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.Set;

/**
 * Fake chat lines that only you see: /fake &amp;c[ADMIN] Minikloon&amp;f: yo whats good. &amp; colour codes work.
 * Nothing is sent to the server or to anyone else. /fake alone opens an editor with colour buttons and saved
 * templates, which can be sent with /fake template &lt;name&gt; or their own key.
 */
public final class FakeMessages {
	/** Set by /fake: the chat screen closes after a command runs, so the editor opens on the next tick. */
	private static boolean openEditor;
	private static final Set<Integer> held = new HashSet<>();

	private FakeMessages() {
	}

	/** &amp; codes as § codes, for Minecraft to draw. */
	public static String colour(String raw) {
		return raw.replaceAll("&([0-9a-fk-orA-FK-OR])", "§$1");
	}

	/** Shows a fake line in your own chat. */
	public static void show(String raw) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || raw == null || raw.isBlank()) return;
		mc.player.sendSystemMessage(Component.literal(colour(raw)));
	}

	public static Config.FakeTemplate template(String name) {
		for (Config.FakeTemplate t : Config.get().fakeTemplates) if (t.name.equalsIgnoreCase(name)) return t;
		return null;
	}

	public static void registerCommand(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(ClientCommands.literal("fake")
				.executes(c -> {
					openEditor = true;
					return 1;
				})
				.then(ClientCommands.literal("template")
						.then(ClientCommands.argument("name", StringArgumentType.greedyString())
								.suggests((c, b) -> SharedSuggestionProvider.suggest(Config.get().fakeTemplates.stream().map(t -> t.name).toList(), b))
								.executes(c -> {
									Config.FakeTemplate t = template(StringArgumentType.getString(c, "name"));
									if (t == null) PlayerEsp.say("§7No template by that name. §f/fake§7 to make one.");
									else show(t.text);
									return 1;
								})))
				.then(ClientCommands.argument("message", StringArgumentType.greedyString()).executes(c -> {
					show(StringArgumentType.getString(c, "message"));
					return 1;
				})));
	}

	/** Each tick: opens the editor if asked, and sends any template whose key was just pressed. */
	public static void tick(Minecraft mc) {
		if (openEditor) {
			openEditor = false;
			mc.setScreen(new FakeScreen(null));
		}
		if (mc.screen != null || mc.getWindow() == null) {
			held.clear();
			return;
		}
		for (Config.FakeTemplate t : Config.get().fakeTemplates) {
			if (t.key < 0) continue;
			boolean down = InputConstants.isKeyDown(mc.getWindow(), t.key);
			if (down && held.add(t.key)) show(t.text);
			else if (!down) held.remove(t.key);
		}
	}
}
