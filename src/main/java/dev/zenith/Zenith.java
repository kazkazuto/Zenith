package dev.zenith;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.LootFeed;
import dev.zenith.core.Outbox;
import dev.zenith.core.ServerStats;
import dev.zenith.core.World;
import dev.zenith.feature.AutoClicker;
import dev.zenith.feature.AutoGG;
import dev.zenith.feature.CommandTools;
import dev.zenith.feature.FireSale;
import dev.zenith.feature.Social;
import dev.zenith.feature.CustomNames;
import dev.zenith.feature.Emojis;
import dev.zenith.feature.FakeMessages;
import dev.zenith.feature.OffhandGuard;
import dev.zenith.feature.QuickJoin;
import dev.zenith.feature.ChatCommands;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.Waypoints;
import dev.zenith.feature.dungeon.KeyAlerts;
import dev.zenith.feature.dungeon.RoomTrails;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudEditorScreen;
import dev.zenith.ui.InfoHuds;
import dev.zenith.ui.StatusHud;
import dev.zenith.ui.Toasts;
import dev.zenith.ui.ZenithScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public final class Zenith implements ClientModInitializer {
	public static final String ID = "zenith";
	public static final Logger LOG = LoggerFactory.getLogger("Zenith");

	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "zenith"));

	public static final KeyMapping MENU_KEY = key("menu", GLFW.GLFW_KEY_RIGHT_CONTROL);
	public static final KeyMapping SEETHROUGH_KEY = key("seethrough", GLFW.GLFW_KEY_UNKNOWN);
	public static final KeyMapping AFK_KEY = key("afk", InputConstants.UNKNOWN.getValue());
	/** Over an item in a menu: how it's made, and what it goes into. */
	public static final KeyMapping RECIPE_KEY = key("recipe", GLFW.GLFW_KEY_R);
	public static final KeyMapping USES_KEY = key("recipeUses", GLFW.GLFW_KEY_U);
	/** Over an item in a menu: opens the item customizer. */
	public static final KeyMapping CUSTOMIZE_KEY = key("customize", GLFW.GLFW_KEY_C);
	public static final KeyMapping FREELOOK_KEY = key("freelook", GLFW.GLFW_KEY_LEFT_ALT);
	public static final KeyMapping LEFT_KEY = key("clickerLeft", InputConstants.UNKNOWN.getValue());
	public static final KeyMapping RIGHT_KEY = key("clickerRight", InputConstants.UNKNOWN.getValue());
	public static final KeyMapping OFFHAND_KEY = key("offhand", InputConstants.UNKNOWN.getValue());
	public static final KeyMapping MEDIA_TOGGLE_KEY = key("media_toggle", InputConstants.UNKNOWN.getValue());
	public static final KeyMapping MEDIA_NEXT_KEY = key("media_next", InputConstants.UNKNOWN.getValue());
	public static final KeyMapping MEDIA_PREV_KEY = key("media_prev", InputConstants.UNKNOWN.getValue());
	public static final KeyMapping HIGH_FIVE_KEY = key("highFive", GLFW.GLFW_KEY_H);
	public static final KeyMapping WORMHOLE_MAP_KEY = key("wormholeMap", GLFW.GLFW_KEY_M);
	public static final KeyMapping ATTACK_KEY = key("attack", InputConstants.UNKNOWN.getValue());
	public static final KeyMapping USE_KEY = key("use", InputConstants.UNKNOWN.getValue());
	public static final KeyMapping FRIENDS_KEY = key("friends", InputConstants.UNKNOWN.getValue());
	public static final KeyMapping FRIENDS_PANEL_KEY = key("friendsPanel", InputConstants.UNKNOWN.getValue());

	/** Every command, for /z help: how it's typed and what it does. */
	private static final String[][] HELP = {
			{"/z, /zenith", "Open the Zenith menu (any capitals)"},
			{"/z help", "This list"},
			{"/boop <name>", "Send someone a Boop!"},
			{"/hug <name>", "Send someone a hug"},
			{"/poke <name>", "Poke someone"},
			{"/slap <name>", "Slap someone with a fish"},
			{"/fake <message>", "A fake chat line only you see (& color codes)"},
			{"/fake", "The fake message editor and templates"},
			{"/fake template <name>", "Show a saved template"},
			{"/z hud, /z gui", "Move the HUD elements"},
			{"/z update", "Install the newest Zenith (when there is one)"},
			{"/z waypoint <name>", "Save a waypoint where you stand (it stays until you remove it)"},
			{"/z waypoint remove <name>", "Remove a saved waypoint"},
			{"/z waypoints", "List your saved waypoints"},
			{"/z waypoints clear", "Remove every waypoint"},
			{"/z afk", "Start or stop DragSim AFK mode"},
			{"/zp <player>", "A player's DragSim profile: stats, inventory, storage, pets"},
			{"/z leaderboard", "Who has found a pirate token, and how many times"},
			{"/z effects", "Lists the particles and sounds near you for 5 seconds, with a button to hide each"},
			{"/f list", "Open your friends list (the menu, when it's on)"},
			{"/zf or /z friends", "Open Zenith friends: chat and requests"},
	};

	/** Whether the "updated" note has been shown this game session. */
	private static boolean announced;

	/** Set by /z and /z hud: the chat screen closes after a command runs, so these open on the next tick. */
	private static boolean openMenu, openHud, openFriends, openZenithFriends, openArcade, openShots;

	private static KeyMapping key(String name, int glfwKey) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + ID + "." + name, InputConstants.Type.KEYSYM, glfwKey, CATEGORY));
	}

	@Override
	public void onInitializeClient() {
		Config.load();
		Changelog.check();

		// Chat, area and world-drawing services, and the settings-driven features.
		Features.register(new DropAlerts());
		Features.register(new RoomTrails());
		Features.register(new KeyAlerts());
		Features.register(new dev.zenith.feature.dungeon.RoomGlow());
		Features.register(new dev.zenith.feature.dungeon.DungeonMap());
		Features.register(new dev.zenith.feature.dungeon.Terminals());
		Features.register(new dev.zenith.feature.dungeon.TerminalHighlight());
		Features.register(new dev.zenith.feature.dungeon.SimonSays());
		Features.register(new dev.zenith.feature.dungeon.Lights());
		Features.register(new dev.zenith.feature.dungeon.ArrowAlign());
		Features.register(new dev.zenith.feature.chat.CopyChat());
		Features.register(new dev.zenith.feature.chat.NameMention());
		Features.register(new dev.zenith.feature.chat.MessageAlert());
		Features.register(new dev.zenith.feature.chat.ChatStack());
		Features.register(new dev.zenith.feature.chat.BossSpam());
		Features.register(new dev.zenith.feature.chat.HideDrops());
		Features.register(new dev.zenith.feature.chat.CloseMisses());
		Features.register(new dev.zenith.feature.chat.DebugMessages());
		Features.register(new dev.zenith.feature.mining.CorpseWaypoints());
		Features.register(new dev.zenith.feature.mining.WormholeWaypoint());
		Features.register(new dev.zenith.feature.mining.WormholeExplorer());
		Features.register(new dev.zenith.feature.chat.ChatTabs());
		Features.register(new dev.zenith.feature.dungeon.puzzle.PuzzleSolvers());
		Features.register(new dev.zenith.feature.chat.ChatWindows());
		Features.register(new dev.zenith.feature.price.IronmanPrices());
		Features.register(new dev.zenith.feature.price.ItemPrices());
		Features.register(new dev.zenith.feature.price.AuctionSell());
		Features.register(new dev.zenith.feature.price.SlayerProfit());
		Features.register(new dev.zenith.feature.price.ZealotProfit());
		Features.register(new dev.zenith.feature.price.CacheProfit());
		Features.register(new dev.zenith.feature.price.DisturbedProfit());
		Features.register(new dev.zenith.feature.price.ProtectorProfit());
		Features.register(new dev.zenith.feature.price.WardenProfit());
		Features.register(new dev.zenith.feature.price.DragonProfit());
		Features.register(new dev.zenith.feature.recipe.RecipeViewer());
		Features.register(new dev.zenith.feature.ActivePet());
		Features.register(new dev.zenith.feature.auction.AuctionSearch());
		Features.register(new dev.zenith.feature.SignKeys());
		Features.register(new dev.zenith.feature.Screenshots());
		Features.register(new dev.zenith.feature.StatBars());
		Features.register(new dev.zenith.feature.MagicFind());
		Features.register(new dev.zenith.feature.SkillXp());
		Features.register(new dev.zenith.feature.KillTimes());
		Features.register(new dev.zenith.feature.FpsDisplay());
		dev.zenith.feature.rift.Rift.init();
		Features.register(new dev.zenith.feature.rift.AntiRift());
		Features.register(new dev.zenith.feature.rift.RiftTimer());
		Features.register(new dev.zenith.feature.rift.PhoenixAlert());
		Features.register(new dev.zenith.feature.RgbEverything());
		Features.register(new dev.zenith.feature.ProtectorStatus());
		Features.register(new dev.zenith.feature.ProtectorAlert());
		Features.register(new dev.zenith.feature.ProtectorWaypoint());
		Features.register(new dev.zenith.feature.TopBar());
		Features.register(new dev.zenith.feature.SlayerSpawn());
		Features.register(new dev.zenith.feature.custom.ItemCustomizer());
		Features.register(new dev.zenith.feature.combat.VoidgloomHelper());
		Features.register(new dev.zenith.feature.combat.SlayerBoss());
		Features.register(new dev.zenith.feature.combat.FadedSouls());
		Features.register(new dev.zenith.feature.combat.DragonTimer());
		Features.register(new dev.zenith.feature.combat.EyeProtection());
		Features.register(new dev.zenith.feature.combat.DragonMath());
		Features.register(new dev.zenith.feature.combat.EndNodes());
		Features.register(new dev.zenith.feature.combat.GoopTimers());
		Features.register(new dev.zenith.feature.combat.DragonAlerts());
		Features.register(new dev.zenith.feature.NametagPopout());
		Features.register(new dev.zenith.feature.ThirdPersonCrosshair());
		Features.register(new dev.zenith.feature.AnvilSound());
		Features.register(new dev.zenith.feature.combat.CryptZombies());
		Features.register(new dev.zenith.feature.WardrobeKeys());
		dev.zenith.ui.CloseGameButton.init();
		Features.register(new dev.zenith.feature.AutoSlayerSwap());
		Features.register(new dev.zenith.feature.dungeon.BloodRoom());
		Features.register(new dev.zenith.feature.dungeon.LividHighlight());
		Features.register(new dev.zenith.feature.dungeon.DoorBoxes());
		Features.register(new dev.zenith.feature.mining.DrillStatus());
		Features.register(new dev.zenith.feature.mining.ForgeRecent());
		Features.register(new dev.zenith.feature.mining.MiningSpread());
		Features.register(new dev.zenith.feature.AbilityCooldowns());
		Features.register(new dev.zenith.feature.item.SlotLock());
		Features.register(new dev.zenith.feature.item.ArmorGuard());
		Features.register(new dev.zenith.feature.item.GlassInventory());
		Features.register(new dev.zenith.feature.item.AuctionTotal());
		Features.register(new dev.zenith.feature.item.MissingAccessories());
		dev.zenith.feature.item.SlotLock.lockKey = key("lock_slot", org.lwjgl.glfw.GLFW.GLFW_KEY_L);
		Features.register(new dev.zenith.feature.world.CameraOptions());
		Features.register(new dev.zenith.feature.ModelScale());
		Features.register(new dev.zenith.feature.world.NoFog());
		Features.register(new dev.zenith.feature.world.NoExplosions());
		Features.register(new dev.zenith.feature.world.EtherwarpOutline());
		Features.register(new dev.zenith.feature.world.BlockSwaps());
		Features.load();
		dev.zenith.core.DragSimOnly.init();
		Area.init();
		Chat.init();
		LootFeed.init();
		World.init();
		for (Feature f : Features.all()) f.init();
		// After the features, so moving it wraps around what the top bar does to it.
		dev.zenith.feature.HeldItemName.init();
		dev.zenith.api.Ext.ready();

		Outbox.init();
		ServerStats.init();
		ChatCommands.init();
		dev.zenith.feature.Borderless.init();
		dev.zenith.feature.DiscordPresence.init();
		dev.zenith.feature.Dopamine.init();
		dev.zenith.feature.Meowmere.init();
		dev.zenith.feature.ChatChannel.init();
		dev.zenith.ui.MessageToasts.init();
		dev.zenith.feature.PublicChatGuard.init();
		Waypoints.init();
		dev.zenith.core.Names.init();
		dev.zenith.feature.DsuImport.init();
		dev.zenith.profile.ProfileViewer.init();
		dev.zenith.feature.fun.TokenBoard.init();
		dev.zenith.feature.Afk.init();
		dev.zenith.feature.AutoReconnect.init();
		AutoGG.init();
		dev.zenith.feature.AutoW.init();
		dev.zenith.feature.Friends.init();
		Emojis.init();
		CustomNames.init();
		dev.zenith.feature.ChatFilter.init();
		dev.zenith.feature.Advent.init();
		dev.zenith.cape.WaveyCloth.init();
		dev.zenith.feature.scene.DropScenes.init();
		dev.zenith.storage.StoragePreview.init();
		dev.zenith.storage.SnapshotStore.init();
		dev.zenith.storage.StorageSearch.init();
		dev.zenith.storage.StorageOverview.init();
		dev.zenith.storage.AutoCheck.init();
		dev.zenith.feature.GlintStyle.init();
		dev.zenith.storage.InventoryPreview.init();
		dev.zenith.feature.DamageNumbers.init();
		dev.zenith.feature.fun.PirateToken.init();
		dev.zenith.feature.fun.Jumpscare.init();
		dev.zenith.ui.PauseButtons.init();
		dev.zenith.feature.Cosmetics.init();
		dev.zenith.feature.Status.init();
		dev.zenith.share.Looks.init();
		dev.zenith.share.Sync.init();
		dev.zenith.feature.fx.ParticleCosmetics.init();
		dev.zenith.feature.Badges.init();
		dev.zenith.feature.ScytheEffects.init();
		dev.zenith.feature.PetBinds.init();
		dev.zenith.feature.Freelook.init();
		OffhandGuard.init();
		dev.zenith.feature.MediaPlayer.init();
		QuickJoin.init();
		FireSale.init();
		Social.init();
		CommandTools.init();
		Hud.register(new StatusHud());
		Hud.register(new dev.zenith.ui.ArrayListHud());
		InfoHuds.init();
		dev.zenith.cape.Capes.init();
		dev.zenith.feature.ZenithFriends.init();
		dev.zenith.update.Updater.init();

		ClientTickEvents.START_CLIENT_TICK.register(dev.zenith.feature.ExtraKeys::tick);
		ClientTickEvents.END_CLIENT_TICK.register(this::endTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			AutoClicker.reset();
			Waypoints.clear();
		});

		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
			if (announced || !Changelog.anyNew()) return;
			announced = true;
			mc.execute(() -> {
				if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§5§lZenith §r§7updated to §fv" + Changelog.VERSION
						+ "§7. Open §f/z§7 and look for the §dNEW§7 badges, or see §fWhat's New§7."));
			});
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> {
			// Zenith's own commands are noted, so another mod's command that rejects what you typed can go to the server.
			java.util.Set<String> before = new java.util.HashSet<>();
			dispatcher.getRoot().getChildren().forEach(n -> before.add(n.getName()));
			try {
				zenithCommands(dispatcher);
			} finally {
				dispatcher.getRoot().getChildren().forEach(n -> {
					if (!before.contains(n.getName())) dev.zenith.core.CommandFix.ownRoot(n.getName());
				});
			}
		});

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "status"), (g, delta) -> {
			// The storage view covers the screen: Zenith's on-screen panels stay out from over it.
			boolean storage = dev.zenith.storage.StorageOverview.active(Minecraft.getInstance().screen);
			dev.zenith.feature.SeeThrough.crosshair(g);
			dev.zenith.feature.ThirdPersonCrosshair.draw(g);
			if (!storage && !dev.zenith.core.DragSimOnly.hidden()) Hud.drawAll(g);
			Toasts.draw(g);
			dev.zenith.ui.MessageToasts.drawHud(g);
			dev.zenith.ui.Celebration.draw(g);
			Social.drawConfetti(g);
			dev.zenith.ui.ScreenshotPreview.drawHud(g);
		});
	}

	private static void zenithCommands(com.mojang.brigadier.CommandDispatcher<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> dispatcher) {
			FakeMessages.registerCommand(dispatcher);
			registerMenu(dispatcher, "z");
			registerMenu(dispatcher, "zenith");
			// /zf: the Zenith friends page (chat and requests), a tick later so the closing chat doesn't take it down.
			dispatcher.register(ClientCommands.literal("zf").executes(c -> {
				openZenithFriends = true;
				return 1;
			}));
			for (String name : new String[]{"z", "zenith"})
				dispatcher.register(ClientCommands.literal(name).then(ClientCommands.literal("scanitems").requires(src -> dev.zenith.core.Owner.is()).executes(c -> {
					dev.zenith.profile.ItemScan.start();
					return 1;
				})));
			for (String name : new String[]{"z", "zenith"})
				dispatcher.register(ClientCommands.literal(name).then(ClientCommands.literal("recipes").executes(c -> {
					// A tick later, so the closing chat doesn't take the screen down with it.
					Minecraft.getInstance().schedule(dev.zenith.feature.recipe.RecipeViewer::browse);
					return 1;
				})));
			for (String name : new String[]{"z", "zenith"}) {
				dispatcher.register(ClientCommands.literal(name).then(ClientCommands.literal("scanrecipes").requires(src -> dev.zenith.core.Owner.is()).executes(c -> {
					Minecraft.getInstance().schedule(dev.zenith.feature.recipe.RecipeScan::toggle);
					return 1;
				})));
				dispatcher.register(ClientCommands.literal(name).then(ClientCommands.literal("scanmenus").requires(src -> dev.zenith.core.Owner.is()).executes(c -> {
					Minecraft.getInstance().schedule(dev.zenith.feature.recipe.MenuScan::toggle);
					return 1;
				})));
				dispatcher.register(ClientCommands.literal(name).then(ClientCommands.literal("scanboss").requires(src -> dev.zenith.core.Owner.is()).executes(c -> {
					Minecraft.getInstance().schedule(dev.zenith.feature.combat.BossScan::toggle);
					return 1;
				})));
			}
			for (String name : new String[]{"z", "zenith"})
				dispatcher.register(ClientCommands.literal(name).then(ClientCommands.literal("scanbestiary").requires(src -> dev.zenith.core.Owner.is()).executes(c -> {
					// A tick later, so the closing chat doesn't take the menu it opens down with it.
					Minecraft.getInstance().schedule(dev.zenith.feature.BestiaryScan::toggle);
					return 1;
				})));
			for (String name : new String[]{"z", "zenith"})
				dispatcher.register(ClientCommands.literal(name).then(ClientCommands.literal("scandebug").requires(src -> dev.zenith.core.Owner.is()).executes(c -> {
					dev.zenith.feature.DebugScan.toggle();
					return 1;
				})));
			// /zp <name>: a player's DragSim profile. Players you've looked up before come first, online or not, then everyone the name list knows.
			dispatcher.register(ClientCommands.literal("zp").requires(s -> Config.get().zpCommand)
					.then(ClientCommands.argument("player", StringArgumentType.word()).suggests((c, b) -> {
						String typed = b.getRemaining().toLowerCase(java.util.Locale.ROOT);
						for (String n : Config.get().profileSearched) if (n.toLowerCase(java.util.Locale.ROOT).startsWith(typed)) b.suggest(n);
						return dev.zenith.core.CommandFix.<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>names().getSuggestions(c, b);
					}).executes(c -> {
						String who = StringArgumentType.getString(c, "player");
						Minecraft.getInstance().execute(() -> dev.zenith.profile.ProfileViewer.show(who));
						return 1;
					})));
			dispatcher.register(ClientCommands.literal("boop")
					.then(ClientCommands.argument("player", StringArgumentType.word())
							.suggests((c, b) -> SharedSuggestionProvider.suggest(online(), b))
							.executes(c -> {
								Social.boop(StringArgumentType.getString(c, "player"));
								return 1;
							})));
			for (Social.Action a : Social.Action.values()) {
				dispatcher.register(ClientCommands.literal(a.command)
						.then(ClientCommands.argument("player", StringArgumentType.word())
								.suggests((c, b) -> SharedSuggestionProvider.suggest(online(), b))
								.executes(c -> {
									Social.act(a, StringArgumentType.getString(c, "player"));
									return 1;
								})));
			}
	}

	private static void registerMenu(CommandDispatcher<FabricClientCommandSource> dispatcher, String name) {
		dispatcher.register(ClientCommands.literal(name)
				.executes(c -> {
					openMenu = true;
					return 1;
				})
				.then(ClientCommands.literal("help").executes(c -> {
					help();
					return 1;
				}))
				.then(ClientCommands.literal("customize").executes(c -> {
					// A tick later, so the closing chat doesn't take the screen down with it.
					Minecraft mc = Minecraft.getInstance();
					mc.schedule(dev.zenith.feature.custom.ItemCustomizer::openHeld);
					return 1;
				}))
				.then(ClientCommands.literal("hud").executes(c -> {
					openHud = true;
					return 1;
				}))
				.then(ClientCommands.literal("gui").executes(c -> {
					openHud = true;
					return 1;
				}))
				.then(ClientCommands.literal("mobinfo").executes(c -> {
					dev.zenith.feature.rift.AntiRift.report();
					return 1;
				}))
				.then(ClientCommands.literal("shots").executes(c -> {
					openShots = true;
					return 1;
				}))
				.then(ClientCommands.literal("friends").executes(c -> {
					openZenithFriends = true;
					return 1;
				}))
				.then(ClientCommands.literal("arcade").executes(c -> {
					openArcade = true;
					return 1;
				}))
				.then(ClientCommands.literal("answer")
						.then(ClientCommands.literal("send").executes(c -> {
							dev.zenith.feature.PublicChatGuard.answer(true);
							return 1;
						}))
						.then(ClientCommands.literal("skip").executes(c -> {
							dev.zenith.feature.PublicChatGuard.answer(false);
							return 1;
						})))
				.then(ClientCommands.literal("update").executes(c -> {
					dev.zenith.update.Updater.update();
					return 1;
				}).then(ClientCommands.literal("later").executes(c -> {
					dev.zenith.update.Updater.later();
					return 1;
				})).then(ClientCommands.literal("restart").executes(c -> {
					dev.zenith.update.Updater.restart();
					return 1;
				})).then(ClientCommands.literal("close").executes(c -> {
					dev.zenith.update.Updater.close();
					return 1;
				})))
				.then(ClientCommands.literal("waypoint")
						.then(ClientCommands.literal("remove").then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(c -> {
							String n = StringArgumentType.getString(c, "name");
							dev.zenith.core.Say.say(Waypoints.remove(n) ? "§7Removed waypoint §f" + n + "§7." : "§7No waypoint called §f" + n + "§7.");
							return 1;
						})))
						.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(c -> {
							Waypoints.save(StringArgumentType.getString(c, "name"));
							return 1;
						})))
				.then(ClientCommands.literal("effects").executes(c -> {
							dev.zenith.feature.ScytheEffects.listen();
							return 1;
						})
						.then(ClientCommands.literal("hide").then(ClientCommands.argument("kind", com.mojang.brigadier.arguments.StringArgumentType.word())
								.then(ClientCommands.argument("id", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> {
									dev.zenith.feature.ScytheEffects.hide(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "kind"),
											com.mojang.brigadier.arguments.StringArgumentType.getString(c, "id"));
									return 1;
								})))))
				.then(ClientCommands.literal("glint").executes(c -> {
							Minecraft.getInstance().execute(dev.zenith.feature.GlintItems::toggleHeld);
							return 1;
						})
						.then(ClientCommands.literal("clear").executes(c -> {
							Minecraft.getInstance().execute(dev.zenith.feature.GlintItems::clear);
							return 1;
						})))
				.then(ClientCommands.literal("leaderboard").executes(c -> {
					Minecraft mc = Minecraft.getInstance();
					mc.execute(() -> mc.setScreen(new dev.zenith.ui.LeaderboardScreen()));
					return 1;
				}))
				.then(ClientCommands.literal("givetoken").requires(s -> owner()).executes(c -> {
					Minecraft mc = Minecraft.getInstance();
					mc.execute(() -> {
						dev.zenith.feature.fun.PirateToken.find();
						dev.zenith.feature.Cosmetics.unlock("pirate");
						dev.zenith.feature.fun.TokenBoard.found();
					});
					return 1;
				}))
				// With /zp off, /z <name> opens the profile instead (and names show in its suggestions).
				// Not behind .requires: the chat box copies the command tree when it joins, so a switch flipped later would never show up.
				.then(ClientCommands.argument("player", StringArgumentType.word()).suggests((c, b) -> {
					if (Config.get().zpCommand) return b.buildFuture();
					String typed = b.getRemaining().toLowerCase(java.util.Locale.ROOT);
					for (String n : Config.get().profileSearched) if (n.toLowerCase(java.util.Locale.ROOT).startsWith(typed)) b.suggest(n);
					return dev.zenith.core.CommandFix.<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>names().getSuggestions(c, b);
				}).executes(c -> {
					String who = StringArgumentType.getString(c, "player");
					if (Config.get().zpCommand) {
						c.getSource().sendFeedback(net.minecraft.network.chat.Component.literal("§5[Zenith] §7Type §f/zp " + who + " §7to open a profile, or turn off \"/zp command\" in the Profile viewer settings to use /z " + who + "."));
						return 0;
					}
					Minecraft.getInstance().execute(() -> dev.zenith.profile.ProfileViewer.show(who));
					return 1;
				}))
				.then(ClientCommands.literal("importdrops").executes(c -> {
					Minecraft.getInstance().execute(() -> dev.zenith.core.Say.say(dev.zenith.feature.DsuImport.run()));
					return 1;
				}))
				.then(ClientCommands.literal("drops").executes(c -> {
					dev.zenith.feature.DsuImport.show(null);
					return 1;
				}).then(ClientCommands.argument("boss", StringArgumentType.greedyString())
						.suggests((c, b) -> SharedSuggestionProvider.suggest(dev.zenith.feature.DsuImport.bossNames(), b))
						.executes(c -> {
							dev.zenith.feature.DsuImport.show(StringArgumentType.getString(c, "boss"));
							return 1;
						})))
				.then(ClientCommands.literal("afk").executes(c -> {
					dev.zenith.feature.Afk.toggle();
					return 1;
				}))
				.then(ClientCommands.literal("waypoints").executes(c -> {
					var names = Waypoints.savedNames();
					dev.zenith.core.Say.say(names.isEmpty() ? "§7No saved waypoints. §f/z waypoint <name>§7 saves one where you stand." : "§7Saved waypoints: §f" + String.join("§7, §f", names));
					return 1;
				}).then(ClientCommands.literal("clear").executes(c -> {
					int n = Waypoints.count();
					Waypoints.clear();
					dev.zenith.core.Say.say("§7Cleared " + n + " waypoint" + (n == 1 ? "" : "s") + ".");
					return 1;
				}))));
	}

	/** The server owner's account, for owner-only commands. */
	private static boolean owner() {
		Minecraft mc = Minecraft.getInstance();
		return mc.getUser() != null && mc.getUser().getName().equalsIgnoreCase("DragSim");
	}

	/** /z with its arguments, for capitals the command system doesn't match (/Z HELP). */
	public static void runMenuCommand(String args) {
		String a = args.trim().toLowerCase(java.util.Locale.ROOT);
		if (a.isEmpty()) openMenu = true;
		else if (a.equals("help")) help();
		else if (a.equals("hud")) openHud = true;
		else if (a.equals("friends") || a.equals("zf")) openZenithFriends = true;
		else if (a.equals("arcade") || a.equals("games")) openArcade = true;
		else if (a.equals("update")) dev.zenith.update.Updater.update();
		else if (a.equals("update later")) dev.zenith.update.Updater.later();
		else if (a.equals("update restart")) dev.zenith.update.Updater.restart();
		else if (a.equals("update close")) dev.zenith.update.Updater.close();
		else if (dev.zenith.api.Ext.text(a, args)) {
		}
		else if (a.equals("waypoints clear")) {
			int n = Waypoints.count();
			Waypoints.clear();
			dev.zenith.core.Say.say("§7Cleared " + n + " waypoint" + (n == 1 ? "" : "s") + ".");
		} else dev.zenith.core.Say.say("§7Unknown: §f/z " + args + "§7. Try §f/z help§7.");
	}

	private static void help() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		mc.player.sendSystemMessage(Component.literal("§5§lZenith §r§8v" + Changelog.VERSION + " §7— commands"));
		for (String[] h : HELP) mc.player.sendSystemMessage(Component.literal(" §d" + h[0] + " §8· §7" + h[1]));
		if (dev.zenith.core.Staff.is()) for (String[] h : dev.zenith.api.Ext.help()) mc.player.sendSystemMessage(Component.literal(" §d" + h[0] + " §8· §7" + h[1]));
		mc.player.sendSystemMessage(Component.literal(" §7Chat commands (typed by anyone, answered by you): §d!" + String.join(" !",
				ChatCommands.COMMANDS.stream().map(ChatCommands.Command::name).toList())
				+ (ChatCommands.customNames().isEmpty() ? "" : " §7· yours: §d!" + String.join(" !", ChatCommands.customNames()))));
		mc.player.sendSystemMessage(Component.literal(" §7Menu key: §f" + Keys.name(MENU_KEY)));
	}

	private static List<String> online() {
		List<String> names = new ArrayList<>();
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) return names;
		connection.getOnlinePlayers().forEach(p -> {
			String n = p.getProfile().name();
			if (n != null && n.matches("\\w{1,16}")) names.add(n);
		});
		return names;
	}

	private void endTick(Minecraft mc) {
		if (openMenu) {
			openMenu = false;
			mc.setScreen(new ZenithScreen());
		}
		if (openHud) {
			openHud = false;
			mc.setScreen(new HudEditorScreen(null));
		}
		while (OFFHAND_KEY.consumeClick()) OffhandGuard.toggle();
		while (MEDIA_TOGGLE_KEY.consumeClick()) dev.zenith.feature.MediaPlayer.command("toggle");
		while (MEDIA_NEXT_KEY.consumeClick()) dev.zenith.feature.MediaPlayer.command("next");
		while (MEDIA_PREV_KEY.consumeClick()) dev.zenith.feature.MediaPlayer.command("prev");
		while (HIGH_FIVE_KEY.consumeClick()) Social.highFiveKey(mc);
		while (FRIENDS_KEY.consumeClick()) if (mc.screen == null) dev.zenith.ui.FriendsScreen.open(Config.get().friendsStyle);
		while (FRIENDS_PANEL_KEY.consumeClick()) if (mc.screen == null) dev.zenith.ui.FriendsScreen.open(Config.FriendsStyle.PANEL);
		if (openArcade) {
			openArcade = false;
			dev.zenith.arcade.ArcadeScreen.open();
		}
		if (openShots) {
			openShots = false;
			mc.setScreen(new dev.zenith.ui.ScreenshotGallery(null));
		}
		if (openFriends) {
			openFriends = false;
			dev.zenith.ui.FriendsScreen.open(Config.get().friendsStyle);
		}
		if (openZenithFriends) {
			openZenithFriends = false;
			dev.zenith.ui.ZenithFriendsScreen.open();
		}
		FakeMessages.tick(mc);
		CommandTools.tick(mc);
		while (MENU_KEY.consumeClick()) {
			if (mc.screen == null) mc.setScreen(new ZenithScreen());
		}
		while (SEETHROUGH_KEY.consumeClick()) dev.zenith.feature.SeeThrough.toggle();
		while (AFK_KEY.consumeClick()) dev.zenith.feature.Afk.toggle();
		dev.zenith.feature.SeeThrough.tick(mc);
		AutoClicker.tick(mc);
	}
}
