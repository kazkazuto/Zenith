package dev.zenith.core;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.zenith.Zenith;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Commands, made to work the same in every lobby:
 * <ul>
 * <li>A command another mod also has on your side ("/checkalts" with no page) goes to the server when that mod's
 * version can't take what you typed ("/checkalts 2"), instead of failing with "Incorrect argument".</li>
 * <li>Commands a lobby sends are remembered (per server), so a lobby that leaves one out (/profileadmin in the hub)
 * still suggests it and doesn't show it red. Staff's /staffcommands menu adds the ones it lists.</li>
 * <li>Slots that take a player name suggest names: the tab list, people seen in chat lately, and friends.</li>
 * </ul>
 */
public final class CommandFix {
	private static final Gson GSON = new Gson();
	private static final int MAX_NODES = 600, MAX_DEPTH = 10;
	/** The commands the server sent most recently, by first word. */
	private static Set<String> serverRoots = Set.of();
	/** First words of Zenith's own client commands; every other client command belongs to another mod. */
	private static final Set<String> own = java.util.concurrent.ConcurrentHashMap.newKeySet();

	public static void ownRoot(String name) {
		own.add(name.toLowerCase(Locale.ROOT));
	}
	/** Learned commands per server address: first word → its saved tree. */
	private static Map<String, Map<String, JsonObject>> learned;
	private static boolean dirty;
	private static long savedAt;

	public static void tick() {
		if (dirty && System.currentTimeMillis() - savedAt >= 2000) saveSoon();
	}

	private CommandFix() {
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static final SuggestionProvider NAMES = (ctx, builder) -> {
		String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
		for (String n : Names.all()) if (n.toLowerCase(Locale.ROOT).startsWith(typed)) builder.suggest(n);
		return builder.buildFuture();
	};

	/** Suggests player names (for Zenith's own commands). */
	@SuppressWarnings("unchecked")
	public static <S> SuggestionProvider<S> names() {
		return (SuggestionProvider<S>) NAMES;
	}

	/** Whether a slot named like this takes a player name. */
	static boolean playerSlot(String name) {
		String n = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
		return n.contains("player") || n.contains("target") || n.equals("name") || n.equals("user") || n.equals("username") || n.equals("ign")
				|| n.equals("who") || n.equals("victim") || n.equals("offender") || n.equals("member") || n.equals("staff") || n.equals("account");
	}

	// ---------------------------------------------------------------- the server's command list arriving

	/** Called with the fresh command list from the server, before the client's own commands join it. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	public static void serverList(CommandDispatcher target) {
		try {
			CommandNode root = target.getRoot();
			Set<String> roots = new HashSet<>();
			Map<String, JsonObject> mine = forServer();
			for (Object o : new ArrayList<>(root.getChildren())) {
				CommandNode child = (CommandNode) o;
				roots.add(child.getName().toLowerCase(Locale.ROOT));
				JsonObject tree = save(child, 0, new int[]{0});
				// A lobby may send only a subset of a command's subcommands.
				if (tree != null) mergeLiterals(tree, mine.get(child.getName()));
				if (tree != null && !tree.equals(mine.get(child.getName()))) {
					mine.put(child.getName(), tree);
					dirty = true;
				}
			}
			serverRoots = roots;
			namesForPlayers(root, new HashSet<>(), 0);
			macroRotate(root);
			if (dirty) saveSoon();
		} catch (RuntimeException e) {
			Zenith.LOG.warn("Couldn't read the server's commands", e);
		}
	}

	/** Called once the client's own commands are in: adds the remembered ones this lobby left out. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	public static void addLearned(CommandDispatcher target) {
		try {
			CommandNode root = target.getRoot();
			for (Map.Entry<String, JsonObject> e : forServer().entrySet()) {
				if (root.getChild(e.getKey()) == null || serverRoots.contains(e.getKey()))
					install(root, build(e.getValue()));
			}
		} catch (RuntimeException e) {
			Zenith.LOG.warn("Couldn't add remembered commands", e);
		}
	}

	/** Restore missing literal branches without replacing the live argument types or suggestion providers. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	private static void install(CommandNode parent, CommandNode saved) {
		CommandNode existing = parent.getChild(saved.getName());
		if (existing == null) parent.addChild(saved);
		else for (Object child : saved.getChildren()) {
			if (child instanceof LiteralCommandNode literal) install(existing,literal);
		}
	}

	private static boolean mergeLiterals(JsonObject target, JsonObject other) {
		if (other == null || !other.has("c")) return false;
		boolean changed = false;
		var children = target.has("c") ? target.getAsJsonArray("c") : new JsonArray();
		for (var entry : other.getAsJsonArray("c")) {
			var branch = entry.getAsJsonObject();
			if (branch.has("a")) continue;
			JsonObject found = null;
			for (var sibling : children) {
				if (sibling.getAsJsonObject().get("n").equals(branch.get("n"))) {
					found = sibling.getAsJsonObject();
					break;
				}
			}
			if (found != null) changed |= mergeLiterals(found, branch);
			else {
				children.add(branch);
				changed = true;
			}
		}
		if (changed) target.add("c", children);
		return changed;
	}

	/** True when a command should go to the server even though a client-side command of the same name rejects it. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	public static boolean toServer(String command, CommandDispatcher dispatcher, Object source) {
		if (dispatcher == null || command == null || command.isBlank()) return false;
		String first = command.trim().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
		// Another mod's command (Zenith's own never are) goes to the server whenever it can't take what was typed: the
		// server may well have it even in a lobby that doesn't list it (staff commands in the hub).
		boolean otherMod = !own.contains(first);
		if (!otherMod && !serverRoots.contains(first) && !forServer().containsKey(first) && !forServerLower(first)) return false;
		try {
			ParseResults parse = dispatcher.parse(command, source);
			if (parse.getContext().getNodes().isEmpty()) return false; // not a client command at all: it goes anyway
			boolean whole = !parse.getReader().canRead() && parse.getExceptions().isEmpty() && parse.getContext().getCommand() != null;
			return !whole;
		} catch (RuntimeException e) {
			return true;
		}
	}

	private static boolean forServerLower(String first) {
		for (String k : forServer().keySet()) if (k.equalsIgnoreCase(first)) return true;
		return false;
	}

	// ---------------------------------------------------------------- player name slots

	/** Swaps each player-name slot in the server's list for one that suggests names (the server sends none). */
	@SuppressWarnings({"rawtypes", "unchecked"})
	private static void namesForPlayers(CommandNode node, Set<CommandNode> seen, int depth) {
		if (depth > MAX_DEPTH || !seen.add(node)) return;
		for (Object o : new ArrayList<>(node.getChildren())) {
			CommandNode child = (CommandNode) o;
			if (depth == 0 && ASK_ROOTS.contains(child.getName().toLowerCase(Locale.ROOT))) askServer(child, new HashSet<>(), 1);
			else if (child instanceof ArgumentCommandNode arg && arg.getCustomSuggestions() == null && playerSlot(arg.getName()) && isText(arg.getType())) {
				RequiredArgumentBuilder b = (RequiredArgumentBuilder) arg.createBuilder();
				b.suggests(NAMES);
				for (Object c : arg.getChildren()) b.then((CommandNode) c);
				CommandNode replaced = b.build();
				replace(node, arg.getName(), replaced);
				namesForPlayers(replaced, seen, depth + 1);
			} else namesForPlayers(child, seen, depth + 1);
		}
	}

	/**
	 * /macrocheck rotate takes a player and then a rotation, but the server lists only the rotation: a player slot (with
	 * names) goes in front of it.
	 */
	@SuppressWarnings({"rawtypes", "unchecked"})
	private static void macroRotate(CommandNode root) {
		CommandNode mc = root.getChild("macrocheck");
		CommandNode rotate = mc == null ? null : mc.getChild("rotate");
		if (rotate == null || rotate.getChild("player") != null) return;
		List<CommandNode> after = new ArrayList<>(rotate.getChildren());
		if (after.isEmpty()) return;
		RequiredArgumentBuilder b = RequiredArgumentBuilder.argument("player", StringArgumentType.word()).suggests(NAMES);
		for (CommandNode c : after) b.then(c);
		CommandNode player = b.build();
		try {
			if (children == null) {
				children = CommandNode.class.getDeclaredField("children");
				children.setAccessible(true);
				arguments = CommandNode.class.getDeclaredField("arguments");
				arguments.setAccessible(true);
			}
			((Map) children.get(rotate)).clear();
			((Map) arguments.get(rotate)).clear();
		} catch (ReflectiveOperationException e) {
			return;
		}
		rotate.addChild(player);
	}

	/** Commands whose names the server itself supplies, for the whole network (every lobby and region). */
	private static final Set<String> ASK_ROOTS = Set.of("goto");

	/** Makes every text slot under a command ask the server for its suggestions, as the game does for ask-server slots. */
	@SuppressWarnings({"rawtypes", "unchecked"})
	private static void askServer(CommandNode node, Set<CommandNode> seen, int depth) {
		if (depth > MAX_DEPTH || !seen.add(node)) return;
		for (Object o : new ArrayList<>(node.getChildren())) {
			CommandNode child = (CommandNode) o;
			if (child instanceof ArgumentCommandNode arg && isText(arg.getType()) && arg.getCustomSuggestions() == null) {
				RequiredArgumentBuilder b = (RequiredArgumentBuilder) arg.createBuilder();
				b.suggests(net.minecraft.commands.synchronization.SuggestionProviders.ASK_SERVER);
				for (Object c : arg.getChildren()) b.then((CommandNode) c);
				CommandNode replaced = b.build();
				replace(node, arg.getName(), replaced);
				askServer(replaced, seen, depth + 1);
			} else askServer(child, seen, depth + 1);
		}
	}

	/** Only plain text slots get names (not numbers, or the game's own player slots that already suggest). */
	private static boolean isText(ArgumentType<?> t) {
		return t instanceof StringArgumentType;
	}

	private static Field children, arguments;

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static void replace(CommandNode parent, String name, CommandNode node) {
		try {
			if (children == null) {
				children = CommandNode.class.getDeclaredField("children");
				children.setAccessible(true);
				arguments = CommandNode.class.getDeclaredField("arguments");
				arguments.setAccessible(true);
			}
			((Map) children.get(parent)).put(name, node);
			((Map) arguments.get(parent)).put(name, node);
		} catch (ReflectiveOperationException e) {
			Zenith.LOG.debug("Couldn't swap a command slot", e);
		}
	}

	// ---------------------------------------------------------------- saving and rebuilding trees

	private static JsonObject save(CommandNode<?> node, int depth, int[] count) {
		if (depth > MAX_DEPTH || ++count[0] > MAX_NODES) return null;
		JsonObject o = new JsonObject();
		o.addProperty("n", node.getName());
		if (node instanceof ArgumentCommandNode<?, ?> a) {
			o.addProperty("a", kind(a.getType()));
			if (a.getCustomSuggestions() != null) o.addProperty("s", true);
		}
		if (node.getCommand() != null) o.addProperty("x", true);
		JsonArray kids = new JsonArray();
		for (CommandNode<?> c : node.getChildren()) {
			JsonObject k = save(c, depth + 1, count);
			if (k == null) return depth == 0 ? null : o;
			kids.add(k);
		}
		if (!kids.isEmpty()) o.add("c", kids);
		return o;
	}

	private static String kind(ArgumentType<?> t) {
		if (t instanceof IntegerArgumentType || t instanceof LongArgumentType) return "int";
		if (t instanceof DoubleArgumentType || t instanceof FloatArgumentType) return "num";
		if (t instanceof BoolArgumentType) return "bool";
		if (t instanceof StringArgumentType s) return switch (s.getType()) {
			case GREEDY_PHRASE -> "greedy";
			case QUOTABLE_PHRASE -> "str";
			default -> "word";
		};
		String n = t.getClass().getSimpleName().toLowerCase(Locale.ROOT);
		return n.contains("message") || n.contains("component") ? "greedy" : "word";
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static CommandNode build(JsonObject o) {
		return builder(o, 0, ASK_ROOTS.contains(o.get("n").getAsString().toLowerCase(Locale.ROOT))).build();
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	private static ArgumentBuilder builder(JsonObject o, int depth, boolean ask) {
		String name = o.get("n").getAsString();
		ArgumentBuilder b;
		if (o.has("a")) {
			ArgumentType<?> type = switch (o.get("a").getAsString()) {
				case "int" -> IntegerArgumentType.integer();
				case "num" -> DoubleArgumentType.doubleArg();
				case "bool" -> BoolArgumentType.bool();
				case "greedy" -> StringArgumentType.greedyString();
				case "str" -> StringArgumentType.string();
				default -> StringArgumentType.word();
			};
			RequiredArgumentBuilder r = RequiredArgumentBuilder.argument(name, type);
			if (type instanceof StringArgumentType && (ask || o.has("s"))) r.suggests(net.minecraft.commands.synchronization.SuggestionProviders.ASK_SERVER);
			else if (playerSlot(name) && type instanceof StringArgumentType) r.suggests(NAMES);
			b = r;
		} else b = LiteralArgumentBuilder.literal(name);
		// Only for suggestions: running it still goes to the server.
		if (o.has("x")) b.executes(c -> 0);
		if (o.has("c") && depth < MAX_DEPTH) for (var k : o.getAsJsonArray("c")) b.then(builder(k.getAsJsonObject(), depth + 1, ask));
		return b;
	}

	// ---------------------------------------------------------------- the staff commands menu

	/** A command read off a menu item, like "/ban <player> <duration> [reason]": remembered if the server never sent it. */
	public static void fromMenu(String text) {
		String t = text.trim();
		if (t.startsWith("/")) t = t.substring(1);
		String[] parts = t.split("\\s+");
		if (parts.length == 0 || !parts[0].matches("[A-Za-z][\\w:-]{0,30}")) return;
		Map<String, JsonObject> mine = forServer();
		String root = parts[0].toLowerCase(Locale.ROOT);
		if (root.equals("admin") && parts.length == 2 && parts[1].equalsIgnoreCase("profile"))
			parts = new String[]{root, "profile", "<player>"};
		JsonObject top = new JsonObject();
		top.addProperty("n", root);
		top.addProperty("x", true);
		JsonObject at = top;
		for (int i = 1; i < parts.length && i < 8; i++) {
			String p = parts[i];
			JsonObject k = new JsonObject();
			if (p.matches("[<\\[].*[>\\]]")) {
				String slot = p.replaceAll("[<>\\[\\]]", "");
				k.addProperty("n", slot.isEmpty() ? "arg" + i : slot);
				boolean last = i == parts.length - 1;
				String low = slot.toLowerCase(Locale.ROOT);
				k.addProperty("a", last && (low.contains("reason") || low.contains("message") || low.contains("text")) ? "greedy" : "word");
			} else k.addProperty("n", p.toLowerCase(Locale.ROOT));
			k.addProperty("x", true);
			JsonArray c = new JsonArray();
			c.add(k);
			at.add("c", c);
			at = k;
		}
		// Anything typed after what the menu shows (a reason, a duration) must not turn the command red.
		JsonObject more = new JsonObject();
		more.addProperty("n", "args");
		more.addProperty("a", "greedy");
		more.addProperty("x", true);
		JsonArray tail = new JsonArray();
		tail.add(more);
		at.add("c", tail);
		JsonObject previous = mine.putIfAbsent(root,top);
		if (previous == null || mergeLiterals(previous,top)) saveSoon();
		var connection = Minecraft.getInstance().getConnection();
		if (connection != null) install(connection.getCommands().getRoot(), build(top));
	}

	// ---------------------------------------------------------------- storage

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("commands.json");
	}

	private static String server() {
		var s = Minecraft.getInstance().getCurrentServer();
		return s == null ? "local" : s.ip.toLowerCase(Locale.ROOT);
	}

	private static synchronized Map<String, JsonObject> forServer() {
		if (learned == null) load();
		return learned.computeIfAbsent(server(), k -> new LinkedHashMap<>());
	}

	private static void load() {
		learned = new LinkedHashMap<>();
		try {
			Path f = file();
			if (!Files.exists(f)) return;
			JsonObject all = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			for (var s : all.entrySet()) {
				Map<String, JsonObject> m = new LinkedHashMap<>();
				for (var c : s.getValue().getAsJsonObject().entrySet()) m.put(c.getKey(), c.getValue().getAsJsonObject());
				learned.put(s.getKey(), m);
			}
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read remembered commands", e);
		}
	}

	private static void saveSoon() {
		dirty = true;
		long now = System.currentTimeMillis();
		if (now - savedAt < 2000) return;
		savedAt = now;
		JsonObject all = new JsonObject();
		synchronized (CommandFix.class) {
			for (var s : learned.entrySet()) {
				JsonObject m = new JsonObject();
				for (var c : s.getValue().entrySet()) m.add(c.getKey(), c.getValue());
				all.add(s.getKey(), m);
			}
		}
		String text = GSON.toJson(all);
		Thread t = new Thread(() -> {
			try {
				Files.createDirectories(file().getParent());
				Files.writeString(file(), text, StandardCharsets.UTF_8);
			} catch (Exception e) {
				Zenith.LOG.warn("Couldn't save remembered commands", e);
			}
		}, "Zenith commands save");
		t.setDaemon(true);
		t.start();
		dirty = false;
	}

	/** How many commands are remembered for this server. */
	public static int count() {
		return forServer().size();
	}

	public static List<String> learnedNames() {
		return new ArrayList<>(forServer().keySet());
	}
}
