package dev.zenith;

import java.util.HashMap;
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
	/** Entity types to stop drawing (some effects are not particles at all): ids like "item_display". */
	public String scytheEntities = "";
	public String scytheParticles = "snowflake, item_snowball, dust, white_smoke";
	public String scytheSounds = "entity.player.hurt_freeze, entity.bat.takeoff";

	/** One particle cosmetic: which one ("" for none) and how it looks. */
	public static final class Fx {
		public String style = "";
		public int color = 0xFFFFFF, color2 = 0xFFFFFF, size = 100;
		public boolean rainbow;

		/** Keeps values read from anywhere within bounds. */
		public void clean() {
			if (style == null) style = "";
			color &= 0xFFFFFF;
			color2 &= 0xFFFFFF;
			size = Math.clamp(size, 50, 200);
		}
	}

	/** What the Zenith Worker was last told, so it isn't told again. */
	public java.util.Map<String, String> shared = new java.util.concurrent.ConcurrentHashMap<>();
	public Fx fxHead = new Fx(), fxBack = new Fx(), fxAura = new Fx();
	/** See other Zenith users' particle cosmetics. */
	public boolean fxOthers = true;
	/** Your status over your head, and the presets to pick it from. */
	public boolean statusOn;
	public int statusPicked;
	public java.util.List<dev.zenith.feature.Status.Preset> statuses = new java.util.ArrayList<>();

	public Fx fx(dev.zenith.feature.fx.Effects.Slot slot) {
		return switch (slot) {
			case HEAD -> fxHead;
			case BACK -> fxBack;
			case AURA -> fxAura;
		};
	}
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
	/** Necron's Handle scene style: false is Modern (smooth gel), true is Zenith (pixel art). */
	public boolean slimeZenith = false;
	public boolean eggPlatform = false;
	public boolean sceneNecron = true, scenePhoenix = true, sceneEgg = true, sceneVoid = true, sceneHeart = true, sceneJudgement = true, sceneFrozen = true, sceneWarden = true;
	/** Storage preview and overview (ported from Endsight), and the inventory preview. */
	public boolean storagePreview = true, storageCapture = true, storageCounts = true, storageOverview = true;
	/** Check every page when Storage opens: 0 off, 1 the first time after joining or switching profile, 2 every time. */
	public int storageAutoCheck = 0;
	/** How long each page stays open while checking, after its items arrive, in milliseconds. */
	public int storageCheckDelay = 20;
	/** DragSim's "Remember Menu Pages" as last seen; on until its settings menu says otherwise. */
	public boolean storageRemembersPages = true;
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
	/** List the presents whose gift lapses soonest first. */
	public boolean adventSortDue;
	public boolean adventHideDoneQuests = true;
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

	// Fullbright
	public boolean fullbright = false;
	/** Brightness while fullbright is on, in percent: 100 to 1500. */
	public int fullbrightLevel = 1000;


	// Friends list
	public enum FriendsStyle {LIST, GRID, PANEL}

	public enum FriendsTheme {MENU, SAKURA, RAINBOW, GALAXY, OCEAN, AURORA, EMBER, SNOWFALL, MIDNIGHT, CUSTOM}

	public enum FriendsSort {RANK, NAME, LOCATION}

	public FriendsStyle friendsStyle = FriendsStyle.LIST;
	public FriendsTheme friendsTheme = FriendsTheme.SAKURA;
	public FriendsSort friendsSort = FriendsSort.RANK;
	/** The Custom friends theme's color, and whether its surfaces stay black. */
	public int friendsColor = 0xFF7C6CF0;
	public boolean friendsBlack = false;
	/** See-through, blurred friends panels, like the menu's frosted glass. */
	public boolean friendsFrosted = false;
	public int friendsFrost = 6, friendsGlass = 45;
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
	/** Entries added to the list since a saved config was made are ticked once, up to this version of them. */
	/** How far the Missing Accessories panel was dragged from beside the bag. */
	public int accessoryPanelX, accessoryPanelY;
	public int arrayAdded = 0;
	/** Zenith keys that need modifiers held, by key name; see Keys. */
	public java.util.Map<String, Integer> keyCombos = new java.util.HashMap<>();
	/** The top bar's memory of your carrot buff and boosters, for places the server doesn't list them. */
	public String topBarCarrot = "";
	public long topBarCarrotUntil;
	public java.util.List<SavedBooster> topBarBoosters = new java.util.ArrayList<>();

	public static final class SavedBooster {
		public String name = "";
		/** The color of each letter of the name; -1 where the server gave none. */
		public java.util.List<Integer> colors = new java.util.ArrayList<>();
		public long until;
	}
	/** The auction house's last searches, newest first. */
	public java.util.ArrayList<String> ahRecent = new java.util.ArrayList<>();
	/** The pet you have out, as last heard. */
	public boolean hudOnlyShown = true;
	/** The faint grid behind the HUD editor. */
	public boolean hudGrid = true;
	/** HUD pieces dropped onto the Top or Bottom Bar, and each bar side's order. */
	public List<String> hudDocked = new ArrayList<>();
	public Map<String, List<String>> barOrder = new HashMap<>();
	public String activePet = "";
	/** The color code the server last wrote that pet's name in: its rarity, which the name alone doesn't say. */
	public String activePetColor = "";
	public int activePetLevel;
	/** In the Rift a Goop can be out as well as another pet: whether one is, and its level. */
	public boolean goopOut;
	public int goopLevel;
	/** Hide Useless Drops: your choices (by lowercase name; true shows), and the drops chat has named. */
	public java.util.HashMap<String, Boolean> debugPicks = new java.util.HashMap<>();
	public java.util.HashMap<String, Boolean> missPicks = new java.util.HashMap<>();
	public java.util.HashMap<String, Boolean> shownDrops = new java.util.HashMap<>();
	/** Drop Alerts' pills: true always alerts, false never does; anything not here goes by rarity. */
	public java.util.LinkedHashMap<String, Boolean> dropPicks = new java.util.LinkedHashMap<>();
	/** Your own price for a drop, as typed, by its name in lower case. */
	public java.util.HashMap<String, String> dropPrices = new java.util.HashMap<>();
	public java.util.List<String> chatDrops = new java.util.ArrayList<>();
	/** Players whose profile you opened with /zp <name>, newest first, to suggest next time. */
	public java.util.List<String> profileSearched = new java.util.ArrayList<>();
	/** Dragsim Utils drop totals brought over (once), and the hint about them shown. */
	public boolean dsuImported, dsuHinted;
	/** The /zp command for a player's profile. */
	public boolean zpCommand = true;
	/** Each pet's head texture as /pet last showed it, skins included: by name, and by name and level. */
	public java.util.HashMap<String, String> petSkins = new java.util.HashMap<>();
	public boolean petSkinsHinted;
	public ArrayTheme arrayTheme = ArrayTheme.GALAXY;
	/** The Custom theme's two colours. */
	public int arrayColorA = 0xFF8B6CFF, arrayColorB = 0xFF5BD3FF;
	/** How fast the colours flow, 1 to 10. */
	public int arraySpeed = 4;
	public boolean arrayBackground = true;
	public boolean arrayBar = false;
	/** How each HUD element's box and text look, by element id; only the ones you've changed. */
	public Map<String, HudLook> hudLooks = new LinkedHashMap<>();
	public int hudStyleVersion;
	/** How round the corners of HUD boxes are; 0 is square. */
	public int hudCorner = 3;
	/** Drops you've switched on or off, by tracker id and lowercase item name. */
	public Map<String, Map<String, Boolean>> trackerDrops = new LinkedHashMap<>();

	/** A plain see-through black box by default, with no border. */
	public static final class HudLook {
		public boolean box = true, shadow = true;
		public int color = 0xFF000000, opacity = 45;
		/** The text's color, or 0 for the HUD theme's. */
		public int text = 0;
	}

	public HudLook hudLook(String id) {
		HudLook look = hudLooks.get(id);
		return look != null ? look : new HudLook();
	}
	public boolean arraySuffix = true;
	public boolean arrayLowercase = false;

	/** Tell you in chat when a new Zenith version is out. */
	public boolean updateNotice = true;
	/** Download a new version without being asked; it installs when the game closes. */
	public boolean updateAuto = false;

	/** How often the update message comes back until you update. */
	public enum UpdateRemind {LOBBY, HALF_HOUR, SESSION, NEVER}

	public UpdateRemind updateRemind = UpdateRemind.LOBBY;
	/** /f list opens the Zenith friends menu instead of printing the list in chat. */
	public boolean friendListOpensMenu = false;
	/** Zenith friends and /f list opening the menu were turned on for everyone, once. */
	public boolean friendsAuto = false;
	/** Zenith friends (private chat with other Zenith users) is on; nothing is sent to the Zenith server until it is. */
	public boolean friendMessageToasts = true;
	/** The corner the message card shows in: 0 bottom right, 1 bottom left, 2 top right, 3 top left. */
	public int friendToastCorner = 0;
	/** The bar's own parts dragged off onto the screen, by their bar ids. */
	public java.util.List<String> barLoose = new java.util.ArrayList<>();
	public boolean friendMessageSound = true;
	/** The message sound's volume, in percent. */
	public int friendSoundVolume = 60;
	public boolean zenithFriends = false;
	/** Whether the menu's search box needs a click before it takes typing (otherwise typing anywhere searches). */
	public boolean searchNeedsClick = true;
	/** Menu look: background blur (0 to 10), font, sounds, and whether the Firestarter theme shows its artwork. */
	public int menuBlur = 5;
	/** How dark the game goes behind the menu, in percent: for every theme, and the themes set apart from that. */
	public int menuDim = 75;
	public java.util.HashMap<String, Integer> menuThemeDim = new java.util.HashMap<>();
	/** Frosted glass menu: the theme and the game show blurred through see-through panels. */
	public boolean menuFrosted = false;
	public int menuFrost = 6, menuGlass = 45;
	/** How bright a theme's video is, in percent. */
	public int menuClipBright = 80;
	/** Rainbow letters in the menu, with sliders separate from RGB Everything's (-1: not yet copied from them). */
	public boolean menuRgbText;
	/** Zenith's features only show on DragSim (see DragSimOnly). */
	public boolean onlyDragSim;
	public int menuRgbSpeed = -1, menuRgbSpread = -1, menuRgbSaturation = -1;
	public MenuFont menuFont = MenuFont.DEFAULT;
	public MenuSound menuSoundTab = MenuSound.NONE;
	public MenuSound menuSoundToggle = MenuSound.NONE;
	public MenuSound menuSoundCategory = MenuSound.NONE;
	public int menuSoundVolume = 60;
	/** The wither spawn sound: 0 its own roar, else one of WitherSound.NAMES; and how loud, 0-100. */
	public int witherSound = 0, witherVolume = 100;
	/** The same for the dragon growl a slayer quest starts with. */
	public int growlSound = 0, growlVolume = 100;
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
	/** The two lines of the Discord activity; they can hold the same live values as a status, and {where} and {name}. */
	public String rpcLine1 = "", rpcLine2 = "{where}";
	/** Pictures: "game", "head", "none" or an https address; and the words shown when the big one is hovered. */
	public String rpcLargeImage = "game", rpcSmallImage = "none", rpcLargeText = "";
	public boolean rpcTimer = true;
	/** The card's title ("" is Discord's "Minecraft"), the Zenith line and logo, and the button to Zenith's Discord. */
	public String rpcTitle = "";
	public boolean rpcZenith = true, rpcInvite = true;
	public String rpcButton1 = "", rpcUrl1 = "", rpcButton2 = "", rpcUrl2 = "";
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
	/** Off holds other players' animated capes on their first frame. */
	public boolean capeOthersAnimate = true;
	public int lunarCapeCacheMb = 100;
	public boolean lunarCapeDeleteOnClose = false;
	public boolean lunarPageOpened = false;
	public boolean favCapesOpened = false;
	/** Starred capes, in the order they were starred. */
	public java.util.List<String> favoriteCapes = new java.util.ArrayList<>();
	public int capeLengthPct = 100;
	/** Length of the Long flowing cape, in percent of its full length. */
	public int capeLengthPctLong = 70;

	// Appearance
	public boolean statusHud = true;
	public MenuTheme menuTheme = MenuTheme.DEFAULT;
	/** The theme of the HUD panels: status labels, ping, coordinates, clock, session, advent quests and rift timer. */
	public MenuTheme hudTheme = MenuTheme.DEFAULT;
	/** What the loan talisman found in your accessory bag takes off a slayer quest's cost, in percent. */
	public int slayerLoan;
	/** The top pop-ups switched off, by {@code Toasts.Source} name. */
	public Set<String> hiddenToasts = new java.util.LinkedHashSet<>();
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
	/** Items you gave a glint with /z glint (by server UUID, else id and name). */
	public java.util.Set<String> glintItems = new java.util.LinkedHashSet<>();
	// Info HUD elements
	public boolean hudPing = false;
	public boolean hudTps = false;
	public boolean hudFacing = false;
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
	/** How solid each on-screen panel is, 0.1 to 1; one not listed is solid. */
	public Map<String, Float> hudOpacity = new LinkedHashMap<>();
	/** Bars stretched in the HUD editor, by element and style: {width, height}. */
	public Map<String, int[]> hudSize = new LinkedHashMap<>();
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

	/** The config file as it was on disk when it was read, settings this version doesn't know included. */
	private static com.google.gson.JsonObject raw;

	public static com.google.gson.JsonObject raw() {
		if (raw == null) {
			raw = new com.google.gson.JsonObject();
			try (Reader r = Files.newBufferedReader(file())) {
				com.google.gson.JsonElement tree = com.google.gson.JsonParser.parseReader(r);
				if (tree.isJsonObject()) raw = tree.getAsJsonObject();
			} catch (Exception e) {
				// No file yet, or one that can't be read: nothing to carry over.
			}
		}
		return raw;
	}

	private static boolean declared(String name) {
		for (java.lang.reflect.Field f : Config.class.getFields()) if (f.getName().equals(name)) return true;
		return false;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith.json");
	}

	public static void load() {
		Path file = file();
		if (!Files.exists(file)) {
			// A new install starts with nothing in the array list: you add what you want shown. The high number keeps
			// later versions from ticking their new features for you.
			instance.arrayModules.clear();
			instance.arrayAdded = 1_000_000;
			return;
		}
		try (Reader r = Files.newBufferedReader(file)) {
			com.google.gson.JsonElement tree = com.google.gson.JsonParser.parseReader(r);
			if (tree.isJsonObject()) raw = tree.getAsJsonObject();
			Config read = GSON.fromJson(tree, Config.class);
			if (read != null) instance = read.clamped();
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read {}, using defaults", file, e);
		}
	}

	public static void save() {
		try {
			Files.createDirectories(file().getParent());
			try (Writer w = Files.newBufferedWriter(file())) {
				dev.zenith.core.DragSimOnly.withReal(() -> {
					com.google.gson.JsonObject out = GSON.toJsonTree(instance.clamped()).getAsJsonObject();
					// Settings belonging to something else (an add-on, a newer version) are carried over, not dropped.
					raw().entrySet().forEach(e -> {
						if (!out.has(e.getKey()) && !declared(e.getKey())) out.add(e.getKey(), e.getValue());
					});
					GSON.toJson(out, w);
					return null;
				});
			}
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save the config", e);
		}
		dev.zenith.api.Ext.saved();
	}

	public boolean commandOn(String name) {
		return chatCommands.getOrDefault(name, true);
	}

	/** Puts any hand-edited or missing value back in range. */
	private Config clamped() {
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
		if (hudTheme == null) hudTheme = MenuTheme.DEFAULT;
		if (hiddenToasts == null) hiddenToasts = new java.util.LinkedHashSet<>();
		if (menuAnimation == null) menuAnimation = MenuAnimation.ZOOM;
		if (favorites == null) favorites = new java.util.LinkedHashSet<>();
		if (favoriteToggles == null) favoriteToggles = new java.util.LinkedHashSet<>();
		if (unfoldedSections == null) unfoldedSections = new java.util.LinkedHashSet<>();
		if (glintItems == null) glintItems = new java.util.LinkedHashSet<>();
		if (commandBinds == null) commandBinds = new ArrayList<>();
		if (aliases == null) aliases = new ArrayList<>();
		customNameSpeed = Math.clamp(customNameSpeed, 1, 10);
		seeThroughOpacity = Math.clamp(seeThroughOpacity, 15, 95);
		pingDelayTenths = Math.clamp(pingDelayTenths, 5, 50);
		guildReplyDelay = Math.clamp(guildReplyDelay, 2, 6);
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
		if (hudOpacity == null) hudOpacity = new LinkedHashMap<>();
		if (hudSize == null) hudSize = new LinkedHashMap<>();
		if (dataUrl == null) dataUrl = "";
		highFiveDelay = Math.clamp(highFiveDelay, 0, 6);
		if (customCommands == null) customCommands = new ArrayList<>();
		if (savedWaypoints == null) savedWaypoints = new ArrayList<>();
		reconnectDelay = Math.max(3, Math.min(60, reconnectDelay));
		fullbrightLevel = Math.clamp(fullbrightLevel, 100, 1500);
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
		dopamineSound = Math.clamp(dopamineSound, 0, 4);
		dopamineVolume = Math.clamp(dopamineVolume, 10, 100);
		dopaminePitch = Math.clamp(dopaminePitch, 50, 200);
		if (capeId == null) capeId = "";
		if (favoriteCapes == null) favoriteCapes = new ArrayList<>();
		if (menuFont == null) menuFont = MenuFont.DEFAULT;
		if (menuSoundTab == null) menuSoundTab = MenuSound.NONE;
		if (menuSoundToggle == null) menuSoundToggle = MenuSound.NONE;
		if (menuSoundCategory == null) menuSoundCategory = MenuSound.NONE;
		menuBlur = Math.max(0, Math.min(10, menuBlur));
		menuDim = Math.clamp(menuDim, 0, 95);
		if (menuThemeDim == null) menuThemeDim = new java.util.HashMap<>();
		if (chatFilters == null) chatFilters = new ArrayList<>();
		if (adventHidden == null) adventHidden = new ArrayList<>();
		if (adventRunEnd == null || adventRunEnd.equals("> EXTRA STATS <,Team Score:")) adventRunEnd = "Dungeon Cleared!";
		gradientSpeed = Math.clamp(gradientSpeed, 1, 10);
		menuSoundVolume = Math.max(0, Math.min(100, menuSoundVolume));
		witherSound = Math.floorMod(witherSound, dev.zenith.feature.WitherSound.NAMES.length);
		growlSound = Math.floorMod(growlSound, dev.zenith.feature.WitherSound.NAMES.length);
		witherVolume = Math.max(0, Math.min(100, witherVolume));
		capeLengthPct = Math.max(25, Math.min(100, capeLengthPct));
		capeLengthPctLong = Math.max(25, Math.min(100, capeLengthPctLong));
		if (arrayModules == null) arrayModules = new java.util.LinkedHashSet<>();
		if (arrayAdded < 500) {
			arrayAdded = 500;
			arrayModules.addAll(List.of("media", "dropscenes", "chatfilter", "gradnames", "rainbowrank", "freelook", "seethrough", "borderless", "nametag", "badges", "outlines", "scythe", "withersound", "portal", "reconnect", "afk", "discord", "antidebuff", "noclip", "nick", "nickreveal", "macrocheck", "f.copyChat", "f.nameMention", "f.messageAlert", "f.chatStack", "f.bossSpam", "f.corpseWaypoints", "f.wormholeCore"));
		}
		if (arrayAdded < 510) {
			arrayAdded = 510;
			arrayModules.add("f.itemPrices");
		}
		if (rpcLine1 == null) rpcLine1 = "";
		if (rpcTitle == null) rpcTitle = "";
		if (rpcLine2 == null) rpcLine2 = "{where}";
		if (rpcLargeImage == null) rpcLargeImage = "game";
		if (rpcSmallImage == null) rpcSmallImage = "none";
		if (rpcLargeText == null) rpcLargeText = "";
		if (rpcButton1 == null) rpcButton1 = "";
		if (rpcUrl1 == null) rpcUrl1 = "";
		if (rpcButton2 == null) rpcButton2 = "";
		if (rpcUrl2 == null) rpcUrl2 = "";
		if (shared == null) shared = new java.util.concurrent.ConcurrentHashMap<>();
		if (fxHead == null) fxHead = new Fx();
		if (fxBack == null) fxBack = new Fx();
		if (fxAura == null) fxAura = new Fx();
		// Effects that were replaced move on to the new one, in its own colors.
		for (Fx fx : new Fx[]{fxHead, fxBack, fxAura}) {
			if (fx == null || fx.style == null) continue;
			String now = dev.zenith.feature.fx.Effects.REPLACED.get(fx.style);
			if (now == null) continue;
			fx.style = now;
			for (var s : dev.zenith.feature.fx.Effects.ALL) if (s.id().equals(now)) {
				fx.color = s.color();
				fx.color2 = s.color2();
			}
		}
		fxHead.clean();
		fxBack.clean();
		fxAura.clean();
		if (statuses == null) statuses = new java.util.ArrayList<>();
		statuses.removeIf(s -> s == null || s.name == null || s.text == null);
		if (statuses.isEmpty()) statuses = dev.zenith.feature.Status.defaults();
		// The default list gained the scythe's white smoke.
		if ("snowflake, item_snowball, dust".equals(scytheParticles)) scytheParticles = "snowflake, item_snowball, dust, white_smoke";
		if (arrayAdded < 520) {
			arrayAdded = 520;
			adventHideDoneQuests = true; // once: a finished quest now leaves the list, unless turned back off
			arrayModules.addAll(List.of("f.antiRift", "f.riftTimer", "f.phoenixAlert", "f.rgbEverything", "f.protectorStatus", "f.itemCustomizer", "f.slayerProfit", "f.wormholeExplorer", "f.chatTabs", "f.chatWindows", "f.puzzleSolvers"));
		}		if (arrayAdded < 530) {
			arrayAdded = 530;
			arrayModules.add("status");
		}
		if (arrayAdded < 550) {
			arrayAdded = 550;
			arrayModules.addAll(List.of("f.auctionSearch", "f.signKeys"));
		}
		if (arrayAdded < 610) {
			arrayAdded = 610;
			arrayModules.addAll(List.of("f.dragonAlerts", "f.hideDrops", "f.slayerSwap"));
		}
		if (arrayAdded < 620) {
			arrayAdded = 620;
			arrayModules.add("f.nametagPop");
		}
		if (arrayAdded < 630) {
			arrayAdded = 630;
			arrayModules.add("f.wardrobeKeys");
		}
		if (arrayAdded < 640) {
			arrayAdded = 640;
			storageAutoCheck = 1; // once: the page check goes to "First open", and stays wherever it's put after that
		}
		if (arrayAdded < 650) {
			arrayAdded = 650;
			arrayModules.addAll(List.of("f.dragonProfit", "f.recipeViewer"));
		}
		if (arrayAdded < 660) {
			arrayAdded = 660;
			arrayModules.addAll(java.util.List.of("f.thirdPersonCrosshair", "f.cryptZombies"));
		}
		if (arrayAdded < 670) {
			arrayAdded = 670;
			arrayModules.add("f.glassBreakSound");
		}
		if (arrayAdded < 680) {
			arrayAdded = 680;
			arrayModules.remove("f.glassBreakSound");
			arrayModules.add("f.anvilSound");
		}
		if (arrayAdded < 690) {
			arrayAdded = 690;
			arrayModules.add("f.closeMisses");
		}
		if (!friendsAuto) {
			// Once: Zenith friends is on from the start (so requests reach you without opening its page), and /f list opens the menu.
			friendsAuto = true;
			zenithFriends = true;
			friendListOpensMenu = true;
		}
		if (hudLooks == null) hudLooks = new LinkedHashMap<>();
		if (trackerDrops == null) trackerDrops = new LinkedHashMap<>();
		hudCorner = Math.clamp(hudCorner, 0, 12);
		// The plain style: no bars or borders on anything already saved that way, once.
		if (hudStyleVersion < 1) {
			hudStyleVersion = 1;
			arrayBar = false;
			mediaOutline = false;
			mediaStyle = 0;
		}
		if (arrayAdded < 560) {
			arrayAdded = 560;
			arrayModules.addAll(List.of("f.zealotTracker", "f.cacheTracker", "f.disturbedTracker", "f.activePet"));
		}
		if (arrayAdded < 570) {
			arrayAdded = 570;
			arrayModules.addAll(List.of("f.slayerSpawn", "f.auctionSell"));
		}
		if (arrayAdded < 580) {
			arrayAdded = 580;
			arrayModules.add("growlsound");
		}
		if (arrayAdded < 590) {
			arrayAdded = 590;
			arrayModules.add("f.topBar");
		}
		if (arrayAdded < 600) {
			arrayAdded = 600;
			arrayModules.addAll(List.of("f.voidgloomHelper", "f.fadedSouls", "f.dragonTimer", "f.eyeProtection", "f.dragonMath", "f.endNodes", "f.goopTimers", "f.bloodRoom", "f.lividHighlight", "f.doorBoxes", "f.drillStatus", "f.quickForge", "f.miningSpread", "f.abilityCooldowns", "f.slotLock", "f.armorGuard", "f.glassInventory", "f.auctionTotal", "f.missingAccessories", "f.cameraOptions", "f.noFog", "f.noExplosions", "f.etherwarpOutline", "f.blockSwaps"));
		}
		if (arrayAdded < 700) {
			arrayAdded = 700;
			arrayModules.addAll(List.of("f.protectorAlert", "f.protectorWaypoint", "f.screenshots", "f.protectorProfit", "f.wardenProfit", "f.statBars", "f.magicFind"));
		}
		if (arrayAdded < 701) {
			arrayAdded = 701;
			arrayModules.add("f.fps");
		}
		// Ping and TPS, and coordinates and facing, each got a switch of their own.
		if (arrayAdded < 702) {
			arrayAdded = 702;
			arrayModules.add("f.skillXp");
			arrayModules.add("f.killTimes");
			hudTps = hudPing;
			hudFacing = hudCoords;
			// Checking every page is off unless you ask for it; "First open" was only ever the default.
			if (storageAutoCheck == 1) storageAutoCheck = 0;
		}
		if (arrayAdded < 703) {
			arrayAdded = 703;
			arrayModules.add("f.slayerBoss");
		}
		if (arrayAdded < 704) {
			arrayAdded = 704;
			hudOnlyShown = true; // once: the editor starts on just what's on screen
		}
		if (keyCombos == null) keyCombos = new java.util.HashMap<>();
		if (ahRecent == null) ahRecent = new java.util.ArrayList<>();
		if (activePet == null) activePet = "";
		if (hudDocked == null) hudDocked = new ArrayList<>();
		if (barOrder == null) barOrder = new HashMap<>();
		if (activePetColor == null) activePetColor = "";
		if (arrayAdded < 705) {
			arrayAdded = 705;
			arrayModules.add("f.debugMessages");
		}
		if (arrayAdded < 706) {
			arrayAdded = 706;
			arrayModules.add("f.ironmanPrices");
		}
		if (arrayAdded < 707) {
			arrayAdded = 707;
			arrayModules.add("f.modelScale");
		}
		if (debugPicks == null) debugPicks = new java.util.HashMap<>();
		if (missPicks == null) missPicks = new java.util.HashMap<>();
		if (shownDrops == null) shownDrops = new java.util.HashMap<>();
		if (dropPicks == null) dropPicks = new java.util.LinkedHashMap<>();
		if (dropPrices == null) dropPrices = new java.util.HashMap<>();
		if (chatDrops == null) chatDrops = new ArrayList<>();
		if (profileSearched == null) profileSearched = new ArrayList<>();
		if (topBarCarrot == null) topBarCarrot = "";
		if (topBarBoosters == null) topBarBoosters = new java.util.ArrayList<>();
		if (petSkins == null) petSkins = new java.util.HashMap<>();

		if (arrayTheme == null) arrayTheme = ArrayTheme.GALAXY;
		if (mediaTheme == null) mediaTheme = "COVER";
		arraySpeed = Math.clamp(arraySpeed, 1, 10);
		arrayColorA |= 0xFF000000;
		arrayColorB |= 0xFF000000;
		if (leftMode == null) leftMode = ClickMode.HOLD;
		if (rightMode == null) rightMode = ClickMode.OFF;
		if (accentMode == null) accentMode = AccentMode.SOLID;
		if (rainbowStyle == null) rainbowStyle = RainbowStyle.WAVE;
		if (chatCommands == null) chatCommands = new LinkedHashMap<>();
		if (seenNew == null) seenNew = new HashSet<>();
		if (newFor == null) newFor = "";
		accentColor |= 0xFF000000;
		return this;
	}
}
