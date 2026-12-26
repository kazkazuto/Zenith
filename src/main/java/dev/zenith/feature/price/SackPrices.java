package dev.zenith.feature.price;

import dev.zenith.Config;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.profile.Catalog;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.HudStyle;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterExtract;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterTick;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseClick;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.AllowMouseScroll;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.Slot;

public final class SackPrices extends Feature {
   private static final Pattern SACK = Pattern.compile("^(?:[\\w' ]+ Sack|Sack of Sacks)$");
   private static final String ALL = "Sack of Sacks";
   private static final int WIDTH = 150;
   private static final int TOP = 46;
   private static final int ROW = 11;
   private static final int GAP = 6;
   private final ChoiceSetting<SackPrices.Shop> market = this.add(
      new ChoiceSetting<>(
         "market",
         "Sell to",
         "Who the sacks are priced for: a shop (NPC), an instant sell on the Bazaar (BZ), or the lowest buy it now (AH), and this week's usual sale price when nobody is selling one. The panel's buttons change it too.",
         SackPrices.Shop.NPC
      )
   );
   private final Map<String, Integer> sacks = new TreeMap<>();
   private boolean told;
   private int[] box;
   private int scroll;

   public SackPrices() {
      super(
         "sackPrices",
         "Sack Value",
         "Beside your sacks: what everything in them sells for to an NPC, on the Bazaar and in the Auction House.",
         Category.INVENTORY,
         true
      );
   }

   @Override
   public void init() {
      ZenithChannel.listen("sacks", reply -> {
         this.sacks.clear();
         this.sacks.putAll(reply.counts("sacks"));
         this.told = true;
      });
      ScreenEvents.AFTER_INIT.register((AfterInit)(mc, screen, w, h) -> {
         String title = Text.plain(screen.getTitle()).trim();
         if (screen instanceof AbstractContainerScreen<?> menu && SACK.matcher(title).matches()) {
            this.scroll = 0;
            this.box = null;
            ScreenEvents.afterTick(screen).register((AfterTick)s -> {
               if (this.enabled()) {
                  ZenithChannel.request("sacks");
               }
            });
            ScreenEvents.afterExtract(screen).register((AfterExtract)(s, g, mx, my, delta) -> {
               if (this.enabled()) {
                  this.draw(g, menu, title, mx, my, w, h);
               }
            });
            ScreenMouseEvents.allowMouseClick(screen).register((AllowMouseClick)(s, click) -> !this.enabled() || !this.click(click.x(), click.y()));
            ScreenMouseEvents.allowMouseScroll(screen).register((AllowMouseScroll)(s, x, y, dx, dy) -> {
               if (this.enabled() && this.over(x, y)) {
                  this.scroll = Math.max(0, this.scroll - (int)Math.signum(dy) * 2);
                  return false;
               } else {
                  return true;
               }
            });
         }
      });
   }

   private boolean over(double x, double y) {
      return this.box != null && Draw.inside(x, y, this.box[0], this.box[1], this.box[2], this.box[3]);
   }

   private boolean click(double x, double y) {
      if (!this.over(x, y)) {
         return false;
      } else {
         for (SackPrices.Shop shop : SackPrices.Shop.values()) {
            if (Draw.inside(x, y, this.buttonX(shop), this.box[1] + 18, this.buttonWidth(), 13)) {
               this.pick(shop);
            }
         }

         return true;
      }
   }

   private void pick(SackPrices.Shop shop) {
      while (this.market.get() != shop) {
         this.market.cycle(1);
      }

      this.scroll = 0;
      Config.save();
   }

   private int buttonWidth() {
      return (this.box[2] - 12 - 6) / 3;
   }

   private int buttonX(SackPrices.Shop shop) {
      return this.box[0] + 6 + shop.ordinal() * (this.buttonWidth() + 3);
   }

   private double price(String id) {
      return switch ((SackPrices.Shop)this.market.get()) {
         case NPC -> Catalog.npcSell(id);
         case BZ -> bazaar(id);
         case AH -> listed(id);
      };
   }

   private static double bazaar(String id) {
      Market.Orders orders = Market.bazaar(id);
      return orders == null ? 0.0 : orders.sell();
   }

   private static double listed(String id) {
      Long lowest = Market.listed(id);
      return lowest == null ? Market.soldFor(id) : lowest.longValue();
   }

   private Map<String, Integer> shown(AbstractContainerScreen<?> menu, String title) {
      if (title.equals("Sack of Sacks")) {
         return this.sacks;
      } else {
         LocalPlayer player = Minecraft.getInstance().player;
         Set<String> names = new HashSet<>();

         for (Slot slot : menu.getMenu().slots) {
            if (player != null && slot.container != player.getInventory()) {
               names.add(Items.name(slot.getItem()).strip());
            }
         }

         Map<String, Integer> out = new TreeMap<>(this.sacks);
         out.keySet().removeIf(id -> !names.contains(name(id)));
         return out;
      }
   }

   private static String name(String id) {
      Catalog.Item item = Catalog.item(id);
      return item == null ? id.replace('_', ' ') : item.name();
   }

   private void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, String title, int mx, int my, int screenW, int screenH) {
      Font font = Minecraft.getInstance().font;
      ContainerScreenAccess place = (ContainerScreenAccess)menu;
      SackValue value = SackValue.of(this.shown(menu, title), this::price);
      int w = Math.min(150, place.zenith$leftPos() - 6 - 2);
      int x = place.zenith$leftPos() - 6 - w;
      int y = Math.max(2, place.zenith$topPos());
      int fit = Math.max(1, Math.min(value.lines().size(), (screenH - y - 46 - 18) / 11));
      this.scroll = Math.clamp((long)this.scroll, 0, Math.max(0, value.lines().size() - fit));
      int h = 46 + fit * 11 + (value.unsold() > 0 ? 11 : 0) + 5;
      this.box = new int[]{x, y, w, h};
      Draw.round(g, x, y, w, h, 4, -267382762);
      HudStyle.panel(g, x, y, w, h);
      Draw.text(g, font, "Sack value", x + 7, y + 6, HudStyle.accent(x, y));

      for (SackPrices.Shop shop : SackPrices.Shop.values()) {
         int at = this.buttonX(shop);
         boolean on = this.market.get() == shop;
         boolean hover = Draw.inside(mx, my, at, y + 18, this.buttonWidth(), 13);
         Draw.round(g, at, y + 18, this.buttonWidth(), 13, 3, on ? -12611761 : (hover ? -11908520 : -13882314));
         Draw.textCentered(g, font, shop.name(), at + this.buttonWidth() / 2, y + 21, !on && !hover ? -5197636 : -1);
      }

      if (!this.told) {
         Draw.text(g, font, Draw.fit(font, ZenithChannel.on() ? "Reading your sacks..." : "Needs /zenith on", w - 14), x + 7, y + 35, -5197636);
      } else {
         Draw.text(g, font, "Total", x + 7, y + 35, -1);
         Draw.textRight(g, font, "§6" + PriceMath.coins(value.total()), x + w - 7, y + 35, -1);
         int row = y + 46;

         for (SackValue.Line line : value.lines().subList(this.scroll, Math.min(value.lines().size(), this.scroll + fit))) {
            String coins = PriceMath.coins(line.total());
            Draw.text(g, font, Draw.fit(font, "§7" + line.count() + "x §f" + name(line.id()), w - 20 - font.width(coins)), x + 7, row, -1);
            Draw.textRight(g, font, "§6" + coins, x + w - 7, row, -1);
            row += 11;
         }

         if (value.unsold() > 0) {
            Draw.text(g, font, Draw.fit(font, "§8" + value.unsold() + " without a price here", w - 14), x + 7, row, -1);
         }
      }
   }

   static enum Shop {
      NPC,
      BZ,
      AH;
   }
}
