package dev.zenith;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Zenith's own settings, saved as config/zenith.json. Keybinds live in Minecraft's options; the settings of
 * the settings-driven features (Drop Alerts, Room Trails, Key Alerts) live in config/zenith-features.json.
 */
public final class Config {
	public enum ClickMode {OFF, HOLD, TOGGLE}

	public enum AccentMode {SOLID, RAINBOW}

	/** Static: a fixed rainbow across the menu. Shifting: one colour that cycles. Wave: the rainbow rolls across. */
	public enum RainbowStyle {STATIC, SHIFTING, WAVE}

	/** The menu's colours: the original look, a festive one, near-black, or built from a colour you pick. */
	public enum MenuTheme {DEFAULT, CHRISTMAS, MIDNIGHT, CUSTOM, HALLOWEEN, VALENTINES, SUMMER, EASTER, NEW_YEAR,
		GALAXY, OCEAN, SUNSET, AURORA, SAKURA, EMBER, RAINBOW, FIRESTARTER, ELYSIA}

	public enum MenuFont {DEFAULT, POPPINS, VARELA, UBUNTU, FIRA, AUDIOWIDE}

	public enum MenuSound {NONE, CLICK, TICK, POP, BELL, CHIME, BUBBLE, MEOW}

	/** How the menu opens. */
	public enum MenuAnimation {NONE, FADE, SLIDE, ZOOM, BOUNCE}

	/** An Auto GG message for drops whose name holds {@code match}. */
	public static final class GgRule {
		public String match = "";
		public String message = "GG!";

		public GgRule() {
		}

		public GgRule(String match, String message) {
			this.match = match;
			this.message = message;
		}
	}

	/** A key that runs a command (or says a message). */
	public static final class CommandBind {
		public int key = -1;
		public String command = "";

		public CommandBind() {
		}
	}

	/** A short command that stands for a longer one: /w for /warp. Both without the slash. */
	public static final class Alias {
		public String from = "";
		public String to = "";

		public Alias() {
		}
	}

	/** Your own chat command: !name answered with reply ({sender}, {me} and {arg} filled in). */
	/** A waypoint you saved with /z waypoint: kept until you remove it, shown only on the server and world it was made in. */
	public static final class SavedWaypoint {
		public String name = "", where = "", area;
		public int x, y, z;

		public SavedWaypoint() {
		}
	}

	public static final class CustomCommand {
		public String name = "";
		public String reply = "";
		public boolean on = true;

		public CustomCommand() {
		}
	}

	/** The array list's colours: preset gradients, the menu's accent, an animated rainbow, or two colours you pick. */
	public enum ArrayTheme {GALAXY, OCEAN, SUNSET, AURORA, SAKURA, EMBER, RAINBOW, ACCENT, CUSTOM}

	/** Off, bigger heads, tiny players, or both at once (bobbleheads). */
	public enum PlayerSize {OFF, BIG_HEADS, TINY, BOBBLEHEADS}

	public enum PetKind {CAT, DOG, DRAGON, CUSTOM}

	/** Who big heads and tiny players apply to. */
	public enum SizeTarget {OTHERS, EVERYONE, ME}

	/** A saved /fake message: its name, its text (with &amp; colour codes), and the key that sends it (-1 for none). */
	public static final class FakeTemplate {
		public String name = "";
		public String text = "";
		public int key = -1;

		public FakeTemplate() {
		}

		public FakeTemplate(String name, String text) {
			this.name = name;
			this.text = text;
		}
	}

	// Freecam
	public int freecamSpeed = 12;
	public int freecamBoost = 3;
	public boolean freecamSmooth = true;
	/** Show your hand and held item while flying (first person); off shows your body instead. */
	public boolean freecamShowHand = false;

	// Player ESP
	public boolean espEnabled = true;
	/** /esp all: every player glows, listed or not. */
	public boolean espAll = false;
	public int espColor = 0xFF5BD3FF;
	public List<String> espTargets = new ArrayList<>();

	// Auto clicker
	public boolean clickerEnabled = true;
	public ClickMode leftMode = ClickMode.HOLD;
	public int leftCps = 10;
	public ClickMode rightMode = ClickMode.OFF;
	public int rightCps = 10;
	public boolean clickInMenus = false;

	// Chat commands
	public boolean chatCommandsEnabled = true;
	/** Each command's own switch, by name ("gay", "ping", ...). Missing ones count as on. */
	public Map<String, Boolean> chatCommands = new LinkedHashMap<>();
	public boolean replyParty = true;
	public boolean replyGuild = true;
	public boolean replyPrivate = true;
	public boolean replyPublic = false;
	/** Ask before a chat command you type goes to public chat. */
	public boolean warnPublicCommands = true;
	/** Ask before answering someone else's chat command in public chat. */
	public boolean askBeforePublicReply = true;
	/** How long to wait before answering in guild chat, in half seconds (2 = 1s ... 6 = 3s): its spam filter blocks quick replies. */
	public int guildReplyDelay = 4;
	/** How long coordinate waypoints stay up, in seconds. */
	public int waypointSeconds = 60;
	public java.util.List<SavedWaypoint> savedWaypoints = new java.util.ArrayList<>();
	/** DragSim: a waypoint on the wormholes' return portal. */
	public boolean portalWaypoint = true;
	/** AFK mode: go to the hub when /afk is needed elsewhere. */
	public boolean afkGoHub = true;
	/** Rejoin after being disconnected, after a few seconds; keep trying if it fails; or only while AFK. */
	public boolean autoReconnect = true, reconnectKeepTrying = true, reconnectOnlyAfk = false;
	// ---- Staff tools (DragSim staff only)
	/** One-click durations, and reasons for a kick or warning, comma separated. */
	public String staffDurations = "1h, 1d, 7d, 14d, 30d, perm";
	public String staffReasons = "Cheating, Macroing, Chat abuse, Scamming, Alt abuse, Inappropriate name";
	/** The punishment ladders: "code name: 1st/2nd/3rd" separated by semicolons; "set" leaves the time to you. */
	public String staffBanRules = dev.zenith.staff.Punish.BAN_RULES;
	public String staffMuteRules = dev.zenith.staff.Punish.MUTE_RULES;
	/** The punish menu runs /history and shows it beside the menu. */
	public boolean staffHistoryPopup = true;
	/** Staff chat on its own HUD panel: lines shown, how long, out of the main chat, its sound (0 pling, 1 bell, 2 chime, 3 none). */
	public boolean staffChatPanel = true, staffChatHide = false, staffChatOwnSound = false;
	public int staffChatLines = 6, staffChatSeconds = 120, staffChatSound = 0, staffChatWidth = 240;
	public String staffChatCommand = "/sc ";
	/** Back into staff chat after changing server, when you were in it. */
	public boolean staffChatKeep = true;
	/** Chat spy DMs on their own HUD panel, and out of the main chat. */
	public boolean chatSpyPanel = true, chatSpyHide = true;
	/** The staff status panel: vanish, nick, chat channel, staff online, open reports. */
	public boolean staffStatusPanel = true;
	/** Report inbox: each report line becomes a card; the line itself hidden; a toast. */
	public boolean staffReports = true, staffReportsHide = true, staffReportsToast = true;
	public String staffReportPattern = dev.zenith.staff.Reports.DEFAULT_PATTERN;
	/** Watch list: marks, join and leave alerts. */
	public boolean staffWatch = true, staffWatchJoins = true, staffWatchChat = true;
	/** Nicked staff shown with their real names. */
	public boolean staffNickReveal = true;
	/** Staff names in chat in their rank's colour (bold). */
	public boolean staffRankColours = true, staffRankBold = true;
	/** A click on a player's name in chat opens the punish menu. */
	public boolean staffClickNames = true;
	/** /checkalts opens its own menu. */
	public boolean staffCheckAltsMenu = true;
	public java.util.List<String> staffAltExcluded = new java.util.ArrayList<>();
	/** Captcha results as toasts. */
	/** The punish drawer on the right of /z <player> (staff only). */
	public boolean staffProfilePunish = true;
	public boolean staffCaptchaToasts = true;
	/** Pirate token finds not yet counted on the leaderboard. */
	public int pendingTokenFinds = 0;
	/** Your own name tag over your head in third person. */
	public boolean ownNameTag = true;
	/** Freelook: hold (or toggle) its key to swing the camera around you without turning. */
	public boolean freelook = true, freelookHold = true, freelookThirdPerson = true;
	/** Keys that summon a pet from /pet: each bind's key, and as its text the pet's place in the menu. */
	public java.util.List<CommandBind> petBinds = new java.util.ArrayList<>();
	/** Frozen and Glacial Scythe effects: hide the ice trail and the sounds, from anyone's scythe. */
	public boolean scytheEffects = true;
	public boolean scytheHideParticles = true;
	public boolean scytheHideSounds = true;
	public boolean scytheLine = false;
	public String scytheParticles = "snowflake, item_snowball, dust";
	public String scytheSounds = "entity.player.hurt_freeze, entity.bat.takeoff";
	/** Zenith badges before the names of Zenith users. */
	public boolean badges = true;
	/** Which badge you show. */
	public String badge = "zenith";
	// Profile viewer look: background 0 menu theme, 1 full black, 2 custom; bars 0 accent, 1 rainbow, 2 custom.
	public int profileBg = 0;
	public int profileBgColor = 0x101018;
	public int profileBgOpacity = 95;
	public int profileBar = 0;
	public int profileBarColor = 0x8B6CFF;
	public boolean profileMaxRainbow = true;
	public int reconnectDelay = 10;

	// Utilities
	/** Stops blocks, paintings, item frames and armour stands being placed from your off hand. */
	public boolean offhandBlock = false;
	/** Blocks every right click with the off hand on a block, not just placing things. */
	public boolean offhandEverything = false;
	public boolean quickJoinButton = true;

	// Chat tools
	public boolean emojiEnabled = true;
	public boolean customNamesEnabled = true;
	/** How fast rainbow names flow, 1 (slow) to 10 (fast). */
	public int customNameSpeed = 5;
	/** Paint the rank in front of a custom name ("[DRAGON]") in the rainbow too. */
	public boolean rainbowRank = false;
	/** Gradient names in chat flow along their own colors. */
	public boolean gradientNames = true;
	public int gradientSpeed = 4;
	/** Which way gradient and rainbow names flow: false is left to right. */
	public boolean gradientReverse = false;
	public boolean rainbowReverse = false;
	/** Chat lines containing any of these are hidden. */
	public boolean chatFilterOn = true;
	/** The chat filter leaves players' messages alone, so mentioning a filtered phrase doesn't hide what they said. */
	public boolean chatFilterSkipPlayers = true;
	public List<String> chatFilters = new ArrayList<>();
	/** Where the shared custom names (and any extra emojis) are read from; empty uses the address built into the mod. */
	public String dataUrl = "";
	public List<FakeTemplate> fakeTemplates = new ArrayList<>();

	// Auto GG
	public boolean autoGgEnabled = true;
	public String autoGgMessage = "GG!";
	/** How many times the message is sent, 1 to 10. */
	public int autoGgRepeat = 1;
	public boolean autoGgOwn = false;
	/** Says gg with random capitals and 1 to 5 "!" instead of the set message. */
	public boolean autoGgRandom = false;
	/** Your own messages for Random GG to pick from; empty uses random capitals and "!". */
	public List<String> autoGgRandomMessages = new ArrayList<>();
	/** Auto GG also answers advent calendar presents. */
	public boolean autoGgAdvent = true;
	/** Also GG drops and presents from [ADMIN], [MANAGER] and [OWNER] players. */
	public boolean autoGgStaffDrops = false, autoGgStaffPresents = false;
	/** Full-screen scenes for Necron's Handle, Phoenix, Golden Egg and Void Core drops, and their sounds. */
	public boolean dropScenes = true;
	public boolean sceneNecron = true, scenePhoenix = true, sceneEgg = true, sceneVoid = true, sceneHeart = true, sceneJudgement = true;
	/** Storage preview and overview (ported from Endsight), and the inventory preview. */
	public boolean storagePreview = true, storageCapture = true, storageCounts = true, storageOverview = true;
	/** Check every page when Storage opens: 0 off, 1 the first time after joining or switching profile, 2 every time. */
	public int storageAutoCheck = 1;
	/** How long each page stays open while checking, after its items arrive, in milliseconds. */
	public int storageCheckDelay = 20;
	public int storageDelay = 200;
	public double storageOpacity = 90;
	public int storagePanelOpacity = 55;
	/** MENU (follow the menu theme), CLEAR, or a menu theme's name. */
	public String storageTheme = "MENU";
	public boolean storageAkali = true, storageRarity = true, storageDecorations = true;
	/** Rarity marks on slots: where, and which styles. */
	public boolean rarityMarks = true, rarityHotbar = true, rarityScreens = true, rarityStorage = true, rarityPreview = true;
	public boolean rarityLine = true, rarityBox = false, rarityFill = false, rarityGlow = true;
	public int rarityFillOpacity = 25, rarityBoxOpacity = 80;
	/** Floating damage numbers: how they show, and their colors. */
	public boolean damageNumbers = false, damageCritsOnly = false, damageAnimated = true;
	public dev.zenith.feature.DamageNumbers.Mode damageMode = dev.zenith.feature.DamageNumbers.Mode.COMPACT;
	public dev.zenith.feature.DamageNumbers.Colors damageColors = dev.zenith.feature.DamageNumbers.Colors.SERVER;
	public int damageColor = 0xFFD166, damageSpeed = 4;
	public ArrayTheme damageTheme = ArrayTheme.GALAXY;
	public boolean storageSearch = true, storageSearchInventory = true, storageMarkUnsearched = true;
	public int storageOffsetX = 0, storageOffsetY = 0;
	public boolean invPreview = false, invPreviewHotbar = true;
	public double invPreviewOpacity = 0.3;
	public boolean dropSceneSounds = true;
	/** Advent presents not to GG: anything "refined", and the common list (some only below a quantity). */
	public boolean autoGgAdventSkipRefined = true;
	public boolean autoGgAdventSkipCommon = true;
	/** Advent calendar quest tracker. */
	public boolean adventTracker = true;
	/** Meow mode: celebrations and Zenith's fixed sounds meow, and fireworks burst into cat faces. */
	public boolean meowMode = false;
	/** Collectibles you've unlocked for good ("pirate" from a pirate token), and the cosmetics you've switched off. */
	public java.util.List<String> unlocks = new java.util.ArrayList<>(), cosmeticsOff = new java.util.ArrayList<>();
	/** The menu's cape preview hangs still instead of gently waving. */
	public boolean capePreviewStill = false;
	/** Dopamine: every game sound becomes the ding (each at its own pitch), and the bouncing Dopamine box. */
	public boolean dopamineAllSounds = true, dopamineDvd = true;
	public int dopamineDvdSpeed = 100;
	/** Meowmere mode: dopamine with meows. Strength 1-100: how many kinds of sound meow and how often. */
	public boolean meowmere = false, meowmereDvd = true;
	public int meowmereStrength = 50, meowmereVolume = 100, meowmereDvdSpeed = 100;
	/** The bouncing cat's picture: 0 the cat photo, 1 Mei Mei. */
	public int meowmerePicture = 0;
	/** Pirate token: a 1 in 137,500 chance on every kill. */
	public boolean pirateToken = false;
	/** Use the fan-made reveal animation (downloaded) instead of the drawn one. */
	public boolean pirateTokenAnimation = true;
	/** Your own dev hour: the pirate token chance multiplied by this, for you only (1 is none). */
	public int pirateBoost = 1;
	/** Jumpscares: a 1 in jumpscareOdds chance every second, from the kinds switched on. */
	public boolean jumpscares = false;
	public int jumpscareOdds = 10_000;
	public boolean scareCreeper = true, scareEnderman = true, scareGhast = true, scareWarden = true, scareSpider = true;
	public boolean adventSync = true;
	public int adventSyncSecs = 60;
	public boolean adventHud = true;
	public boolean adventHideDone = true;
	public boolean adventHideDoneQuests = false;
	public boolean adventToasts = true;
	public boolean adventConfetti = true;
	public boolean adventDebug = false;
	public List<String> adventHidden = new ArrayList<>();
	/** Chat text that means a dungeon run finished (commas between). */
	public String adventRunEnd = "Dungeon Cleared!";
	/** With your own random messages: send just one, even when Times to send is more. */
	public boolean autoGgRandomOnce = true;
	/** Drops that always get exactly "GG!", whatever else is set: comma separated, matched anywhere in the drop's name. */
	public String autoGgSuperRare = "Necron's Handle, [Lvl 100] Phoenix";
	/** Comma separated words: an announcement containing any of them never gets a GG (item, player, mob, anything in the line). */
	public String autoGgNever = "";
	public List<GgRule> autoGgRules = new ArrayList<>();

	// Auto W (boosters)
	public boolean autoWEnabled = true;
	public String autoWMessage = "W";
	public boolean autoWRandom = false;
	public List<String> autoWRandomMessages = new ArrayList<>();
	public boolean autoWRandomOnce = true;
	public int autoWRepeat = 1;
	public boolean autoWOwn = false;
	/** The kinds of booster answered, by AutoW.Kind name. */
	public Set<String> autoWKinds = new java.util.LinkedHashSet<>(List.of("WHALE", "DUNGEONS", "ADMIN", "MAGIC_FIND", "COMBAT", "OTHER"));

	// Fire sale
	/** Runs /firesale the moment the server announces one. */
	public boolean firesaleAuto = true;
	/** Puts the mouse two slots above the gems emerald when the fire sale menu opens. */
	public boolean firesaleCursor = true;

	// Commands
	public List<CommandBind> commandBinds = new ArrayList<>();
	public List<Alias> aliases = new ArrayList<>();

	// Social
	public boolean autoBoopBack = true;
	public boolean highFive = true;
	/** Least time between high five key presses, in half seconds: 0 (none) to 6 (3s). */
	public int highFiveDelay = 0;
	/** Your own !commands. */
	public List<CustomCommand> customCommands = new ArrayList<>();
	/** Fireworks and confetti on your screen when Auto GG answers a super rare drop. */
	public boolean dropCelebration = true;
	/** Celebrate every drop Auto GG answers, not only super rare ones. */
	public boolean dropCelebrationAll = false;

	// Fun
	public PlayerSize playerSize = PlayerSize.OFF;
	public SizeTarget sizeTarget = SizeTarget.OTHERS;
	/** Hide armor: on whom, and which pieces. */
	public ArmorHide hideArmor = ArmorHide.OFF;
	public boolean hideHelmet = true, hideChestplate = true, hideLeggings = true, hideBoots = true;

	public enum ArmorHide { OFF, ME, OTHERS, EVERYONE }
	/** Head size for big heads, in tenths: 15 to 40. */
	public int bigHeadSize = 25;
	/** Body size for tiny players, in percent: 20 to 90. */
	public int tinySize = 50;
	public boolean petEnabled = false;
	public PetKind pet = PetKind.CAT;
	/** The custom pet's picture: a PNG file name in .minecraft/zenith/pets. */
	public String petImage = "";
	public String petName = "";
	/** Pet size in percent, 50 to 200. */
	public int petSize = 100;
	/** A pet that sits on your head: "", cat, dragon, bobble or skin:<key of a custom pet>. */
	public String headPet = "";
	public int headPetSize = 100;
	/** Sizes of the other two head pet kinds (headPetSize is the Zenith pets). */
	public int headPetSizeBobble = 100;
	/** Which way sleeping head pets face, in degrees. */
	public int headPetRestAngle = 0;
	public int headPetSizeSkin = 200;
	/** Set once the skin pet size has been moved to its new default of 200. */
	public boolean skinPetSize200 = false;
	public boolean shareHeadPet = true;
	public boolean seeOtherHeadPets = true;

	// Fullbright
	public boolean fullbright = false;
	/** Brightness while fullbright is on, in percent: 100 to 1500. */
	public int fullbrightLevel = 1000;

	// Staff teleport key
	/** The player /z tp add bound to the teleport key. */
	public String staffTpTarget = "";
	/** The teleport key, a GLFW key code; -1 for none. */
	public CommandBind staffTpKey = new CommandBind();
	/** Forget the bound player when you change lobby. */
	public boolean staffTpReset = true;
	/** Keep your head where it is when a teleport moves you. */
	public boolean staffTpNoRotate = true;
	/** Keep my head still only while vanished. */
	public boolean staffTpNoRotateVanished = false;
	/** How many blocks behind the player /follow stays. */
	public int followDistance = 3;
	/** How many blocks above the followed player you stay. */
	public int followHeight = 1;
	/** Seconds stuck on terrain before /follow teleports you to the player (0 = never). */
	public int followStuck = 3;
	/** How much /follow smooths out the followed player's small movements (0 = none, 100 = very smooth). */
	public int followSmooth = 50;

	// Friends list
	public enum FriendsStyle {LIST, GRID, PANEL}

	public enum FriendsTheme {MENU, SAKURA, RAINBOW, GALAXY, OCEAN, AURORA, EMBER, SNOWFALL, MIDNIGHT}

	public enum FriendsSort {RANK, NAME, LOCATION}

	public FriendsStyle friendsStyle = FriendsStyle.LIST;
	public FriendsTheme friendsTheme = FriendsTheme.SAKURA;
	public FriendsSort friendsSort = FriendsSort.RANK;
	public boolean friendsHideOffline = false;
	public boolean friendsGroupByRank = true;
	public boolean friendsShowLocation = true;
	public boolean friendsShowRank = true;
	public boolean friendsShowZenith = true;
	public boolean friendsShowIronman = true;
	public boolean friendsCustomNames = true;
	public boolean friendsOfflineFolded = true;
	public boolean friendsPanelRight = true;
	/** Players seen using Zenith, by lower-case name, for the friends list's icon. */
	public Set<String> zenithUsers = new java.util.LinkedHashSet<>();

	// Array list
	public boolean arrayList = false;
	/** Which features show in the array list, by id. */
	public Set<String> arrayModules = new java.util.LinkedHashSet<>(List.of("freecam", "clickleft", "clickright", "esp", "vanish", "fly", "offhand", "autogg"));
	public ArrayTheme arrayTheme = ArrayTheme.GALAXY;
	/** The Custom theme's two colours. */
	public int arrayColorA = 0xFF8B6CFF, arrayColorB = 0xFF5BD3FF;
	/** How fast the colours flow, 1 to 10. */
	public int arraySpeed = 4;
	public boolean arrayBackground = true;
	public boolean arrayBar = true;
	public boolean arraySuffix = true;
	public boolean arrayLowercase = false;

	// Staff
	public boolean flySpeedEnabled = false;
	public dev.zenith.feature.FlySpeed.Mode flySpeedMode = dev.zenith.feature.FlySpeed.Mode.HOLD;
	/** Fly speed multiplier in tenths: 30 is 3 times normal. */
	public int flySpeedTenths = 30;
	/** Tell you in chat when a new Zenith version is out. */
	public boolean updateNotice = true;

	/** How often the update message comes back until you update. */
	public enum UpdateRemind {LOBBY, HALF_HOUR, SESSION, NEVER}

	public UpdateRemind updateRemind = UpdateRemind.LOBBY;
	public boolean vanishHud = true;
	/** Staff: "NICKED" and the nick on screen while you're /nick'd. */
	public boolean nickHud = true;
	/** Staff: whether each automatic feature may still act while you are vanished. Off by default, so vanish stays quiet. */
	public boolean vanishClicker = false;
	public boolean vanishAutoGg = false;
	public boolean vanishAutoW = false;
	public boolean vanishChatCommands = false;
	/** /f list opens the Zenith friends menu instead of printing the list in chat. */
	public boolean friendListOpensMenu = false;
	/** Zenith friends (private chat with other Zenith users) is on; nothing is sent to the Zenith server until it is. */
	public boolean friendMessageToasts = true;
	public boolean zenithFriends = false;
	/** Whether the menu's search box needs a click before it takes typing (otherwise typing anywhere searches). */
	public boolean searchNeedsClick = true;
	/** Menu look: background blur (0 to 10), font, sounds, and whether the Firestarter theme shows its artwork. */
	public int menuBlur = 5;
	public MenuFont menuFont = MenuFont.DEFAULT;
	public MenuSound menuSoundTab = MenuSound.NONE;
	public MenuSound menuSoundToggle = MenuSound.NONE;
	public MenuSound menuSoundCategory = MenuSound.NONE;
	public int menuSoundVolume = 60;
	/** The wither spawn sound: 0 its own roar, else one of WitherSound.NAMES; and how loud, 0-100. */
	public int witherSound = 0, witherVolume = 100;
	public boolean akaliArt = true;
	/** See-through window: the Minecraft window fades so you can watch something behind it. */
	public boolean seeThrough = false;
	public int seeThroughOpacity = 40;
	/** A bold, high-contrast crosshair while the window is see-through. */
	public boolean seeThroughCrosshair = true;
	/** Window title shown as just "Minecraft", so Discord recognizes the game. */
	public boolean plainWindowTitle = true;
	public boolean borderless = false;
	/** Tells the Discord app you're playing Minecraft (rich presence), which also lets it offer the game for Go Live. */
	public boolean discordPresence = true;
	public boolean discordShowServer = true;
	/** A Discord application id to show instead of the built-in one. */
	public String discordAppId = "";
	/** Dopamine mode: a ding on every click or swing. */
	/** The media player on the HUD (what's playing on Spotify, YouTube and so on, with buttons). */
	public boolean mediaPlayer = false, mediaArt = true, mediaShowApp = true, mediaHidePaused = false;
	public int mediaOpacity = 80;
	/** Its colours: "COVER" (from the album cover) or an array list theme's name. Its card: 0 dark, 1 tinted, 2 glass. */
	public String mediaTheme = "COVER";
	public int mediaStyle = 1, mediaColorA = 0xFF8A5CFF, mediaColorB = 0xFF4FC3F7;
	public boolean mediaOutline = false;
	public boolean dopamine = false;
	public int dopamineSound = 0;
	public int dopamineVolume = 100;
	public int dopaminePitch = 140;
	public boolean dopamineLeft = true;
	public boolean dopamineRight = true;
	/** Firestarter's fire also climbs the sides and top of the menu. */
	public boolean fireWrap = true;
	/** Elysia: which clip plays (0 "Herrscher of Human: Ego", 1 "Hi♪ Love Elf"), and her decorations. */
	public int elysiaVariant = 0;
	public boolean elysiaVideo = true, elysiaPetals = true, elysiaHearts = true, elysiaRibbons = true, elysiaSparkles = true, elysiaFrame = true;
	/** Scrolling the hotbar stops at the first and last slot instead of wrapping round. */
	public boolean hotbarScrollLock = false;
	/** The cape you wear (a Capes id; empty for none), its shape and length, cloth movement, and whether you see other Zenith users' capes. */
	public String capeId = "";
	public boolean capeLong = false;
	public boolean capePhysics = true;
	/** How wavy the cloth is, 0 to 100. */
	public int capeWave = 40;
	public boolean seeOtherCapes = true;
	public int capeLengthPct = 100;
	/** Length of the Long flowing cape, in percent of its full length. */
	public int capeLengthPctLong = 70;
	// Player check timers (breaking power, mining speed, frozen) and alerts
	public boolean checkBp = true, checkMs = true, checkFrozen = true;
	public boolean checkEndMessage = true;
	/** Seconds a timer stays on screen after its check is lifted, 1 to 10. */
	public int checkLinger = 5;
	public boolean dingTurn180 = true, dingTurnAround = true, dingNudge = true, dingSwap = true;
	/** Dings when a check timer starts and when one is lifted. */
	public boolean dingCheckStart = true, dingCheckEnd = true;
	public boolean macroCheck = true;

	// Appearance
	public boolean statusHud = true;
	public MenuTheme menuTheme = MenuTheme.DEFAULT;
	/** The Custom theme's colour: hue 0-360, saturation and brightness 0-100. */
	public int customHue = 265, customSat = 45, customBright = 55;
	/** Custom theme with pure black surfaces (the hue then only colours the accent). */
	public boolean customBlack = false;
	/** Storage view, No theme: 0 the dark mode pack's greys, 100 pure black. */
	public int storageNoneDark = 50;
	public boolean themeDecorations = true;
	/** Christmas through December and Halloween through October, whatever theme is picked. */
	public boolean seasonalTheme = false;
	public MenuAnimation menuAnimation = MenuAnimation.ZOOM;
	/** Menu pages starred as favourites, by id. */
	public Set<String> favorites = new java.util.LinkedHashSet<>();
	/** Starred toggles (by row id): the Favorites page shows just these, each unfoldable to its own settings. */
	public Set<String> favoriteToggles = new java.util.LinkedHashSet<>();
	/** Menu sections opened (page/section); every other section stays folded. */
	public Set<String> unfoldedSections = new java.util.LinkedHashSet<>();
	/** Anti-debuff: effects whose look is removed from your screen. */
	/** Enchantment outlines (from a pack made for them): items that shine count as enchanted, and the outline's color. */
	public boolean glintCountsEnchanted = true, enchantOutlines = true, outlineRainbow = false;
	public int outlineColor = 0xFFC77DFE, outlineRainbowSpeed = 60;
	/** Outlines only on weapons, bows, drills and armor. */
	public boolean outlineGearOnly = false;
	/** The enchantment glint: recolored (any color, or matching the outline), and its brightness and speed in percent. */
	public boolean glintTint = true, glintMatchOutline = true;
	public int glintColor = 0xFFC77DFE, glintStrength = 45, glintSpeed = 35;
	/** Staff /follow: pass through blocks while following. */
	public boolean followNoclip = false;
	/** Items you gave a glint with /z glint (by server UUID, else id and name). */
	public java.util.Set<String> glintItems = new java.util.LinkedHashSet<>();
	public boolean antiDebuff = false;
	public boolean noBlindness = true;
	public boolean noDarkness = true;
	public boolean noNausea = true;
	// Info HUD elements
	public boolean hudPing = false;
	/** How often the ping is measured, in tenths of a second (0.5s to 5s). */
	public int pingDelayTenths = 10;
	public boolean hudCoords = false;
	public boolean hudClock = false;
	public boolean hudClockSeconds = false;
	public boolean hudSession = false;
	/** Where each movable HUD element sits, as {x, y} fractions of the screen. */
	public Map<String, float[]> hud = new LinkedHashMap<>();
	/** Each movable HUD element's size, 0.5 to 3 (1 is normal); set by scrolling over it in the HUD editor. */
	public Map<String, Float> hudScale = new LinkedHashMap<>();
	public AccentMode accentMode = AccentMode.SOLID;
	public int accentColor = 0xFF8B6CFF;
	public RainbowStyle rainbowStyle = RainbowStyle.WAVE;
	/** 1 (slow) to 10 (fast). */
	public int rainbowSpeed = 4;

	// What's new
	/** The version whose new things have been looked at, and the pages already visited since it arrived. */
	public String newFor = "";
	public Set<String> seenNew = new HashSet<>();

	public static final int MAX_CPS = 10;
	public static final int MIN_SPEED = 1, MAX_SPEED = 60, MIN_BOOST = 1, MAX_BOOST = 6;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance = new Config();

	public static Config get() {
		return instance;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith.json");
	}

	public static void load() {
		Path file = file();
		if (!Files.exists(file)) return;
		try (Reader r = Files.newBufferedReader(file)) {
			Config read = GSON.fromJson(r, Config.class);
			if (read != null) instance = read.clamped();
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read {}, using defaults", file, e);
		}
	}

	public static void save() {
		try {
			Files.createDirectories(file().getParent());
			try (Writer w = Files.newBufferedWriter(file())) {
				GSON.toJson(instance.clamped(), w);
			}
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save the config", e);
		}
	}

	public boolean commandOn(String name) {
		return chatCommands.getOrDefault(name, true);
	}

	/** Puts any hand-edited or missing value back in range. */
	private Config clamped() {
		freecamSpeed = Math.clamp(freecamSpeed, MIN_SPEED, MAX_SPEED);
		freecamBoost = Math.clamp(freecamBoost, MIN_BOOST, MAX_BOOST);
		leftCps = Math.clamp(leftCps, 1, MAX_CPS);
		rightCps = Math.clamp(rightCps, 1, MAX_CPS);
		rainbowSpeed = Math.clamp(rainbowSpeed, 1, 10);
		waypointSeconds = Math.clamp(waypointSeconds, 10, 600);
		autoGgRepeat = Math.clamp(autoGgRepeat, 1, 10);
		customHue = Math.clamp(customHue, 0, 360);
		customSat = Math.clamp(customSat, 0, 100);
		customBright = Math.clamp(customBright, 0, 100);
		storageNoneDark = Math.clamp(storageNoneDark, 0, 100);
		if (menuTheme == null) menuTheme = MenuTheme.DEFAULT;
		if (menuAnimation == null) menuAnimation = MenuAnimation.ZOOM;
		if (favorites == null) favorites = new java.util.LinkedHashSet<>();
		if (favoriteToggles == null) favoriteToggles = new java.util.LinkedHashSet<>();
		if (unfoldedSections == null) unfoldedSections = new java.util.LinkedHashSet<>();
		if (glintItems == null) glintItems = new java.util.LinkedHashSet<>();
		if (commandBinds == null) commandBinds = new ArrayList<>();
		if (aliases == null) aliases = new ArrayList<>();
		customNameSpeed = Math.clamp(customNameSpeed, 1, 10);
		flySpeedTenths = Math.clamp(flySpeedTenths, 10, 200);
		checkLinger = Math.clamp(checkLinger, 1, 10);
		followDistance = Math.clamp(followDistance, 1, 10);
		followHeight = Math.clamp(followHeight, 0, 10);
		followStuck = Math.clamp(followStuck, 0, 10);
		followSmooth = Math.clamp(followSmooth, 0, 100);
		headPetSizeBobble = Math.clamp(headPetSizeBobble, 30, 200);
		if (!skinPetSize200) {
			if (headPetSizeSkin == 100) headPetSizeSkin = 200;
			skinPetSize200 = true;
		}
		headPetSizeSkin = Math.clamp(headPetSizeSkin, 30, 200);
		seeThroughOpacity = Math.clamp(seeThroughOpacity, 15, 95);
		pingDelayTenths = Math.clamp(pingDelayTenths, 5, 50);
		guildReplyDelay = Math.clamp(guildReplyDelay, 2, 6);
		if (flySpeedMode == null) flySpeedMode = dev.zenith.feature.FlySpeed.Mode.HOLD;
		if (autoGgMessage == null || autoGgMessage.isBlank()) autoGgMessage = "GG!";
		if (autoGgRules == null) autoGgRules = new ArrayList<>();
		if (autoGgSuperRare == null) autoGgSuperRare = "";
		if (autoGgNever == null) autoGgNever = "";
		if (autoGgRandomMessages == null) autoGgRandomMessages = new ArrayList<>();
		if (autoWMessage == null) autoWMessage = "W";
		if (autoWRandomMessages == null) autoWRandomMessages = new ArrayList<>();
		autoWRepeat = Math.clamp(autoWRepeat, 1, 10);
		if (autoWKinds == null) autoWKinds = new java.util.LinkedHashSet<>();
		if (fakeTemplates == null) fakeTemplates = new ArrayList<>();
		if (hud == null) hud = new LinkedHashMap<>();
		if (hudScale == null) hudScale = new LinkedHashMap<>();
		if (dataUrl == null) dataUrl = "";
		highFiveDelay = Math.clamp(highFiveDelay, 0, 6);
		if (customCommands == null) customCommands = new ArrayList<>();
		if (savedWaypoints == null) savedWaypoints = new ArrayList<>();
		if (staffAltExcluded == null) staffAltExcluded = new ArrayList<>();
		reconnectDelay = Math.max(3, Math.min(60, reconnectDelay));
		fullbrightLevel = Math.clamp(fullbrightLevel, 100, 1500);
		if (staffTpTarget == null) staffTpTarget = "";
		if (staffTpKey == null) staffTpKey = new CommandBind();
		if (friendsStyle == null) friendsStyle = FriendsStyle.LIST;
		if (friendsTheme == null) friendsTheme = FriendsTheme.SAKURA;
		if (friendsSort == null) friendsSort = FriendsSort.RANK;
		if (updateRemind == null) updateRemind = UpdateRemind.LOBBY;
		if (zenithUsers == null) zenithUsers = new java.util.LinkedHashSet<>();
		if (playerSize == null) playerSize = PlayerSize.OFF;
		if (sizeTarget == null) sizeTarget = SizeTarget.OTHERS;
		if (hideArmor == null) hideArmor = ArmorHide.OFF;
		if (damageMode == null) damageMode = dev.zenith.feature.DamageNumbers.Mode.COMPACT;
		if (damageColors == null) damageColors = dev.zenith.feature.DamageNumbers.Colors.SERVER;
		if (damageTheme == null) damageTheme = ArrayTheme.GALAXY;
		capeWave = Math.clamp(capeWave, 0, 100);
		bigHeadSize = Math.clamp(bigHeadSize, 15, 40);
		tinySize = Math.clamp(tinySize, 20, 90);
		if (pet == null) pet = PetKind.CAT;
		if (petImage == null) petImage = "";
		if (headPet == null) headPet = "";
		headPetSize = Math.clamp(headPetSize, 30, 200);
		dopamineSound = Math.clamp(dopamineSound, 0, 4);
		dopamineVolume = Math.clamp(dopamineVolume, 10, 100);
		dopaminePitch = Math.clamp(dopaminePitch, 50, 200);
		if (petName == null) petName = "";
		if (capeId == null) capeId = "";
		if (menuFont == null) menuFont = MenuFont.DEFAULT;
		if (menuSoundTab == null) menuSoundTab = MenuSound.NONE;
		if (menuSoundToggle == null) menuSoundToggle = MenuSound.NONE;
		if (menuSoundCategory == null) menuSoundCategory = MenuSound.NONE;
		menuBlur = Math.max(0, Math.min(10, menuBlur));
		if (chatFilters == null) chatFilters = new ArrayList<>();
		if (adventHidden == null) adventHidden = new ArrayList<>();
		if (adventRunEnd == null || adventRunEnd.equals("> EXTRA STATS <,Team Score:")) adventRunEnd = "Dungeon Cleared!";
		gradientSpeed = Math.clamp(gradientSpeed, 1, 10);
		menuSoundVolume = Math.max(0, Math.min(100, menuSoundVolume));
		witherSound = Math.floorMod(witherSound, dev.zenith.feature.WitherSound.NAMES.length);
		witherVolume = Math.max(0, Math.min(100, witherVolume));
		capeLengthPct = Math.max(25, Math.min(100, capeLengthPct));
		capeLengthPctLong = Math.max(25, Math.min(100, capeLengthPctLong));
		petSize = Math.clamp(petSize, 50, 200);
		if (arrayModules == null) arrayModules = new java.util.LinkedHashSet<>();
		if (arrayTheme == null) arrayTheme = ArrayTheme.GALAXY;
		if (mediaTheme == null) mediaTheme = "COVER";
		arraySpeed = Math.clamp(arraySpeed, 1, 10);
		arrayColorA |= 0xFF000000;
		arrayColorB |= 0xFF000000;
		if (leftMode == null) leftMode = ClickMode.HOLD;
		if (rightMode == null) rightMode = ClickMode.OFF;
		if (accentMode == null) accentMode = AccentMode.SOLID;
		if (rainbowStyle == null) rainbowStyle = RainbowStyle.WAVE;
		if (espTargets == null) espTargets = new ArrayList<>();
		if (chatCommands == null) chatCommands = new LinkedHashMap<>();
		if (seenNew == null) seenNew = new HashSet<>();
		if (newFor == null) newFor = "";
		espColor |= 0xFF000000;
		accentColor |= 0xFF000000;
		return this;
	}
}
