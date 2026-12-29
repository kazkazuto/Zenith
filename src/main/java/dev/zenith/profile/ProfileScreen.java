package dev.zenith.profile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.authlib.GameProfile;
import dev.zenith.feature.price.CosmeticPrices;
import dev.zenith.feature.price.Dsm;
import dev.zenith.feature.price.NetWorth;
import dev.zenith.ui.MenuTooltip;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import org.joml.Matrix3x2fStack;

public class ProfileScreen extends Screen {
   private static final int COLS = 9;
   private static final int CELL = 18;
   private static final int HEADER_H = 32;
   private static final int TABS_H = 22;
   private static final int DRAWER_W = 112;
   private static final int MODEL_W = 76;
   private static final int SIDE_W = 120;
   private static final int SIDE_GAP = 6;
   private static final int SEARCH_W = 110;
   private static final Set<String> SMALL_GRIDS = Set.of("inventory", "ender_chest", "accessory_bag", "pets");
   private static final Map<String, String> SLAYERS = Map.of(
      "zombie", "Revenant", "enderman", "Voidgloom", "spider", "Tarantula", "wolf", "Sven", "blaze", "Inferno", "vampire", "Riftstalker"
   );
   protected final String player;
   protected final String uuid;
   private final String rank;
   private final String profileLine;
   private final java.util.function.Supplier<net.minecraft.client.renderer.PlayerSkinRenderCache.RenderInfo> appearance;
   private final List<String[]> stats = new ArrayList<>();
   private final List<Component> worthTip = new ArrayList<>();
   private static final int TOP_FETCHES = 40;
   private static final int UNPRICED_SHOWN = 15;
   private final List<ProfileScreen.Bar> skills = new ArrayList<>();
   private final List<ProfileScreen.Bar> slayers = new ArrayList<>();
   private int leftH;
   private int rightH;
   private final List<String[]> dungeonFacts = new ArrayList<>();
   private ProfileScreen.Bar catacombs;
   private final List<ProfileScreen.Tab> tabs = new ArrayList<>();
   private final Map<String, ProfileItems.Container> containers = new LinkedHashMap<>();
   private final Map<Integer, ItemStack> armour = new TreeMap<>();
   private final Map<Integer, ItemStack> equipment = new TreeMap<>();
   private RemotePlayer model;
   private final Anim.Smooth lookX = new Anim.Smooth(6.0F, 0.0F);
   private final Anim.Smooth lookY = new Anim.Smooth(6.0F, 0.0F);
   protected final List<ProfileScreen.Hit> hits = new ArrayList<>();
   private String pagerTip;
   private MenuTooltip menuTip;
   private String tab = "overview";
   private int page;
   private final dev.zenith.ui.TextField queryF = new dev.zenith.ui.TextField(32).lowerCase();
   private boolean typing;
   private int searchX;
   private int searchY;
   private double scroll;
   private int contentH;
   private int viewH;
   private int bodyX;
   private int bodyY;
   private int bodyW;
   private int bodyH;
   private final dev.zenith.ui.ProfileStyle style = new dev.zenith.ui.ProfileStyle();
   private final long openedAt = Util.getMillis();
   protected final Anim.Group<Object> hover = new Anim.Group<>(14.0F);
   private final Anim.Group<Integer> cells = new Anim.Group<>(20.0F);
   private final Anim.Smooth tabX = new Anim.Smooth(16.0F, -1.0F);
   private final Anim.Smooth tabW = new Anim.Smooth(16.0F, 0.0F);
   private final Anim.Smooth shownScroll = new Anim.Smooth(18.0F, 0.0F);
   private final Anim.Group<Object> bars = new Anim.Group<>(6.0F);
   private final Map<String, Double> exact = new HashMap<>();
   private final Map<String, double[]> byId = new HashMap<>();

   public ProfileScreen(String requested, JsonObject root) {
      super(Component.literal("Profile"));
      JsonObject p = ProfileItems.obj(root, "player");
      this.player = p.has("player") ? ProfileItems.str(p, "player") : requested;
      this.uuid = p.has("uuid") ? ProfileItems.str(p, "uuid") : "";
      this.rank = p.has("rank") && !p.get("rank").isJsonNull() ? ProfileItems.str(p, "rank") : "";
      JsonObject profile = ProfileItems.obj(root, "profile");
      String name = profile.has("profile_name") ? Text.plain(ProfileItems.str(profile, "profile_name")) : "";
      String mode = profile.has("profile_mode") ? ProfileItems.pretty(ProfileItems.str(profile, "profile_mode")) : "";
      this.profileLine = name + (!mode.isEmpty() && !mode.equalsIgnoreCase("normal") ? (name.isEmpty() ? "" : " · ") + mode : "");
      Minecraft mc = Minecraft.getInstance();
      PlayerInfo online = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(this.player);
      ResolvableProfile skin = online != null ? ResolvableProfile.createResolved(online.getProfile())
         : this.uuid.isBlank() ? ResolvableProfile.createUnresolved(this.player) : ResolvableProfile.createUnresolved(this.uuid());
      this.appearance = mc.playerSkinRenderCache().createLookup(skin);
      this.readStats(profile);
      ProfileItems.KEYS.clear();
      this.readContainers(profile);
      this.siteNetworth(profile.has("id") ? ProfileItems.str(profile, "id") : "");
   }

   private void siteNetworth(String profileId) {
      String path = "/api/networth/" + Http.encode(this.player) + "?mode=main" + (profileId.isEmpty() ? "" : "&profile=" + Http.encode(profileId));
      Minecraft mc = Minecraft.getInstance();
      boolean cold = dev.zenith.feature.price.ItemValue.warm();
      Http.json(path)
         .thenCompose(json -> {
            Set<String> ids = json instanceof JsonObject o && o.get("rows") instanceof JsonArray rows ? NetWorth.ids(rows) : Set.of();
            return Dsm.ask(ids).completeOnTimeout(null, 8L, java.util.concurrent.TimeUnit.SECONDS).thenApply(done -> json);
         })
         // The parts of a wither blade have no price until the market is read.
         .thenCompose(json -> cold ? java.util.concurrent.CompletableFuture.supplyAsync(() -> json,
            java.util.concurrent.CompletableFuture.delayedExecutor(3L, java.util.concurrent.TimeUnit.SECONDS)) : java.util.concurrent.CompletableFuture.completedFuture(json))
         .whenComplete(
            (json, error) -> mc.execute(
               () -> {
                  if (error == null && json != null && json.isJsonObject()) {
                     JsonObject o = json.getAsJsonObject();
                     if (o.has("hidden") && o.get("hidden").isJsonPrimitive() && o.get("hidden").getAsBoolean()) {
                        this.stats.addFirst(new String[]{"Networth", "§8Hidden"});
                     } else if (isNumber(o.get("total"))) {
                        double total = o.get("total").getAsDouble();
                        int found = 0;
                        Map<String, double[]> byName = new LinkedHashMap<>();
                        JsonElement patt0$temp = o.get("rows");
                        if (patt0$temp instanceof JsonArray) {
                           for (JsonElement e : (JsonArray)patt0$temp) {
                              if (e instanceof JsonObject r) {
                                 double value = isNumber(r.get("value")) ? r.get("value").getAsDouble() : 0.0;
                                 long qty = Math.max(1L, isNumber(r.get("quantity")) ? r.get("quantity").getAsLong() : 1L);
                                 String name = r.has("name") && r.get("name").isJsonPrimitive() ? Text.plain(r.get("name").getAsString()) : "";
                                 double fixed = NetWorth.of(r, npc(name, r.get("item") instanceof JsonObject it ? it : null), CosmeticPrices::any, dev.zenith.feature.price.ItemValue::blade);
                                 total += fixed - Math.max(0.0, value);
                                 if (value <= 0.0 && fixed > 0.0) {
                                    found++;
                                 }

                                 value = fixed;
                                 if (!(value <= 0.0)) {
                                    if (!name.isEmpty()) {
                                       double[] a = byName.computeIfAbsent(name, k -> new double[2]);
                                       a[0] += qty;
                                       a[1] += value;
                                    }

                                    if (r.get("item") instanceof JsonObject item) {
                                       this.exact.put(ProfileItems.key(item), value / qty);
                                       if (item.has("entry")) {
                                          double[] a = this.byId.computeIfAbsent(item.get("entry").getAsString().toLowerCase(Locale.ROOT), k -> new double[2]);
                                          a[0] += qty;
                                          a[1] += value;
                                       }
                                    }
                                 }
                              }
                           }
                        }

                        this.stats.addFirst(new String[]{"Networth", Text.compact(total)});
                        this.worthTip.clear();
                        this.worthTip.add(Component.literal("§6§lNetworth §f" + Text.compact(total)));
                        this.worthTip.add(Component.literal("§8Coins plus every item, with prices from dragsim.co and DSM"));
                        byName.entrySet()
                           .stream()
                           .sorted((a, b) -> Double.compare(b.getValue()[1], a.getValue()[1]))
                           .limit(12L)
                           .forEach(
                              ex -> this.worthTip
                                 .add(
                                    Component.literal(
                                       "§f"
                                          + (String)ex.getKey()
                                          + (((double[])ex.getValue())[0] > 1.0 ? " §8×" + (long)((double[])ex.getValue())[0] : "")
                                          + "  §6"
                                          + Text.compact(((double[])ex.getValue())[1])
                                    )
                                 )
                           );
                        int unpriced = Math.max(0, (isNumber(o.get("unpriced")) ? o.get("unpriced").getAsInt() : 0) - found);
                        boolean partial = o.has("partial") && o.get("partial").isJsonPrimitive() && o.get("partial").getAsBoolean();
                        if (unpriced > 0) {
                           this.worthTip.add(Component.literal("§8" + unpriced + " item" + (unpriced == 1 ? "" : "s") + " had no price"));
                        } else if (partial) {
                           this.worthTip.add(Component.literal("§8Some of the profile couldn't be priced"));
                        }
                     }
                  }
               }
            )
         );
   }

   /** What an NPC pays for one: Zenith's newest number, then the item's own, then the catalog's. */
   private static double npc(String name, JsonObject item) {
      long known = dev.zenith.feature.price.NpcPrices.of(name);
      if (known > 0L) {
         return known;
      } else if (item != null && ProfileItems.obj(item, "item_data").get("npc_sell_price") instanceof JsonPrimitive p && p.isNumber() && p.getAsDouble() > 0.0) {
         return p.getAsDouble();
      } else {
         String id = item != null && item.has("entry") ? item.get("entry").getAsString() : Catalog.id(name);
         return id == null ? 0.0 : Math.max(0L, Catalog.npcSell(id));
      }
   }

   private double value(ItemStack s) {
      String key = ProfileItems.KEYS.get(s);
      if (key == null) {
         return -1.0;
      } else {
         Double v = this.exact.get(key);
         if (v != null) {
            return v;
         } else {
            double[] a = this.byId.get(key.substring(0, key.indexOf(35)));
            return a == null ? -1.0 : a[1] / a[0];
         }
      }
   }

   private void itemTooltip(GuiGraphicsExtractor g, ItemStack s, int mx, int my) {
      double each = this.value(s);
      if (each <= 0.0) {
         g.setTooltipForNextFrame(this.font, s, mx, my);
      } else {
         List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(this.minecraft, s));
         lines.add(Component.empty());
         lines.add(
            Component.literal(
               "§7Value §6" + Text.compact(each) + (s.getCount() > 1 ? " §8each · §6" + Text.compact(each * s.getCount()) + " §8for " + s.getCount() : "")
            )
         );
         g.setTooltipForNextFrame(this.font, lines, Optional.empty(), mx, my);
      }
   }

   private void readStats(JsonObject profile) {
      for (String k : new String[]{"coins", "bits", "motes", "dragon_essence", "haunted_candy_earned"}) {
         if (isNumber(profile.get(k))) {
            this.stats.add(new String[]{ProfileItems.label(k), Text.compact(profile.get(k).getAsDouble())});
         }
      }

      if (profile.has("accessory_power") && profile.get("accessory_power").isJsonPrimitive()) {
         this.stats.add(new String[]{"Accessory power", ProfileItems.pretty(ProfileItems.str(profile, "accessory_power"))});
      }

      JsonObject skillXp = ProfileItems.obj(profile, "skills");
      JsonObject slayer = ProfileItems.obj(profile, "slayer");
      JsonObject dungeons = ProfileItems.obj(profile, "dungeons");
      int combatCap = 50 + Math.clamp((long)(num(slayer, "zombie_level") - 4), 0, 5) + Math.clamp((long)(num(slayer, "enderman_level") - 4), 0, 5);

      for (Entry<String, JsonElement> e : skillXp.entrySet()) {
         if (!e.getKey().equals("catacombs") && isNumber(e.getValue())) {
            this.skills.add(bar(ProfileItems.pretty(e.getKey()), e.getKey(), e.getValue().getAsDouble(), e.getKey().equals("combat") ? combatCap : 50));
         }
      }

      Map<String, double[]> bosses = new LinkedHashMap<>();

      for (Entry<String, JsonElement> ex : slayer.entrySet()) {
         String kx = ex.getKey();
         if (isNumber(ex.getValue())) {
            if (kx.endsWith("_level")) {
               bosses.computeIfAbsent(kx.substring(0, kx.length() - 6), b -> new double[]{-1.0, -1.0})[0] = ex.getValue().getAsDouble();
            } else if (kx.endsWith("_xp")) {
               bosses.computeIfAbsent(kx.substring(0, kx.length() - 3), b -> new double[]{-1.0, -1.0})[1] = ex.getValue().getAsDouble();
            }
         }
      }

      bosses.forEach((boss, v) -> {
         int lv = (int)Math.max(0.0, v[0]);
         this.slayers.add(new ProfileScreen.Bar(SLAYERS.getOrDefault(boss, ProfileItems.pretty(boss)), lv, 9, lv / 9.0F, Math.max(0.0, v[1]), -1.0));
      });
      double xp = -1.0;

      for (String kx : new String[]{"catacombs_xp", "catacombs", "experience", "xp"}) {
         if (isNumber(dungeons.get(kx))) {
            xp = dungeons.get(kx).getAsDouble();
            break;
         }
      }

      if (xp < 0.0 && isNumber(skillXp.get("catacombs"))) {
         xp = skillXp.get("catacombs").getAsDouble();
      }

      if (xp >= 0.0) {
         this.catacombs = bar("Catacombs", "catacombs", xp, 50);
      }

      if (dungeons.has("class") && dungeons.get("class").isJsonPrimitive()) {
         this.dungeonFacts.add(new String[]{"Class", ProfileItems.pretty(ProfileItems.str(dungeons, "class"))});
      }

      for (Entry<String, JsonElement> exx : dungeons.entrySet()) {
         String kxx = exx.getKey();
         if (!List.of("class", "catacombs_xp", "catacombs", "experience", "xp").contains(kxx) && isNumber(exx.getValue())) {
            this.dungeonFacts.add(new String[]{ProfileItems.label(kxx), Text.compact(exx.getValue().getAsDouble())});
         }
      }
   }

   private static ProfileScreen.Bar bar(String name, String skill, double xp, int cap) {
      double[] curve = Catalog.curve(skill);
      if (curve.length == 0) {
         return new ProfileScreen.Bar(name, 0, 0, 0.0F, xp, -1.0);
      } else {
         int max = Math.min(cap, curve.length);
         int lv = 0;

         while (lv < max && xp >= curve[lv]) {
            lv++;
         }

         if (lv >= max) {
            return new ProfileScreen.Bar(name, lv, max, 1.0F, xp, -1.0);
         } else {
            double from = lv == 0 ? 0.0 : curve[lv - 1];
            double to = curve[lv];
            return new ProfileScreen.Bar(name, lv, max, (float)Math.clamp((xp - from) / Math.max(1.0, to - from), 0.0, 1.0), xp, to);
         }
      }
   }

   private void readContainers(JsonObject profile) {
      this.tabs.add(new ProfileScreen.Tab("overview", "Overview", new ItemStack(Items.WRITABLE_BOOK)));
      ProfileItems.wearing(profile.get("inventory"));
      Map<Integer, ItemStack> inv = ProfileItems.slots(profile.get("inventory"));
      Map<Integer, ItemStack> main = new TreeMap<>();
      inv.forEach((slot, s) -> {
         if (slot < 36) {
            main.put(slot, s);
         } else if (slot >= 41 && slot <= 44) {
            this.armour.put(slot - 41, s);
         } else {
            this.equipment.put(slot, s.has(DataComponents.PROFILE) || s.has(DataComponents.DYED_COLOR) ? s : ItemLooks.item(s));
         }
      });
      this.addTab("inventory", "Inventory", Items.CHEST, new ProfileItems.Container(main, List.of()), !inv.isEmpty());
      this.addTab("ender_chest", "Ender Chest", Items.ENDER_CHEST, new ProfileItems.Container(ProfileItems.slots(profile.get("ender_chest")), List.of()), false);
      this.addTab("storage", "Storage", Items.BARREL, ProfileItems.storage(profile.get("storage")), false);
      this.addTab("accessory_bag", "Accessories", Items.EMERALD, new ProfileItems.Container(ProfileItems.slots(profile.get("accessory_bag")), List.of()), false);
      this.addTab(
         "wardrobe",
         "Wardrobe",
         Items.LEATHER_CHESTPLATE,
         new ProfileItems.Container(ProfileItems.wardrobe(profile.get("wardrobe"), profile.get("inventory")), List.of()),
         false
      );
      this.addTab("pets", "Pets", Items.BONE, new ProfileItems.Container(ProfileItems.pets(profile.get("pets")), List.of()), false);
      this.tabs.add(new Tab("settings", "Settings", new ItemStack(Items.COMPARATOR)));
   }

   private void addTab(String id, String title, Item icon, ProfileItems.Container c, boolean force) {
      this.tabs.add(new ProfileScreen.Tab(id, title, new ItemStack(icon)));
      if (force || !c.items().isEmpty()) {
         this.containers.put(id, c);
      }
   }

   @Override public void extractBackground(GuiGraphicsExtractor g, int x, int y, float tick) {}

   @Override public void removed() {
      style.close();
      dev.zenith.ui.FriendsScreen.unfrost();
      super.removed();
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
      super.extractRenderState(g, mouseX, mouseY, partialTick);
      this.hits.clear();
      Theme.refresh();
      float open = Anim.since(this.openedAt, 260L);
      Draw.opacity = open;

      try {
         this.draw(g, mouseX, mouseY, Math.round((1.0F - open) * 10.0F), open);
      } finally {
         Draw.opacity = 1.0F;
      }
   }

   protected float drawerShare() {
      return 0.0F;
   }

   protected int drawerWidth() {
      return 0;
   }

   protected void drawDrawer(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, float share) {
   }

   protected boolean modal() {
      return false;
   }

   protected void drawOverlay(GuiGraphicsExtractor g, int px, int py, int pw, int ph, int mx, int my) {
   }

   protected int headerButtons(GuiGraphicsExtractor g, int right, int py, int mx, int my) {
      return right;
   }

   protected int fullWidth() {
      return 460;
   }

   protected boolean overlayMousePressed(MouseButtonEvent event) {
      return false;
   }

   protected void overlayMouseReleased() {
   }

   protected boolean overlayScroll(double mx, double my, double dy) {
      return false;
   }

   protected boolean overlayOpen() {
      return false;
   }

   protected boolean overlayKey(KeyEvent event) {
      return true;
   }

   protected boolean overlayChar(CharacterEvent event) {
      return true;
   }

   protected String nickOf(String player) {
      return null;
   }

   protected void copy(String text, String what) {
      if (this.minecraft != null) {
         this.minecraft.keyboardHandler.setClipboard(text);
      }
   }

   private void draw(GuiGraphicsExtractor g, int mx, int my, int rise, float open) {
      int pw = this.panelW();
      int ph = this.panelH();
      int px = this.panelX();
      int py = (this.height - ph) / 2 + rise;
      Draw.rect(g, 0, 0, this.width, this.height, 0x62030712);
      int extra = this.side() ? 126 : 0;
      menuTip = null;
      style.panel(g, px - extra, py, pw + extra, ph);
      Draw.rect(g, px + 10, py + 30, pw - 20, 1, Theme.LINE);
      if (this.side()) {
         int sx = px - extra;
         Draw.rect(g, px - 3, py + 9, 1, ph - 18, Theme.LINE);
         this.figure(g, sx + 6, py + 6, 116, ph - 12, this.modal() ? -1 : mx, this.modal() ? -1 : my);
      }

      boolean modal = this.modal();
      int fmx = modal ? -1 : mx;
      int fmy = modal ? -1 : my;
      this.header(g, px, py, pw, fmx, fmy, open);
      int ty = py + 32;
      int tabsEnd = this.tabStrip(g, px + 8, ty, pw - 16, fmx, fmy);
      this.searchX = -1;
      if (!this.tab.equals("overview") && this.containers.containsKey(this.tab) && px + pw - 8 - 110 > tabsEnd + 6) {
         this.search(g, px + pw - 8 - 110, ty + 3, fmx, fmy);
      }

      Draw.rect(g, px + 10, ty + 22 + 1, pw - 20, 1, Theme.LINE);
      float d = this.drawerShare();
      int drawerW = this.drawerWidth();
      this.bodyX = px + 10;
      this.bodyY = ty + 22 + 6;
      this.bodyW = pw - 20 - Math.round(drawerW * d);
      this.bodyH = py + ph - 6 - this.bodyY;
      if (this.tab.equals("settings")) {
         style.settings(g, font, bodyX, bodyY, bodyW, bodyH, fmx, fmy, hits);
      } else if (this.tab.equals("overview")) {
         this.overview(g, fmx, fmy);
      } else if (this.containers.containsKey(this.tab)) {
         this.container(g, fmx, fmy, open);
      } else {
         Draw.textCentered(g, this.font, "Nothing here in this profile's data.", this.bodyX + this.bodyW / 2, this.bodyY + this.bodyH / 2 - 4, Theme.MUTED);
      }

      if (d > 0.01F) {
         this.drawDrawer(g, px + pw - Math.round(drawerW * d), ty + 22 + 1, Math.round(drawerW * d), py + ph - ty - 22 - 1, fmx, fmy, d);
      }

      this.drawOverlay(g, px, py, pw, ph, mx, my);
      if (!modal && menuTip != null) style.tooltip(g, font, menuTip, mx, my, width, height);
   }

   private boolean side() {
      return dev.zenith.Config.get().profileModel && this.width - this.panelW() >= 138;
   }

   protected int panelX() {
      int pw = this.panelW();
      return this.side() ? (this.width - pw + 120 + 6) / 2 : (this.width - pw) / 2;
   }

   protected int panelW() {
      return Math.min(this.fullWidth(), this.width - 10);
   }

   protected int panelH() {
      return Math.min(310, this.height - 10);
   }

   private void header(GuiGraphicsExtractor g, int px, int py, int pw, int mx, int my, float open) {
      if (open > 0.5F) {
         Draw.round(g, px + 8, py + 5, 21, 21, 4, 0x30FFFFFF);
         PlayerFaceExtractor.extractRenderState(g, this.appearance.get().playerSkin(), px + 10, py + 7, 17);
      }

      int nx = px + 32;
      Draw.text(g, this.font, "§l" + this.player, nx, py + 7, Theme.TEXT);
      int after = nx + this.font.width("§l" + this.player) + 5;
      if (!this.rank.isEmpty()) {
         String tag = rankTag(this.rank);
         int tint = rankColour(this.rank);
         after = tag == null
            ? this.chip(g, this.rank, after, py + 6, Theme.ACCENT_SOFT, Theme.ACCENT) + 4
            : this.chip(g, tag, after, py + 6, 1073741824 | tint & 16777215, 0xFF000000 | tint) + 4;
      }

      if (!this.profileLine.isEmpty()) {
         Draw.text(g, this.font, this.profileLine, nx, py + 18, Theme.MUTED);
      }

      this.hits.add(new ProfileScreen.Hit(nx, py + 5, this.font.width("§l" + this.player), 10, () -> this.copy(this.player, "name")));
      int right = px + pw - 8;
      right = this.headerButtons(g, right, py, mx, my);

      for (int i = 0; i < Math.min(2, this.stats.size()); i++) {
         String[] s = this.stats.get(i);
         int w = Math.max(this.font.width(s[1]), this.font.width(s[0])) + 4;
         if (right - w < after + 10) {
            break;
         }

         Draw.textRight(g, this.font, s[0], right, py + 7, Theme.FAINT);
         Draw.textRight(g, this.font, "§6" + s[1], right, py + 18, Theme.TEXT);
         if (s[0].equals("Networth") && this.worthTip.size() > 1 && Draw.inside(mx, my, right - w, py + 6, w, 22)) {
            menuTip = new MenuTooltip(worthTip.getFirst().getString(),
                  worthTip.stream().skip(1).map(Component::getString).collect(java.util.stream.Collectors.joining("\n")).replace("§8", "§7"), "");
         }

         right -= w + 10;
      }
   }

   static String rankTag(String rank) {
      String staff = Ranks.tag(rank);
      if (staff != null) {
         return staff;
      } else {
         String var2 = rankKey(rank);

         return switch (var2) {
            case "VIP" -> "§aVIP";
            case "VIP+" -> "§aVIP§6+";
            case "MVP" -> "§bMVP";
            case "MVP+" -> "§bMVP§c+";
            case "DRAGON" -> "§dDRAGON";
            default -> null;
         };
      }
   }

   private static int rankColour(String rank) {
      String key = rankKey(rank);
      switch (Ranks.code(rank)) {
         case '2':
            return 43520;
         case '4':
            return 11141120;
         case '9':
            return 5592575;
         case 'a':
            return 5635925;
         case 'b':
            return 5636095;
         case 'c':
            return 16733525;
         default:
            if (key.startsWith("VIP")) {
               return 5635925;
            } else if (key.startsWith("MVP")) {
               return 5636095;
            } else {
               return switch (key) {
                  case "DRAGON" -> 16733695;
                  case "MOD" -> 43520;
                  default -> 16733525;
               };
            }
      }
   }

   static String rankKey(String rank) {
      return Ranks.key(rank);
   }

   private int chip(GuiGraphicsExtractor g, String text, int x, int y, int bg, int fg) {
      int w = this.font.width(text) + 8;
      Draw.round(g, x, y, w, 11, bg);
      Draw.text(g, this.font, text, x + 4, y + 2, fg);
      return x + w;
   }

   private int tabStrip(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
      int tx = x;
      ProfileScreen.Tab hovered = null;

      for (ProfileScreen.Tab t : this.tabs) {
         boolean sel = t.id.equals(this.tab);
         boolean has = t.id.equals("settings") || t.id.equals("overview") || this.containers.containsKey(t.id);
         boolean label = sel || t.id.equals("settings") && w >= 394;
         int tw = label ? 22 + this.font.width(t.title) + 6 : 22;
         boolean over = Draw.inside(mx, my, tx, y + 2, tw, 18);
         float h = this.hover.to("tab:" + t.id, sel || over);
         if (sel) {
            if (this.tabX.get() < 0.0F) {
               this.tabX.snap(tx);
            }

            this.tabX.to(tx);
            this.tabW.to(tw);
         }

         if (sel) {
            Draw.round(g, tx, y + 2, tw, 18, 6, Theme.accent(tx, y));
            Draw.roundOutline(g, tx, y + 2, tw, 18, 6, Theme.accent(tx, y));
         } else {
            Draw.round(g, tx, y + 2, tw, 18, 6, has ? Anim.lerpColor(Theme.FIELD, Theme.FIELD_HOVER, h) : Theme.FIELD);
         }

         g.item(t.icon, tx + 3, y + 3);
         if (!has) {
            Draw.rect(g, tx + 3, y + 3, 16, 16, Draw.alpha(Theme.FIELD & 16777215, 0.7F));
         }

         if (label) {
            g.text(this.font, t.title, tx + 22, y + 7, sel ? 0xFF09111F : Theme.MUTED, false);
         }

         if (over && !sel) {
            hovered = t;
         }

         if (has) {
            this.hits.add(new ProfileScreen.Hit(tx, y + 2, tw, 18, () -> {
               this.tab = t.id;
               this.page = 0;
               this.resetScroll();
            }));
         }

         tx += tw + 3;
      }

      if (hovered != null) {
         boolean hasx = hovered.id.equals("settings") || hovered.id.equals("overview") || this.containers.containsKey(hovered.id);
         menuTip = hasx ? MenuTooltip.plain(hovered.title) : new MenuTooltip(hovered.title, "Unavailable for this profile", "");
      }

      return tx;
   }

   private void search(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
      this.searchX = x;
      this.searchY = y;
      boolean over = Draw.inside(mx, my, x, y, 110, 16);
      Draw.round(g, x, y, 110, 16, 8, !over && !this.typing ? Theme.FIELD : Theme.FIELD_HOVER);
      if (this.typing) {
         Draw.roundOutline(g, x, y, 110, 16, 8, Theme.accent(x, y));
      }

      if (this.queryF.isEmpty() && !this.typing) {
         Draw.text(g, this.font, "Search items", x + 6, y + 4, Theme.FAINT);
      } else {
         this.queryF.draw(g, this.font, x, y, 110, Theme.TEXT, this.typing);
      }
   }

   private boolean matches(ItemStack s) {
      return s != null && !s.isEmpty() && Text.plain(s.getHoverName()).toLowerCase(Locale.ROOT).contains(this.queryF.text());
   }

   private boolean pageMatches(ProfileItems.Container c, int p) {
      for (Entry<Integer, ItemStack> e : c.items().entrySet()) {
         if (e.getKey() / 54 == p && this.matches(e.getValue())) {
            return true;
         }
      }

      return false;
   }

   private void searched() {
      ProfileItems.Container c = this.containers.get(this.tab);
      if (c != null && !this.queryF.isEmpty() && !this.tab.equals("inventory") && !this.pageMatches(c, this.page)) {
         c.items().entrySet().stream().filter(e -> this.matches(e.getValue())).mapToInt(e -> e.getKey() / 54).min().ifPresent(p -> this.page = p);
      }
   }

   private void resetScroll() {
      this.scroll = 0.0;
      this.shownScroll.snap(0.0F);
   }

   private void overview(GuiGraphicsExtractor g, int mx, int my) {
      this.viewH = this.bodyH;
      this.scroll = Math.clamp(this.scroll, 0.0, (double)Math.max(0, this.contentH - this.viewH));
      int off = Math.round(this.shownScroll.to((float)this.scroll));
      int modelW = dev.zenith.Config.get().profileModel && !this.side() && this.bodyW >= 300 ? 76 : 0;
      if (modelW > 0) {
         this.figure(g, this.bodyX, this.bodyY, modelW, this.bodyH, mx, my);
      }

      int colW = (this.bodyW - modelW - 12) / 2;
      int lx = this.bodyX + modelW;
      int rx = lx + colW + 12;
      g.enableScissor(this.bodyX - 2, this.bodyY - 2, this.bodyX + this.bodyW + 2, this.bodyY + this.bodyH);
      int ly = this.bodyY - off;
      int ry = this.bodyY - off;
      if (this.leftH > 0) {
         Draw.round(g, lx - 2, ly - 2, colW + 8, this.leftH + 4, 7, Theme.CARD);
      }

      if (this.rightH > 0) {
         Draw.round(g, rx - 2, ry - 2, colW + 8, this.rightH + 4, 7, Theme.CARD);
      }

      lx += 4;
      rx += 4;
      colW -= 4;
      ly += 4;
      ry += 4;
      int ry0 = ry;
      ly = this.section(g, "Skills", lx, ly);

      for (ProfileScreen.Bar b : this.skills) {
         ly = this.barRow(g, b, lx, ly, colW, mx, my, true);
      }

      if (this.skills.isEmpty()) {
         ly = this.muted(g, "No skills shared.", lx, ly);
      }

      if (this.catacombs != null || !this.dungeonFacts.isEmpty()) {
         ry = this.section(g, "Dungeons", rx, ry);
         if (this.catacombs != null) {
            ry = this.barRow(g, this.catacombs, rx, ry, colW, mx, my, true);
         }

         ry = this.facts(g, this.dungeonFacts, rx, ry, colW);
      }

      if (!this.slayers.isEmpty()) {
         ry = this.section(g, "Slayer", rx, ry + 4);

         for (ProfileScreen.Bar b : this.slayers) {
            ry = this.barRow(g, b, rx, ry, colW, mx, my, false);
         }
      }

      if (!this.stats.isEmpty()) {
         if (ly <= ry) {
            ly = this.section(g, "Purse", lx, ly + 5);
            ly = this.facts(g, this.stats, lx, ly, colW);
         } else {
            ry = this.section(g, "Purse", rx, ry + 5);
            ry = this.facts(g, this.stats, rx, ry, colW);
         }
      }

      g.disableScissor();
      this.leftH = ly - ry0 + 4;
      this.rightH = ry == ry0 ? 0 : ry - ry0 + 4;
      this.contentH = Math.max(ly, ry) + off - this.bodyY + 4;
      if (this.contentH > this.viewH) {
         dev.zenith.ui.Scrollbar.draw(g,bodyX+bodyW+3,bodyY,viewH,contentH,off,v -> {scroll=v; shownScroll.snap(v);});
      }
   }

   private void figure(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
      int fw = w - 8;
      int fh = this.side() ? h : Math.min(h, 118);
      Draw.round(g, x, y, fw, fh, 8, 0x14FFFFFF);
      Draw.round(g, x + fw / 2 - 18, y + fh - 12, 36, 4, 805306368);
      RemotePlayer p = this.model();
      if (p != null && !this.modal()) {
         boolean over = Draw.inside(mx, my, x, y, fw, fh);
         int cx = x + fw / 2;
         int cy = y + fh / 3;
         float tx = this.lookX.to(over ? mx : cx - 40);
         float ty = this.lookY.to(over ? my : cy + 12);
         InventoryScreen.extractEntityInInventoryFollowsMouse(
            g, x + 2, y + 4, x + fw - 2, y + fh - 8, Math.round(Math.min(fh * 0.38F, fw * 0.62F)), 0.0625F, tx, ty, p
         );
      }
   }

   private RemotePlayer model() {
      if (this.model != null) {
         return this.model;
      } else {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null) {
            return null;
         } else {
            PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(this.player);
            GameProfile profile = info != null ? info.getProfile() : new GameProfile(this.uuid(), this.player);
            this.model = new RemotePlayer(mc.level, profile) {
               @Override public PlayerSkin getSkin() {
                  return appearance.get().playerSkin();
               }
            };
            EquipmentSlot[] slots = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            this.armour.forEach((ix, s) -> {
               if (ix >= 0 && ix < 4) {
                  this.model.setItemSlot(slots[ix], s.copy());
               }
            });
            ProfileItems.Container inv = this.containers.get("inventory");
            if (inv != null) {
               ItemStack held = inv.items().get(0);

               for (int i = 0; held == null && i < 9; i++) {
                  held = inv.items().get(i);
               }

               if (held != null) {
                  this.model.setItemSlot(EquipmentSlot.MAINHAND, held.copy());
               }
            }

            return this.model;
         }
      }
   }

   protected String shownName() {
      String nick = this.nickOf(this.player);
      if (nick != null) {
         return nick;
      } else {
         UUID id = this.uuid();
         ClientPacketListener connection = this.minecraft == null ? null : this.minecraft.getConnection();
         PlayerInfo info = id != null && connection != null ? connection.getPlayerInfo(id) : null;
         String name = info == null ? "" : info.getProfile().name();
         return name != null && !name.isBlank() ? name : this.player;
      }
   }

   private UUID uuid() {
      String u = this.uuid.replace("-", "");
      if (u.length() == 32) {
         try {
            return new UUID(Long.parseUnsignedLong(u.substring(0, 16), 16), Long.parseUnsignedLong(u.substring(16), 16));
         } catch (NumberFormatException var3) {
         }
      }

      return UUID.nameUUIDFromBytes(("OfflinePlayer:" + this.player).getBytes(StandardCharsets.UTF_8));
   }

   private int section(GuiGraphicsExtractor g, String title, int x, int y) {
      Draw.round(g, x, y, 2, 8, 1, Theme.accent(x, y));
      Draw.text(g, this.font, "§l" + title, x + 6, y, Theme.TEXT);
      return y + 13;
   }

   private int muted(GuiGraphicsExtractor g, String text, int x, int y) {
      Draw.text(g, this.font, text, x, y, Theme.FAINT);
      return y + 12;
   }

   private int barRow(GuiGraphicsExtractor g, ProfileScreen.Bar b, int x, int y, int w, int mx, int my, boolean xpCurve) {
      boolean maxed = b.max > 0 && b.level >= b.max;
      String lv = b.max == 0 ? Text.compact(b.xp) + " xp" : String.valueOf(b.level);
      Draw.text(g, this.font, dev.zenith.ui.Draw.fit(font, b.name, Math.max(10, w - font.width(lv) - 5)), x, y, Theme.TEXT);
      Draw.textRight(g, this.font, lv, x + w, y, maxed ? Theme.bar(x + w, y, true) : Theme.TEXT);
      float fill = this.bars.to(b, b.progress);
      Draw.round(g, x, y + 10, w, 4, 2, Theme.OFF);
      int fw = fill <= 0 ? 0 : Math.max(4, Math.round(w * fill));

      for (int i = 0; i < fw; i += 2) {
         int cw = Math.min(2, fw - i);
         int c = Theme.bar(x + i, y, maxed);
         boolean end = i == 0 || i + 2 >= fw;
         Draw.rect(g, x + i, y + (end ? 11 : 10), cw, end ? 2 : 4, c);
      }

      if (Draw.inside(mx, my, x, y - 1, w, 15) && my >= this.bodyY && my < this.bodyY + this.bodyH) {
         String tip = xpCurve && b.next > 0.0
            ? b.name + " " + b.level + " §8· §f" + Text.compact(b.xp) + "§8 / " + Text.compact(b.next) + " xp to " + (b.level + 1)
            : b.name + " §8· §f" + Text.compact(b.xp) + " xp" + (maxed ? " §6max" : "");
         menuTip = MenuTooltip.plain(tip.replace("§8", "§7"));
      }

      return y + 18;
   }

   private int facts(GuiGraphicsExtractor g, List<String[]> rows, int x, int y, int w) {
      for (String[] r : rows) {
         Draw.text(g, this.font, dev.zenith.ui.Draw.fit(font, r[0], Math.max(10, w - font.width(r[1]) - 5)), x, y, Theme.MUTED);
         Draw.textRight(g, this.font, r[1], x + w, y, Theme.TEXT);
         y += 11;
      }

      return y + 2;
   }

   private void container(GuiGraphicsExtractor g, int mx, int my, float open) {
      ProfileItems.Container c = this.containers.get(this.tab);
      int gridW = 162;
      boolean inventory = this.tab.equals("inventory");
      int pages = 1;
      int contentW;
      int contentH;
      if (inventory) {
         contentW = gridW + 24;
         contentH = 78 + (this.equipment.isEmpty() ? 0 : 26);
      } else {
         int last = c.items().keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
         pages = Math.max(c.pageTitles().size(), last / 54 + 1);
         this.page = Math.clamp((long)this.page, 0, pages - 1);
         int rows = Math.max(1, (pages == 1 ? last : 53) / 9 + 1);
         int pagerRows = pages > 1 ? (pages + gridW / 15 - 1) / (gridW / 15) : 0;
         contentW = gridW;
         contentH = (pages > 1 ? (pagerRows - 1) * 14 + 28 : 0) + rows * 18;
      }

      float fit = Math.min((float)(this.bodyW - 8) / contentW, (float)(this.bodyH - 4) / contentH);
      boolean small = SMALL_GRIDS.contains(this.tab);
      float k = Math.clamp(fit * (small ? 0.6F : 0.8F), 1.0F, small ? 1.5F : 2.0F);
      int ox = this.bodyX + Math.round((this.bodyW - contentW * k) / 2.0F);
      int oy = this.bodyY + Math.max(0, Math.round((this.bodyH - 4 - contentH * k) / 2.0F));
      int lmx = Math.round((mx - ox) / k);
      int lmy = Math.round((my - oy) / k);
      int firstHit = this.hits.size();
      this.pagerTip = null;
      Matrix3x2fStack pose = g.pose();
      pose.pushMatrix();
      pose.translate(ox, oy);
      pose.scale(k, k);
      int gx = inventory ? 24 : 0;
      int gy = 0;
      ItemStack[] hovered = new ItemStack[1];
      if (inventory) {
         for (int i = 0; i < 4; i++) {
            this.cell(g, gx - 24, gy + i * 18, 100 + i, this.armour.get(i), lmx, lmy, open, hovered);
         }

         for (int i = 0; i < 27; i++) {
            this.cell(g, gx + i % 9 * 18, gy + i / 9 * 18, i, c.items().get(9 + i), lmx, lmy, open, hovered);
         }

         for (int i = 0; i < 9; i++) {
            this.cell(g, gx + i * 18, gy + 54 + 6, 27 + i, c.items().get(i), lmx, lmy, open, hovered);
         }

         if (!this.equipment.isEmpty()) {
            int ey = gy + 72 + 14;
            int i = 0;
            Draw.text(g, this.font, "Equipment", gx - 24, ey + 5, Theme.FAINT);

            for (ItemStack s : this.equipment.values()) {
               this.cell(g, gx + 36 + i++ * 18, ey, 200 + i, s, lmx, lmy, open, hovered);
            }
         }
      } else {
         if (pages > 1) {
            gy = this.pager(g, c, pages, gx, gy, gridW, lmx, lmy);
         }

         int shown = pages == 1 ? Math.max(1, c.items().keySet().stream().mapToInt(Integer::intValue).max().orElse(0) / 9 + 1) * 9 : 54;

         for (int i = 0; i < Math.min(shown, 54); i++) {
            this.cell(g, gx + i % 9 * 18, gy + i / 9 * 18, i, c.items().get(this.page * 54 + i), lmx, lmy, open, hovered);
         }
      }

      pose.popMatrix();

      for (int i = firstHit; i < this.hits.size(); i++) {
         ProfileScreen.Hit h = this.hits.get(i);
         this.hits
            .set(i, new ProfileScreen.Hit(ox + Math.round(h.x() * k), oy + Math.round(h.y() * k), Math.round(h.w() * k), Math.round(h.h() * k), h.action()));
      }

      if (hovered[0] != null) {
         this.itemTooltip(g, hovered[0], mx, my);
      } else if (this.pagerTip != null) {
         menuTip = MenuTooltip.plain(pagerTip);
      }
   }

   private void cell(GuiGraphicsExtractor g, int x, int y, int key, ItemStack s, int mx, int my, float open, ItemStack[] hovered) {
      boolean over = Draw.inside(mx, my, x, y, 17, 17);
      float h = this.cells.to(key, over);
      Draw.round(g, x, y, 17, 17, Anim.lerpColor(s == null ? 0x14FFFFFF : 0x28FFFFFF, 0x60FFFFFF, h));
      if (s != null && !(open < 0.5F) && !this.modal()) {
         g.item(s, x, y);
         g.itemDecorations(this.font, s, x, y);
         if (!this.queryF.isEmpty()) {
            if (this.matches(s)) {
               Draw.outline(g, x - 1, y - 1, 19, 19, Theme.ACCENT);
            } else {
               Draw.rect(g, x, y, 17, 17, Draw.alpha(Theme.PANEL & 16777215, 0.75F));
            }
         }

         if (over) {
            hovered[0] = s;
         }
      }
   }

   private int pager(GuiGraphicsExtractor g, ProfileItems.Container c, int pages, int gx, int gy, int gridW, int mx, int my) {
      int x = gx;
      int y = gy;
      int perRow = gridW / 15;

      for (int i = 0; i < pages; i++) {
         if (i > 0 && i % perRow == 0) {
            x = gx;
            y += 14;
         }

         int p = i;
         boolean sel = p == this.page;
         float h = this.hover.to("page" + p, sel || Draw.inside(mx, my, x, y, 13, 12));
         Draw.round(g, x, y, 13, 12, 4, sel ? Theme.accent(x, y) : Anim.lerpColor(Theme.FIELD, Theme.FIELD_HOVER, h));
         if (!this.queryF.isEmpty() && !sel && this.pageMatches(c, p)) {
            Draw.outline(g, x - 1, y - 1, 15, 14, Theme.ACCENT);
         }

         Draw.textCentered(g, this.font, String.valueOf(p + 1), x + 7, y + 2, sel ? Theme.TEXT : Theme.MUTED);
         if (!sel && Draw.inside(mx, my, x, y, 13, 12) && p < c.pageTitles().size()) {
            this.pagerTip = c.pageTitles().get(p);
         }

         this.hits.add(new ProfileScreen.Hit(x, y, 13, 12, () -> this.page = p));
         x += 15;
      }

      String title = this.page < c.pageTitles().size() ? c.pageTitles().get(this.page) : "Page " + (this.page + 1);
      Draw.text(g, this.font, title, gx, y + 16, Theme.MUTED);
      return y + 28;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (tab.equals("settings") && !modal() && style.click(font, event.x(), event.y())) return true;
      if (this.overlayMousePressed(event)) {
         return true;
      } else {
         this.typing = this.searchX >= 0 && Draw.inside(event.x(), event.y(), this.searchX, this.searchY, 110, 16);
         if (this.typing) {
            this.queryF.click(this.font, this.searchX, 110, event.x(), dev.zenith.ui.TextField.shiftHeld());
            return true;
         } else {
            for (int i = this.hits.size() - 1; i >= 0; i--) {
               ProfileScreen.Hit h = this.hits.get(i);
               if (Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) {
                  h.action.run();
                  return true;
               }
            }

            return super.mouseClicked(event, doubleClick);
         }
      }
   }

   @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
      return style.drag(e.x(), e.y()) || super.mouseDragged(e, dx, dy);
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      style.release();
      this.overlayMouseReleased();
      return super.mouseReleased(event);
   }

   public boolean mouseScrolled(double mx, double my, double dx, double dy) {
      if (this.overlayScroll(mx, my, dy)) {
         return true;
      } else {
         if (this.tab.equals("settings")) return true;
         if (this.tab.equals("overview")) {
            this.scroll -= dy * 20.0;
         } else {
            this.page += dy < 0.0 ? 1 : -1;
         }

         return true;
      }
   }

   public boolean keyPressed(KeyEvent event) {
      if (style.key(event)) return true;
      if (this.typing && !this.overlayOpen()) {
         if (this.queryF.key(event)) {
            this.searched();
         } else if (event.key() == 256 || event.key() == 257 || event.key() == 335) {
            this.typing = false;
         }

         return true;
      } else {
         return !this.overlayOpen() ? super.keyPressed(event) : this.overlayKey(event);
      }
   }

   public boolean charTyped(CharacterEvent event) {
      if (style.input(event.codepointAsString())) return true;
      if (this.typing && !this.overlayOpen()) {
         this.queryF.type(event.codepointAsString());

         this.searched();
         return true;
      } else {
         return !this.overlayOpen() ? super.charTyped(event) : this.overlayChar(event);
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   private static boolean isNumber(JsonElement e) {
      return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber();
   }

   private static int num(JsonObject o, String key) {
      return isNumber(o.get(key)) ? o.get(key).getAsInt() : 0;
   }

   private record Bar(String name, int level, int max, float progress, double xp, double next) {
   }

   public record Hit(int x, int y, int w, int h, Runnable action) {
   }

   private record Tab(String id, String title, ItemStack icon) {
   }
}
