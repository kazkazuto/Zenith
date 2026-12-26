package dev.zenith.hoard;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Dust {
   private static final int MOST = 170;
   private static final Random RANDOM = new Random();
   private final List<Dust.Bit> bits = new ArrayList<>();

   private Dust.Bit add(String sprite, int size, float x, float y, float dx, float dy, float weight, float scale, float life, int color) {
      if (this.bits.size() >= 170) {
         this.bits.removeFirst();
      }

      Dust.Bit bit = new Dust.Bit();
      bit.sprite = sprite;
      bit.size = size;
      bit.x = x;
      bit.y = y;
      bit.dx = dx;
      bit.dy = dy;
      bit.weight = weight;
      bit.scale = scale;
      bit.life = life;
      bit.color = color;
      bit.turn = RANDOM.nextFloat() * 6.28F;
      bit.spin = (RANDOM.nextFloat() - 0.5F) * 14.0F;
      this.bits.add(bit);
      return bit;
   }

   private static float around(float spread) {
      return (RANDOM.nextFloat() - 0.5F) * 2.0F * spread;
   }

   void coins(float x, float y, int count, float force) {
      for (int i = 0; i < count; i++) {
         this.add(
            "icon/coin",
            32,
            x + around(60.0F),
            y + around(4.0F),
            around(force * 0.9F),
            -force * (0.5F + RANDOM.nextFloat() * 0.7F),
            420.0F,
            0.22F + RANDOM.nextFloat() * 0.14F,
            1.5F,
            -1
         );
      }
   }

   void sparks(float x, float y, int count, float force, int color) {
      for (int i = 0; i < count; i++) {
         this.add(null, 1, x, y, around(force), around(force), 40.0F, 1.0F + RANDOM.nextFloat() * 1.4F, 0.35F + RANDOM.nextFloat() * 0.4F, color);
      }
   }

   void crumbs(float x, float y, int count, int color) {
      for (int i = 0; i < count; i++) {
         this.add(
            "ticket/crumb_" + RANDOM.nextInt(6),
            6,
            x + around(4.0F),
            y + around(4.0F),
            around(45.0F),
            -10.0F - RANDOM.nextFloat() * 50.0F,
            330.0F,
            0.8F + RANDOM.nextFloat() * 0.5F,
            0.8F,
            color
         );
      }
   }

   void embers(float x, float y, float width, int color) {
      this.add(null, 1, x + RANDOM.nextFloat() * width, y, around(8.0F), -14.0F - RANDOM.nextFloat() * 24.0F, -6.0F, 1.0F + RANDOM.nextFloat(), 1.6F, color).spin = 0.0F;
   }

   void fly(String icon, float x, float y, float toX, float toY, float life) {
      Dust.Bit bit = this.add("icon/" + icon, 32, x, y, (toX - x) / life, (toY - y) / life - 60.0F * life, 120.0F, 0.4F, life, -1);
      bit.spin = 3.0F;
   }

   void draw(float dt) {
      for (int i = this.bits.size() - 1; i >= 0; i--) {
         Dust.Bit bit = this.bits.get(i);
         bit.age += dt;
         if (!(bit.age >= bit.life) && !(bit.y > 380.0F)) {
            bit.dy = bit.dy + bit.weight * dt;
            bit.x = bit.x + bit.dx * dt;
            bit.y = bit.y + bit.dy * dt;
            bit.turn = bit.turn + bit.spin * dt;
            float left = 1.0F - bit.age / bit.life;
            int color = Paint.alpha(bit.color, Math.min(1.0F, left * 2.5F));
            if (bit.sprite == null) {
               Paint.rect(bit.x - bit.scale / 2.0F, bit.y - bit.scale / 2.0F, bit.scale, bit.scale, color);
            } else {
               Paint.sprite(bit.sprite, bit.x, bit.y, bit.size, bit.size, bit.scale, bit.scale, bit.turn, color);
            }
         } else {
            this.bits.remove(i);
         }
      }
   }

   private static final class Bit {
      String sprite;
      int size;
      int color;
      float x;
      float y;
      float dx;
      float dy;
      float weight;
      float turn;
      float spin;
      float scale;
      float age;
      float life;
   }
}
