package dev.zenith.testmode;

import dev.zenith.feature.price.Tracker;
import dev.zenith.mixin.BossBarAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Display.BillboardConstraints;
import net.minecraft.world.entity.Display.ItemDisplay;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;

final class Props {
   private static final int FIRST = -770000;
   private static final int CELL = 16;
   private static final int PITCH = 20;
   private static final int EDGE = 14;
   private static final MapId MAP = new MapId(-7701);
   private static final int NORMAL = 63;
   private static final int GREEN = 30;
   private static final int DOOR = 63;
   private static final String[] ROOMS = new String[]{"NPNNB", "NNMNN", "TNNNF", "NNPNN", "NENNN"};
   private static final List<Entity> ENTITIES = new ArrayList<>();
   private static final List<UUID> BARS = new ArrayList<>();
   private static LerpingBossEvent bar;
   static MapId map;

   private Props() {
   }

   private static Minecraft mc() {
      return Minecraft.getInstance();
   }

   private static <E extends Entity> E place(E entity, Vec3 at) {
      entity.setId(-770000 - ENTITIES.size());
      entity.setPos(at.x, at.y, at.z);
      entity.setOldPosAndRot();
      ENTITIES.add(entity);
      mc().level.addEntity(entity);
      return entity;
   }

   static void remove(Entity entity) {
      if (mc().level != null && mc().level.getEntity(entity.getId()) == entity) {
         mc().level.removeEntity(entity.getId(), RemovalReason.DISCARDED);
      }
   }

   static void clearEntities() {
      ENTITIES.forEach(Props::remove);
      ENTITIES.clear();
   }

   static void clear() {
      clearEntities();
      Map<UUID, LerpingBossEvent> events = ((BossBarAccess)mc().gui.getBossOverlay()).zenith$events();
      BARS.forEach(events::remove);
      BARS.clear();
      bar = null;
      map = null;
   }

   private static Vec3 ahead(double blocks) {
      Vec3 look = Vec3.directionFromRotation(0.0F, mc().player.getYRot());
      return mc().player.position().add(look.scale(blocks));
   }

   private static void label(Vec3 at, String text) {
      TextDisplay label = new TextDisplay(EntityType.TEXT_DISPLAY, mc().level);
      label.setText(Component.literal(text));
      label.setBillboardConstraints(BillboardConstraints.CENTER);
      place(label, at);
   }

   private static void item(Vec3 at, ItemStack stack) {
      ItemDisplay item = new ItemDisplay(EntityType.ITEM_DISPLAY, mc().level);
      item.setItemStack(stack);
      place(item, at);
   }

   static ItemStack stack(String name) {
      ItemStack made = Tracker.itemFor(name);
      return made != null && !made.isEmpty() ? made : new ItemStack(Items.CHEST);
   }

   static void ground(String name) {
      clearEntities();
      Vec3 at = ahead(4.0).add(0.0, 0.6, 0.0);
      item(at, stack(name));
      label(at.add(0.0, 0.45, 0.0), "§f1x §6" + name);
   }

   static Vec3 star(int number, int of) {
      clearEntities();
      Vec3 at = floor(12 + number * 4);
      item(at.add(0.0, 0.5, 0.0), new ItemStack(Items.GLOWSTONE));
      label(at.add(0.0, 2.2, 0.0), "§d✦ Fallen Star §7" + number + "/" + of + "\n§7Mine it with your §dOrion pick");
      return at;
   }

   private static Vec3 floor(double blocks) {
      ClientLevel level = mc().level;
      Vec3 from = mc().player.position();

      for (int turn = 0; turn < 12; turn++) {
         Vec3 at = from.add(Vec3.directionFromRotation(0.0F, mc().player.getYRot() + turn * 30 * (turn % 2 == 0 ? 1 : -1)).scale(blocks));

         for (int down = 5; down >= -10; down--) {
            BlockPos block = BlockPos.containing(at.x, from.y + down, at.z);
            if (!level.getBlockState(block).getCollisionShape(level, block).isEmpty()
               && level.getBlockState(block.above()).isAir()
               && level.getBlockState(block.above(2)).isAir()) {
               return Vec3.atBottomCenterOf(block.above());
            }
         }
      }

      return ahead(blocks);
   }

   static List<Entity> blazes(int... healths) {
      List<Entity> out = new ArrayList<>();
      Vec3 middle = ahead(9.0).add(0.0, 3.5, 0.0);
      Vec3 side = Vec3.directionFromRotation(0.0F, mc().player.getYRot() + 90.0F);

      for (int i = 0; i < healths.length; i++) {
         Props.StillBlaze blaze = new Props.StillBlaze(mc().level);
         blaze.setNoGravity(true);
         blaze.setSilent(true);
         blaze.setCustomName(Component.literal("§cBlaze §a" + String.format("%,d", healths[i]) + "§f/§a" + String.format("%,d", healths[i]) + "§c❤"));
         blaze.setCustomNameVisible(true);
         out.add(place(blaze, middle.add(side.scale((i - healths.length / 2) * 2.6)).add(0.0, i % 2 * 1.4, 0.0)));
      }

      return out;
   }

   static void bar(String name, BossBarColor colour, float progress) {
      bar = new LerpingBossEvent(UUID.randomUUID(), Component.literal(name), progress, colour, BossBarOverlay.PROGRESS, false, false, false);
      BARS.add(bar.getId());
      ((BossBarAccess)mc().gui.getBossOverlay()).zenith$events().put(bar.getId(), bar);
   }

   static void onlyBar(String name, BossBarColor colour, float progress) {
      if (bar != null) {
         ((BossBarAccess)mc().gui.getBossOverlay()).zenith$events().remove(bar.getId());
      }

      bar(name, colour, progress);
   }

   static void bar(String name, float progress) {
      bar.setName(Component.literal(name));
      bar.setProgress(progress);
   }

   static void bar(String name, BossBarColor colour) {
      bar.setName(Component.literal(name));
      bar.setColor(colour);
   }

   static int rooms() {
      return ROOMS.length * ROOMS[0].length();
   }

   static void dungeon(int cleared) {
      MapItemSavedData data = MapItemSavedData.createForClient((byte)0, false, mc().level.dimension());
      int ticks = 0;

      for (int row = 0; row < ROOMS.length; row++) {
         for (int column = 0; column < ROOMS[row].length(); column++) {
            int x = 14 + column * 20;
            int y = 14 + row * 20;
            char room = ROOMS[row].charAt(column);

            int colour = switch (room) {
               case 'B' -> 18;
               default -> 63;
               case 'E' -> 30;
               case 'F' -> 82;
               case 'M' -> 74;
               case 'P' -> 66;
               case 'T' -> 62;
            };
            fill(data, x, y, 16, 16, colour);
            if (column + 1 < ROOMS[row].length()) {
               fill(data, x + 16, y + 6, 4, 4, 63);
            }

            if (row + 1 < ROOMS.length) {
               fill(data, x + 6, y + 16, 4, 4, 63);
            }

            if (room != 'E' && ticks++ < cleared) {
               fill(data, x + 6, y + 6, 4, 4, 30);
            }
         }
      }

      mc().level.overrideMapData(MAP, data);
      map = MAP;
   }

   private static void fill(MapItemSavedData data, int x, int y, int w, int h, int colour) {
      for (int row = y; row < y + h; row++) {
         for (int column = x; column < x + w; column++) {
            data.colors[row * 128 + column] = (byte)colour;
         }
      }
   }

   private static final class StillBlaze extends Blaze {
      StillBlaze(ClientLevel level) {
         super(EntityType.BLAZE, level);
      }

      public boolean isPickable() {
         return false;
      }

      public boolean isPushable() {
         return false;
      }
   }
}
