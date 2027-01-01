package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.Text;
import dev.zenith.mixin.TabTextAccess;
import dev.zenith.profile.ProfileItems;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.BarLayout;
import dev.zenith.ui.Clock;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import dev.zenith.ui.Theme;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

public final class TopBar extends Feature {
   public static final int HEIGHT = 16;
   private static final int PAD = 4;
   private static final int GAP = 6;
   private static final int ICON = 12;
   private static final int ICON_GAP = 3;
   private static final int TEXT_Y = 4;
   private static final int WHITE = -1;
   private static final int GOLD = -22016;
   private static final int PINK = -43521;
   private static final int GRAY = -5592406;
   private static final int DIM = -8947849;
   private static final int BLUE = -7362305;
   private static final int RED = -43691;
   private static final int GREEN = -11141291;
   private static final int YELLOW = -171;
   private static final int BADGE = -10929;
   private static final Pattern SLAYER = Pattern.compile(
      "^(Revenant Horror|Atoned Horror|Voidgloom Seraph|Riftborn Seraph|Voidbound(?: Dragon)?|Umbral Wyrmling|Dreadfang Drake|Abyssal Harbinger|Endermauler|Nihil,? the Eclipsed One|Sven Packmaster|Fenrir)(?:\\s+(I{1,3}|IV|V))?$"
   );
   private static final Pattern BOOSTER = Pattern.compile("([A-Za-z0-9_\\- ]+?Booster)\\s+((?:\\d+\\s*[dhms]\\s*)+)", 2);
   private static final Pattern TIME = Pattern.compile("(\\d+)\\s*([dhms])");
   private static TopBar instance;
   private static final Pattern PLACE = Pattern.compile("^\\s*[^\\p{L}\\p{N}\\s]\\s+(\\p{Lu}.+?)\\s*$");
   private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
   private static final int LINE = 687865855;
   private static final int FAINT = -8748911;
   private final ChoiceSetting<TopBar.Position> position = this.add(
      new ChoiceSetting<>("position", "Position", "Along the top of the screen, or along the bottom with the hotbar moved up.", TopBar.Position.TOP)
   );
   private final ChoiceSetting<TopBar.BarStyle> style = this.add(
      new ChoiceSetting<>("style", "Style", "Plain: see-through. Detailed: solid, with a lit edge, dividers and labels.", TopBar.BarStyle.PLAIN)
   );
   private final BoolSetting yourName = this.add(new BoolSetting("yourName", "Your head and name", "On the left of the bar.", true));
   private final BoolSetting purseOn = this.add(new BoolSetting("purse", "Purse", "Your coins.", true));
   private final BoolSetting gemsOn = this.add(new BoolSetting("gems", "Gems", "Your gems.", true));
   private final BoolSetting areaOn = this.add(new BoolSetting("area", "Area", "Where you are.", true));
   private final BoolSetting arrowsOn = this.add(new BoolSetting("arrows", "Arrows", "The arrows you're carrying, while you have some.", true));
   private final BoolSetting carrotOn = this.add(new BoolSetting("carrot", "Carrot buff", "How long your carrot buff lasts.", true));
   private final BoolSetting boosterOn = this.add(new BoolSetting("booster", "Booster", "Your booster and its time.", true));
   private final BoolSetting dateOn = this.add(new BoolSetting("date", "Date", "Today's date.", false));
   private final BoolSetting timeOn = this.add(
      new BoolSetting("time", "Time", "Your computer's clock. The separate Clock on your screen is hidden while this shows.", false)
   );
   private final BoolSetting hideSidebar = this.add(
      new BoolSetting(
         "hideSidebar", "Hide the scoreboard", "Takes the sidebar away while the bar is showing. Anything on it that the bar doesn't list goes with it.", true
      )
   );
   private final BoolSetting shortPurse = this.add(new BoolSetting("shortPurse", "Short purse", "1.2M instead of 1,234,567.", true));
   private final BoolSetting slayer = this.add(new BoolSetting("slayer", "Slayer in the middle", "Your slayer quest and its XP while you're on one.", true));
   private final BoolSetting dungeon = this.add(new BoolSetting("dungeon", "Dungeon in the middle", "Keys, time and cleared during a dungeon run.", true));
   private final BoolSetting dragon = this.add(new BoolSetting("dragon", "Dragon health and damage", "A line under the boss bar during a dragon fight.", true));
   private final BoolSetting dragonColors = this.add(
      new BoolSetting(
         "dragonColors",
         "Themed boss bars",
         "Each dragon gets its own animated boss bar and name color, and the Disturbed a slime bar that changes with the fight.",
         true
      )
   );
   private final BoolSetting hookPet = this.add(
      new BoolSetting(
         "hookPet",
         "Hook your pet onto the bar",
         "On: your active pet is part of the bar. Off: it stays in its own panel, wherever you put it in Edit HUD.",
         true
      )
   );
   private final IntSetting barSize = this.add(
      new IntSetting("size", "Bar size", "How big the bar is. It already keeps the same size at GUI scale 3 and up as at 2.", 100, 50, 150, "%")
   );
   private final IntSetting nameSpeed = this.add(
      new IntSetting(
         "nameSpeed",
         "Name gradient speed",
         "How fast your name's colors flow on the bar, if it has a gradient, rainbow or gold. 0 holds them still.",
         3,
         0,
         10,
         ""
      )
   );
   private TopBar.Shown shown;
   private int ticks;
   private long carrotGone;
   private long boosterGone;
   private static final Pattern TAB_SLAYER = Pattern.compile(
      "(Revenant Horror|Atoned Horror|Voidgloom Seraph|Riftborn Seraph|Voidbound(?: Dragon)?|Umbral Wyrmling|Dreadfang Drake|Abyssal Harbinger|Endermauler|Nihil,? the Eclipsed One|Sven Packmaster|Fenrir)(?:\\s+(IV|III|II|I|V)\\b)?"
   );
   private static final Pattern TAB_XP = Pattern.compile(
      "(?i)([\\d,.]+[kmb]?\\s*/\\s*[\\d,.]+[kmb]?)\\)?\\s*(?:Combat\\s+)?XP\\b|\\bXP\\b\\s*:?\\s*([\\d,.]+[kmb]?(?:\\s*/\\s*[\\d,.]+[kmb]?)?)"
   );
   private static final Pattern GEMS = Pattern.compile("(?i)^\\W{0,3}gems\\b\\s*[:»]?\\s*([\\d,.]+\\s?[kmbt]?)\\b");
   private static final String[][] PARTS = new String[][]{
      {"bar.me", "Your head and name"},
      {"bar.purse", "Purse"},
      {"bar.gems", "Gems"},
      {"bar.area", "Area"},
      {"bar.arrows", "Arrows"},
      {"bar.carrot", "Carrot buff"},
      {"bar.booster", "Booster"},
      {"bar.date", "Date"},
      {"bar.time", "Time"}
   };
   private static final Map<UUID, TopBar.Drain> DRAINS = new HashMap<>();

   public TopBar() {
      super(
         "topBar",
         "Top / Bottom Bar",
         "The scoreboard as a bar along the top or bottom of your screen: purse, gems, area, pet, arrows, booster, carrot buff, slayer or dungeon, and dragon fights. Made by Madison.",
         Category.DISPLAY,
         false
      );
      instance = this;
   }

   public static boolean showing() {
      return instance != null && instance.enabled() && instance.shown != null;
   }

   private static float size() {
      double gui = Minecraft.getInstance().getWindow().getGuiScale();
      return (float)(gui > 2.0 ? 2.0 / gui : 1.0) * (instance == null ? 1.0F : instance.barSize.get().intValue() / 100.0F);
   }

   public static int height() {
      return Math.round(16.0F * size());
   }

   public static boolean atTop() {
      return showing() && instance.position.get() == TopBar.Position.TOP;
   }

   public static boolean atBottom() {
      Minecraft mc = Minecraft.getInstance();
      return showing() && instance.position.get() == TopBar.Position.BOTTOM && mc.player != null && !mc.options.hideGui;
   }

   public static boolean showsTime() {
      return showing() && instance.timeOn.on();
   }

   static void raised(GuiGraphicsExtractor g, Runnable draw) {
      g.pose().pushMatrix();
      if (atBottom()) {
         g.pose().translate(0.0F, -height());
      }

      draw.run();
      g.pose().popMatrix();
   }

   static boolean holdsPet() {
      ActivePet pets = pets();
      return showing() && instance.hookPet.on() && pets != null && pets.enabled();
   }

   @Override
   public void init() {
      for (String[] part : PARTS) {
         Hud.register(new TopBar.Loose(part[0], part[1]));
      }

      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if ((this.enabled() || DragonInfo.on()) && mc.level != null && mc.player != null) {
            if (this.ticks++ % 5 == 0) {
               var side = read(mc);
               DragonInfo.update(side == null ? null : side.dragonHp(), side == null ? null : side.dragonDamage());
               this.shown = this.enabled() ? this.remembered(side) : null;
            }
         } else {
            this.shown = null;
            this.ticks = 0;
            DragonInfo.update(null,null);
         }
      });
      HudElementRegistry.attachElementBefore(VanillaHudElements.BOSS_BAR, Identifier.fromNamespaceAndPath("zenith", "top_bar"), (g, delta) -> this.draw(g));

      for (Identifier element : new Identifier[]{VanillaHudElements.BOSS_BAR, VanillaHudElements.MOB_EFFECTS}) {
         HudElementRegistry.replaceElement(element, original -> lowered(original));
      }

      for (Identifier element : new Identifier[]{
         VanillaHudElements.HOTBAR,
         VanillaHudElements.HEALTH_BAR,
         VanillaHudElements.ARMOR_BAR,
         VanillaHudElements.FOOD_BAR,
         VanillaHudElements.AIR_BAR,
         VanillaHudElements.MOUNT_HEALTH,
         VanillaHudElements.INFO_BAR,
         VanillaHudElements.EXPERIENCE_LEVEL,
         VanillaHudElements.HELD_ITEM_TOOLTIP,
         VanillaHudElements.SPECTATOR_TOOLTIP,
         VanillaHudElements.OVERLAY_MESSAGE
      }) {
         HudElementRegistry.replaceElement(element, original -> (g, delta) -> raised(g, () -> original.extractRenderState(g, delta)));
      }

      HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, original -> (g, delta) -> {
         if (!showing() || !this.hideSidebar.on()) {
            original.extractRenderState(g, delta);
         }
      });
   }

   private static HudElement lowered(HudElement original) {
      return (g, delta) -> {
         g.pose().pushMatrix();
         if (atTop()) {
            g.pose().translate(0.0F, height());
         }

         original.extractRenderState(g, delta);
         g.pose().popMatrix();
      };
   }

   private static TopBar.Shown read(Minecraft mc) {
      Scoreboard board = mc.level.getScoreboard();
      Objective side = board.getDisplayObjective(DisplaySlot.SIDEBAR);
      if (side == null) {
         return null;
      } else {
         List<PlayerScoreEntry> entries = new ArrayList<>(board.listPlayerScores(side));
         entries.removeIf(PlayerScoreEntry::isHidden);
         entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER));
         List<Component> styled = entries.stream().<Component>map(e -> PlayerTeam.formatNameForTeam(board.getPlayersTeam(e.owner()), e.ownerName())).toList();
         List<String> lines = styled.stream().map(c -> Text.plain(c).strip()).toList();
         String purse = null;
         String gems = null;
         String carrot = null;
         String slayer = null;
         String slayerXp = null;
         String dragonHp = null;
         String dragonDamage = null;
         String sideBooster = null;
         String sideLeft = null;
         Component keys = null;
         Component time = null;
         Component cleared = null;

         for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String value;
            if ((value = after(line, "Purse:")) != null) {
               purse = value;
            } else if ((value = gemsOf(line)) != null) {
               gems = value;
            } else if ((value = after(line, "Carrot Buff:")) != null) {
               carrot = value;
            } else if ((value = after(line, "Booster:")) != null) {
               if (!value.equalsIgnoreCase("None")) {
                  sideBooster = value;
                  if (i + 1 < lines.size() && lines.get(i + 1).endsWith(" left")) {
                     sideLeft = lines.get(i + 1).substring(0, lines.get(i + 1).length() - 5).strip();
                  }
               }
            } else if (after(line, "Keys:") != null) {
               keys = styledAfter(styled.get(i), "Keys:");
            } else if (after(line, "Time Elapsed:") != null) {
               time = styledAfter(styled.get(i), "Time Elapsed:");
            } else if (after(line, "Cleared:") != null) {
               cleared = styledAfter(styled.get(i), "Cleared:");
            } else if ((value = after(line, "Dragon HP:")) != null) {
               dragonHp = value;
            } else if ((value = after(line, "Your Damage:")) != null) {
               dragonDamage = value;
            } else if (i + 1 < lines.size() && lines.get(i + 1).startsWith("XP:")) {
               Matcher m = SLAYER.matcher(line);
               if (m.matches()) {
                  slayer = label(m.group(1), m.group(2));
                  slayerXp = lines.get(i + 1).substring(3).strip();
               }
            }
         }

         Map<String, TopBar.Booster> boosters = new LinkedHashMap<>();
         if (mc.getConnection() != null) {
            for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
               Component name = info.getTabListDisplayName();
               if (name == null) {
                  name = Component.literal(info.getProfile().name());
               }

               PlayerTeam team = board.getPlayersTeam(info.getProfile().name());
               boosters((Component)(team == null ? name : PlayerTeam.formatNameForTeam(team, name)), boosters);
            }
         }

         TabTextAccess tab = (TabTextAccess)mc.gui.getTabList();
         boosters(tab.zenith$header(), boosters);
         boosters(tab.zenith$footer(), boosters);
         if (boosters.isEmpty() && sideBooster != null) {
            boosters.put(sideBooster, new TopBar.Booster(Component.literal(sideBooster), sideLeft == null ? null : duration(sideLeft)));
         }

         if (slayer == null && mc.getConnection() != null) {
            String[] found = tabSlayer(mc, board, tab);
            if (found != null) {
               slayer = found[0];
               slayerXp = found[1];
            }
         }

         return new TopBar.Shown(purse, gems, carrot, List.copyOf(boosters.values()), keys, time, cleared, slayer, slayerXp, dragonHp, dragonDamage);
      }
   }

   private static String[] tabSlayer(Minecraft mc, Scoreboard board, TabTextAccess tab) {
      List<PlayerInfo> infos = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
      infos.sort(
         Comparator.<PlayerInfo>comparingInt(i -> -i.getTabListOrder())
            .thenComparing(i -> i.getTeam() == null ? "" : i.getTeam().getName())
            .thenComparing(i -> i.getProfile().name(), String.CASE_INSENSITIVE_ORDER)
      );
      List<String> lines = new ArrayList<>();

      for (PlayerInfo info : infos) {
         Component name = info.getTabListDisplayName();
         PlayerTeam team = board.getPlayersTeam(info.getProfile().name());
         if (name == null) {
            name = Component.literal(info.getProfile().name());
         }

         lines.add(Text.plain((Component)(team == null ? name : PlayerTeam.formatNameForTeam(team, name))).strip());
      }

      for (Component c : new Component[]{tab.zenith$header(), tab.zenith$footer()}) {
         if (c != null) {
            for (String line : Text.plain(c).split("\n")) {
               lines.add(line.strip());
            }
         }
      }

      for (int i = 0; i < lines.size(); i++) {
         if (lines.get(i).toLowerCase(Locale.ROOT).contains("slayer")) {
            for (int j = i; j < Math.min(lines.size(), i + 4); j++) {
               Matcher boss = TAB_SLAYER.matcher(lines.get(j));
               if (boss.find()) {
                  for (int k = j; k < Math.min(lines.size(), j + 3); k++) {
                     Matcher xp = TAB_XP.matcher(lines.get(k));
                     if (xp.find()) {
                        return new String[]{label(boss.group(1), boss.group(2)), xp.group(1) != null ? xp.group(1) : xp.group(2)};
                     }
                  }

                  return new String[]{label(boss.group(1), boss.group(2)), null};
               }
            }
         }
      }

      return null;
   }

   private TopBar.Shown remembered(TopBar.Shown s) {
      if (s == null) {
         return null;
      } else {
         Config c = Config.get();
         long now = System.currentTimeMillis();
         boolean dungeonRun = s.time() != null || s.cleared() != null;
         boolean loaded = !dungeonRun && s.purse() != null;
         boolean changed = false;
         String carrot = s.carrot();
         if (carrot != null) {
            this.carrotGone = 0L;
            long until = seconds(carrot) < 0L ? 0L : now + seconds(carrot) * 1000L;
            if (until == 0L ? !carrot.equals(c.topBarCarrot) || c.topBarCarrotUntil != 0L : Math.abs(until - c.topBarCarrotUntil) > 90000L) {
               c.topBarCarrot = carrot;
               c.topBarCarrotUntil = until;
               changed = true;
            }

            carrot = seconds(carrot) < 0L ? carrot : duration(seconds(carrot));
         } else {
            if (!loaded) {
               this.carrotGone = 0L;
            } else if (this.carrotGone == 0L) {
               this.carrotGone = now;
            }

            boolean ranOut = c.topBarCarrotUntil != 0L && c.topBarCarrotUntil <= now;
            if (!c.topBarCarrot.isEmpty() && (ranOut || c.topBarCarrotUntil == 0L && this.carrotGone != 0L && now - this.carrotGone > 5000L)) {
               c.topBarCarrot = "";
               c.topBarCarrotUntil = 0L;
               changed = true;
            }

            if (c.topBarCarrotUntil > now) {
               carrot = duration((c.topBarCarrotUntil - now) / 1000L);
            } else if (c.topBarCarrotUntil == 0L && !c.topBarCarrot.isEmpty()) {
               carrot = c.topBarCarrot;
            }
         }

         List<TopBar.Booster> boosters = s.boosters();
         if (!boosters.isEmpty()) {
            this.boosterGone = 0L;
            List<Config.SavedBooster> seen = new ArrayList<>();

            for (TopBar.Booster b : boosters) {
               StringBuilder name = new StringBuilder();
               List<Integer> colors = new ArrayList<>();
               flatten(b.name(), name, colors);
               Config.SavedBooster saved = new Config.SavedBooster();
               saved.name = name.toString();
               saved.colors = colors.stream().map(v -> v == null ? -1 : v).toList();
               long left = b.time() == null ? -1L : seconds(b.time());
               saved.until = left < 0L ? 0L : now + left * 1000L;
               seen.add(saved);
            }

            boolean same = seen.size() == c.topBarBoosters.size();

            for (int i = 0; same && i < seen.size(); i++) {
               same = seen.get(i).name.equals(c.topBarBoosters.get(i).name) && Math.abs(seen.get(i).until - c.topBarBoosters.get(i).until) <= 90000L;
            }

            if (!same) {
               c.topBarBoosters = seen;
               changed = true;
            }
         } else {
            if (!loaded) {
               this.boosterGone = 0L;
            } else if (this.boosterGone == 0L) {
               this.boosterGone = now;
            }

            if (this.boosterGone != 0L && now - this.boosterGone > 5000L && !c.topBarBoosters.isEmpty()) {
               c.topBarBoosters = new ArrayList<>();
               changed = true;
            }

            boosters = new ArrayList<>();

            for (Config.SavedBooster saved : c.topBarBoosters) {
               if (saved.until == 0L || saved.until > now) {
                  List<Integer> colors = saved.colors.stream().map(v -> (Integer)(v != null && v >= 0 ? v : null)).toList();
                  Component name = slice(new StringBuilder(saved.name), colors, 0, Math.min(saved.name.length(), colors.size()));
                  if (name != null) {
                     boosters.add(new TopBar.Booster(name, saved.until == 0L ? null : duration((saved.until - now) / 1000L)));
                  }
               }
            }
         }

         if (changed) {
            Config.save();
         }

         return new TopBar.Shown(
            s.purse(), s.gems(), carrot, boosters, s.keys(), s.time(), s.cleared(), s.slayer(), s.slayerXp(), s.dragonHp(), s.dragonDamage()
         );
      }
   }

   private static String label(String boss, String numeral) {
      String type = boss.startsWith("Sven") || boss.equals("Fenrir") ? "Sven" : boss.endsWith("Horror") ? "Rev" : (boss.endsWith("Seraph") ? "Eman" : "Vbound Drag");
      int var10000;
      if (boss.startsWith("Nihil")) {
         var10000 = 5;
      } else {
         switch (boss) {
            case "Atoned Horror":
            case "Riftborn Seraph":
            case "Fenrir":
               var10000 = 5;
               break;
            case "Endermauler":
               var10000 = 4;
               break;
            case "Umbral Wyrmling":
               var10000 = 1;
               break;
            case "Dreadfang Drake":
               var10000 = 2;
               break;
            case "Abyssal Harbinger":
               var10000 = 3;
               break;
            default:
               var10000 = numeral == null ? 0 : List.of("I", "II", "III", "IV", "V").indexOf(numeral) + 1;
         }
      }

      int tier = var10000;
      return tier == 0 ? type : type + " T" + tier;
   }

   private static String gemsOf(String line) {
      Matcher m = GEMS.matcher(line);
      return m.find() ? m.group(1).trim() : null;
   }

   private static String after(String line, String prefix) {
      if (!line.startsWith(prefix)) {
         return null;
      } else {
         String value = line.substring(prefix.length()).strip();
         return value.isEmpty() ? null : value;
      }
   }

   static void flatten(Component component, StringBuilder text, List<Integer> colors) {
      component.visit((style, segment) -> {
         Integer base = style.getColor() == null ? null : style.getColor().getValue();
         Integer legacy = null;

         for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if (c == 167 && i + 1 < segment.length()) {
               ChatFormatting code = ChatFormatting.getByCode(segment.charAt(++i));
               if (code == ChatFormatting.RESET) {
                  legacy = null;
               } else if (code != null) {
                  TextColor color = TextColor.fromLegacyFormat(code);
                  if (color != null) {
                     legacy = color.getValue();
                  }
               }
            } else {
               text.append(c == 160 ? ' ' : c);
               colors.add(legacy != null ? legacy : base);
            }
         }

         return Optional.empty();
      }, Style.EMPTY);
   }

   static Component slice(StringBuilder text, List<Integer> colors, int start, int end) {
      while (start < end && Character.isWhitespace(text.charAt(start))) {
         start++;
      }

      while (end > start && Character.isWhitespace(text.charAt(end - 1))) {
         end--;
      }

      if (start >= end) {
         return null;
      } else {
         MutableComponent out = Component.empty();
         int i = start + 1;

         for (int from = start; i <= end; i++) {
            if (i >= end || !Objects.equals(colors.get(i), colors.get(from))) {
               MutableComponent run = Component.literal(text.substring(from, i));
               if (colors.get(from) != null) {
                  run.withStyle(Style.EMPTY.withColor(colors.get(from)));
               }

               out.append(run);
               from = i;
            }
         }

         return out;
      }
   }

   private static Component styledAfter(Component line, String prefix) {
      StringBuilder text = new StringBuilder();
      List<Integer> colors = new ArrayList<>();
      flatten(line, text, colors);
      int at = text.indexOf(prefix);
      return at < 0 ? null : slice(text, colors, at + prefix.length(), text.length());
   }

   private static void boosters(Component component, Map<String, TopBar.Booster> out) {
      if (component != null && component.getString().contains("ooster")) {
         StringBuilder text = new StringBuilder();
         List<Integer> colors = new ArrayList<>();
         flatten(component, text, colors);
         int start = 0;

         for (String line : text.toString().split("\n", -1)) {
            Matcher m = BOOSTER.matcher(line);
            if (m.find()) {
               Component name = slice(text, colors, start + m.start(1), start + m.end(1));
               if (name != null) {
                  out.putIfAbsent(name.getString().toLowerCase(Locale.ROOT), new TopBar.Booster(name, duration(m.group(2))));
               }
            }

            start += line.length() + 1;
         }
      }
   }

   private static long seconds(String text) {
      long seconds = 0L;
      boolean any = false;

      for (Matcher m = TIME.matcher(text); m.find(); any = true) {
         long var10001 = Long.parseLong(m.group(1));
         String var5 = m.group(2);

         seconds += var10001 * switch (var5) {
            case "d" -> 86400;
            case "h" -> 3600;
            case "m" -> 60;
            default -> 1;
         };
      }

      return any ? seconds : -1L;
   }

   private static String duration(long seconds) {
      if (seconds >= 86400L) {
         return seconds / 86400L + "d " + seconds % 86400L / 3600L + "h";
      } else {
         return seconds >= 3600L ? seconds / 3600L + "h " + seconds % 3600L / 60L + "m" : seconds / 60L + "m " + seconds % 60L + "s";
      }
   }

   private static String duration(String raw) {
      long seconds = seconds(raw);
      return seconds < 0L ? raw.strip() : duration(seconds);
   }

   private static final long[] SIZES = {1000000000000000L, 1000000000000L, 1000000000L, 1000000L, 1000L};
   private static final String[] SUFFIXES = {"Q", "T", "B", "M", "K"};

   static String shorten(String raw, long smallest) {
      long value = 0;
      int digits = 0;
      for (int i = 0; i < raw.length(); i++) {
         char c = raw.charAt(i);
         if (c < '0' || c > '9') continue;
         if (++digits > 18) return raw;
         value = value * 10 + (c - '0');
      }
      for (int i = 0; i < SIZES.length; i++) {
         long size = SIZES[i];
         if (value >= size && size >= smallest) {
            return value / size + "." + value % size / (size / 10L) + SUFFIXES[i];
         }
      }
      return raw;
   }

   private void draw(GuiGraphicsExtractor g) {
      Minecraft mc = Minecraft.getInstance();
      TopBar.Shown s = this.shown;
      if (s != null && this.enabled() && mc.player != null && !mc.options.hideGui) {
         boolean low = this.position.get() == TopBar.Position.BOTTOM;
         if (low && mc.screen instanceof ChatScreen) {
            BarLayout.keep("bar");
         } else {
            this.drawBar(g, mc, s, low, this.style.get() == TopBar.BarStyle.DETAILED);
            if (!DragonInfo.on() && this.dragon.on() && s.dragonHp() != null) {
               this.dragonLine(g, mc.font, s, low);
            }
         }
      }
   }

   private void drawBar(GuiGraphicsExtractor g, Minecraft mc, TopBar.Shown s, boolean low, boolean labels) {
      Font font = mc.font;
      boolean detailed = this.style.get() == TopBar.BarStyle.DETAILED;
      int screen = g.guiWidth();
      int y = 4;
      float size = size();
      List<BarLayout.Segment> mine = new ArrayList<>();
      List<BarLayout.Segment> theirs = new ArrayList<>();
      this.parts(g, mc, s, labels, mine, theirs, null);
      List<List<BarLayout.Segment>> sides = BarLayout.arrange("bar", mine, theirs, g, 0, 16);
      int gap = detailed ? 16 : 7;
      int leftWidth = width(sides.get(0), gap);
      int rightWidth = width(sides.get(1), gap);
      TopBar.Middle middle = this.middle(s);
      int middleWidth = middle == null
         ? 0
         : (middle.parts().size() - 1) * font.width(" | ") + (middle.mark() == null ? 0 : 15) + middle.parts().stream().mapToInt(font::width).sum();
      int needed = 8 + leftWidth + rightWidth + (middle == null ? gap : middleWidth + gap * 4);
      if (needed * size > screen && labels && detailed) {
         this.drawBar(g, mc, s, low, false);
      } else {
         float fit = Math.min(size, (float)screen / needed);
         int width = (int)Math.ceil(screen / fit);
         BarLayout.begin("bar", low ? g.guiHeight() - Math.round(16.0F * fit) : 0, Math.round(16.0F * fit), this::draw);
         g.pose().pushMatrix();
         g.pose().translate(0.0F, low ? g.guiHeight() - 16.0F * fit : 0.0F);
         g.pose().scale(fit, fit);
         background(g, width, low, detailed);
         int x = 4;

         for (BarLayout.Segment part : sides.get(0)) {
            part.paint().accept(x);
            BarLayout.place(part.id(), false, x * fit, part.width() * fit);
            x += part.width() + gap;
            if (detailed && part != sides.get(0).getLast()) {
               divider(g, x - gap / 2);
            }
         }

         if (!sides.get(0).isEmpty()) {
            x -= gap;
         }

         int right = width - 4 - rightWidth;
         int at = right;

         for (BarLayout.Segment partx : sides.get(1)) {
            if (detailed && partx != sides.get(1).getFirst()) {
               divider(g, at - gap / 2);
            }

            partx.paint().accept(at);
            BarLayout.place(partx.id(), true, at * fit, partx.width() * fit);
            at += partx.width() + gap;
         }

         if (middle != null) {
            int mx = Math.max(x + gap, Math.min((width - middleWidth) / 2, right - gap - middleWidth));
            if (middle.mark() != null) {
               icon(g, middle.mark(), mx, 2);
               mx += 15;
            }

            for (int i = 0; i < middle.parts().size(); i++) {
               if (i > 0) {
                  mx = text(g, font, " | ", mx, y, -8947849);
               }

               g.text(font, middle.parts().get(i), mx, y, -1);
               mx += font.width((FormattedText)middle.parts().get(i));
            }
         }

         g.pose().popMatrix();
      }
   }

   // A detached HUD element measures and draws its own segment. Skip unrelated inventory,
   // sidebar and player lookups, and leave the detached segments out of the bar itself.
   private static boolean included(String only, String id) {
      return only == null ? !Config.get().barLoose.contains(id) : id.equals(only);
   }

   private void parts(GuiGraphicsExtractor g, Minecraft mc, TopBar.Shown s, boolean labels,
                      List<BarLayout.Segment> mine, List<BarLayout.Segment> theirs, String only) {
      Font font = mc.font;
      boolean detailed = this.style.get() == TopBar.BarStyle.DETAILED;
      int y = 4;
      boolean dungeonRun = s.time() != null || s.cleared() != null;
      String purse = !included(only, "bar.purse") || !this.purseOn.on() || dungeonRun || s.purse() == null ? null : (this.shortPurse.on() ? shorten(s.purse(), 1000L) : s.purse());
      String gems = !included(only, "bar.gems") || !this.gemsOn.on() || dungeonRun || s.gems() == null ? null : (this.shortPurse.on() ? shorten(s.gems(), 1000L) : s.gems());
      String area = null;
      if (included(only, "bar.area") && this.areaOn.on()) {
         for (String line : Area.sidebar()) {
            Matcher m = PLACE.matcher(line);
            if (m.find()) {
               area = m.group(1);
            }
         }
      }

      String pet = Config.get().activePet;
      String petText = !included(only, "bar.pet") || !holdsPet() ? null : (pet.isEmpty() ? "None" : petLabel(pet));
      boolean goop = petText != null && Config.get().goopOut && !pet.equals("Goop") && Area.place() == Area.Place.RIFT;
      if (included(only, "bar.me") && this.yourName.on()) {
         Component me = myName(mc);
         mine.add(new BarLayout.Segment("bar.me", 14 + font.width(me), x -> {
            PlayerFaceExtractor.extractRenderState(g, mc.player.getSkin(), x, 3, 10);
            g.text(font, me, x + 14, y, -1);
         }));
      }

      if (purse != null) {
         mine.add(item(g, font, "bar.purse", barIcon(detailed ? Items.GOLD_INGOT : Items.GOLD_BLOCK), labels && detailed ? "PURSE" : null, purse, -22016));
      }

      if (gems != null) {
         mine.add(item(g, font, "bar.gems", barIcon(Items.EMERALD), labels && detailed ? "GEMS" : null, gems, -11141206));
      }

      if (area != null) {
         mine.add(item(g, font, "bar.area", barIcon(Items.COMPASS), labels && detailed ? "AREA" : null, area, -7362305));
      }

      if (petText != null) {
         int petWidth = 15 + font.width(petText) + (goop ? font.width(" + ") + 12 + 3 + font.width("Goop") : 0);
         mine.add(new BarLayout.Segment("bar.pet", petWidth, at -> {
            ActivePet pets = pets();
            int x;
            if (pets != null && !pet.isEmpty()) {
               icon(g, pets.icon(pet), at, 2);
               x = pets.drawText(g, font, pet, at + 12 + 3, y);
            } else {
               x = value(g, font, barIcon(Items.BONE), petText, -8947849, at, y);
            }

            if (goop) {
               x = text(g, font, " + ", x, y, -5592406);
               ItemStack head = ProfileItems.icon("Goop");
               value(g, font, head == null ? barIcon(Items.SLIME_BALL) : head, "Goop", -22016, x, y);
            }
         }));
      }

      if (included(only, "bar.arrows") && this.arrowsOn.on()) {
         int count = 0;
         ItemStack first = null;

         for (ItemStack stack : mc.player.getInventory()) {
            if (stack.getItem() instanceof ArrowItem) {
               if (first == null) {
                  first = stack;
               }

               count += stack.getCount();
            }
         }

         if (first != null) {
            theirs.add(
               item(g, font, "bar.arrows", first, labels && detailed ? "ARROWS" : null, String.format(Locale.ROOT, "%,d", count), count < 64 ? -43691 : -43521)
            );
         }
      }

      if (included(only, "bar.carrot") && this.carrotOn.on()) {
         theirs.add(
            item(g, font, "bar.carrot", barIcon(Items.CARROT), null, s.carrot() == null ? "None" : s.carrot(), s.carrot() == null ? -8947849 : -43521)
         );
      }

      if (included(only, "bar.booster") && this.boosterOn.on()) {
         TopBar.Booster booster = s.boosters().isEmpty() ? null : s.boosters().get((int)(System.currentTimeMillis() / 15000L % s.boosters().size()));
         String more = s.boosters().size() > 1 ? "+" + (s.boosters().size() - 1) + " " : "";
         int boosterWidth = 15
            + (
               booster == null
                  ? font.width("None")
                  : font.width(more) + font.width(booster.name()) + (booster.time() == null ? 0 : font.width(" " + booster.time()))
            );
         theirs.add(new BarLayout.Segment("bar.booster", boosterWidth, at -> {
            icon(g, barIcon(Items.POTION), at, 2);
            int x = at + 12 + 3;
            if (booster == null) {
               text(g, font, "None", x, y, -8947849);
            } else {
               x = text(g, font, more, x, y, -10929);
               g.text(font, booster.name(), x, y, -7362305);
               if (booster.time() != null) {
                  text(g, font, " " + booster.time(), x + font.width(booster.name()), y, -5592406);
               }
            }
         }));
      }

      if (only != null && !only.equals("bar.date") && !only.equals("bar.time")) return;
      LocalDateTime now = LocalDateTime.now();
      if (included(only, "bar.date") && this.dateOn.on()) {
         String date = DATE.format(now);
         theirs.add(new BarLayout.Segment("bar.date", font.width(date), x -> g.text(font, date, x, y, -1)));
      }

      if (included(only, "bar.time") && this.timeOn.on()) {
         String time = Clock.time(now);
         theirs.add(new BarLayout.Segment("bar.time", font.width(time), x -> g.text(font, time, x, y, -1)));
      }
   }

   private BoolSetting switchOf(String id) {
      return switch (id) {
         case "bar.me" -> this.yourName;
         case "bar.purse" -> this.purseOn;
         case "bar.gems" -> this.gemsOn;
         case "bar.area" -> this.areaOn;
         case "bar.arrows" -> this.arrowsOn;
         case "bar.carrot" -> this.carrotOn;
         case "bar.booster" -> this.boosterOn;
         case "bar.date" -> this.dateOn;
         case "bar.time" -> this.timeOn;
         default -> null;
      };
   }

   public static boolean loosen(String id, int x, int y, int screenW, int screenH) {
      if (instance == null) {
         return false;
      } else if (id.equals("bar.pet")) {
         ActivePet pets = pets();
         if (pets == null) {
            return false;
         } else {
            instance.hookPet.set(false);
            Hud.move(pets, x, y, screenW, screenH);
            return true;
         }
      } else {
         Hud.Element e = Hud.byId(id);
         if (e == null) {
            return false;
         } else {
            if (!Config.get().barLoose.contains(id)) {
               Config.get().barLoose.add(id);
            }

            Hud.move(e, x, y, screenW, screenH);
            return true;
         }
      }
   }

   public static void rehook(String id) {
      Config.get().barLoose.remove(id);
      Config.get().hud.remove(id);
   }

   public static void trash(String id) {
      if (instance != null) {
         if (id.equals("bar.pet")) {
            ActivePet pets = pets();
            if (pets != null) {
               pets.setEnabled(false);
            }
         } else {
            BoolSetting on = instance.switchOf(id);
            if (on != null) {
               on.set(false);
            }
         }
      }
   }

   private static int width(List<BarLayout.Segment> side, int gap) {
      return side.stream().mapToInt(BarLayout.Segment::width).sum() + gap * Math.max(0, side.size() - 1);
   }

   private static void background(GuiGraphicsExtractor g, int width, boolean low, boolean detailed) {
      if (!detailed) {
         g.fill(0, 0, width, 16, -1879048192);
      } else {
         g.fillGradient(0, 0, width, 16, low ? -401271268 : -234288627, low ? -234288627 : -401271268);
         int accent = Theme.accent() & 16777215;
         int edge = low ? 0 : 15;
         var strip = new dev.zenith.ui.Quads((width + 3) / 4);

         for (int x = 0; x < width; x += 4) {
            float near = 1.0F - Math.abs(x + 2 - width / 2.0F) / (width / 2.0F);
            strip.add(x, edge, x + 4, edge + 1, Math.round(40.0F + 190.0F * Math.max(0.0F, near)) << 24 | accent);
         }
         strip.draw(g);
      }
   }

   private static void divider(GuiGraphicsExtractor g, int x) {
      g.fill(x, 4, x + 1, 13, 687865855);
   }

   private static BarLayout.Segment item(GuiGraphicsExtractor g, Font font, String id, ItemStack stack, String label, String value, int color) {
      int width = 15 + (label == null ? 0 : font.width(label) + 4) + font.width(value);
      return new BarLayout.Segment(id, width, at -> {
         icon(g, stack, at, 2);
         int x = at + 12 + 3;
         if (label != null) {
            g.text(font, label, x, 4, -8748911);
            x += font.width(label) + 4;
         }

         g.text(font, value, x, 4, color);
      });
   }

   private void dragonLine(GuiGraphicsExtractor g, Font font, TopBar.Shown s, boolean low) {
      String health = shorten(s.dragonHp(), 1000000L);
      String damage = s.dragonDamage() == null ? "" : shorten(s.dragonDamage(), 1000000L);
      int below = 12 + (low ? 0 : height()) + 8 + (this.dragonColors.on() ? 4 : 0);
      int total = 15 + font.width(health) + (damage.isEmpty() ? 0 : font.width(" | ") + 12 + 3 + font.width(damage));
      int dx = (g.guiWidth() - total) / 2;
      g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/heart/full"), dx + 1, below - 1, 9, 9);
      dx = text(g, font, health, dx + 12 + 3, below, -11141291);
      if (!damage.isEmpty()) {
         dx = text(g, font, " | ", dx, below, -8947849);
         icon(g, barIcon(Items.DIAMOND_SWORD), dx, below - 2);
         text(g, font, damage, dx + 12 + 3, below, -43691);
      }
   }

   private static Component myName(Minecraft mc) {
      String name = mc.getUser().getName();
      PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
      if (info == null) {
         return Component.literal(name);
      } else {
         Component listed = info.getTabListDisplayName();
         if (listed == null) {
            listed = Component.literal(info.getProfile().name());
         }

         PlayerTeam team = mc.level.getScoreboard().getPlayersTeam(info.getProfile().name());
         if (team != null) {
            listed = PlayerTeam.formatNameForTeam(team, listed);
         }

         StringBuilder text = new StringBuilder();
         List<Integer> colors = new ArrayList<>();
         flatten(listed, text, colors);
         int at = text.indexOf(name);
         Component colored = (Component)(at < 0 ? Component.literal(name) : slice(text, colors, at, at + name.length()));
         int speed = instance.nameSpeed.get();
         CustomNames.speed = speed;

         Component custom;
         try {
            custom = CustomNames.apply(colored, true);
         } finally {
            CustomNames.speed = null;
         }

         return custom == colored && at >= 0 ? flowing(colored, speed) : custom;
      }
   }

   private static Component flowing(Component name, int speed) {
      StringBuilder text = new StringBuilder();
      List<Integer> colors = new ArrayList<>();
      flatten(name, text, colors);
      if (!colors.contains(null) && colors.stream().distinct().count() >= 3L) {
         int[] now = GradientNames.flow(colors.stream().mapToInt(Integer::intValue).toArray(), speed);
         return slice(text, Arrays.stream(now).boxed().toList(), 0, text.length());
      } else {
         return name;
      }
   }

   private TopBar.Middle middle(TopBar.Shown s) {
      List<Component> parts = new ArrayList<>();
      if (!this.dungeon.on() || s.time() == null && s.cleared() == null) {
         if (this.slayer.on() && s.slayer() != null) {
            parts.add(Component.literal(s.slayer()).withStyle(Style.EMPTY.withColor(16733525)));
            if (s.slayerXp() != null) {
               parts.add(part("XP: ", Component.literal(s.slayerXp()).withStyle(Style.EMPTY.withColor(16777045))));
            }

            Item mark = s.slayer().startsWith("Rev") ? Items.ROTTEN_FLESH : (s.slayer().startsWith("Eman") ? Items.ENDER_PEARL : Items.DRAGON_HEAD);
            return new TopBar.Middle(barIcon(mark), parts);
         } else {
            return null;
         }
      } else {
         if (s.keys() != null) {
            parts.add(part("Keys: ", s.keys()));
         }

         if (s.time() != null) {
            parts.add(part("Time: ", s.time()));
         }

         if (s.cleared() != null) {
            parts.add(part("Cleared: ", s.cleared()));
         }

         return new TopBar.Middle(null, parts);
      }
   }

   private static Component part(String name, Component value) {
      return Component.empty().append(Component.literal(name).withStyle(Style.EMPTY.withColor(11184810))).append(value);
   }

   private static ActivePet pets() {
      for (Feature f : Features.all()) {
         if (f instanceof ActivePet p) {
            return p;
         }
      }

      return null;
   }

   private static String petLabel(String pet) {
      int level = Config.get().activePetLevel;
      return level > 0 ? "[Lvl " + level + "] " + pet : pet;
   }

   private static int value(GuiGraphicsExtractor g, Font font, ItemStack stack, String value, int color, int x, int y) {
      icon(g, stack, x, 2);
      return text(g, font, value, x + 12 + 3, y, color);
   }

   private static int text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
      g.text(font, s, x, y, color);
      return x + font.width(s);
   }

   // Only the fixed decorative icons are shared. Real player stacks still draw as supplied.
   private static final Map<Item, ItemStack> ICONS = new HashMap<>();

   private static ItemStack barIcon(Item item) {
      return ICONS.computeIfAbsent(item, ItemStack::new);
   }

   private static void icon(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
      g.pose().pushMatrix();
      g.pose().translate(x, y - 0.5F);
      g.pose().scale(0.75F, 0.75F);
      g.item(stack, 0, 0);
      g.pose().popMatrix();
   }

   private static boolean themed() {
      return instance != null && instance.enabled() && instance.dragonColors.on();
   }

   private static DragonBarArt.Dragon dragonOf(Component name) {
      return themed() ? DragonBarArt.Dragon.of(name.getString()) : null;
   }

   public static Component dragonName(Component name) {
      DragonBarArt.Dragon which = dragonOf(name);
      return (Component)(which == null ? name : Component.literal(Text.plain(name)).withStyle(Style.EMPTY.withColor(which.color)));
   }

   public static boolean drawDragonBar(GuiGraphicsExtractor g, int x, int y, BossEvent event) {
      DragonBarArt.Dragon which = dragonOf(event.getName());
      if (which == null && themed()) {
         which = DragonBarArt.Dragon.ofSlime(Text.plain(event.getName()), event.getColor());
      }

      if (which == null) {
         return false;
      } else {
         TopBar.Drain drain = DRAINS.computeIfAbsent(event.getId(), id -> new TopBar.Drain());
         drain.step(progress(event));
         DragonBarArt.draw(g, x, y, which, drain.shown, drain.trail);
         return true;
      }
   }

   private static float progress(BossEvent event) {
      float progress = event.getProgress();
      if (!Float.isNaN(progress)) {
         return progress;
      } else {
         if (event instanceof LerpingBossEvent) {
            for (Field field : LerpingBossEvent.class.getDeclaredFields()) {
               if (field.getType() == float.class && !Modifier.isStatic(field.getModifiers())) {
                  try {
                     field.setAccessible(true);
                     float target = field.getFloat(event);
                     return Float.isNaN(target) ? 0.0F : target;
                  } catch (IllegalAccessException var7) {
                     return 0.0F;
                  }
               }
            }
         }

         return 0.0F;
      }
   }

   public static enum BarStyle {
      PLAIN,
      DETAILED;
   }

   private record Booster(Component name, String time) {
   }

   private static final class Drain {
      float shown = -1.0F;
      float trail;
      private float last;
      private long at;
      private long held;

      void step(float target) {
         long now = System.currentTimeMillis();
         float dt = (float)(now - this.at) / 1000.0F;
         this.at = now;
         if (this.shown < 0.0F || dt > 1.0F) {
            this.shown = this.trail = this.last = target;
         }

         if (target < this.last) {
            this.held = now;
         }

         this.last = target;
         this.shown = this.shown + (target - this.shown) * (1.0F - (float)Math.exp(-dt * 14.0F));
         if (Math.abs(target - this.shown) < 0.002F) {
            this.shown = target;
         }

         if (this.trail < this.shown) {
            this.trail = this.shown;
         } else if (now - this.held > 250L) {
            this.trail = this.trail + (this.shown - this.trail) * (1.0F - (float)Math.exp(-dt * 6.0F));
         }
      }
   }

   private final class Loose implements Hud.Element {
      private final String id;
      private final String label;

      Loose(String id, String label) {
         Objects.requireNonNull(TopBar.this);
         super();
         this.id = id;
         this.label = label;
      }

      @Override
      public String id() {
         return this.id;
      }

      @Override
      public String name() {
         return this.label;
      }

      @Override
      public float defaultX() {
         return 0.4F;
      }

      @Override
      public float defaultY() {
         return 0.4F;
      }

      @Override
      public boolean available() {
         return Config.get().barLoose.contains(this.id);
      }

      @Override
      public boolean switchedOn() {
         return TopBar.this.enabled() && this.available() && TopBar.this.switchOf(this.id).on();
      }

      @Override
      public boolean removable() {
         return true;
      }

      @Override
      public void turnOff() {
         TopBar.this.switchOf(this.id).set(false);
      }

      private BarLayout.Segment part(GuiGraphicsExtractor g) {
         Minecraft mc = Minecraft.getInstance();
         if (this.switchedOn() && TopBar.this.shown != null && mc.player != null && !mc.options.hideGui) {
            List<BarLayout.Segment> mine = new ArrayList<>();
            List<BarLayout.Segment> theirs = new ArrayList<>();
            TopBar.this.parts(g, mc, TopBar.this.shown, TopBar.this.style.get() == TopBar.BarStyle.DETAILED, mine, theirs, this.id);
            mine.addAll(theirs);

            for (BarLayout.Segment p : mine) {
               if (p.id().equals(this.id)) {
                  return p;
               }
            }

            return null;
         } else {
            return null;
         }
      }

      @Override
      public int[] size(boolean sample) {
         BarLayout.Segment p = this.part(null);
         return p == null ? null : new int[]{p.width() + 10, 16};
      }

      @Override
      public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
         BarLayout.Segment p = this.part(g);
         if (p != null) {
            HudStyle.panel(g, x, y, p.width() + 10, 16);
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            p.paint().accept(5);
            g.pose().popMatrix();
         }
      }
   }

   private record Middle(ItemStack mark, List<Component> parts) {
   }

   public static enum Position {
      TOP,
      BOTTOM;
   }

   private record Shown(
      String purse,
      String gems,
      String carrot,
      List<TopBar.Booster> boosters,
      Component keys,
      Component time,
      Component cleared,
      String slayer,
      String slayerXp,
      String dragonHp,
      String dragonDamage
   ) {
   }
}
