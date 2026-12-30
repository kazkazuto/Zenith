package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.ChatPicks;
import dev.zenith.core.DropColours;
import dev.zenith.core.Drops;
import dev.zenith.core.Feature;
import dev.zenith.core.GroundLoot;
import dev.zenith.core.Items;
import dev.zenith.core.LootFeed;
import dev.zenith.core.LootLines;
import dev.zenith.core.LootPreferences;
import dev.zenith.core.Meow;
import dev.zenith.core.Text;
import dev.zenith.feature.chat.HideDrops;
import dev.zenith.feature.price.PriceMath;
import dev.zenith.feature.price.Tracker;
import dev.zenith.feature.scene.DropScenes;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.mixin.GameRendererAccess;
import dev.zenith.profile.ProfileItems;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.setting.TextSetting;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.DropPreviewScreen;
import dev.zenith.ui.Theme;
import dev.zenith.ui.Toasts;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.FontDescription.Resource;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

public final class DropAlerts extends Feature {
   public static DropAlerts INSTANCE;
   private static final Pattern METERED = Pattern.compile("^RNG METER - (?:Guaranteed (.+?) from the .+!|(.+?) dropped on its own, the meter starts over\\.)$");
   private static final long FLASH_MS = 700L;
   private static final long RAINBOW_MS = 3000L;
   private static final long POPUP_MS = 2000L;
   private static final List<String[]> PREVIEWS = List.of(
      new String[]{"Common", "§f"},
      new String[]{"Uncommon", "§a"},
      new String[]{"Rare", "§9"},
      new String[]{"Epic", "§5"},
      new String[]{"Legendary", "§6"},
      new String[]{"Mythic", "§d"},
      new String[]{"Divine", "§b"},
      new String[]{"RNGesus", "§6"}
   );
   private final ChoiceSetting<DropAlerts.From> from = this.add(
      new ChoiceSetting<>(
         "from", "Alert from", "The lowest rarity that triggers an alert. RNGESUS covers the rarest drops, like cores and scrolls.", DropAlerts.From.EPIC
      )
   );
   private final TextSetting names = this.add(
      new TextSetting(
         "names",
         "Other items to alert for",
         "For anything without a pill below: names separated by commas. Part of a name works: \"core\" matches every core.",
         "",
         200
      )
   );
   private final TextSetting ignore = this.add(
      new TextSetting(
         "ignore",
         "Never alert for",
         "Items you don't want an alert for: names separated by commas. Part of a name works, and a green pill below wins over it.",
         "",
         200
      )
   );
   private final ChoiceSetting<DropAlerts.Sound> sound = this.add(
      new ChoiceSetting<>("sound", "Sound", "The sound that plays with the alert.", DropAlerts.Sound.LEVEL_UP)
   );
   private final IntSetting meowVolume = this.add(
      new IntSetting("meowVolume", "Meow volume", "Volume of the Meow sound. Above 100% is louder than Minecraft normally goes.", 100, 10, 300, "%")
   );
   private final BoolSetting flash = this.add(
      new BoolSetting("flash", "Flash", "Flashes the screen in the drop's rarity color (rainbow for RNGESUS drops).", true)
   );
   private final BoolSetting price = this.add(
      new BoolSetting(
         "price",
         "Show price",
         "Show glowing gold prices on both drop alerts and drop scenes. Turn off to hide prices in both. Unknown prices stay hidden.",
         true
      )
   );
   private final BoolSetting toast = this.add(
      new BoolSetting("toast", "Toast", "Shows the drop's name in a small notification at the top of the screen.", true)
   );
   private final BoolSetting popup = this.add(
      new BoolSetting(
         "popup",
         "Pop-up",
         "Shows the item large in the middle of the screen with a totem-style animation, plus its rarity and name, in place of the server's own pop-up. Drops that go straight to sacks show too.",
         true
      )
   );
   private final ChoiceSetting<DropAlerts.From> popupFrom = this.add(
      new ChoiceSetting<>("popupFrom", "Pop up from", "The lowest rarity that gets the big pop-up. Void Fragments always do.", DropAlerts.From.RARE)
   );
   private final ChoiceSetting<DropAlerts.PopStyle> popStyle = this.add(
      new ChoiceSetting<>(
         "popStyle",
         "Pop-up style",
         "Zenith: the outlined words. Lines: the tier in a shifting rainbow between two fading lines with the item's name under it.",
         DropAlerts.PopStyle.ZENITH
      )
   );
   private final ActionSetting preview = this.add(
      new ActionSetting(
         "preview",
         "Preview",
         "Try out the flash and pop-up in game. Left-click to replay, right-click for the next rarity, Esc to return.",
         "Preview",
         () -> Minecraft.getInstance().setScreen(new DropPreviewScreen(Minecraft.getInstance().screen, DropPreviewScreen.Kind.POPUP))
      )
   );
   private long flashedAt = -1L;
   private int flashColour = -11930;
   private boolean rainbow;
   private long poppedAt = -1L;
   private long popUntil;
   private String popTier = "";
   private String popName = "";
   private String popItem = "";
   private int popCount = 1;
   private int popColour = Theme.TEXT;
   private boolean popRainbow;
   private int previewed = -1;
   private boolean own;
   private final ServerDropPopup server = new ServerDropPopup();
   private final DropDebugTiming debugTiming = new DropDebugTiming();
   private final Landing landing = new Landing();
   private static DropAlerts instance;
   private boolean forced;
   private ItemStack sceneStack = ItemStack.EMPTY;
   private int nameColour = -857920;
   private static final int LABEL = -43521;
   private static final int OUTLINE = -15066598;

   public DropAlerts() {
      super(
         "dropAlerts",
         "Drop Alerts",
         "Get a sound, a screen flash and a pop-up whenever you get a good drop. Pick the lowest rarity that counts, then turn single drops on or off.",
         Category.GENERAL,
         true
      );
      INSTANCE = this;
      this.sound.preview(this::playSound);
   }

   @Override
   public void init() {
      instance = this;
      Chat.hold((line, hidden) -> !hidden && this.holdDebugHit(line));
      net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT
         .register((handler, client) -> {
            this.debugTiming.clear();
            this.server.clear();
            this.landing.cancel();
            this.poppedAt = -1L;
         });
      LootFeed.present(loot -> {
         if (!Gamble.waiting()) {
            this.loot(loot, !Gamble.showed(loot.drop().item()));
         }
      });
      GroundLoot.listen(found -> this.early(found.drop().item(), found.entities()));
      Chat.listen(line -> {
         String item = metered(line.text());
         if (item != null) {
            this.early(item, Set.of());
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         this.debugTiming.expire(Util.getMillis());
         this.fallback(mc, Util.getMillis());
         if (this.landing.waiting(Util.getMillis())) {
            if (this.enabled() && (this.popup.on() || DropScenes.showing())) {
               ItemStack stack = this.landed();
               if (!stack.isEmpty()) {
                  if (DropScenes.showing()) {
                     this.sceneStack = stack;
                     this.landing.cancel();
                  } else {
                     this.totem(stack);
                  }
               }
            } else {
               this.landing.cancel();
            }
         }
      });
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("zenith", "drop_flash"), (g, delta) -> this.drawFlash(g));
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("zenith", "drop_popup"), (g, delta) -> this.drawPopup(g));
   }

   private boolean holdDebugHit(Chat.Line line) {
      if (!this.enabled() || !this.popup.on() && !Config.get().dropScenes) return false;
      LootLines.Roll roll = LootLines.read(line.text());
      if (roll == null || roll.miss() || roll.mob() || roll.item().isEmpty()) return false;
      String item = roll.item().replaceFirst("(?i)^bonus\\s+", "");
      if (!syncDebug(item)) return false;
      boolean scene = DropScenes.has(item) && !DropScenes.played(item);
      if (!scene && (!this.popup.on() || neverAlerts(item))) return false;
      return this.debugTiming.hold(item, line.component(), Util.getMillis());
   }

   private static boolean syncDebug(String item) {
      var rule = LootPreferences.get(item);
      return rule.alertChoice() != LootPreferences.Choice.HIDE
         && rule.gambleChoice() == LootPreferences.Choice.HIDE;
   }

   private void presented(String item) {
      this.server.claim(item, Util.getMillis());
      if (syncDebug(item)) this.debugTiming.presented(item, Util.getMillis());
   }

   private void loot(LootFeed.Loot loot, boolean popUp) {
      if (this.enabled()) {
         Drops.Drop drop = loot.drop();
         if (LootPreferences.get(drop.item()).alertChoice() == LootPreferences.Choice.HIDE) {
            this.server.claim(drop.item(), Util.getMillis());
            return;
         }
         boolean ordinary = loot.tier().equals("NONE");
         String tier = ordinary ? "" : loot.tier();
         if (DropScenes.has(drop.item())) {
            if (DropScenes.showing()) {
               DropScenes.retitle(tier);
            } else if (!DropScenes.played(drop.item())) {
               this.landing.expect(drop.item(), Util.getMillis());
               this.sceneStack = this.shownStack(drop.item());
               DropScenes.start(tier, drop.item(), this::sceneItem);
               this.presented(drop.item());
            }

            stopServerPopUp();
            this.server.claim(drop.item(), Util.getMillis());
         } else if (!ordinary || Boolean.TRUE.equals(pick(drop.item())) || named(drop.item(), this.names.get())) {
            if (neverAlerts(drop.item())) {
               this.server.claim(drop.item(), Util.getMillis());
            } else {
               boolean orion = loot.mob() != null && loot.mob().startsWith("starfall_");
               int colour = (orion || loot.mob() == null) && Drops.ORION_REWARDS.contains(drop.item()) ? 0xFFFF55FF
                  : orion && dev.zenith.feature.starfall.OrionMob.COMMON.contains(drop.item()) ? 0xFFFFFFFF
                  : colour(DropColours.of(drop.item()));
               boolean big = Drops.tierRank(tier) == Drops.tierRank("RNGESUS");
               boolean named = Boolean.TRUE.equals(pick(drop.item())) || named(drop.item(), this.names.get());
               boolean alerts = this.forced || named || tiered(tier, this.from.get());
               if (alerts) {
                  this.alert(drop, colour, big);
               }

               boolean wanted = popUp
                  && this.popup.on()
                  && (this.forced || named || alerts && !tier.isEmpty() || tiered(tier, this.popupFrom.get()) || drop.item().equalsIgnoreCase("Void Fragment"));
               if (wanted) this.popUp(tier, drop, colour, big);
            }
         }
      }
   }

   static String metered(String line) {
      Matcher m = METERED.matcher(line.strip());
      return !m.matches() ? null : (m.group(1) != null ? m.group(1) : m.group(2));
   }

   private void early(String item, Set<Integer> entities) {
      if (this.enabled() && LootPreferences.get(item).alertChoice() != LootPreferences.Choice.HIDE && !Gamble.holding() && DropScenes.has(item) && !DropScenes.showing() && !DropScenes.played(item)) {
         this.landing.expect(item, Util.getMillis());
         this.sceneStack = this.shownStack(item);
         DropScenes.suspense(item, this::sceneItem, entities);
         this.presented(item);
      }
   }

   public static boolean active() {
      return instance != null && instance.enabled();
   }

   public static void replay(LootFeed.Loot loot, boolean popUp) {
      if (instance != null) {
         instance.loot(loot, popUp);
      }
   }

   public static void mostWanted(String item) {
      DropAlerts d = instance;
      if (d != null && !Gamble.waiting()) {
         Drops.Drop drop = new Drops.Drop(item, 1);
         d.forced = true;

         try {
            String var4 = String.valueOf(DropColours.of(item));

            String tier = switch (var4) {
               case "§9" -> "RARE";
               case "§5" -> "EPIC";
               case "§6" -> "LEGENDARY";
               default -> "";
            };
            d.loot(new LootFeed.Loot(drop, null, System.currentTimeMillis(), tier), true);
         } finally {
            d.forced = false;
         }
      }
   }

   public static boolean priceShown() {
      return INSTANCE != null && INSTANCE.price.on();
   }

   public static boolean neverAlerts(String item) {
      var choice = LootPreferences.get(item).alertChoice();
      return choice == LootPreferences.Choice.DEFAULT ? legacyNeverAlerts(item) : choice == LootPreferences.Choice.HIDE;
   }

   public static boolean legacyNeverAlerts(String item) {
      Boolean pill = legacyPick(item);
      return pill != null ? !pill : instance != null && named(Text.plain(item), Text.plain(instance.ignore.get()));
   }

   /** The picks by name key, looked up in one step; made again when they change (the menu asks for hundreds a frame). */
   private static java.util.Map<String, Boolean> pickIndex;
   private static Object pickSource;
   private static int pickSize;

   public static Boolean pick(String item) {
      var choice = LootPreferences.get(item).alertChoice();
      if (choice == LootPreferences.Choice.DEFAULT) return legacyPick(item);
      return choice == LootPreferences.Choice.SHOW;
   }

   private static Boolean legacyPick(String item) {
      LinkedHashMap<String, Boolean> picks = Config.get().dropPicks;
      if (pickIndex == null || pickSource != picks || pickSize != picks.size()) {
         java.util.Map<String, Boolean> index = new java.util.HashMap<>();
         for (Entry<String, Boolean> e : picks.entrySet()) {
            index.putIfAbsent(ChatPicks.key(e.getKey()), e.getValue());
         }

         pickIndex = index;
         pickSource = picks;
         pickSize = picks.size();
      }

      return pickIndex.get(ChatPicks.key(Text.plain(item)));
   }

   public static void cyclePick(String item) {
      Boolean now = legacyPick(item);
      LinkedHashMap<String, Boolean> picks = Config.get().dropPicks;
      picks.keySet().removeIf(k -> ChatPicks.key(k).equals(ChatPicks.key(item)));
      if (now == null) {
         picks.put(item, true);
      } else if (now) {
         picks.put(item, false);
      }

      pickIndex = null;
      Config.save();
   }

   public static List<String> pickedList() {
      return new ArrayList<>(Config.get().dropPicks.keySet());
   }

   static boolean named(String item, String list) {
      String name = item.toLowerCase(Locale.ROOT);

      for (String entry : list.split(",")) {
         String e = entry.trim().toLowerCase(Locale.ROOT);
         if (!e.isEmpty() && name.contains(e)) {
            return true;
         }
      }

      return false;
   }

   static boolean tiered(String tier, DropAlerts.From from) {
      if (from == DropAlerts.From.NEVER) {
         return false;
      } else {
         int rank = Drops.tierRank(tier);
         return rank >= 0 && rank >= Drops.tierRank(from.name());
      }
   }

   static int colour(String code) {
      if (code != null && code.length() == 2) {
         ChatFormatting f = ChatFormatting.getByCode(code.charAt(1));
         return f != null && f.getColor() != null ? 0xFF000000 | f.getColor() : -11930;
      } else {
         return -11930;
      }
   }

   static int rainbow(long millis) {
      return 0xFF000000 | Mth.hsvToRgb((float)(millis % 1500L) / 1500.0F, 0.75F, 1.0F);
   }

   private void alert(Drops.Drop drop, int colour, boolean big) {
      Minecraft mc = Minecraft.getInstance();
      if (this.toast.on()) {
         Toasts.show("§6✦ §f" + (drop.count() > 1 ? drop.count() + "x " : "") + drop.item(), colour);
      }

      if (LootPreferences.get(drop.item()).alertChoice() == LootPreferences.Choice.SHOW || !HideDrops.hidden(drop.item())) {
         this.playSound();
      }

      if (this.flash.on()) {
         this.flash(colour, big);
      }
   }

   private void playSound() {
      Minecraft mc = Minecraft.getInstance();

      SoundEvent s = switch ((DropAlerts.Sound)this.sound.get()) {
         case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
         case PLING -> (SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value();
         case BELL -> (SoundEvent)SoundEvents.NOTE_BLOCK_BELL.value();
         case CHIME -> (SoundEvent)SoundEvents.NOTE_BLOCK_CHIME.value();
         case MEOW -> Meow.SOUND;
         case NONE -> null;
      };
      if (this.sound.get() == DropAlerts.Sound.MEOW) {
         Meow.play(this.meowVolume.get().intValue() / 100.0F);
      } else if (s != null && mc.player != null) {
         mc.player.playSound(s, 1.0F, 1.0F);
      }
   }

   private void flash(int colour, boolean big) {
      this.flashedAt = Util.getMillis();
      this.flashColour = colour;
      this.rainbow = big;
   }

   private void popUp(String tier, Drops.Drop drop, int colour, boolean big) {
      this.landing.expect(drop.item(), Util.getMillis());
      if (DropScenes.has(drop.item())) {
         this.sceneStack = this.shownStack(drop.item());
         DropScenes.start(tier, drop.item(), this::sceneItem);
      } else {
         this.popUp(
            (tier.isEmpty() ? "" : tier.toUpperCase(Locale.ROOT) + " ") + "DROP",
            (drop.count() > 1 ? "§7" + drop.count() + "x §r" : "") + drop.item(),
            colour,
            big,
            ItemStack.EMPTY
         );
         this.popItem = drop.item();
         this.popCount = drop.count();
         ItemStack stack = this.shownStack(drop.item());
         if (stack.isEmpty()) stack = this.server.model(drop.item());
         if (stack.isEmpty() && Drops.ORION_REWARDS.contains(drop.item()))
            stack = new ItemStack(net.minecraft.world.item.Items.NETHER_STAR);
         if (!stack.isEmpty()) {
            this.landing.cancel();
            this.totem(stack);
         }
      }
      this.presented(drop.item());
   }

   private ItemStack shownStack(String item) {
      if (item.equalsIgnoreCase("Goop Pet") || item.equalsIgnoreCase("Goop")) {
         ItemStack goop = item.equalsIgnoreCase("Goop Pet") ? ProfileItems.icon("Goop") : Tracker.itemFor(item);
         return goop == null ? ItemStack.EMPTY : goop;
      } else {
         ItemStack held = this.landed();
         if (!held.isEmpty()) {
            return held;
         } else {
            ItemStack made = Tracker.itemFor(item);
            return made == null ? ItemStack.EMPTY : made;
         }
      }
   }

   private static void stopServerPopUp() {
      Minecraft mc = Minecraft.getInstance();
      ((GameRendererAccess)mc.gameRenderer).zenith$screenEffects().resetItemActivation();
      mc.gui.clearTitles();
   }

   private ItemStack sceneItem() {
      return this.sceneStack;
   }

   private ItemStack landed() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null) {
         return ItemStack.EMPTY;
      } else {
         List<ItemStack> held = mc.player.getInventory().getNonEquipmentItems();
         int i = this.landing.find(held.stream().map(Items::name).toList(), Util.getMillis());
         return i < 0 ? ItemStack.EMPTY : held.get(i).copy();
      }
   }

   private void popUp(String tier, String name, int colour, boolean big, ItemStack stack) {
      this.poppedAt = Util.getMillis();
      this.popUntil = this.poppedAt + 2000L;
      this.popTier = "✦ " + tier + " ✦";
      this.popName = name;
      this.popItem = name;
      this.popCount = 1;
      this.popColour = colour;
      this.popRainbow = big;
      if (!stack.isEmpty()) {
         this.totem(stack);
      }
   }

   private void totem(ItemStack stack) {
      this.own = true;

      try {
         Minecraft.getInstance().gameRenderer.displayItemActivation(stack);
      } finally {
         this.own = false;
      }

      long now = Util.getMillis();
      if (this.poppedAt < 0L) {
         this.poppedAt = now;
      }

      this.popUntil = now + 2000L;
   }

   public static String previewNext() {
      if (INSTANCE == null) {
         return "";
      } else {
         INSTANCE.previewed = (INSTANCE.previewed + 1) % PREVIEWS.size();
         INSTANCE.preview();
         return PREVIEWS.get(INSTANCE.previewed)[0];
      }
   }

   public static String previewAgain() {
      if (INSTANCE == null) {
         return "";
      } else {
         if (INSTANCE.previewed < 0) {
            INSTANCE.previewed = 0;
         }

         INSTANCE.preview();
         return PREVIEWS.get(INSTANCE.previewed)[0];
      }
   }

   public static void testLines() {
      if (INSTANCE != null) {
         INSTANCE.popStyle.set(DropAlerts.PopStyle.LINES);
         INSTANCE.popUp("RNGESUS DROP", "Magical Scroll", -857920, true, ItemStack.EMPTY);
      }
   }

   public static void stopPreview() {
      if (INSTANCE != null) {
         INSTANCE.previewed = -1;
         INSTANCE.flashedAt = -1L;
         INSTANCE.poppedAt = -1L;
      }
   }

   private void preview() {
      String[] p = PREVIEWS.get(this.previewed);
      boolean big = this.previewed == PREVIEWS.size() - 1;
      int colour = colour(p[1]);
      this.flash(colour, big);
      this.landing.cancel();
      this.popUp(
         big ? "RNGESUS DROP" : p[0].toUpperCase(Locale.ROOT) + " DROP",
         big ? "A core, a scroll" : "A " + p[0] + " drop",
         colour,
         big,
         new ItemStack(big ? net.minecraft.world.item.Items.NETHER_STAR : net.minecraft.world.item.Items.DIAMOND)
      );
   }

   public static boolean itemPopUp(ItemStack stack) {
      DropAlerts d = INSTANCE;
      if (d == null || d.own || stack.isEmpty()) return false;
      boolean totem = stack.is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING);
      if (totem && stack.getComponentsPatch().isEmpty()) return false;
      if (DropScenes.showing()) return true;
      String name = Items.name(stack);
      long now = Util.getMillis();
      if (!totem && d.enabled() && DropScenes.has(name)) {
         d.server.claim(name, now);
         if (!Gamble.waiting() && !DropScenes.played(name) && LootPreferences.get(name).alertChoice() != LootPreferences.Choice.HIDE) {
            d.sceneStack = stack.copy();
            DropScenes.start("", name, d::sceneItem);
            d.presented(name);
         }
         return true;
      }
      if (!Gamble.waiting() && (!d.enabled() || !d.popup.on())) return false;
      d.server.item(stack, now);
      // Zenith may already have the label but no model for a newly added server item.
      if (!Gamble.waiting() && d.landing.waiting(now) && d.poppedAt >= 0 && now <= d.popUntil
            && ServerDropPopup.key(name).equals(ServerDropPopup.key(d.popItem))) {
         d.landing.cancel();
         d.totem(stack.copy());
      }
      return true;
   }

   public static boolean textPopUp(Component text, Runnable replay) {
      DropAlerts d = INSTANCE;
      if (d == null || d.own || text == null || !serverFont(text)) return false;
      if (DropScenes.showing()) return true;
      if (!Gamble.waiting() && (!d.enabled() || !d.popup.on())) return false;
      d.server.text(replay, Util.getMillis());
      return true;
   }

   static boolean serverFont(Component text) {
      return text.visit(
            (style, part) -> style.getFont() instanceof Resource r && isDropFont(r.id().toString()) ? Optional.of(true) : Optional.empty(), Style.EMPTY
         )
         .orElse(false);
   }

   static boolean isDropFont(String id) {
      return id.equals("dragsim:rare_drop") || id.equals("dragsim:rare_drop_banner");
   }

   private void fallback(Minecraft mc, long now) {
      if (mc.level == null || DropScenes.showing()) {
         this.server.clear();
         return;
      }
      if (Gamble.waiting() || this.poppedAt >= 0 && now < this.popUntil) return;
      ServerDropPopup.Burst pending = this.server.poll(now);
      if (pending == null || neverAlerts(pending.item()) || DropScenes.has(pending.item())) return;
      this.own = true;
      try {
         if (!pending.stack.isEmpty()) mc.gameRenderer.displayItemActivation(pending.stack);
         pending.text.forEach(Runnable::run);
      } finally {
         this.own = false;
      }
      if (!pending.stack.isEmpty() && syncDebug(pending.item())) this.debugTiming.presented(pending.item(), now);
   }

   public static void drawOver(GuiGraphicsExtractor g) {
      if (INSTANCE != null && INSTANCE.previewed >= 0) {
         INSTANCE.drawFlash(g);
         INSTANCE.drawPopup(g);
      }
   }

   private void drawFlash(GuiGraphicsExtractor g) {
      if (this.flashedAt >= 0L) {
         long now = Util.getMillis();
         long length = this.rainbow ? 3000L : 700L;
         float t = (float)(now - this.flashedAt) / (float)length;
         if (!(t >= 1.0F) && this.enabled()) {
            float a = this.rainbow ? 0.3F * Math.min(1.0F, (1.0F - t) * 4.0F) : 0.35F * (1.0F - t);
            int colour = this.rainbow ? rainbow(now) : this.flashColour;
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), Anim.withAlpha(colour, a));
         } else {
            this.flashedAt = -1L;
         }
      }
   }

   private void drawPopup(GuiGraphicsExtractor g) {
      if (this.poppedAt >= 0L) {
         long now = Util.getMillis();
         if (now <= this.popUntil && this.enabled()) {
            int priceBottom = this.drawPrice(g, now);
            if (this.popStyle.get() == DropAlerts.PopStyle.LINES) {
               this.drawLines(g, now);
            } else {
               float in = Anim.out((float)(now - this.poppedAt) / 200.0F);
               float out = Math.min(1.0F, (float)(this.popUntil - now) / 400.0F);
               int colour = this.popRainbow ? rainbow(now) : this.popColour;
               Font font = Minecraft.getInstance().font;
               int cx = g.guiWidth() / 2;
               int top = Math.max(priceBottom, g.guiHeight() / 2 - 70) + Math.round((1.0F - in) * 6.0F);
               Draw.alpha = Math.min(in, out);

               try {
                  Matrix3x2fStack pose = g.pose();
                  pose.pushMatrix();
                  pose.translate(cx, top);
                  pose.scale(1.5F, 1.5F);
                  Draw.outlinedCentered(g, font, "§l§o" + this.popTier, 0, 0, -43521, -15066598, 2);
                  pose.popMatrix();
                  pose.pushMatrix();
                  pose.translate(cx, top + 20);
                  pose.scale(1.25F, 1.25F);
                  Draw.outlinedCentered(g, font, this.popName, 0, 0, colour, -15066598, 1);
                  pose.popMatrix();
               } finally {
                  Draw.alpha = 1.0F;
               }
            }
         } else {
            this.poppedAt = -1L;
         }
      }
   }

   private void drawLines(GuiGraphicsExtractor g, long now) {
      Font font = Minecraft.getInstance().font;
      float in = Math.min(1.0F, (float)(now - this.poppedAt) / 120.0F);
      float out = Math.min(1.0F, (float)(this.popUntil - now) / 300.0F);
      float a = Math.min(in, out);
      String tier = this.popTier.replaceAll("[✦★]", "").trim();
      int cx = g.guiWidth() / 2;
      int ty = Math.round(g.guiHeight() * 0.33F);
      float ts = 1.6F;
      Matrix3x2fStack pose = g.pose();
      if (!tier.isEmpty()) {
         int tw = Math.round(font.width(tier) * ts);
         int gap = 10;
         int len = Math.max(40, Math.round(tw * 0.75F));
         int ly = ty + Math.round(4.0F * ts);

         for (int i = 0; i < len; i++) {
            float k = (float)i / len;
            int lc = this.popRainbow ? Theme.hsv((float)now / 2600.0F + 0.82F - k * 0.08F, 0.55F, 1.0F) : this.popColour;
            int rc = this.popRainbow ? Theme.hsv((float)now / 2600.0F + 0.72F + k * 0.08F, 0.55F, 1.0F) : this.popColour;
            float fade = (1.0F - k) * (1.0F - k);
            Draw.rect(g, cx - tw / 2 - gap - i, ly, 1, 1, Anim.withAlpha(lc, a * fade));
            Draw.rect(g, cx + tw / 2 + gap + i, ly, 1, 1, Anim.withAlpha(rc, a * fade));
         }

         pose.pushMatrix();
         pose.translate(cx - tw / 2.0F, ty);
         pose.scale(ts, ts);
         int x = 0;

         for (int i = 0; i < tier.length(); i++) {
            String ch = tier.substring(i, i + 1);
            int c = this.popRainbow ? Theme.hsv((float)now / 2600.0F + i * 0.045F, 0.62F, 1.0F) : this.popColour;
            g.text(font, ch, x + 1, 1, Anim.withAlpha(-14013910, a * 0.8F), false);
            g.text(font, ch, x, 0, Anim.withAlpha(c, a), false);
            x += font.width(ch);
         }

         pose.popMatrix();
      }

      if (!this.popName.isEmpty()) {
         String name = this.popName;
         float ns = 1.35F;
         int nw = Math.round(font.width(name) * ns);
         int nc = this.popRainbow ? this.nameColour : (this.popColour == 0 ? this.nameColour : this.popColour);
         pose.pushMatrix();
         pose.translate(cx - nw / 2.0F, ty + 16.0F * ts / 1.6F + 4.0F);
         pose.scale(ns, ns);
         g.text(font, name, 1, 1, Anim.withAlpha(-14013910, a * 0.8F), false);
         g.text(font, name, 0, 0, Anim.withAlpha(nc, a), false);
         pose.popMatrix();
      }
   }

   private int drawPrice(GuiGraphicsExtractor g, long now) {
      if (priceShown() && !this.popItem.isEmpty() && !DropScenes.showing()) {
         double each = Tracker.each(this.popItem);
         if (each > 0.0 && Double.isFinite(each)) {
            String text = "[+" + PriceMath.coins(each * Math.max(1, this.popCount)) + " Coins]";
            return DropScenes.drawAlertPrice(g, this.popItem, text, now - this.poppedAt, this.popUntil - now);
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }

   public static enum From {
      NEVER,
      RARE,
      EPIC,
      LEGENDARY,
      RNGESUS;
   }

   public static enum PopStyle {
      ZENITH,
      LINES;
   }

   public static enum Sound {
      LEVEL_UP,
      PLING,
      BELL,
      CHIME,
      MEOW,
      NONE;
   }
}
