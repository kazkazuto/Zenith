package dev.zenith;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.api.Ext;
import dev.zenith.core.DragSimOnly;
import dev.zenith.core.Manners;
import dev.zenith.feature.DamageNumbers;
import dev.zenith.feature.Status;
import dev.zenith.feature.WitherSound;
import dev.zenith.feature.fx.Effects;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
   public boolean clickerEnabled = true;
   public Config.ClickMode leftMode = Config.ClickMode.HOLD;
   public int leftCps = 10;
   public Config.ClickMode rightMode = Config.ClickMode.OFF;
   public int rightCps = 10;
   public boolean clickInMenus = false;
   public boolean chatCommandsEnabled = true;
   public Map<String, Boolean> chatCommands = new LinkedHashMap<>();
   public boolean replyParty = true;
   public boolean replyGuild = true;
   public boolean replyPrivate = true;
   public boolean replyPublic = false;
   public boolean warnPublicCommands = true;
   public boolean askBeforePublicReply = true;
   public int guildReplyDelay = 4;
   public int waypointSeconds = 60;
   public List<Config.SavedWaypoint> savedWaypoints = new ArrayList<>();
   public boolean portalWaypoint = true;
   public boolean afkGoHub = true;
   public boolean afkCommand = false;
   public boolean afkPerformance = false;
   public boolean afkCredits = true;
   public boolean autoReconnect = true;
   public boolean reconnectKeepTrying = true;
   public boolean reconnectOnlyAfk = false;
   public int pendingTokenFinds = 0;
   public boolean ownNameTag = true;
   public boolean freelook = true;
   public boolean freelookHold = true;
   public boolean freelookThirdPerson = true;
   public List<Config.CommandBind> petBinds = new ArrayList<>();
   public boolean scytheEffects = true;
   public boolean scytheHideParticles = true;
   public boolean scytheHideSounds = true;
   public boolean scytheLine = false;
   public String scytheEntities = "";
   public String scytheParticles = "minecraft:cloud, minecraft:snowflake";
   public String scytheSounds = "minecraft:entity.firework_rocket.launch";
   public Map<String, String> shared = new ConcurrentHashMap<>();
   public Config.Fx fxHead = new Config.Fx();
   public Config.Fx fxBack = new Config.Fx();
   public Config.Fx fxAura = new Config.Fx();
   public boolean fxOthers = true;
   /** How each cosmetic was last set up, by its id, so it comes back the same way. */
   public Map<String, Config.Fx> fxSaved = new java.util.HashMap<>();
   /** The effect on each kind of kill, by {@link dev.zenith.feature.fx.KillEffects.Kind}, and every other one's own setup. */
   public Map<String, Config.KillLook> killLooks = new java.util.HashMap<>();
   public Map<String, Config.Fx> killSaved = new java.util.HashMap<>();
   public int fxMenuDim = 20;
   public int fxMenuPanel = 80;
   public boolean fxMenuSpin = true;
   public boolean fxMenuCape = true;
   /** Capes made of particles move like cloth, and how much they ripple. */
   public boolean fxWavy = true;
   public int fxWave = 40;
   public boolean statusOn;
   public int statusPicked;
   public List<Status.Preset> statuses = new ArrayList<>();
   public boolean badges = true;
   public String badge = "zenith";
   public boolean profileModel = true;
   public Boolean profileFrosted;
   public int profileBgEnd = -1;
   public int profileBg = 0;
   public int profileBgColor = 1052696;
   public int profileBgOpacity = 95;
   public int profileBar = 0;
   public int profileBarColor = 9137407;
   public boolean profileMaxRainbow = true;
   public int reconnectDelay = 10;
   public boolean offhandBlock = false;
   public boolean offhandEverything = false;
   public boolean quickJoinButton = true;
   public boolean emojiEnabled = true;
   public boolean customNamesEnabled = true;
   public int customNameSpeed = 5;
   public boolean rainbowRank = false;
   public Map<String, String> currentGradients = new HashMap<>();
   public String[] savedGradients = new String[5];
   public boolean gradientNames = true;
   public Boolean gradientPreviewAnimated;
   public int gradientSpeed = 4;
   public boolean gradientReverse = false;
   public boolean rainbowReverse = false;
   public boolean chatFilterOn = true;
   public boolean chatFilterSkipPlayers = true;
   public List<String> chatFilters = new ArrayList<>();
   public String dataUrl = "";
   public List<Config.FakeTemplate> fakeTemplates = new ArrayList<>();
   public boolean zenithChannel = true;
   public boolean dropScenes = true;
   public boolean slimeZenith = false;
   public boolean eggPlatform = false;
   public boolean sceneNecron = true;
   public boolean scenePhoenix = true;
   public boolean sceneEgg = true;
   public boolean sceneMedia = false;
   public boolean sceneVoid = true;
   public boolean sceneHeart = true;
   public boolean sceneJudgement = true;
   public boolean sceneFrozen = true;
   public boolean sceneWarden = true;
   public boolean storagePreview = true;
   public boolean storageCapture = true;
   public boolean storageCounts = true;
   public boolean storageOverview = true;
   public int storageAutoCheck = 0;
   public int storageCheckDelay = 20;
   public boolean storageRemembersPages = true;
   public int storageDelay = 200;
   public double storageOpacity = 90.0;
   public int storagePanelOpacity = 55;
   public String storageTheme = "MENU";
   public boolean storageAkali = true;
   public boolean storageRarity = true;
   public boolean storageDecorations = true;
   public boolean rarityMarks = true;
   public boolean rarityHotbar = true;
   public boolean rarityScreens = true;
   public boolean rarityStorage = true;
   public boolean rarityPreview = true;
   public boolean rarityLine = true;
   public boolean rarityBox = false;
   public boolean rarityFill = false;
   public boolean rarityGlow = true;
   public int rarityFillOpacity = 25;
   public int rarityBoxOpacity = 80;
   public boolean rarityGradient = false;
   public boolean rarityBackground = false;
   public int rarityBackgroundOpacity = 85;
   public int cardsBlackOpacity = 97;
   public Config.ItemDesign itemDesign = Config.ItemDesign.SERVER;

   /** How item tooltips are laid out. */
   public enum ItemDesign {
      SERVER,
      CLASSIC,
      CARDS
   }
   public boolean damageNumbers = false;
   public boolean damageCritsOnly = false;
   public boolean damageAnimated = true;
   public DamageNumbers.Mode damageMode = DamageNumbers.Mode.COMPACT;
   public DamageNumbers.Colors damageColors = DamageNumbers.Colors.SERVER;
   public int damageColor = 16765286;
   public int damageSpeed = 4;
   public Config.ArrayTheme damageTheme = Config.ArrayTheme.GALAXY;
   public boolean storageSearch = true;
   public boolean storageSearchInventory = true;
   public boolean storageMarkUnsearched = true;
   public int storageOffsetX = 0;
   public int storageOffsetY = 0;
   public boolean invPreview = false;
   public boolean invPreviewHotbar = true;
   public double invPreviewOpacity = 0.3;
   public boolean dropSceneSounds = true;
   public boolean adventTracker = true;
   public boolean meowMode = false;
   public List<String> unlocks = new ArrayList<>();
   public List<String> cosmeticsOff = new ArrayList<>();
   public boolean capePreviewStill = false;
   public static final int MAX_DVD_BOXES = 128;
   public static final int MAX_DVD_SPEED = 4000;
   public static final int MAX_DVD_PULSE = 250;
   public boolean dopamineMax;
   public DopamineMix dopamineNormal = new DopamineMix();
   public DopamineMix dopamineBoosted = DopamineMix.max();

   public DopamineMix dopamineMix() {
      return dopamineMax ? dopamineBoosted : dopamineNormal;
   }

   public static final class DopamineMix {
      public boolean allSounds = true, left = true, right = true;
      public int sound, volume = 100, pitch = 140, bassMix, kickMix;
      public boolean dvd = true, rainbow, trails, sparks, waves, bounceSound, clickPulse, bass;
      public int dvdCount = 1, dvdSpeed = 100, boxSize = 100, opacity = 100;
      public int rainbowSpeed = 100, trailLength = 5, sparkCount = 5, waveWidth = 100;
      public int bounceVolume = 40, bounceInterval = 200;
      public int pulse = 70, sensitivity = 100, response;
      public boolean pulseSize = true, pulseBrightness = true, pulseSpeed = true;

      public static DopamineMix max() {
         DopamineMix m = new DopamineMix();
         m.dvdCount = MAX_DVD_BOXES;
         m.dvdSpeed = MAX_DVD_SPEED;
         m.boxSize = 35;
         m.pulse = MAX_DVD_PULSE;
         m.rainbow = m.trails = m.sparks = m.waves = m.bounceSound = m.clickPulse = true;
         m.sound = dev.zenith.feature.Dopamine.SOUNDS - 1;
         m.bassMix = m.kickMix = 100;
         return m;
      }

      private void clamp() {
         sound = Math.clamp(sound, 0, dev.zenith.feature.Dopamine.SOUNDS - 1);
         volume = Math.clamp(volume, 0, sound == 5 ? 300 : 100);
         pitch = Math.clamp(pitch, 50, 200);
         bassMix = Math.clamp(bassMix, 0, 100);
         kickMix = Math.clamp(kickMix, 0, 100);
         dvdCount = Math.clamp(dvdCount, 1, MAX_DVD_BOXES);
         dvdSpeed = Math.clamp(dvdSpeed, 25, MAX_DVD_SPEED);
         boxSize = Math.clamp(boxSize, 20, 200);
         opacity = Math.clamp(opacity, 5, 100);
         rainbowSpeed = Math.clamp(rainbowSpeed, 10, 400);
         trailLength = Math.clamp(trailLength, 1, 12);
         sparkCount = Math.clamp(sparkCount, 1, 15);
         waveWidth = Math.clamp(waveWidth, 10, 250);
         bounceVolume = Math.clamp(bounceVolume, 0, 100);
         bounceInterval = Math.clamp(bounceInterval, 100, 1500);
         pulse = Math.clamp(pulse, 1, MAX_DVD_PULSE);
         sensitivity = Math.clamp(sensitivity, 25, 300);
         response = Math.clamp(response, 0, 2);
      }
   }

   // The former fixed Max preset inherited these controls from the regular mix.
   /** A comma separated list of ids with the old ones taken out and the new one first. */
   static String swapped(String list, String now, String... old) {
      List<String> out = new ArrayList<>();
      out.add(now);
      for (String id : list == null ? new String[0] : list.split(",")) {
         String plain = id.trim().replaceFirst("^minecraft:", "");
         if (!plain.isEmpty() && !List.of(old).contains(plain) && !out.contains("minecraft:" + plain)) out.add(id.trim());
      }
      return String.join(", ", out);
   }

   private void migrateDopamine(JsonObject json) {
      if (!json.has("dopamineNormal")) {
         JsonObject regular = new JsonObject();
         for (Field field : DopamineMix.class.getFields()) {
            String key = field.getName();
            JsonElement old = json.remove("dopamine" + Character.toUpperCase(key.charAt(0)) + key.substring(1));
            if (old != null) regular.add(key, old);
         }
         dopamineNormal = GSON.fromJson(regular, DopamineMix.class);
         dopamineNormal.clickPulse = dopamineNormal.waves;
         dopamineNormal.kickMix = dopamineNormal.bassMix;
      }
      if (!json.has("dopamineBoosted") && dopamineNormal != null) {
         dopamineBoosted.bass = dopamineNormal.bass;
         dopamineBoosted.volume = Math.min(100, dopamineNormal.volume);
         dopamineBoosted.pitch = dopamineNormal.pitch;
         dopamineBoosted.left = dopamineNormal.left;
         dopamineBoosted.right = dopamineNormal.right;
         dopamineBoosted.allSounds = dopamineNormal.allSounds;
      }
   }
   public boolean meowmere = false;
   public boolean meowmereDvd = true;
   public int meowmereStrength = 50;
   public int meowmereVolume = 100;
   public int meowmereDvdSpeed = 100;
   public int meowmerePicture = 0;
   public boolean pirateToken = false;
   public boolean pirateTokenAnimation = true;
   public int pirateBoost = 1;
   public boolean jumpscares = false;
   public int jumpscareOdds = 10000;
   public boolean scareCreeper = true;
   public boolean scareEnderman = true;
   public boolean scareGhast = true;
   public boolean scareWarden = true;
   public boolean scareSpider = true;
   public boolean adventSync = true;
   public int adventSyncSecs = 60;
   public boolean adventHud = true;
   public boolean adventHideDone = true;
   public boolean adventSortDue;
   public boolean adventHideDoneQuests = true;
   public boolean adventToasts = true;
   public boolean adventConfetti = true;
   public List<String> adventHidden = new ArrayList<>();
   public boolean autoWEnabled = true;
   public String autoWMessage = "W";
   public boolean autoWRandom = false;
   public List<String> autoWRandomMessages = new ArrayList<>();
   public boolean autoWRandomOnce = true;
   public int autoWRepeat = 1;
   public boolean autoWOwn = false;
   public Set<String> autoWKinds = new LinkedHashSet<>(List.of("WHALE", "DUNGEONS", "ADMIN", "MAGIC_FIND", "COMBAT", "OTHER"));
   public boolean firesaleAuto = true;
   public boolean firesaleCursor = true;
   public List<Config.CommandBind> commandBinds = new ArrayList<>();
   public List<Config.Alias> aliases = new ArrayList<>();
   public record InventoryButton(String name, String command, String icon) {}
   public Map<Integer, InventoryButton> inventoryButtons = new LinkedHashMap<>();
   public Map<String, Map<Integer, InventoryButton>> buttonPresets = new LinkedHashMap<>();
   public boolean autoBoopBack = true;
   public boolean highFive = true;
   public int highFiveDelay = 0;
   public List<Config.CustomCommand> customCommands = new ArrayList<>();
   public Config.PlayerSize playerSize = Config.PlayerSize.OFF;
   public Config.SizeTarget sizeTarget = Config.SizeTarget.OTHERS;
   public Config.ArmorHide hideArmor = Config.ArmorHide.OFF;
   public boolean hideHelmet = true;
   public boolean hideChestplate = true;
   public boolean hideLeggings = true;
   public boolean hideBoots = true;
   public int bigHeadSize = 25;
   public int tinySize = 50;
   public boolean fullbright = false;
   /** Moving textures from resource packs (the optifine/anim format). */
   public boolean packAnimations = true;
   /** Your pack's hotbar, bars and crosshair over the plain ones in the server's pack. */
   public boolean keepHud = true;
   public int fullbrightLevel = 1000;
   public Config.FriendsStyle friendsStyle = Config.FriendsStyle.LIST;
   public Config.FriendsTheme friendsTheme = Config.FriendsTheme.SAKURA;
   public Config.FriendsSort friendsSort = Config.FriendsSort.RANK;
   public int friendsColor = -8622864;
   public int friendsColorEnd = 0xFF63D9E9;
   public int galleryColumns = 0;
   public int galleryGap = 8;
   public int galleryDim = 90;
   public boolean galleryFill = true;
   /** Zenith Clip That: where clips go (empty for the game folder), the player's own FFmpeg, their microphone, and their yes to listening. */
   public String clipFolder = "";
   public String clipFfmpeg = "";
   public String clipMic = "";
   public boolean clipVoiceAgreed = false;
   /** The one-time note about sharing NPC prices has been shown. */
   public boolean npcShareAsked = false;
   public boolean galleryDates = false;
   public boolean galleryOldest = false;
   public boolean galleryDetails = true;
   public boolean galleryWheel = true;
   public boolean friendsBlack = false;
   public boolean friendsFrosted = false;
   public int friendsFrost = 6;
   public int friendsGlass = 45;
   public boolean friendsHideOffline = false;
   public boolean friendsGroupByRank = true;
   public boolean friendsShowLocation = true;
   public boolean friendsShowRank = true;
   public boolean friendsShowZenith = true;
   public boolean friendsShowIronman = true;
   public boolean friendsCustomNames = true;
   public boolean friendsOfflineFolded = true;
   public boolean friendsPanelRight = true;
   public Set<String> zenithUsers = new LinkedHashSet<>();
   public boolean arrayList = false;
   public Set<String> arrayModules = new LinkedHashSet<>(List.of("freecam", "clickleft", "clickright", "esp", "vanish", "fly", "offhand", "autogg"));
   public Map<String,String> sackLocations = new LinkedHashMap<>();
   public int sackWidth = 236, sackHeight = 282, sackX, sackY, sackView = 1;
   public boolean sackFolded, sackGlass = true;
   public int accessoryPanelX;
   public int accessoryPanelY;
   public int accessoryWidth = 252;
   public int accessoryHeight = 312;
   public boolean accessoryGrid;
   public boolean accessoryGlass = true;
   public int arrayAdded = 0;
   public Map<String, Integer> keyCombos = new HashMap<>();
   public String topBarCarrot = "";
   public long topBarCarrotUntil;
   public List<Config.SavedBooster> topBarBoosters = new ArrayList<>();
   public ArrayList<String> ahRecent = new ArrayList<>();
   public boolean hudOnlyShown = true;
   public boolean hudGrid = true;
   public List<String> hudDocked = new ArrayList<>();
   public Map<String, List<String>> barOrder = new HashMap<>();
   public String activePet = "";
   public String activePetColor = "";
   public int activePetLevel;
   public String activePetSkin = "";
   public boolean goopOut;
   /** Running Community Shop upgrades and when they finish; below 0 once you've been told. */
   public boolean hudChatDrag = true;
   public dev.zenith.feature.mining.WormholeRuns.Totals wormholeRuns = new dev.zenith.feature.mining.WormholeRuns.Totals();
   public HashMap<String, Long> communityUpgrades = new HashMap<>();
   public int goopLevel;
   public boolean lootDefaults;
   /** Wolf quest lines came after the other slayers' ones: hidden at first for whoever hides those. */
   public boolean wolfSpamFollows;
   public HashMap<String, dev.zenith.core.LootPreferences.Rule> lootRules = new HashMap<>();
   public HashMap<String, Boolean> debugPicks = new HashMap<>();
   public HashMap<String, Boolean> missPicks = new HashMap<>();
   public HashMap<String, Boolean> shownDrops = new HashMap<>();
   public LinkedHashMap<String, Boolean> dropPicks = new LinkedHashMap<>();
   public HashMap<String, String> dropPrices = new HashMap<>();
   public List<String> chatDrops = new ArrayList<>();
   public List<String> profileSearched = new ArrayList<>();
   public boolean dsuImported;
   public boolean dsuHinted;
   public boolean zpCommand = true;
   public HashMap<String, String> petSkins = new HashMap<>();
   public boolean petSkinsHinted;
   public Config.ArrayTheme arrayTheme = Config.ArrayTheme.GALAXY;
   public int arrayColorA = -7639809;
   public int arrayColorB = -10759169;
   public int arraySpeed = 4;
   public boolean arrayBackground = true;
   public boolean arrayBar = false;
   public Map<String, Config.HudLook> hudLooks = new LinkedHashMap<>();
   public int hudStyleVersion;
   public int hudCorner = 3;
   public Map<String, Map<String, Boolean>> trackerDrops = new LinkedHashMap<>();
   public boolean arraySuffix = true;
   public boolean arrayLowercase = false;
   public boolean updateNotice = true;
   public boolean updateAuto = false;
   public Config.UpdateRemind updateRemind = Config.UpdateRemind.LOBBY;
   public boolean friendListOpensMenu = false;
   public boolean friendsAuto = false;
   public boolean friendMessageToasts = true;
   public int friendToastCorner = 0;
   public List<String> barLoose = new ArrayList<>();
   public boolean friendMessageSound = true;
   public int friendSoundVolume = 60;
   public boolean zenithFriends = false;
   public boolean searchNeedsClick = true;
   public int menuBlur = 5;
   public int menuDim = 75;
   public HashMap<String, Integer> menuThemeDim = new HashMap<>();
   public boolean menuFrosted = false;
   public int menuFrost = 6;
   public int menuGlass = 45;
   /** The Glass themes' own look, so the other themes keep theirs. */
   public boolean glassFrosted = true;
   public int glassFrost = 6;
   public int glassTint = 45;
   public int glassTop = -8622864;
   public int glassBottom = 0xFF63D9E9;
   public boolean glassBlack = false;
   public int menuClipBright = 80;
   public boolean menuRgbText;
   public boolean onlyDragSim;
   public int menuRgbSpeed = -1;
   public int menuRgbSpread = -1;
   public int menuRgbSaturation = -1;
   public Config.MenuFont menuFont = Config.MenuFont.DEFAULT;
   public Config.MenuSound menuSoundTab = Config.MenuSound.NONE;
   public Config.MenuSound menuSoundToggle = Config.MenuSound.NONE;
   public Config.MenuSound menuSoundCategory = Config.MenuSound.NONE;
   public int menuSoundVolume = 60;
   public int witherSound = 0;
   public int witherVolume = 100;
   public int growlSound = 0;
   public int growlVolume = 100;
   /** How loud the server's ding for a kill is. */
   public int killDingVolume = 100;
   public boolean akaliArt = true;
   public boolean seeThrough = false;
   public int seeThroughOpacity = 40;
   public boolean seeThroughCrosshair = true;
   public boolean plainWindowTitle = true;
   public boolean borderless = false;
   public boolean discordPresence = true;
   public boolean discordShowServer = true;
   public String rpcLine1 = "";
   public String rpcLine2 = "{where}";
   public String rpcLargeImage = "game";
   public String rpcSmallImage = "none";
   public String rpcLargeText = "";
   public boolean rpcTimer = true;
   public boolean rpcAfk = true;
   public String rpcTitle = "";
   public boolean rpcZenith = true;
   public boolean rpcInvite = true;
   public String rpcButton1 = "";
   public String rpcUrl1 = "";
   public String rpcButton2 = "";
   public String rpcUrl2 = "";
   public String discordAppId = "";
   public boolean mediaPlayer = false;
   public boolean mediaArt = true;
   public boolean mediaShowApp = true;
   public boolean mediaHidePaused = false;
   public int mediaOpacity = 80;
   public String mediaTheme = "COVER";
   public int mediaStyle = 1;
   public int mediaColorA = -7709441;
   public int mediaColorB = -11549705;
   public boolean mediaOutline = false;
   public boolean dopamine = false;
   public boolean fireWrap = true;
   public int elysiaVariant = 0;
   public boolean elysiaVideo = true;
   public boolean elysiaPetals = true;
   public boolean elysiaHearts = true;
   public boolean elysiaRibbons = true;
   public boolean elysiaSparkles = true;
   public boolean elysiaFrame = true;
   public boolean hotbarScrollLock = false;
   public String capeId = "";
   public boolean capeLong = false;
   public boolean capePhysics = true;
   public int capeWave = 40;
   public boolean seeOtherCapes = true;
   public boolean capeOthersAnimate = true;
   public int lunarCapeCacheMb = 100;
   public boolean lunarCapeDeleteOnClose = false;
   public boolean lunarPageOpened = false;
   public boolean favCapesOpened = false;
   public List<String> favoriteCapes = new ArrayList<>();
   public int capeLengthPct = 100;
   public int capeLengthPctLong = 70;
   public boolean statusHud = true;
   public Config.MenuTheme menuTheme = Config.MenuTheme.DEFAULT;
   public Config.MenuTheme hudTheme = Config.MenuTheme.DEFAULT;
   public boolean topPopups = true;
   public boolean orionPhases = true;
   public LinkedHashMap<String, Boolean> pinnedRecipes = new LinkedHashMap<>();
   public boolean recipesMinimized;
   public Set<String> hiddenToasts = new LinkedHashSet<>();
   public int customHue = 265;
   public int customSat = 45;
   public int customBright = 55;
   public boolean customBlack = false;
   public int storageNoneDark = 50;
   public boolean themeDecorations = true;
   public boolean seasonalTheme = false;
   public Config.MenuAnimation menuAnimation = Config.MenuAnimation.ZOOM;
   public Set<String> favorites = new LinkedHashSet<>();
   public Set<String> favoriteToggles = new LinkedHashSet<>();
   /** Favorites kept at the top, in the order they were pinned, and the Favorites folders that are closed. */
   public Set<String> pinnedFavorites = new LinkedHashSet<>();
   public Set<String> foldedFavorites = new LinkedHashSet<>();
   public Set<String> unfoldedSections = new LinkedHashSet<>();
   public boolean glintCountsEnchanted = true;
   public boolean enchantOutlines = true;
   public boolean outlineRainbow = false;
   public int outlineColor = -3703298;
   public int outlineRainbowSpeed = 60;
   public boolean outlineGearOnly = false;
   public boolean glintTint = true;
   public boolean glintMatchOutline = true;
   public int glintColor = -3703298;
   public int glintStrength = 45;
   public int glintSpeed = 35;
   public Set<String> glintItems = new LinkedHashSet<>();
   public boolean hudPing = false;
   public boolean hudTps = false;
   public boolean hudFacing = false;
   public int pingDelayTenths = 10;
   public boolean hudCoords = false;
   public boolean hudClock = false;
   public boolean hudClockSeconds = false;
   public boolean hudSession = false;
   public Map<String, float[]> hud = new LinkedHashMap<>();
   public Map<String, Float> hudScale = new LinkedHashMap<>();
   public Map<String, Float> hudOpacity = new LinkedHashMap<>();
   public Map<String, int[]> hudSize = new LinkedHashMap<>();
   public Config.AccentMode accentMode = Config.AccentMode.SOLID;
   public int accentColor = -7639809;
   public Config.RainbowStyle rainbowStyle = Config.RainbowStyle.WAVE;
   public int rainbowSpeed = 4;
   public String newFor = "";
   public Set<String> seenNew = new HashSet<>();
   public static final int MAX_CPS = 10;
   public static final int MIN_SPEED = 1;
   public static final int MAX_SPEED = 60;
   public static final int MIN_BOOST = 1;
   public static final int MAX_BOOST = 6;
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static Config instance = new Config();
   private static JsonObject raw;

   /** The style as you last set it up, or as it comes. */
   public Config.Fx fxLook(Effects.Style style) {
      Config.Fx worn = this.fx(style.slot());
      if (worn.style.equals(style.id())) {
         return worn;
      }

      Config.Fx saved = this.fxSaved.get(style.id());
      return saved != null ? saved : Config.Fx.of(style);
   }

   /** Puts a style on (null takes it off), remembering how the one before it was set up. */
   public void wearFx(Effects.Slot slot, Effects.Style style) {
      Config.Fx worn = this.fx(slot);
      if (!worn.style.isEmpty()) {
         Config.Fx kept = new Config.Fx();
         kept.copy(worn);
         this.fxSaved.put(worn.style, kept);
      }

      if (style == null) {
         worn.style = "";
      } else {
         worn.copy(this.fxLook(style));
         worn.style = style.id();
         worn.clean();
      }
   }

   public Config.KillLook kill(dev.zenith.feature.fx.KillEffects.Kind kind) {
      return this.killLooks.computeIfAbsent(kind.name(), k -> {
         Config.KillLook look = new Config.KillLook();
         look.style = kind.first;
         look.fx = dev.zenith.feature.fx.KillStyles.look(dev.zenith.feature.fx.KillStyles.byId(kind.first));
         return look;
      });
   }

   /** Picks an effect ("" for none, or random), remembering how the one before it was set up. */
   public void chooseKill(dev.zenith.feature.fx.KillEffects.Kind kind, String style) {
      Config.KillLook look = this.kill(kind);
      Config.Fx kept = new Config.Fx();
      kept.copy(look.fx);
      if (!look.style.isEmpty()) this.killSaved.put(kind.name() + "/" + look.style, kept);
      look.style = style;
      Config.Fx saved = this.killSaved.get(kind.name() + "/" + style);
      dev.zenith.feature.fx.KillStyles.Style now = dev.zenith.feature.fx.KillStyles.byId(style);
      if (saved != null) look.fx.copy(saved);
      else if (now != null) look.fx.copy(dev.zenith.feature.fx.KillStyles.look(now));
   }

   public Config.Fx fx(Effects.Slot slot) {
      return switch (slot) {
         case HEAD -> this.fxHead;
         case BACK -> this.fxBack;
         case AURA -> this.fxAura;
      };
   }

   public Config.HudLook hudLook(String id) {
      Config.HudLook look = this.hudLooks.get(id);
      return look != null ? look : new Config.HudLook();
   }

   public static Config get() {
      return instance;
   }

   public static JsonObject raw() {
      if (raw == null) {
         raw = new JsonObject();

         try (Reader r = Files.newBufferedReader(file())) {
            JsonElement tree = JsonParser.parseReader(r);
            if (tree.isJsonObject()) {
               raw = tree.getAsJsonObject();
            }
         } catch (Exception var5) {
         }
      }

      return raw;
   }

   private static boolean declared(String name) {
      for (Field f : Config.class.getFields()) {
         if (f.getName().equals(name)) {
            return true;
         }
      }

      return false;
   }

   private static Path file() {
      return FabricLoader.getInstance().getConfigDir().resolve("zenith.json");
   }

   public static void load() {
      Path file = file();
      if (!Files.exists(file)) {
         instance.lootDefaults = true;
         instance.arrayModules.clear();
         instance.arrayAdded = 1000000;
      } else {
         try (Reader r = Files.newBufferedReader(file)) {
            JsonElement tree = JsonParser.parseReader(r);
            if (tree.isJsonObject()) {
               raw = tree.getAsJsonObject();
            }

            Config read = (Config)GSON.fromJson(tree, Config.class);
            if (read != null) {
               read.migrateDopamine(tree.getAsJsonObject());
               instance = read.clamped();
            }
         } catch (Exception var6) {
            Zenith.LOG.warn("Couldn't read {}, using defaults", file, var6);
         }
      }
   }

   public static void save() {
      try {
         Files.createDirectories(file().getParent());

         try (Writer w = Files.newBufferedWriter(file())) {
            DragSimOnly.withReal(() -> {
               JsonObject out = GSON.toJsonTree(instance.clamped()).getAsJsonObject();
               raw().entrySet().forEach(ex -> {
                  if (!out.has((String)ex.getKey()) && !declared((String)ex.getKey())) {
                     out.add((String)ex.getKey(), (JsonElement)ex.getValue());
                  }
               });
               GSON.toJson(out, w);
               return null;
            });
         }
      } catch (Exception var5) {
         Zenith.LOG.warn("Couldn't save the config", var5);
      }

      Ext.saved();
   }

   public boolean commandOn(String name) {
      return this.chatCommands.getOrDefault(name, true);
   }

   private Config clamped() {
      this.leftCps = Math.clamp((long)this.leftCps, 1, 10);
      this.rightCps = Math.clamp((long)this.rightCps, 1, 10);
      this.rainbowSpeed = Math.clamp((long)this.rainbowSpeed, 1, 10);
      this.waypointSeconds = Math.clamp((long)this.waypointSeconds, 10, 600);
      this.customHue = Math.clamp((long)this.customHue, 0, 360);
      this.customSat = Math.clamp((long)this.customSat, 0, 100);
      this.customBright = Math.clamp((long)this.customBright, 0, 100);
      this.storageNoneDark = Math.clamp((long)this.storageNoneDark, 0, 100);
      if (this.menuTheme == null) {
         this.menuTheme = Config.MenuTheme.DEFAULT;
      }

      if (this.hudTheme == null) {
         this.hudTheme = Config.MenuTheme.DEFAULT;
      }

      if (this.hiddenToasts == null) {
         this.hiddenToasts = new LinkedHashSet<>();
      }

      if (this.menuAnimation == null) {
         this.menuAnimation = Config.MenuAnimation.ZOOM;
      }

      if (this.favorites == null) {
         this.favorites = new LinkedHashSet<>();
      }

      if (this.favoriteToggles == null) {
         this.favoriteToggles = new LinkedHashSet<>();
      }

      if (this.pinnedFavorites == null) {
         this.pinnedFavorites = new LinkedHashSet<>();
      }

      if (this.foldedFavorites == null) {
         this.foldedFavorites = new LinkedHashSet<>();
      }

      if (this.unfoldedSections == null) {
         this.unfoldedSections = new LinkedHashSet<>();
      }

      if (this.glintItems == null) {
         this.glintItems = new LinkedHashSet<>();
      }

      if (this.commandBinds == null) {
         this.commandBinds = new ArrayList<>();
      }

      if (this.aliases == null) {
         this.aliases = new ArrayList<>();
      }

      this.customNameSpeed = Math.clamp((long)this.customNameSpeed, 1, 10);
      this.seeThroughOpacity = Math.clamp((long)this.seeThroughOpacity, 15, 95);
      this.pingDelayTenths = Math.clamp((long)this.pingDelayTenths, 5, 50);
      this.guildReplyDelay = Math.clamp((long)this.guildReplyDelay, 2, 6);
      if (this.autoWMessage == null) {
         this.autoWMessage = "W";
      }

      if (this.autoWRandomMessages == null) {
         this.autoWRandomMessages = new ArrayList<>();
      }

      this.autoWRepeat = Math.clamp((long)this.autoWRepeat, 1, 10);
      if (this.autoWKinds == null) {
         this.autoWKinds = new LinkedHashSet<>();
      }

      if (this.fakeTemplates == null) {
         this.fakeTemplates = new ArrayList<>();
      }

      if (this.hud == null) {
         this.hud = new LinkedHashMap<>();
      }

      if (this.hudScale == null) {
         this.hudScale = new LinkedHashMap<>();
      }

      if (this.hudOpacity == null) {
         this.hudOpacity = new LinkedHashMap<>();
      }

      if (this.hudSize == null) {
         this.hudSize = new LinkedHashMap<>();
      }

      if (this.dataUrl == null) {
         this.dataUrl = "";
      }

      this.highFiveDelay = Math.clamp((long)this.highFiveDelay, 0, 6);
      if (this.customCommands == null) {
         this.customCommands = new ArrayList<>();
      }

      if (this.savedWaypoints == null) {
         this.savedWaypoints = new ArrayList<>();
      }

      this.reconnectDelay = Math.max(3, Math.min(60, this.reconnectDelay));
      this.fullbrightLevel = Math.clamp((long)this.fullbrightLevel, 100, 1500);
      if (this.friendsStyle == null) {
         this.friendsStyle = Config.FriendsStyle.LIST;
      }

      if (this.friendsTheme == null) {
         this.friendsTheme = Config.FriendsTheme.SAKURA;
      }

      if (this.friendsSort == null) {
         this.friendsSort = Config.FriendsSort.RANK;
      }

      if (this.updateRemind == null) {
         this.updateRemind = Config.UpdateRemind.LOBBY;
      }

      if (this.zenithUsers == null) {
         this.zenithUsers = new LinkedHashSet<>();
      }

      if (this.playerSize == null) {
         this.playerSize = Config.PlayerSize.OFF;
      }

      if (this.sizeTarget == null) {
         this.sizeTarget = Config.SizeTarget.OTHERS;
      }

      if (this.hideArmor == null) {
         this.hideArmor = Config.ArmorHide.OFF;
      }

      if (this.damageMode == null) {
         this.damageMode = DamageNumbers.Mode.COMPACT;
      }

      if (this.damageColors == null) {
         this.damageColors = DamageNumbers.Colors.SERVER;
      }

      if (this.damageTheme == null) {
         this.damageTheme = Config.ArrayTheme.GALAXY;
      }

      this.capeWave = Math.clamp((long)this.capeWave, 0, 100);
      this.fxWave = Math.clamp((long)this.fxWave, 0, 100);
      this.bigHeadSize = Math.clamp((long)this.bigHeadSize, 15, 40);
      this.tinySize = Math.clamp((long)this.tinySize, 20, 90);
      if (dopamineNormal == null) dopamineNormal = new DopamineMix();
      if (dopamineBoosted == null) dopamineBoosted = DopamineMix.max();
      dopamineNormal.clamp();
      dopamineBoosted.clamp();
      if (this.capeId == null) {
         this.capeId = "";
      }

      if (this.favoriteCapes == null) {
         this.favoriteCapes = new ArrayList<>();
      }

      if (this.menuFont == null) {
         this.menuFont = Config.MenuFont.DEFAULT;
      }

      if (this.menuSoundTab == null) {
         this.menuSoundTab = Config.MenuSound.NONE;
      }

      if (this.menuSoundToggle == null) {
         this.menuSoundToggle = Config.MenuSound.NONE;
      }

      if (this.menuSoundCategory == null) {
         this.menuSoundCategory = Config.MenuSound.NONE;
      }

      this.menuBlur = Math.max(0, Math.min(10, this.menuBlur));
      this.menuDim = Math.clamp((long)this.menuDim, 0, 95);
      this.glassFrost = Math.clamp(this.glassFrost, 1, 10);
      this.glassTint = Math.clamp(this.glassTint, 10, 90);
      if (this.menuThemeDim == null) {
         this.menuThemeDim = new HashMap<>();
      }

      if (this.chatFilters == null) {
         this.chatFilters = new ArrayList<>();
      }

      if (this.adventHidden == null) {
         this.adventHidden = new ArrayList<>();
      }

      if (this.currentGradients == null) this.currentGradients = new HashMap<>();
      if (this.savedGradients == null) this.savedGradients = new String[5];
      else if (this.savedGradients.length != 5) this.savedGradients = java.util.Arrays.copyOf(this.savedGradients, 5);
      this.gradientSpeed = Math.clamp((long)this.gradientSpeed, 1, 10);
      this.menuSoundVolume = Math.max(0, Math.min(100, this.menuSoundVolume));
      this.witherSound = Math.floorMod(this.witherSound, WitherSound.NAMES.length);
      this.growlSound = Math.floorMod(this.growlSound, WitherSound.NAMES.length);
      this.witherVolume = Math.max(0, Math.min(100, this.witherVolume));
      this.capeLengthPct = Math.max(25, Math.min(100, this.capeLengthPct));
      this.capeLengthPctLong = Math.max(25, Math.min(100, this.capeLengthPctLong));
      if (this.arrayModules == null) {
         this.arrayModules = new LinkedHashSet<>();
      }

      if (this.arrayAdded < 500) {
         this.arrayAdded = 500;
         this.arrayModules
            .addAll(
               List.of(
                  "media",
                  "dropscenes",
                  "chatfilter",
                  "gradnames",
                  "rainbowrank",
                  "freelook",
                  "seethrough",
                  "borderless",
                  "nametag",
                  "badges",
                  "outlines",
                  "scythe",
                  "withersound",
                  "portal",
                  "reconnect",
                  "afk",
                  "discord",
                  "antidebuff",
                  "noclip",
                  "nick",
                  "nickreveal",
                  "macrocheck",
                  "f.copyChat",
                  "f.nameMention",
                  "f.messageAlert",
                  "f.chatStack",
                  "f.bossSpam",
                  "f.corpseWaypoints",
                  "f.wormholeCore"
               )
            );
      }

      if (this.arrayAdded < 510) {
         this.arrayAdded = 510;
         this.arrayModules.add("f.itemPrices");
      }

      if (this.rpcLine1 == null) {
         this.rpcLine1 = "";
      }

      if (this.rpcTitle == null) {
         this.rpcTitle = "";
      }

      if (this.rpcLine2 == null) {
         this.rpcLine2 = "{where}";
      }

      if (this.rpcLargeImage == null) {
         this.rpcLargeImage = "game";
      }

      if (this.rpcSmallImage == null) {
         this.rpcSmallImage = "none";
      }

      if (this.rpcLargeText == null) {
         this.rpcLargeText = "";
      }

      if (this.rpcButton1 == null) {
         this.rpcButton1 = "";
      }

      if (this.rpcUrl1 == null) {
         this.rpcUrl1 = "";
      }

      if (this.rpcButton2 == null) {
         this.rpcButton2 = "";
      }

      if (this.rpcUrl2 == null) {
         this.rpcUrl2 = "";
      }

      if (this.shared == null) {
         this.shared = new ConcurrentHashMap<>();
      }

      if (this.fxHead == null) {
         this.fxHead = new Config.Fx();
      }

      if (this.fxBack == null) {
         this.fxBack = new Config.Fx();
      }

      if (this.fxAura == null) {
         this.fxAura = new Config.Fx();
      }

      for (Config.Fx fx : new Config.Fx[]{this.fxHead, this.fxBack, this.fxAura}) {
         String now = fx.style == null ? null : Effects.REPLACED.get(fx.style);
         if (now != null) {
            fx.copy(Config.Fx.of(Effects.byId(now)));
         }
      }

      if (this.fxSaved == null) {
         this.fxSaved = new java.util.HashMap<>();
      }

      this.fxSaved.values().removeIf(java.util.Objects::isNull);
      this.fxSaved.values().forEach(Config.Fx::clean);
      if (this.killLooks == null) this.killLooks = new java.util.HashMap<>();
      if (this.killSaved == null) this.killSaved = new java.util.HashMap<>();
      this.killLooks.values().removeIf(java.util.Objects::isNull);
      this.killLooks.values().forEach(Config.KillLook::clean);
      this.killSaved.values().removeIf(java.util.Objects::isNull);
      this.killSaved.values().forEach(Config.Fx::clean);
      this.fxMenuDim = Math.clamp((long)this.fxMenuDim, 0, 100);
      this.fxMenuPanel = Math.clamp((long)this.fxMenuPanel, 10, 100);
      this.fxHead.clean();
      this.fxBack.clean();
      this.fxAura.clean();
      if (this.statuses == null) {
         this.statuses = new ArrayList<>();
      }

      this.statuses.removeIf(sx -> sx == null || sx.name == null || sx.text == null);
      for (Status.Preset p : this.statuses) {
         p.name = Manners.tidyStatus(p.name);
         p.text = Manners.tidyStatus(p.text);
      }
      for (Config.CommandBind b : this.commandBinds) b.command = Manners.outgoing(b.command);
      if (this.petBinds == null) this.petBinds = new ArrayList<>();
      for (Config.CommandBind b : this.petBinds) b.command = Manners.outgoing(b.command);
      for (Config.Alias a : this.aliases) a.to = Manners.outgoing(a.to);
      for (Config.CustomCommand c : this.customCommands) {
         c.name = Manners.tidy(c.name);
         c.reply = Manners.tidy(c.reply);
      }
      for (Config.FakeTemplate t : this.fakeTemplates) {
         t.name = Manners.tidy(t.name);
         t.text = Manners.tidy(t.text);
      }
      this.autoWMessage = Manners.tidy(this.autoWMessage);
      this.autoWRandomMessages.replaceAll(Manners::tidy);
      this.rpcLine1 = Manners.tidy(this.rpcLine1);
      this.rpcLine2 = Manners.tidy(this.rpcLine2);
      this.rpcTitle = Manners.tidy(this.rpcTitle);
      this.rpcLargeText = Manners.tidy(this.rpcLargeText);
      this.rpcButton1 = Manners.tidy(this.rpcButton1);
      this.rpcButton2 = Manners.tidy(this.rpcButton2);
      if (this.statuses.isEmpty()) {
         this.statuses = Status.defaults();
      }

      if (this.arrayAdded < 732) {
         // The scythes' effects are these now. Anything you added yourself stays.
         this.scytheParticles = swapped(swapped(this.scytheParticles, "minecraft:snowflake"), "minecraft:cloud", "item_snowball", "dust", "white_smoke");
         this.scytheSounds = swapped(this.scytheSounds, "minecraft:entity.firework_rocket.launch", "entity.player.hurt_freeze", "entity.bat.takeoff");
      }

      if (this.arrayAdded < 520) {
         this.arrayAdded = 520;
         this.adventHideDoneQuests = true;
         this.arrayModules
            .addAll(
               List.of(
                  "f.antiRift",
                  "f.riftTimer",
                  "f.phoenixAlert",
                  "f.rgbEverything",
                  "f.protectorStatus",
                  "f.itemCustomizer",
                  "f.slayerProfit",
                  "f.wormholeExplorer",
                  "f.chatTabs",
                  "f.chatWindows",
                  "f.puzzleSolvers"
               )
            );
      }

      if (this.arrayAdded < 530) {
         this.arrayAdded = 530;
         this.arrayModules.add("status");
      }

      if (this.arrayAdded < 550) {
         this.arrayAdded = 550;
         this.arrayModules.addAll(List.of("f.auctionSearch", "f.signKeys"));
      }

      if (this.arrayAdded < 610) {
         this.arrayAdded = 610;
         this.arrayModules.addAll(List.of("f.dragonAlerts", "f.hideDrops", "f.slayerSwap"));
      }

      if (this.arrayAdded < 620) {
         this.arrayAdded = 620;
         this.arrayModules.add("f.nametagPop");
      }

      if (this.arrayAdded < 630) {
         this.arrayAdded = 630;
         this.arrayModules.add("f.wardrobeKeys");
      }

      if (this.arrayAdded < 640) {
         this.arrayAdded = 640;
         this.storageAutoCheck = 1;
      }

      if (this.arrayAdded < 650) {
         this.arrayAdded = 650;
         this.arrayModules.addAll(List.of("f.dragonProfit", "f.recipeViewer"));
      }

      if (this.arrayAdded < 660) {
         this.arrayAdded = 660;
         this.arrayModules.addAll(List.of("f.thirdPersonCrosshair", "f.cryptZombies"));
      }

      if (this.arrayAdded < 670) {
         this.arrayAdded = 670;
         this.arrayModules.add("f.glassBreakSound");
      }

      if (this.arrayAdded < 680) {
         this.arrayAdded = 680;
         this.arrayModules.remove("f.glassBreakSound");
         this.arrayModules.add("f.anvilSound");
      }

      if (this.arrayAdded < 690) {
         this.arrayAdded = 690;
         this.arrayModules.add("f.closeMisses");
      }

      if (!this.friendsAuto) {
         this.friendsAuto = true;
         this.zenithFriends = true;
         this.friendListOpensMenu = true;
      }

      if (this.hudLooks == null) {
         this.hudLooks = new LinkedHashMap<>();
      }

      if (this.trackerDrops == null) {
         this.trackerDrops = new LinkedHashMap<>();
      }

      this.hudCorner = Math.clamp((long)this.hudCorner, 0, 12);
      if (this.hudStyleVersion < 1) {
         this.hudStyleVersion = 1;
         this.arrayBar = false;
         this.mediaOutline = false;
         this.mediaStyle = 0;
      }

      if (this.arrayAdded < 560) {
         this.arrayAdded = 560;
         this.arrayModules.addAll(List.of("f.zealotTracker", "f.cacheTracker", "f.disturbedTracker", "f.activePet"));
      }

      if (this.arrayAdded < 570) {
         this.arrayAdded = 570;
         this.arrayModules.addAll(List.of("f.slayerSpawn", "f.auctionSell"));
      }

      if (this.arrayAdded < 580) {
         this.arrayAdded = 580;
         this.arrayModules.add("growlsound");
      }

      if (this.arrayAdded < 590) {
         this.arrayAdded = 590;
         this.arrayModules.add("f.topBar");
      }

      if (this.arrayAdded < 600) {
         this.arrayAdded = 600;
         this.arrayModules
            .addAll(
               List.of(
                  "f.voidgloomHelper",
                  "f.fadedSouls",
                  "f.dragonTimer",
                  "f.eyeProtection",
                  "f.dragonMath",
                  "f.endNodes",
                  "f.goopTimers",
                  "f.bloodRoom",
                  "f.lividHighlight",
                  "f.doorBoxes",
                  "f.drillStatus",
                  "f.quickForge",
                  "f.miningSpread",
                  "f.abilityCooldowns",
                  "f.slotLock",
                  "f.armorGuard",
                  "f.glassInventory",
                  "f.auctionTotal",
                  "f.missingAccessories",
                  "f.cameraOptions",
                  "f.noFog",
                  "f.noExplosions",
                  "f.etherwarpOutline",
                  "f.blockSwaps"
               )
            );
      }

      if (this.arrayAdded < 700) {
         this.arrayAdded = 700;
         this.arrayModules
            .addAll(List.of("f.protectorAlert", "f.protectorWaypoint", "f.screenshots", "f.protectorProfit", "f.wardenProfit", "f.statBars", "f.magicFind"));
      }

      if (this.arrayAdded < 701) {
         this.arrayAdded = 701;
         this.arrayModules.add("f.fps");
      }

      if (this.arrayAdded < 702) {
         this.arrayAdded = 702;
         this.arrayModules.add("f.skillXp");
         this.arrayModules.add("f.killTimes");
         this.hudTps = this.hudPing;
         this.hudFacing = this.hudCoords;
         if (this.storageAutoCheck == 1) {
            this.storageAutoCheck = 0;
         }
      }

      if (this.arrayAdded < 703) {
         this.arrayAdded = 703;
         this.arrayModules.add("f.slayerBoss");
      }

      if (this.arrayAdded < 704) {
         this.arrayAdded = 704;
         this.hudOnlyShown = true;
      }

      if (this.keyCombos == null) {
         this.keyCombos = new HashMap<>();
      }

      if (this.ahRecent == null) {
         this.ahRecent = new ArrayList<>();
      }

      if (this.activePet == null) {
         this.activePet = "";
      }

      if (this.hudDocked == null) {
         this.hudDocked = new ArrayList<>();
      }

      if (this.barOrder == null) {
         this.barOrder = new HashMap<>();
      }

      if (this.activePetSkin == null) {
         this.activePetSkin = "";
      }

      if (this.activePetColor == null) {
         this.activePetColor = "";
      }

      if (this.arrayAdded < 705) {
         this.arrayAdded = 705;
         this.arrayModules.add("f.debugMessages");
      }

      if (this.arrayAdded < 706) {
         this.arrayAdded = 706;
         this.arrayModules.add("f.ironmanPrices");
      }

      if (this.arrayAdded < 707) {
         this.arrayAdded = 707;
         this.arrayModules.add("f.modelScale");
      }

      if (this.arrayAdded < 708) {
         this.arrayAdded = 708;
         this.arrayModules.add("itemdesign");
      }

      if (this.arrayAdded < 709) {
         this.arrayAdded = 709;
         this.arrayModules.add("f.chestProfit");
      }

      if (this.arrayAdded < 710) {
         this.arrayAdded = 710;
         this.arrayModules.add("packanim");
      }

      if (this.arrayAdded < 711) {
         this.arrayAdded = 711;
         this.arrayModules.add("f.animatedInventory");
      }

      if (this.arrayAdded < 712) {
         this.arrayAdded = 712;
         this.arrayModules.add("f.inventoryButtons");
      }

      if (this.arrayAdded < 713) {
         this.arrayAdded = 713;
         this.arrayModules.add("f.hideSpawnPlayers");
      }
      if (this.arrayAdded < 714) {
         this.arrayAdded = 714;
         this.arrayModules.add("f.rgbFilter");
      }
      if (this.arrayAdded < 715) {
         this.arrayAdded = 715;
         this.arrayModules.add("f.collectionLog");
         this.arrayModules.add("f.dryStreaks");
      }
      if (this.arrayAdded < 716) {
         this.arrayAdded = 716;
         this.arrayModules.add("f.sessionRecap");
      }
      if (this.arrayAdded < 717) {
         this.arrayAdded = 717;
         this.arrayModules.add("f.clipThat");
         this.arrayModules.add("f.clipVoice");
      }
      if (this.arrayAdded < 718) {
         this.arrayAdded = 718;
         this.arrayModules.add("f.partyFinder");
         this.arrayModules.add("f.partyPanel");
      }
      if (this.arrayAdded < 719) {
         this.arrayAdded = 719;
         this.arrayModules.add("f.killEffects");
      }
      if (sackLocations == null) sackLocations = new LinkedHashMap<>();
      if (this.arrayAdded < 720) {
         this.arrayAdded = 720;
         this.arrayModules.add("f.dragonInfo");
      }
      if (this.arrayAdded < 721) {
         this.arrayAdded = 721;
         this.arrayModules.add("f.achievements");
      }
      if (this.arrayAdded < 722) {
         this.arrayAdded = 722;
         this.arrayModules.add("f.emotes");
      }
      if (this.arrayAdded < 723) {
         this.arrayAdded = 723;
         this.arrayModules.add("f.starfall");
         this.arrayModules.add("f.orionSpam");
      }
      if (this.arrayAdded < 724) {
         this.arrayAdded = 724;
         this.arrayModules.add("f.rngHighlight");
         this.arrayModules.add("f.orionHealth");
      }
      if (this.arrayAdded < 725) {
         this.arrayAdded = 725;
         this.arrayModules.add("f.popupScanner");
      }
      if (this.arrayAdded < 726) {
         this.arrayAdded = 726;
         this.arrayModules.add("topPopups");
      }
      if (this.arrayAdded < 727) {
         this.arrayAdded = 727;
         this.arrayModules.addAll(List.of("f.goopPetAlert", "f.hideBlockBits", "f.communityUpgrades"));
      }
      if (this.arrayAdded < 728) {
         this.arrayAdded = 728;
         this.arrayModules.add("f.armorDisplay");
      }
      if (this.arrayAdded < 729) {
         this.arrayAdded = 729;
         this.arrayModules.addAll(List.of("f.powderTracker", "f.powderChestAlert", "f.wormholeRuns", "f.satchelLoot", "f.coreLoot"));
      }
      if (this.arrayAdded < 730) {
         this.arrayAdded = 730;
         this.arrayModules.addAll(List.of("f.stashAlert", "f.stashValue"));
      }
      if (this.arrayAdded < 731) {
         this.arrayAdded = 731;
         this.arrayModules.add("f.ophionTracker");
      }
      if (this.arrayAdded < 732) {
         this.arrayAdded = 732;
         this.arrayModules.remove("f.modelScale");
         this.arrayModules.addAll(List.of("f.autoSprint", "f.handCustomizer"));
      }
      if (this.arrayAdded < 733) {
         this.arrayAdded = 733;
         // Names the drop list picked up that aren't drops, and the Most Wanted ones under their own names.
         if (this.chatDrops != null) this.chatDrops = new ArrayList<>(this.chatDrops.stream().map(dev.zenith.core.ChatPicks::tidy).filter(java.util.Objects::nonNull).distinct().toList());
         for (Map<String, ?> picks : java.util.Arrays.asList(this.shownDrops, this.missPicks, this.debugPicks, this.lootRules)) if (picks != null) dev.zenith.core.ChatPicks.tidy(picks);
         this.arrayModules.addAll(List.of("f.wolfSounds", "f.wolfGlow"));
         // Every wolf drops a bone, and says so.
         dev.zenith.core.LootPreferences.routine(this, "Bone");
         this.wolfSpamFollows = true;
      }
      this.killDingVolume = Math.clamp(this.killDingVolume, 0, 100);
      if (this.arrayAdded < 734) {
         this.arrayAdded = 734;
         this.arrayModules.add("killding");
      }
      if (this.wormholeRuns == null) this.wormholeRuns = new dev.zenith.feature.mining.WormholeRuns.Totals();
      if (this.communityUpgrades == null) this.communityUpgrades = new HashMap<>();
      if (this.clipFolder == null) this.clipFolder = "";
      if (this.clipFfmpeg == null) this.clipFfmpeg = "";
      if (this.clipMic == null) this.clipMic = "";
      if (this.inventoryButtons == null) this.inventoryButtons = new LinkedHashMap<>();
      if (this.buttonPresets == null) this.buttonPresets = new LinkedHashMap<>();

      if (this.itemDesign == null) {
         this.itemDesign = Config.ItemDesign.SERVER;
      }

      if (this.lootRules == null) this.lootRules = new HashMap<>();
      if (this.debugPicks == null) {
         this.debugPicks = new HashMap<>();
      }

      if (this.missPicks == null) {
         this.missPicks = new HashMap<>();
      }

      if (this.shownDrops == null) {
         this.shownDrops = new HashMap<>();
      }

      if (this.dropPicks == null) {
         this.dropPicks = new LinkedHashMap<>();
      }

      if (this.dropPrices == null) {
         this.dropPrices = new HashMap<>();
      }

      if (this.chatDrops == null) {
         this.chatDrops = new ArrayList<>();
      }

      if (this.profileSearched == null) {
         this.profileSearched = new ArrayList<>();
      }

      if (this.topBarCarrot == null) {
         this.topBarCarrot = "";
      }

      if (this.topBarBoosters == null) {
         this.topBarBoosters = new ArrayList<>();
      }

      if (this.petSkins == null) {
         this.petSkins = new HashMap<>();
      }

      if (this.arrayTheme == null) {
         this.arrayTheme = Config.ArrayTheme.GALAXY;
      }

      if (this.mediaTheme == null) {
         this.mediaTheme = "COVER";
      }

      this.arraySpeed = Math.clamp((long)this.arraySpeed, 1, 10);
      this.arrayColorA |= -16777216;
      this.arrayColorB |= -16777216;
      if (this.leftMode == null) {
         this.leftMode = Config.ClickMode.HOLD;
      }

      if (this.rightMode == null) {
         this.rightMode = Config.ClickMode.OFF;
      }

      if (this.accentMode == null) {
         this.accentMode = Config.AccentMode.SOLID;
      }

      if (this.rainbowStyle == null) {
         this.rainbowStyle = Config.RainbowStyle.WAVE;
      }

      if (this.chatCommands == null) {
         this.chatCommands = new LinkedHashMap<>();
      }

      if (this.seenNew == null) {
         this.seenNew = new HashSet<>();
      }

      if (this.newFor == null) {
         this.newFor = "";
      }

      this.accentColor |= -16777216;
      return this;
   }

   public static enum AccentMode {
      SOLID,
      RAINBOW;
   }

   public static final class Alias {
      public String from = "";
      public String to = "";
   }

   public static enum ArmorHide {
      OFF,
      ME,
      OTHERS,
      EVERYONE;
   }

   public static enum ArrayTheme {
      GALAXY,
      OCEAN,
      SUNSET,
      AURORA,
      SAKURA,
      EMBER,
      RAINBOW,
      ACCENT,
      CUSTOM;
   }

   public static enum ClickMode {
      OFF,
      HOLD,
      TOGGLE;
   }

   public static final class CommandBind {
      public int key = -1;
      public String command = "";
   }

   public static final class CustomCommand {
      public String name = "";
      public String reply = "";
      public boolean on = true;
   }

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

   public static enum FriendsSort {
      RANK,
      NAME,
      LOCATION;
   }

   public static enum FriendsStyle {
      LIST,
      GRID,
      PANEL;
   }

   public static enum FriendsTheme {
      MENU,
      SAKURA,
      RAINBOW,
      GALAXY,
      OCEAN,
      AURORA,
      EMBER,
      SNOWFALL,
      MIDNIGHT,
      CUSTOM;
   }

   /** One worn cosmetic and how it looks. Sizes and strengths are percentages; height is in hundredths of a block. */
   public static final class Fx {
      public String style = "";
      public int color = 16777215;
      public int color2 = 16777215;
      public int size = 100;
      /** The first color runs through the rainbow. */
      public boolean rainbow;
      /** The same for the second color. Missing from before the two were separate, when one switch covered both. */
      public Boolean rainbow2;
      public int speed = 100;
      public int glow = 100;
      public int sparkles = 100;
      public int opacity = 100;
      public int height;

      /** A cosmetic as it comes. */
      public static Config.Fx of(Effects.Style style) {
         Config.Fx fx = new Config.Fx();
         fx.style = style.id();
         fx.color = style.color();
         fx.color2 = style.color2();
         fx.clean();
         return fx;
      }

      public void copy(Config.Fx from) {
         this.style = from.style;
         this.color = from.color;
         this.color2 = from.color2;
         this.size = from.size;
         this.rainbow = from.rainbow;
         this.rainbow2 = from.rainbow2;
         this.speed = from.speed;
         this.glow = from.glow;
         this.sparkles = from.sparkles;
         this.opacity = from.opacity;
         this.height = from.height;
      }

      public void clean() {
         if (this.style == null) {
            this.style = "";
         }

         if (this.rainbow2 == null) {
            this.rainbow2 = this.rainbow;
         }

         this.color &= 16777215;
         this.color2 &= 16777215;
         this.size = Math.clamp((long)this.size, 50, 200);
         this.speed = Math.clamp((long)this.speed, 10, 300);
         this.glow = Math.clamp((long)this.glow, 0, 200);
         this.sparkles = Math.clamp((long)this.sparkles, 0, 300);
         this.opacity = Math.clamp((long)this.opacity, 10, 100);
         this.height = Math.clamp((long)this.height, -50, 50);
      }
   }

   public static final class KillLook {
      /** An effect's id, "random", or empty for none. */
      public String style = "";
      public Config.Fx fx = new Config.Fx();
      /** A game sound's id; empty for the effect's own, "-" for none. */
      public String sound = "";
      public int volume = 100;

      void clean() {
         if (this.fx == null) this.fx = new Config.Fx();
         this.fx.clean();
         if (this.style == null || dev.zenith.feature.fx.KillStyles.byId(this.style) == null && !this.style.equals("random")) this.style = "";
         this.sound = dev.zenith.feature.fx.KillEffects.SOUNDS[dev.zenith.feature.fx.KillEffects.soundIndex(this.sound == null ? "" : this.sound)][1];
         this.volume = Math.clamp((long)this.volume, 0, 100);
      }
   }

   public static final class HudLook {
      public boolean box = true;
      public boolean shadow = true;
      public int color = -16777216;
      public int opacity = 45;
      public int text = 0;
   }

   public static enum MenuAnimation {
      NONE,
      FADE,
      SLIDE,
      ZOOM,
      BOUNCE;
   }

   public static enum MenuFont {
      DEFAULT,
      POPPINS,
      VARELA,
      UBUNTU,
      FIRA,
      AUDIOWIDE;
   }

   public static enum MenuSound {
      NONE,
      CLICK,
      TICK,
      POP,
      BELL,
      CHIME,
      BUBBLE,
      MEOW;
   }

   public static enum MenuTheme {
      DEFAULT,
      CHRISTMAS,
      MIDNIGHT,
      CUSTOM,
      HALLOWEEN,
      VALENTINES,
      SUMMER,
      EASTER,
      NEW_YEAR,
      GALAXY,
      OCEAN,
      SUNSET,
      AURORA,
      SAKURA,
      EMBER,
      RAINBOW,
      FIRESTARTER,
      ELYSIA,
      GLASS_SAKURA,
      GLASS_RAINBOW,
      GLASS_GALAXY,
      GLASS_OCEAN,
      GLASS_AURORA,
      GLASS_EMBER,
      GLASS_SNOWFALL,
      GLASS_MIDNIGHT,
      GLASS_CUSTOM;
   }

   public static enum PlayerSize {
      OFF,
      BIG_HEADS,
      TINY,
      BOBBLEHEADS;
   }

   public static enum RainbowStyle {
      STATIC,
      SHIFTING,
      WAVE;
   }

   public static final class SavedBooster {
      public String name = "";
      public List<Integer> colors = new ArrayList<>();
      public long until;
   }

   public static final class SavedWaypoint {
      public String name = "";
      public String where = "";
      public String area;
      public int x;
      public int y;
      public int z;
   }

   public static enum SizeTarget {
      OTHERS,
      EVERYONE,
      ME;
   }

   public static enum UpdateRemind {
      LOBBY,
      HALF_HOUR,
      SESSION,
      NEVER;
   }
}
