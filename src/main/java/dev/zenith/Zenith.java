package dev.zenith;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.zenith.api.Ext;
import dev.zenith.arcade.ArcadeScreen;
import dev.zenith.cape.Capes;
import dev.zenith.cape.WaveyCloth;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.CommandFix;
import dev.zenith.core.DragSimOnly;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.GroundLoot;
import dev.zenith.core.LootFeed;
import dev.zenith.core.Names;
import dev.zenith.core.Outbox;
import dev.zenith.core.Owner;
import dev.zenith.core.Say;
import dev.zenith.core.ServerStats;
import dev.zenith.core.Staff;
import dev.zenith.core.World;
import dev.zenith.feature.AbilityCooldowns;
import dev.zenith.feature.ActivePet;
import dev.zenith.feature.Advent;
import dev.zenith.feature.Afk;
import dev.zenith.feature.AnvilSound;
import dev.zenith.feature.AutoClicker;
import dev.zenith.feature.AutoReconnect;
import dev.zenith.feature.AutoSlayerSwap;
import dev.zenith.feature.AutoW;
import dev.zenith.feature.Badges;
import dev.zenith.feature.BestiaryScan;
import dev.zenith.feature.Borderless;
import dev.zenith.feature.ChatChannel;
import dev.zenith.feature.ChatCommands;
import dev.zenith.feature.ChatFilter;
import dev.zenith.feature.CommandTools;
import dev.zenith.feature.Cosmetics;
import dev.zenith.feature.CustomNames;
import dev.zenith.feature.DamageNumbers;
import dev.zenith.feature.DebugScan;
import dev.zenith.feature.DiscordPresence;
import dev.zenith.feature.Dopamine;
import dev.zenith.feature.RgbFilter;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.DsuImport;
import dev.zenith.feature.Emojis;
import dev.zenith.feature.ExtraKeys;
import dev.zenith.feature.FakeMessages;
import dev.zenith.feature.FireSale;
import dev.zenith.feature.FpsDisplay;
import dev.zenith.feature.Freelook;
import dev.zenith.feature.Friends;
import dev.zenith.feature.GlintItems;
import dev.zenith.feature.GlintStyle;
import dev.zenith.feature.HeldItemName;
import dev.zenith.feature.KillTimes;
import dev.zenith.feature.MagicFind;
import dev.zenith.feature.MediaPlayer;
import dev.zenith.feature.Meowmere;
import dev.zenith.feature.HideSpawnPlayers;
import dev.zenith.feature.HandCustomizer;
import dev.zenith.feature.NametagPopout;
import dev.zenith.feature.OffhandGuard;
import dev.zenith.feature.PetBinds;
import dev.zenith.feature.ProtectorAlert;
import dev.zenith.feature.ProtectorStatus;
import dev.zenith.feature.ProtectorWaypoint;
import dev.zenith.feature.PublicChatGuard;
import dev.zenith.feature.QuickJoin;
import dev.zenith.feature.RgbEverything;
import dev.zenith.feature.Screenshots;
import dev.zenith.feature.ScytheEffects;
import dev.zenith.feature.SeeThrough;
import dev.zenith.feature.SignKeys;
import dev.zenith.feature.SkillXp;
import dev.zenith.feature.SlayerSpawn;
import dev.zenith.feature.Social;
import dev.zenith.feature.StatBars;
import dev.zenith.feature.Status;
import dev.zenith.feature.ThirdPersonCrosshair;
import dev.zenith.feature.TopBar;
import dev.zenith.feature.WardrobeKeys;
import dev.zenith.feature.Waypoints;
import dev.zenith.feature.ZenithFriends;
import dev.zenith.feature.auction.AuctionSearch;
import dev.zenith.feature.chat.BossSpam;
import dev.zenith.feature.chat.ChatStack;
import dev.zenith.feature.chat.ChatTabs;
import dev.zenith.feature.chat.ChatWindows;
import dev.zenith.feature.chat.CloseMisses;
import dev.zenith.feature.chat.CopyChat;
import dev.zenith.feature.chat.DebugMessages;
import dev.zenith.feature.chat.HideDrops;
import dev.zenith.feature.chat.MessageAlert;
import dev.zenith.feature.chat.NameMention;
import dev.zenith.feature.chat.RngHighlight;
import dev.zenith.feature.combat.BossScan;
import dev.zenith.feature.combat.CryptZombies;
import dev.zenith.feature.combat.DragonAlerts;
import dev.zenith.feature.combat.DragonMath;
import dev.zenith.feature.combat.DragonTimer;
import dev.zenith.feature.combat.EndNodes;
import dev.zenith.feature.combat.EyeProtection;
import dev.zenith.feature.combat.FadedSouls;
import dev.zenith.feature.combat.GoopTimers;
import dev.zenith.feature.combat.SlayerBoss;
import dev.zenith.feature.combat.VoidgloomHelper;
import dev.zenith.feature.custom.ItemCustomizer;
import dev.zenith.feature.dungeon.ArrowAlign;
import dev.zenith.feature.dungeon.BloodRoom;
import dev.zenith.feature.dungeon.DoorBoxes;
import dev.zenith.feature.dungeon.DungeonMap;
import dev.zenith.feature.dungeon.KeyAlerts;
import dev.zenith.feature.dungeon.Lights;
import dev.zenith.feature.dungeon.LividHighlight;
import dev.zenith.feature.dungeon.RoomGlow;
import dev.zenith.feature.dungeon.RoomTrails;
import dev.zenith.feature.dungeon.ScoreHelper;
import dev.zenith.feature.dungeon.SimonSays;
import dev.zenith.feature.dungeon.TerminalHighlight;
import dev.zenith.feature.dungeon.Terminals;
import dev.zenith.feature.dungeon.puzzle.PuzzleSolvers;
import dev.zenith.feature.fun.Jumpscare;
import dev.zenith.feature.fun.PirateToken;
import dev.zenith.feature.fun.TokenBoard;
import dev.zenith.feature.fx.ParticleCosmetics;
import dev.zenith.feature.item.ArmorGuard;
import dev.zenith.feature.item.AuctionTotal;
import dev.zenith.feature.item.GlassInventory;
import dev.zenith.feature.item.MissingAccessories;
import dev.zenith.feature.item.SlotLock;
import dev.zenith.feature.mining.CorpseWaypoints;
import dev.zenith.feature.mining.DrillStatus;
import dev.zenith.feature.mining.ForgeRecent;
import dev.zenith.feature.mining.MiningSpread;
import dev.zenith.feature.mining.StarfallTrail;
import dev.zenith.feature.mining.WormholeExplorer;
import dev.zenith.feature.mining.WormholeWaypoint;
import dev.zenith.feature.price.AuctionSell;
import dev.zenith.feature.price.CacheProfit;
import dev.zenith.feature.price.DisturbedProfit;
import dev.zenith.feature.price.DragonProfit;
import dev.zenith.feature.price.IronmanPrices;
import dev.zenith.feature.price.ItemPrices;
import dev.zenith.feature.price.OrionProfit;
import dev.zenith.feature.price.ProtectorProfit;
import dev.zenith.feature.price.SackPrices;
import dev.zenith.feature.price.SlayerProfit;
import dev.zenith.feature.price.WardenProfit;
import dev.zenith.feature.price.ZealotProfit;
import dev.zenith.feature.recipe.MenuScan;
import dev.zenith.feature.recipe.RecipeScan;
import dev.zenith.feature.recipe.RecipeViewer;
import dev.zenith.feature.rift.AntiRift;
import dev.zenith.feature.rift.PhoenixAlert;
import dev.zenith.feature.rift.Rift;
import dev.zenith.feature.rift.RiftTimer;
import dev.zenith.feature.scene.DropScenes;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.feature.world.BlockSwaps;
import dev.zenith.feature.world.CameraOptions;
import dev.zenith.feature.world.EtherwarpOutline;
import dev.zenith.feature.world.NoExplosions;
import dev.zenith.feature.world.NoFog;
import dev.zenith.hoard.HoardLink;
import dev.zenith.profile.ItemScan;
import dev.zenith.profile.ProfileViewer;
import dev.zenith.share.Looks;
import dev.zenith.share.Sync;
import dev.zenith.storage.AutoCheck;
import dev.zenith.storage.InventoryPreview;
import dev.zenith.storage.SnapshotStore;
import dev.zenith.storage.StorageOverview;
import dev.zenith.storage.StoragePreview;
import dev.zenith.storage.StorageSearch;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.ArrayListHud;
import dev.zenith.ui.CloseGameButton;
import dev.zenith.ui.FriendsScreen;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudEditorScreen;
import dev.zenith.ui.InfoHuds;
import dev.zenith.ui.LeaderboardScreen;
import dev.zenith.ui.MessageToasts;
import dev.zenith.ui.PauseButtons;
import dev.zenith.ui.ScreenshotGallery;
import dev.zenith.ui.ScreenshotPreview;
import dev.zenith.ui.StatusHud;
import dev.zenith.ui.Toasts;
import dev.zenith.ui.ZenithFriendsScreen;
import dev.zenith.ui.ZenithScreen;
import dev.zenith.update.Updater;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Join;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping.Category;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Zenith implements ClientModInitializer {
   public static final String ID = "zenith";
   public static final Logger LOG = LoggerFactory.getLogger("Zenith");
   public static final Category CATEGORY = Category.register(Identifier.fromNamespaceAndPath("zenith", "zenith"));
   public static final KeyMapping MENU_KEY = key("menu", 345);
   public static final KeyMapping SEETHROUGH_KEY = key("seethrough", -1);
   public static final KeyMapping AFK_KEY = key("afk", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping RECAP_KEY = key("recap", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping PARTY_KEY = key("party", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping CLIP_KEY = key("clip", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping LISTEN_KEY = key("clipListen", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping UPGRADES_KEY = key("upgrades", org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL);
   public static final KeyMapping RECIPE_KEY = key("recipe", 82);
   public static final KeyMapping USES_KEY = key("recipeUses", 85);
   public static final KeyMapping CUSTOMIZE_KEY = key("customize", 67);
   public static final KeyMapping CUSTOMIZE_OPEN_KEY = key("customizeopen", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping LOADOUT_KEY = key("loadout", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping FREELOOK_KEY = key("freelook", 342);
   public static final KeyMapping LEFT_KEY = key("clickerLeft", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping RIGHT_KEY = key("clickerRight", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping GAMBLE_SKIP_KEY = key("gamble_skip", 259);
   public static final KeyMapping OFFHAND_KEY = key("offhand", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping MEDIA_TOGGLE_KEY = key("media_toggle", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping MEDIA_NEXT_KEY = key("media_next", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping MEDIA_PREV_KEY = key("media_prev", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping EMOTE_KEY = key("emoteWheel", 71);
   public static final KeyMapping HIGH_FIVE_KEY = key("highFive", 72);
   public static final KeyMapping WORMHOLE_MAP_KEY = key("wormholeMap", 77);
   public static final KeyMapping ATTACK_KEY = key("attack", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping USE_KEY = key("use", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping FRIENDS_KEY = key("friends", InputConstants.UNKNOWN.getValue());
   public static final KeyMapping FRIENDS_PANEL_KEY = key("friendsPanel", InputConstants.UNKNOWN.getValue());
   private static final String[][] HELP = new String[][]{
      {"/z, /zenith", "Open the Zenith menu (any capitals)"},
      {"/z help", "This list"},
      {"/zenith on, /zenith off", "DragSim's data channel. On by itself on DragSim until you turn it off"},
      {"/boop <name>", "Send someone a Boop!"},
      {"/hug <name>", "Send someone a hug"},
      {"/poke <name>", "Poke someone"},
      {"/slap <name>", "Slap someone with a fish"},
      {"/fake <message>", "A fake chat line only you see (& color codes)"},
      {"/fake", "The fake message editor and templates"},
      {"/fake template <name>", "Show a saved template"},
      {"/z clip", "Save the last moments as a video (Zenith Clip That)"},
      {"/z clips", "Your saved clips"},
      {"/z loadout [name]", "Your saved item looks, or put one on by name"},
      {"/z hud, /z gui", "Move the HUD elements"},
      {"/z update", "Install the newest Zenith (when there is one)"},
      {"/z waypoint <name>", "Save a waypoint where you stand (it stays until you remove it)"},
      {"/z waypoint remove <name>", "Remove a saved waypoint"},
      {"/z waypoints", "List your saved waypoints"},
      {"/z waypoints clear", "Remove every waypoint"},
      {"/z afk", "Start or stop DragSim AFK mode"},
      {"/z afk credits", "The dragon credits you've earned while AFK"},
      {"/zv <player>", "Open a DragSim profile, even when /zp is turned off"},
      {"/z emote [name]", "Preview, play, join or stop an emote"},
      {"/z achievements", "View achievements and spend points in the shop"},
      {"/gradient", "Preview and save your rank and name colors"},
      {"/zp <player>", "A player's DragSim profile: stats, inventory, storage, pets"},
      {"/z gamble", "Drop Gamble: a prize wheel for Wormhole Cores, and a wheel, reel, slots or cards for each boss"},
      {"/z leaderboard", "Who has found a pirate token, and how many times"},
      {"/z effects", "Lists the particles and sounds near you for 5 seconds, with a button to hide each"},
      {"/zpf or /z party", "Open the party finder. Add a saved setup's name to host it at once"},
      {"/f list", "Open your friends list (the menu, when it's on)"},
      {"/zf or /z friends", "Open Zenith friends: chat and requests"}
   };
   private static boolean announced;
   private static boolean openMenu;
   private static boolean openHud;
   private static boolean openFriends;
   private static boolean openZenithFriends;
   private static boolean openArcade;
   private static boolean openShots;

   private static KeyMapping key(String name, int glfwKey) {
      return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.zenith." + name, Type.KEYSYM, glfwKey, CATEGORY));
   }

   public void onInitializeClient() {
      dev.zenith.core.Gate.init();
      dev.zenith.ui.Scrollbar.init();
      Config.load();
      dev.zenith.core.Manners.init();
      Changelog.check();
      Features.register(new Gamble());
      Features.register(new DropAlerts());
      Features.register(new RoomTrails());
      Features.register(new KeyAlerts());
      Features.register(new RoomGlow());
      Features.register(new DungeonMap());
      Features.register(new ScoreHelper());
      Features.register(new Terminals());
      Features.register(new TerminalHighlight());
      Features.register(new SimonSays());
      Features.register(new Lights());
      Features.register(new ArrowAlign());
      Features.register(new CopyChat());
      Features.register(new NameMention());
      Features.register(new RngHighlight());
      Features.register(new MessageAlert());
      Features.register(new ChatStack());
      Features.register(new BossSpam());
      Features.register(new HideDrops());
      Features.register(new CloseMisses());
      Features.register(new DebugMessages());
      Features.register(new CorpseWaypoints());
      Features.register(new WormholeWaypoint());
      Features.register(new WormholeExplorer());
      Features.register(new dev.zenith.feature.mining.WormholeRuns());
      Features.register(new dev.zenith.feature.mining.PowderTracker());
      Features.register(new dev.zenith.feature.mining.PowderChestAlert());
      Features.register(new dev.zenith.feature.starfall.Starfall());
      Features.register(new StarfallTrail());
      Features.register(new dev.zenith.feature.starfall.OrionSpam());
      Features.register(new dev.zenith.feature.starfall.OrionHealth());
      Features.register(new dev.zenith.feature.starfall.OphionTracker());
      Features.register(new ChatTabs());
      Features.register(new PuzzleSolvers());
      Features.register(new ChatWindows());
      Features.register(new IronmanPrices());
      Features.register(new ItemPrices());
      Features.register(new AuctionSell());
      Features.register(new dev.zenith.feature.price.DropHistory());
      Features.register(new dev.zenith.feature.price.DryStreaks());
      Features.register(new dev.zenith.feature.price.SessionRecap());
      Features.register(new dev.zenith.feature.price.Achievements());
      Features.register(new SlayerProfit());
      Features.register(new ZealotProfit());
      Features.register(new CacheProfit());
      Features.register(new dev.zenith.feature.StashAlert());
      Features.register(new dev.zenith.feature.price.StashValue());
      Features.register(new dev.zenith.feature.price.SatchelLoot());
      Features.register(new dev.zenith.feature.price.CoreLoot());
      Features.register(new DisturbedProfit());
      Features.register(new ProtectorProfit());
      Features.register(new WardenProfit());
      Features.register(new DragonProfit());
      Features.register(new OrionProfit());
      Features.register(new SackPrices());
      Features.register(new RecipeViewer());
      Features.register(new ActivePet());
      Features.register(new AuctionSearch());
      Features.register(new SignKeys());
      Features.register(new Screenshots());
      Features.register(new dev.zenith.feature.party.PartyFinder());
      Features.register(new dev.zenith.feature.party.PartyPanel());
      Features.register(new dev.zenith.feature.clip.ClipThat());
      Features.register(new dev.zenith.feature.clip.ClipVoice());
      Features.register(new StatBars());
      Features.register(new MagicFind());
      Features.register(new SkillXp());
      Features.register(new KillTimes());
      Features.register(new dev.zenith.feature.CommunityUpgrades());
      Features.register(new FpsDisplay());
      Rift.init();
      Features.register(new AntiRift());
      Features.register(new RiftTimer());
      Features.register(new PhoenixAlert());
      Features.register(new dev.zenith.feature.rift.GoopPetAlert());
      Features.register(new RgbEverything());
      Features.register(new ProtectorStatus());
      Features.register(new ProtectorAlert());
      Features.register(new ProtectorWaypoint());
      Features.register(new TopBar());
      Features.register(new SlayerSpawn());
      Features.register(new ItemCustomizer());
      Features.register(new VoidgloomHelper());
      Features.register(new SlayerBoss());
      Features.register(new FadedSouls());
      Features.register(new DragonTimer());
      Features.register(new dev.zenith.feature.DragonInfo());
      Features.register(new EyeProtection());
      Features.register(new DragonMath());
      Features.register(new EndNodes());
      Features.register(new GoopTimers());
      Features.register(new DragonAlerts());
      Features.register(new NametagPopout());
      Features.register(new dev.zenith.feature.PopupEditor());
      Features.register(new ThirdPersonCrosshair());
      Features.register(new dev.zenith.feature.AutoSprint());
      Features.register(new AnvilSound());
      Features.register(new dev.zenith.feature.WolfSounds());
      Features.register(new CryptZombies());
      Features.register(new dev.zenith.feature.combat.WolfGlow());
      Features.register(new WardrobeKeys());
      CloseGameButton.init();
      dev.zenith.feature.KillDing.init();
      Features.register(new AutoSlayerSwap());
      Features.register(new BloodRoom());
      Features.register(new LividHighlight());
      Features.register(new DoorBoxes());
      Features.register(new DrillStatus());
      Features.register(new dev.zenith.feature.ArmorDisplay());
      Features.register(new ForgeRecent());
      Features.register(new MiningSpread());
      Features.register(new AbilityCooldowns());
      Features.register(new SlotLock());
      Features.register(new dev.zenith.feature.item.InventoryButtons());
      Features.register(new ArmorGuard());
      Features.register(new GlassInventory());
      Features.register(new dev.zenith.feature.pack.AnimatedInventory());
      Features.register(new AuctionTotal());
      Features.register(new MissingAccessories());
      SlotLock.lockKey = key("lock_slot", 76);
      Features.register(new CameraOptions());
      Features.register(new HideSpawnPlayers());
      Features.register(new dev.zenith.feature.fx.KillEffects());
      Features.register(new dev.zenith.feature.emote.Emotes());
      Features.register(new RgbFilter());
      Features.register(new HandCustomizer());
      Features.register(new NoFog());
      Features.register(new NoExplosions());
      Features.register(new dev.zenith.feature.world.HideBlockBits());
      Features.register(new EtherwarpOutline());
      Features.register(new BlockSwaps());
      Features.register(new dev.zenith.feature.dungeon.ChestProfit());
      Features.load();
      DragSimOnly.init();
      Area.init();
      Chat.init();
      ZenithChannel.init();
      LootFeed.init();
      GroundLoot.init();
      World.init();

      for (Feature f : Features.all()) {
         f.init();
      }

      HeldItemName.init();
      Ext.ready();
      Outbox.init();
      ServerStats.init();
      ChatCommands.init();
      Borderless.init();
      DiscordPresence.init();
      Dopamine.init();
      Meowmere.init();
      ChatChannel.init();
      MessageToasts.init();
      PublicChatGuard.init();
      Waypoints.init();
      dev.zenith.feature.starfall.OphionScan.init();
      Names.init();
      DsuImport.init();
      ProfileViewer.init();
      TokenBoard.init();
      Afk.init();
      AutoReconnect.init();
      AutoW.init();
      Friends.init();
      HoardLink.init();
      Emojis.init();
      CustomNames.init();
      ChatFilter.init();
      Advent.init();
      WaveyCloth.init();
      DropScenes.init();
      StoragePreview.init();
      SnapshotStore.init();
      StorageSearch.init();
      StorageOverview.init();
      AutoCheck.init();
      GlintStyle.init();
      InventoryPreview.init();
      DamageNumbers.init();
      PirateToken.init();
      Jumpscare.init();
      PauseButtons.init();
      Cosmetics.init();
      Status.init();
      dev.zenith.ui.GradientScreen.initMenu();
      ClientTickEvents.END_CLIENT_TICK.register(mc -> CommandFix.tick());
      Looks.init();
      Sync.init();
      ParticleCosmetics.init();
      dev.zenith.feature.pack.AnimatedTextures.init();
      Badges.init();
      ScytheEffects.init();
      PetBinds.init();
      Freelook.init();
      OffhandGuard.init();
      MediaPlayer.init();
      dev.zenith.ui.ChatHudDrag.init();
      QuickJoin.init();
      FireSale.init();
      Social.init();
      CommandTools.init();
      Hud.register(new StatusHud());
      Hud.register(new ArrayListHud());
      Hud.register(Toasts.HUD);
      InfoHuds.init();
      Capes.init();
      ZenithFriends.init();
      Updater.init();
      ClientTickEvents.START_CLIENT_TICK.register(ExtraKeys::tick);
      ClientTickEvents.END_CLIENT_TICK.register(this::endTick);
      TestMode.init();
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, mc) -> {
         AutoClicker.reset();
         Waypoints.clear();
      });
      ClientPlayConnectionEvents.JOIN
         .register(
            (Join)(handler, sender, mc) -> {
               if (!announced && Changelog.anyNew()) {
                  announced = true;
                  mc.execute(
                     () -> {
                        if (mc.player != null) {
                           mc.player
                              .sendSystemMessage(
                                 Component.literal("§5§lZenith §r§7updated to §fv" + Changelog.VERSION + "§7. Open §f/z§7 and look for the §dNEW§7 badges, or see §fWhat's New§7.")
                              );
                        }
                     }
                  );
               }
            }
         );
      ClientCommandRegistrationCallback.EVENT.register((ClientCommandRegistrationCallback)(dispatcher, ctx) -> {
         Set<String> before = new HashSet<>();
         dispatcher.getRoot().getChildren().forEach(n -> before.add(n.getName()));

         try {
            zenithCommands(dispatcher);
         } finally {
            dispatcher.getRoot().getChildren().forEach(n -> {
               if (!before.contains(n.getName())) {
                  CommandFix.ownRoot(n.getName());
                  dev.zenith.core.Gate.guard(n);
               }
            });
         }
      });
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("zenith", "status"), (g, delta) -> {
         boolean storage = StorageOverview.active(Minecraft.getInstance().screen);
         SeeThrough.crosshair(g);
         ThirdPersonCrosshair.draw(g);
         if (!storage && !DragSimOnly.hidden()) {
            Hud.drawAll(g);
         }

         Gamble.paint(g);
         TestMode.banner(g);
         if ((storage || DragSimOnly.hidden()) && !Hud.editing()) Hud.draw(g, Toasts.HUD, false);
         MessageToasts.drawHud(g);
         Social.drawConfetti(g);
         ScreenshotPreview.drawHud(g);
      });
   }

   private static void zenithCommands(CommandDispatcher<FabricClientCommandSource> dispatcher) {
      FakeMessages.registerCommand(dispatcher);
      registerMenu(dispatcher, "z");
      registerMenu(dispatcher, "zenith");
      dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal("zf").executes(c -> {
         openZenithFriends = true;
         return 1;
      }));

      for (String name : new String[]{"z", "zenith"}) {
         dispatcher.register(
            (LiteralArgumentBuilder)ClientCommands.literal(name)
               .then(((LiteralArgumentBuilder)ClientCommands.literal("scanitems").requires(src -> Owner.is())).executes(c -> {
                  ItemScan.start();
                  return 1;
               }))
         );
      }

      for (String name : new String[]{"z", "zenith"}) {
         channelCommands(dispatcher, name);
      }

      dispatcher.register(partyCommand("zpf"));
      for (String name : new String[]{"z", "zenith"}) {
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(partyCommand("party")));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(ClientCommands.literal("emote")
            .executes(c -> { Minecraft.getInstance().schedule(dev.zenith.ui.EmoteScreen::open); return 1; })
            .then(ClientCommands.argument("move", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
               .suggests((c,b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.zenith.feature.emote.Emotes.names(), b))
               .executes(c -> {
                  String move=c.getArgument("move",String.class);
                  Minecraft.getInstance().schedule(() -> dev.zenith.feature.emote.Emotes.command(move));
                  return 1;
               }))));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(ClientCommands.literal("loadout")
            .executes(c -> { Minecraft.getInstance().schedule(dev.zenith.feature.custom.Loadouts::open); return 1; })
            .then(ClientCommands.argument("loadout", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
               .suggests((c,b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(dev.zenith.feature.custom.Loadouts.names(), b))
               .executes(c -> {
                  String wanted=c.getArgument("loadout",String.class);
                  Minecraft.getInstance().schedule(() -> dev.zenith.feature.custom.Loadouts.wear(wanted));
                  return 1;
               }))));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(ClientCommands.literal("achievements").executes(c -> {
            Minecraft.getInstance().schedule(dev.zenith.ui.AchievementScreen::open);
            return 1;
         })));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(ClientCommands.literal("popups").executes(c -> {
            Minecraft.getInstance().schedule(dev.zenith.ui.PopupScreen::open);
            return 1;
         })));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(ClientCommands.literal("starfall").executes(c -> {
            Minecraft.getInstance().schedule(dev.zenith.ui.StarfallScreen::open);
            return 1;
         })));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(ClientCommands.literal("recap").executes(c -> {
            Minecraft.getInstance().schedule(dev.zenith.ui.RecapScreen::open);
            return 1;
         })));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(ClientCommands.literal("clip").executes(c -> {
            dev.zenith.feature.clip.ClipThat.ask("Command");
            return 1;
         })));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(ClientCommands.literal("clips").executes(c -> {
            Minecraft.getInstance().schedule(dev.zenith.feature.clip.ClipGallery::open);
            return 1;
         })));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(((LiteralArgumentBuilder)ClientCommands.literal("cliptest").requires(src -> Owner.is())).executes(c -> {
            Minecraft.getInstance().schedule(dev.zenith.feature.clip.ClipTestScreen::open);
            return 1;
         })));
         dispatcher.register((LiteralArgumentBuilder)ClientCommands.literal(name).then(ClientCommands.literal("recipes").then(ClientCommands.literal("orion").executes(c -> {
            Minecraft.getInstance().schedule(RecipeViewer::browseOrion);
            return 1;
         })).then(ClientCommands.literal("dragons").executes(c -> {
            Minecraft.getInstance().schedule(RecipeViewer::browseDragons);
            return 1;
         })).executes(c -> {
            Minecraft.getInstance().schedule(RecipeViewer::browse);
            return 1;
         })));
      }

      for (String name : new String[]{"z", "zenith"}) {
         dispatcher.register(
            (LiteralArgumentBuilder)ClientCommands.literal(name)
               .then(((LiteralArgumentBuilder)ClientCommands.literal("scanrecipes").requires(src -> Owner.is())).executes(c -> {
                  Minecraft.getInstance().schedule(RecipeScan::toggle);
                  return 1;
               }))
         );
         dispatcher.register(
            (LiteralArgumentBuilder)ClientCommands.literal(name)
               .then(((LiteralArgumentBuilder)ClientCommands.literal("scanmenus").requires(src -> Owner.is())).executes(c -> {
                  Minecraft.getInstance().schedule(MenuScan::toggle);
                  return 1;
               }))
         );
         dispatcher.register(
            (LiteralArgumentBuilder)ClientCommands.literal(name)
               .then(((LiteralArgumentBuilder)ClientCommands.literal("scanboss").requires(src -> Owner.is())).executes(c -> {
                  Minecraft.getInstance().schedule(BossScan::toggle);
                  return 1;
               }))
         );
      }

      for (String name : new String[]{"z", "zenith"}) {
         dispatcher.register(
            (LiteralArgumentBuilder)ClientCommands.literal(name)
               .then(((LiteralArgumentBuilder)ClientCommands.literal("scanbestiary").requires(src -> Owner.is())).executes(c -> {
                  Minecraft.getInstance().schedule(BestiaryScan::toggle);
                  return 1;
               }))
         );
      }

      for (String name : new String[]{"z", "zenith"}) {
         dispatcher.register(
            (LiteralArgumentBuilder)ClientCommands.literal(name)
               .then(((LiteralArgumentBuilder)ClientCommands.literal("scandebug").requires(src -> Owner.is())).executes(c -> {
                  DebugScan.toggle();
                  return 1;
               }))
         );
      }

      for (String alias : new String[]{"zp", "zv"}) {
         dispatcher.register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(alias).requires(s -> alias.equals("zv") || Config.get().zpCommand))
               .then(ClientCommands.argument("player", StringArgumentType.word()).suggests((c, b) -> {
                  String typed = b.getRemaining().toLowerCase(Locale.ROOT);

                  for (String n : Config.get().profileSearched) {
                     if (n.toLowerCase(Locale.ROOT).startsWith(typed)) {
                        b.suggest(n);
                     }
                  }

                  return CommandFix.names().getSuggestions((com.mojang.brigadier.context.CommandContext)c, b);
               }).executes(c -> {
                  String who = StringArgumentType.getString(c, "player");
                  Minecraft.getInstance().execute(() -> ProfileViewer.show(who));
                  return 1;
               }))
         );
      }
      dispatcher.register(
         (LiteralArgumentBuilder)ClientCommands.literal("boop")
            .then(
               ClientCommands.argument("player", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(online(), b)).executes(c -> {
                  Social.boop(StringArgumentType.getString(c, "player"));
                  return 1;
               })
            )
      );

      for (Social.Action a : Social.Action.values()) {
         dispatcher.register(
            (LiteralArgumentBuilder)ClientCommands.literal(a.command)
               .then(
                  ClientCommands.argument("player", StringArgumentType.word())
                     .suggests((c, b) -> SharedSuggestionProvider.suggest(online(), b))
                     .executes(c -> {
                        Social.act(a, StringArgumentType.getString(c, "player"));
                        return 1;
                     })
               )
         );
      }
   }

   private static void channelCommands(CommandDispatcher<FabricClientCommandSource> dispatcher, String name) {
      LiteralArgumentBuilder<FabricClientCommandSource> root = (LiteralArgumentBuilder<FabricClientCommandSource>)((LiteralArgumentBuilder)ClientCommands.literal(
               name
            )
            .then(ClientCommands.literal("on").executes(c -> {
               ZenithChannel.choose(true);
               return 1;
            })))
         .then(ClientCommands.literal("off").executes(c -> {
            ZenithChannel.choose(false);
            return 1;
         }));

      for (String read : ZenithChannel.READS) {
         root.then(ClientCommands.literal(read).executes(c -> {
            ZenithChannel.type(read);
            return 1;
         }));
      }

      LiteralArgumentBuilder<FabricClientCommandSource> export = ClientCommands.literal("export");

      for (String kind : new String[]{"items", "recipes", "bestiary"}) {
         export.then(ClientCommands.literal(kind).executes(c -> {
            ZenithChannel.type("export " + kind);
            return 1;
         }));
      }

      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)root.then(export))
            .then(
               ((LiteralArgumentBuilder)ClientCommands.literal("test").executes(c -> {
                     Minecraft.getInstance().schedule(() -> TestMode.command(""));
                     return 1;
                  }))
                  .then(
                     ClientCommands.argument("test", StringArgumentType.word())
                        .suggests((c, b) -> Staff.is() ? SharedSuggestionProvider.suggest(TestMode.ids(), b) : b.buildFuture())
                        .executes(c -> {
                           String which = StringArgumentType.getString(c, "test");
                           Minecraft.getInstance().schedule(() -> TestMode.command(which));
                           return 1;
                        })
                  )
            )
      );
   }

   private static void registerMenu(CommandDispatcher<FabricClientCommandSource> dispatcher, String name) {
      dispatcher.register(
         (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal(
                                                                              name
                                                                           )
                                                                           .executes(c -> {
                                                                              openMenu = true;
                                                                              return 1;
                                                                           }))
                                                                        .then(ClientCommands.literal("gamble").executes(c -> {
                                                                           Minecraft mc = Minecraft.getInstance();
                                                                           mc.schedule(() -> mc.setScreen(ZenithScreen.at("gamble")));
                                                                           return 1;
                                                                        })))
                                                                     .then(ClientCommands.literal("help").executes(c -> {
                                                                        help();
                                                                        return 1;
                                                                     })))
                                                                  .then(ClientCommands.literal("customize").executes(c -> {
                                                                     Minecraft mc = Minecraft.getInstance();
                                                                     mc.schedule(ItemCustomizer::openHeld);
                                                                     return 1;
                                                                  })))
                                                               .then(ClientCommands.literal("hud").executes(c -> {
                                                                  openHud = true;
                                                                  return 1;
                                                               })))
                                                            .then(ClientCommands.literal("gui").executes(c -> {
                                                               openHud = true;
                                                               return 1;
                                                            })))
                                                         .then(ClientCommands.literal("mobinfo").executes(c -> {
                                                            AntiRift.report();
                                                            return 1;
                                                         })))
                                                      .then(ClientCommands.literal("shots").executes(c -> {
                                                         openShots = true;
                                                         return 1;
                                                      })))
                                                   .then(ClientCommands.literal("friends").executes(c -> {
                                                      openZenithFriends = true;
                                                      return 1;
                                                   })))
                                                .then(ClientCommands.literal("arcade").executes(c -> {
                                                   openArcade = true;
                                                   return 1;
                                                })))
                                             .then(
                                                ((LiteralArgumentBuilder)ClientCommands.literal("answer").then(ClientCommands.literal("send").executes(c -> {
                                                   PublicChatGuard.answer(true);
                                                   return 1;
                                                }))).then(ClientCommands.literal("skip").executes(c -> {
                                                   PublicChatGuard.answer(false);
                                                   return 1;
                                                }))
                                             ))
                                          .then(
                                             ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)ClientCommands.literal("update")
                                                         .executes(c -> {
                                                            Updater.update();
                                                            return 1;
                                                         }))
                                                      .then(ClientCommands.literal("later").executes(c -> {
                                                         Updater.later();
                                                         return 1;
                                                      })))
                                                   .then(ClientCommands.literal("restart").executes(c -> {
                                                      Updater.restart();
                                                      return 1;
                                                   })))
                                                .then(ClientCommands.literal("close").executes(c -> {
                                                   Updater.close();
                                                   return 1;
                                                }))
                                          ))
                                       .then(
                                          ((LiteralArgumentBuilder)ClientCommands.literal("waypoint")
                                                .then(
                                                   ClientCommands.literal("remove")
                                                      .then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(c -> {
                                                         String n = StringArgumentType.getString(c, "name");
                                                         Say.say(
                                                            Waypoints.remove(n) ? "§7Removed waypoint §f" + n + "§7." : "§7No waypoint called §f" + n + "§7."
                                                         );
                                                         return 1;
                                                      }))
                                                ))
                                             .then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(c -> {
                                                Waypoints.save(StringArgumentType.getString(c, "name"));
                                                return 1;
                                             }))
                                       ))
                                    .then(
                                       ((LiteralArgumentBuilder)ClientCommands.literal("effects").executes(c -> {
                                             ScytheEffects.listen();
                                             return 1;
                                          }))
                                          .then(
                                             ClientCommands.literal("hide")
                                                .then(
                                                   ClientCommands.argument("kind", StringArgumentType.word())
                                                      .then(ClientCommands.argument("id", StringArgumentType.greedyString()).executes(c -> {
                                                         ScytheEffects.hide(StringArgumentType.getString(c, "kind"), StringArgumentType.getString(c, "id"));
                                                         return 1;
                                                      }))
                                                )
                                          )
                                    ))
                                 .then(((LiteralArgumentBuilder)ClientCommands.literal("glint").executes(c -> {
                                    Minecraft.getInstance().execute(GlintItems::toggleHeld);
                                    return 1;
                                 })).then(ClientCommands.literal("clear").executes(c -> {
                                    Minecraft.getInstance().execute(GlintItems::clear);
                                    return 1;
                                 }))))
                              .then(ClientCommands.literal("leaderboard").executes(c -> {
                                 Minecraft mc = Minecraft.getInstance();
                                 mc.execute(() -> mc.setScreen(new LeaderboardScreen()));
                                 return 1;
                              })))
                           .then(((LiteralArgumentBuilder)ClientCommands.literal("givetoken").requires(s -> owner())).executes(c -> {
                              Minecraft mc = Minecraft.getInstance();
                              mc.execute(() -> {
                                 PirateToken.find();
                                 Cosmetics.unlock("pirate");
                                 TokenBoard.found();
                              });
                              return 1;
                           })))
                        .then(
                           ClientCommands.argument("player", StringArgumentType.word())
                              .suggests((c, b) -> {
                                 if (Config.get().zpCommand) {
                                    return b.buildFuture();
                                 } else {
                                    String typed = b.getRemaining().toLowerCase(Locale.ROOT);

                                    for (String n : Config.get().profileSearched) {
                                       if (n.toLowerCase(Locale.ROOT).startsWith(typed)) {
                                          b.suggest(n);
                                       }
                                    }

                                    return CommandFix.names().getSuggestions((com.mojang.brigadier.context.CommandContext)c, b);
                                 }
                              })
                              .executes(
                                 c -> {
                                    String who = StringArgumentType.getString(c, "player");
                                    if (Config.get().zpCommand) {
                                       ((FabricClientCommandSource)c.getSource())
                                          .sendFeedback(
                                             Component.literal(
                                                "§5[Zenith] §7Type §f/zp "
                                                   + who
                                                   + " §7to open a profile, or turn off \"/zp command\" in the Profile viewer settings to use /z "
                                                   + who
                                                   + "."
                                             )
                                          );
                                       return 0;
                                    } else {
                                       Minecraft.getInstance().execute(() -> ProfileViewer.show(who));
                                       return 1;
                                    }
                                 }
                              )
                        ))
                     .then(ClientCommands.literal("importdrops").executes(c -> {
                        Minecraft.getInstance().execute(() -> Say.say(DsuImport.run()));
                        return 1;
                     })))
                  .then(
                     ((LiteralArgumentBuilder)ClientCommands.literal("drops").executes(c -> {
                           DsuImport.show(null);
                           return 1;
                        }))
                        .then(
                           ClientCommands.argument("boss", StringArgumentType.greedyString())
                              .suggests((c, b) -> SharedSuggestionProvider.suggest(DsuImport.bossNames(), b))
                              .executes(c -> {
                                 DsuImport.show(StringArgumentType.getString(c, "boss"));
                                 return 1;
                              })
                        )
                  ))
               .then(ClientCommands.literal("afk").executes(c -> {
                  Afk.toggle();
                  return 1;
               }).then(ClientCommands.literal("credits").executes(c -> {
                  Minecraft.getInstance().schedule(() -> dev.zenith.feature.AfkCredits.open(null));
                  return 1;
               }))))
            .then(
               ((LiteralArgumentBuilder)ClientCommands.literal("waypoints")
                     .executes(
                        c -> {
                           List<String> names = Waypoints.savedNames();
                           Say.say(
                              names.isEmpty()
                                 ? "§7No saved waypoints. §f/z waypoint <name>§7 saves one where you stand."
                                 : "§7Saved waypoints: §f" + String.join("§7, §f", names)
                           );
                           return 1;
                        }
                     ))
                  .then(ClientCommands.literal("clear").executes(c -> {
                     int n = Waypoints.count();
                     Waypoints.clear();
                     Say.say("§7Cleared " + n + " waypoint" + (n == 1 ? "" : "s") + ".");
                     return 1;
                  }))
            )
      );
   }

   private static LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> partyCommand(String name) {
      return ClientCommands.literal(name).executes(c -> {
         Minecraft.getInstance().schedule(dev.zenith.feature.party.PartyScreen::open);
         return 1;
      }).then(ClientCommands.argument("setup", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).suggests((c, b) -> {
         String typed = b.getRemaining().toLowerCase(Locale.ROOT);
         for (var l : dev.zenith.feature.party.PartyBook.get().presets) if (l.name().toLowerCase(Locale.ROOT).startsWith(typed)) b.suggest(l.name());
         return b.buildFuture();
      }).executes(c -> {
         String words = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "setup");
         Minecraft.getInstance().schedule(() -> dev.zenith.feature.party.PartyFinder.quick(words));
         return 1;
      }));
   }

   private static boolean owner() {
      Minecraft mc = Minecraft.getInstance();
      return mc.getUser() != null && mc.getUser().getName().equalsIgnoreCase("DragSim");
   }

   public static void runMenuCommand(String args) {
      String a = args.trim().toLowerCase(Locale.ROOT);
      if (dev.zenith.core.Gate.locked() && !a.startsWith("update")) {
         dev.zenith.core.Gate.tell();
         return;
      }
      if (a.isEmpty()) {
         openMenu = true;
      } else if (a.equals("help")) {
         help();
      } else if (a.equals("hud")) {
         openHud = true;
      } else if (a.equals("test") || a.startsWith("test ")) {
         Minecraft.getInstance().schedule(() -> TestMode.command(a.substring(4)));
      } else if (a.equals("friends") || a.equals("zf")) {
         openZenithFriends = true;
      } else if (a.equals("arcade") || a.equals("games")) {
         openArcade = true;
      } else if (a.equals("update")) {
         Updater.update();
      } else if (a.equals("update later")) {
         Updater.later();
      } else if (a.equals("update restart")) {
         Updater.restart();
      } else if (a.equals("update close")) {
         Updater.close();
      } else if (!Ext.text(a, args)) {
         if (a.equals("waypoints clear")) {
            int n = Waypoints.count();
            Waypoints.clear();
            Say.say("§7Cleared " + n + " waypoint" + (n == 1 ? "" : "s") + ".");
         } else {
            Say.say("§7Unknown: §f/z " + args + "§7. Try §f/z help§7.");
         }
      }
   }

   private static void help() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.player.sendSystemMessage(Component.literal("§5§lZenith §r§8v" + Changelog.VERSION + " §7— commands"));

         for (String[] h : HELP) {
            mc.player.sendSystemMessage(Component.literal(" §d" + h[0] + " §8· §7" + h[1]));
         }

         if (Staff.is()) {
            mc.player.sendSystemMessage(Component.literal(" §d/z test §8· §7Preview drops, bosses, scores and screens"));
            for (String[] h : Ext.help()) {
               mc.player.sendSystemMessage(Component.literal(" §d" + h[0] + " §8· §7" + h[1]));
            }
         }

         mc.player
            .sendSystemMessage(
               Component.literal(
                  " §7Chat commands (typed by anyone, answered by you): §d!"
                     + String.join(" !", ChatCommands.COMMANDS.stream().map(ChatCommands.Command::name).toList())
                     + (ChatCommands.customNames().isEmpty() ? "" : " §7· yours: §d!" + String.join(" !", ChatCommands.customNames()))
               )
            );
         mc.player.sendSystemMessage(Component.literal(" §7Menu key: §f" + Keys.name(MENU_KEY)));
      }
   }

   private static List<String> online() {
      List<String> names = new ArrayList<>();
      ClientPacketListener connection = Minecraft.getInstance().getConnection();
      if (connection == null) {
         return names;
      } else {
         connection.getOnlinePlayers().forEach(p -> {
            String n = p.getProfile().name();
            if (n != null && n.matches("\\w{1,16}")) {
               names.add(n);
            }
         });
         return names;
      }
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

      while (OFFHAND_KEY.consumeClick()) {
         OffhandGuard.toggle();
      }

      while (MEDIA_TOGGLE_KEY.consumeClick()) {
         MediaPlayer.command("toggle");
      }

      while (MEDIA_NEXT_KEY.consumeClick()) {
         MediaPlayer.command("next");
      }

      while (MEDIA_PREV_KEY.consumeClick()) {
         MediaPlayer.command("prev");
      }

      while (HIGH_FIVE_KEY.consumeClick()) {
         Social.highFiveKey(mc);
      }

      while (FRIENDS_KEY.consumeClick()) {
         if (mc.screen == null) {
            FriendsScreen.open(Config.get().friendsStyle);
         }
      }

      while (FRIENDS_PANEL_KEY.consumeClick()) {
         if (mc.screen == null) {
            FriendsScreen.open(Config.FriendsStyle.PANEL);
         }
      }

      if (openArcade) {
         openArcade = false;
         ArcadeScreen.open();
      }

      if (openShots) {
         openShots = false;
         mc.setScreen(new ScreenshotGallery(null));
      }

      if (openFriends) {
         openFriends = false;
         FriendsScreen.open(Config.get().friendsStyle);
      }

      if (openZenithFriends) {
         openZenithFriends = false;
         ZenithFriendsScreen.open();
      }

      FakeMessages.tick(mc);
      CommandTools.tick(mc);

      while (MENU_KEY.consumeClick()) {
         if (mc.screen == null) {
            var particles = dev.zenith.ui.ParticlesScreen.resume();
            mc.setScreen(particles != null ? particles : new ZenithScreen());
         }
      }

      while (SEETHROUGH_KEY.consumeClick()) {
         SeeThrough.toggle();
      }

      while (AFK_KEY.consumeClick()) {
         Afk.toggle();
      }

      while (CLIP_KEY.consumeClick()) {
         dev.zenith.feature.clip.ClipThat.ask("Key");
      }

      while (PARTY_KEY.consumeClick()) {
         if (mc.screen == null) dev.zenith.feature.party.PartyScreen.open();
      }

      while (CUSTOMIZE_OPEN_KEY.consumeClick()) {
         dev.zenith.feature.custom.ItemCustomizer.openKey();
      }

      while (LOADOUT_KEY.consumeClick()) {
         if (mc.screen == null) dev.zenith.feature.custom.Loadouts.next();
      }

      while (RECAP_KEY.consumeClick()) {
         if (mc.screen == null) dev.zenith.ui.RecapScreen.open();
      }

      SeeThrough.tick(mc);
      AutoClicker.tick(mc);
   }
}
