package dev.zenith.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.scene.DropScenes;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

public final class DropPreviewScreen extends Screen {
   private static final String[][] SCENES = new String[][]{
      {"Necron's Handle", "CRAZY RARE"},
      {"Phoenix", "PET"},
      {"Golden Egg", "RNGESUS"},
      {"Void Core", "RNGESUS"},
      {"Warden Heart", "CRAZY RARE"},
      {"Judgement Core", "CRAZY RARE"},
      {"Frozen Core", "RNGESUS"},
      {"Warden Core", "LEGENDARY"}
   };
   private final Screen parent;
   private final DropPreviewScreen.Kind kind;
   private int index = -1;
   private String label = "";
   private static final String PHOENIX_TEXTURE = "eyJ0ZXh0dXJlcyI6IHsiU0tJTiI6IHsidXJsIjogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMjNhYWY3YjFhNzc4OTQ5Njk2Y2I5OWQ0ZjA0YWQxYWE1MThjZWVlMjU2YzcyZTVlZDY1YmZhNWMyZDg4ZDllIn19fQ==";
   private static final String WARDEN_HEART_TEXTURE = "ewogICJ0aW1lc3RhbXAiIDogMTYxMDQwMjM1OTkxMSwKICAicHJvZmlsZUlkIiA6ICJiYjdjY2E3MTA0MzQ0NDEyOGQzMDg5ZTEzYmRmYWI1OSIsCiAgInByb2ZpbGVOYW1lIiA6ICJsYXVyZW5jaW8wMSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS8xOWEzYjVmYWIwMWRmYWJmMWY4YTgxNDQ0MGE4Y2U4MGRlMTA5YjEzNWE1MWFlZjIyNWM5ZWU5OGZlNDQ3ZTAiCiAgICB9CiAgfQp9";
   private static final String JUDGEMENT_CORE_TEXTURE = "ewogICJ0aW1lc3RhbXAiIDogMTY1ODkwNDIzNTQ3MywKICAicHJvZmlsZUlkIiA6ICIxNDU1MDNhNDRjZmI0NzcwYmM3NWNjMTRjYjUwMDE4NyIsCiAgInByb2ZpbGVOYW1lIiA6ICJMaWtlbHlFcmljIiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzk1ZjM3MjZmNmJmYmM4MWYwNzAyNWYxZDZjYmVjN2Y4ZjdmYTdhYmRmM2EwYTg2YjgxOTdlMDkyMjE0ODYwYmEiCiAgICB9CiAgfQp9";
   private static final String WARDEN_CORE_TEXTURE = "eyJ0aW1lc3RhbXAiOjE1ODc4NTE2MTE5NDksInByb2ZpbGVJZCI6ImIwZDczMmZlMDBmNzQwN2U5ZTdmNzQ2MzAxY2Q5OGNhIiwicHJvZmlsZU5hbWUiOiJPUHBscyIsInNpZ25hdHVyZVJlcXVpcmVkIjp0cnVlLCJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZTVlYjBiZDg1YWFkZGYwZDI5ZWQwODJlYWMwM2ZjYWRlNDNkMGVlODAzYjBlODE2MmFkZDI4YTYzNzlmYjU0ZSIsIm1ldGFkYXRhIjp7Im1vZGVsIjoic2xpbSJ9fX19";

   public DropPreviewScreen(Screen parent, DropPreviewScreen.Kind kind) {
      super(Component.literal("Drop preview"));
      this.parent = parent;
      this.kind = kind;
   }

   protected void init() {
      if (this.index < 0) {
         this.next();
      }
   }

   private void next() {
      if (this.kind == DropPreviewScreen.Kind.POPUP) {
         this.label = DropAlerts.previewNext();
      } else {
         this.index = (this.index + 1) % SCENES.length;
         this.play();
      }

      if (this.kind == DropPreviewScreen.Kind.POPUP) {
         this.index = Math.max(this.index, 0);
      }
   }

   private void play() {
      if (this.kind == DropPreviewScreen.Kind.POPUP) {
         this.label = DropAlerts.previewAgain();
      } else {
         String[] s = SCENES[this.index];
         ItemStack stack = stand(this.index);
         DropScenes.preview(s[1], s[0], () -> stack);
         this.label = s[0];
      }
   }

   public static ItemStack stand(int i) {
      ItemStack st;
      String name;
      String rarity;
      int color;
      switch (i) {
         case 0:
            st = new ItemStack(Items.STICK);
            name = "Necron's Handle";
            rarity = "EPIC";
            color = 11141290;
            break;
         case 1:
            st = phoenixHead();
            name = "[Lvl 1] Phoenix";
            rarity = "LEGENDARY PET";
            color = 16755200;
            break;
         case 2:
            st = new ItemStack(Items.DRAGON_EGG);
            name = "Golden Egg";
            rarity = "MYTHIC";
            color = 16733695;
            break;
         case 3:
         default:
            st = new ItemStack(Items.HEART_OF_THE_SEA);
            name = "Void Core";
            rarity = "DIVINE";
            color = 5636095;
            break;
         case 4:
            st = head(
               "ewogICJ0aW1lc3RhbXAiIDogMTYxMDQwMjM1OTkxMSwKICAicHJvZmlsZUlkIiA6ICJiYjdjY2E3MTA0MzQ0NDEyOGQzMDg5ZTEzYmRmYWI1OSIsCiAgInByb2ZpbGVOYW1lIiA6ICJsYXVyZW5jaW8wMSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS8xOWEzYjVmYWIwMWRmYWJmMWY4YTgxNDQ0MGE4Y2U4MGRlMTA5YjEzNWE1MWFlZjIyNWM5ZWU5OGZlNDQ3ZTAiCiAgICB9CiAgfQp9",
               "Warden Heart"
            );
            name = "Warden Heart";
            rarity = "LEGENDARY";
            color = 16755200;
            break;
         case 5:
            st = head(
               "ewogICJ0aW1lc3RhbXAiIDogMTY1ODkwNDIzNTQ3MywKICAicHJvZmlsZUlkIiA6ICIxNDU1MDNhNDRjZmI0NzcwYmM3NWNjMTRjYjUwMDE4NyIsCiAgInByb2ZpbGVOYW1lIiA6ICJMaWtlbHlFcmljIiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzk1ZjM3MjZmNmJmYmM4MWYwNzAyNWYxZDZjYmVjN2Y4ZjdmYTdhYmRmM2EwYTg2YjgxOTdlMDkyMjE0ODYwYmEiCiAgICB9CiAgfQp9",
               "Judgement Core"
            );
            name = "Judgement Core";
            rarity = "LEGENDARY";
            color = 16755200;
            break;
         case 6:
            st = frozenCore();
            name = "Frozen Core";
            rarity = "LEGENDARY";
            color = 16755200;
            break;
         case 7:
            st = held(
               "Warden Core",
               head(
                  "eyJ0aW1lc3RhbXAiOjE1ODc4NTE2MTE5NDksInByb2ZpbGVJZCI6ImIwZDczMmZlMDBmNzQwN2U5ZTdmNzQ2MzAxY2Q5OGNhIiwicHJvZmlsZU5hbWUiOiJPUHBscyIsInNpZ25hdHVyZVJlcXVpcmVkIjp0cnVlLCJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZTVlYjBiZDg1YWFkZGYwZDI5ZWQwODJlYWMwM2ZjYWRlNDNkMGVlODAzYjBlODE2MmFkZDI4YTYzNzlmYjU0ZSIsIm1ldGFkYXRhIjp7Im1vZGVsIjoic2xpbSJ9fX19",
                  "Warden Core"
               )
            );
            name = "Warden Core";
            rarity = "LEGENDARY";
            color = 16755200;
      }

      if (!st.has(DataComponents.CUSTOM_NAME) || i != 7) {
         st.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(sty -> sty.withColor(color).withItalic(false)));
      }

      st.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(rarity).withStyle(sty -> sty.withColor(color).withBold(true).withItalic(false)))));
      return st;
   }

   private static ItemStack held(String name, ItemStack other) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         for (ItemStack s : player.getInventory().getNonEquipmentItems()) {
            if (dev.zenith.core.Items.name(s).contains(name)) {
               return s.copy();
            }
         }
      }

      return other;
   }

   private static ItemStack frozenCore() {
      ItemStack st = held("Frozen Core", new ItemStack(Items.HEART_OF_THE_SEA));
      Identifier model = Identifier.fromNamespaceAndPath("dragsim", "f1/frozen_core");
      ResourceManager files = Minecraft.getInstance().getResourceManager();
      if (st.is(Items.HEART_OF_THE_SEA) && files.getResource(model.withPath(p -> "items/" + p + ".json")).isPresent()) {
         st.set(DataComponents.ITEM_MODEL, model);
      }

      return st;
   }

   private static ItemStack phoenixHead() {
      return head(
         "eyJ0ZXh0dXJlcyI6IHsiU0tJTiI6IHsidXJsIjogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMjNhYWY3YjFhNzc4OTQ5Njk2Y2I5OWQ0ZjA0YWQxYWE1MThjZWVlMjU2YzcyZTVlZDY1YmZhNWMyZDg4ZDllIn19fQ==",
         "Phoenix"
      );
   }

   private static ItemStack head(String texture, String owner) {
      ItemStack st = new ItemStack(Items.PLAYER_HEAD);

      try {
         JsonObject o = new JsonObject();
         JsonArray id = new JsonArray();
         int hsh = texture.hashCode();

         for (int v : new int[]{1514085408 ^ hsh, 1854622993, -1674936573 ^ owner.hashCode(), 1264703973}) {
            id.add(v);
         }

         o.add("id", id);
         o.addProperty("name", owner.replace(" ", "").replace("'", ""));
         JsonArray props = new JsonArray();
         JsonObject t = new JsonObject();
         t.addProperty("name", "textures");
         t.addProperty("value", texture);
         props.add(t);
         o.add("properties", props);
         ResolvableProfile.CODEC.parse(JsonOps.INSTANCE, o).result().ifPresent(pr -> st.set(DataComponents.PROFILE, pr));
      } catch (Exception var10) {
      }

      return st;
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
      super.extractRenderState(g, mouseX, mouseY, partialTick);
      String hint = "Previewing: "
         + this.label
         + "   ·   Right-click: next "
         + (this.kind == DropPreviewScreen.Kind.POPUP ? "rarity" : "scene")
         + "   ·   Left-click: again   ·   Esc: back to menu";
      int y = this.height - 6;

      for (String text : Draw.wrap(this.font, hint, this.width - 24).reversed()) {
         int w = this.font.width(text) + 16;
         y -= 16;
         Draw.round(g, (this.width - w) / 2, y, w, 16, 5, -1341124588);
         Draw.textCentered(g, this.font, text, this.width / 2, y + 4, -1644818);
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() == 1) {
         this.next();
      } else if (event.button() == 0) {
         this.play();
      }

      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      if (event.key() == 256) {
         this.onClose();
         return true;
      } else {
         return super.keyPressed(event);
      }
   }

   public void onClose() {
      DropScenes.stop();
      DropAlerts.stopPreview();
      this.minecraft.setScreen(this.parent);
   }

   public boolean isPauseScreen() {
      return false;
   }

   public static enum Kind {
      POPUP,
      SCENE;
   }
}
