package dev.zenith.feature.scene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

record GambleSpin(List<String> strip, int target, double landing, long millis) {
   static final int TARGET = 34;
   static final int AFTER = 6;
   static final int WEDGES = 12;
   static final int CARDS = 5;
   private static final int TURNS = 4;
   private static final double RISE = 0.12;
   private static final double DRAG = 1.6;
   private static final double WHOLE = 0.3984615384615384;

   static GambleSpin reel(List<String> pool, String result, long millis, double wobble, Random random) {
      List<String> strip = new ArrayList<>();

      for (int i = 0; i < 40; i++) {
         String next = pool.get(random.nextInt(pool.size()));
         if (i > 0 && pool.size() > 1) {
            while (next.equals(strip.get(i - 1))) {
               next = pool.get(random.nextInt(pool.size()));
            }
         }

         strip.add(next);
      }

      strip.set(34, result);
      return new GambleSpin(strip, 34, 34.0 + (random.nextDouble() - 0.5) * wobble, millis);
   }

   static GambleSpin wheel(List<String> pool, String result, long millis, Random random) {
      List<String> strip = new ArrayList<>(pool);
      if (pool.size() > 12) {
         Collections.shuffle(strip, random);
      }

      while (strip.size() < 12) {
         strip.addAll(pool);
      }

      strip = new ArrayList<>(strip.subList(0, 12));
      Collections.rotate(strip, random.nextInt(12));
      int target = random.nextInt(12);
      if (!strip.contains(result)) {
         strip.set(target, result);
      }

      while (!strip.get(target).equals(result)) {
         target = (target + 1) % 12;
      }

      return new GambleSpin(strip, target, 48 + target + (random.nextDouble() - 0.5) * 0.84, millis);
   }

   static GambleSpin cards(List<String> pool, String result, long millis, Random random) {
      List<String> strip = others(pool, result, random);

      while (strip.size() < 5) {
         strip.addAll(List.copyOf(strip));
      }

      List<String> var7 = new ArrayList<>(strip.subList(0, 5));
      int target = random.nextInt(5);
      var7.set(target, result);
      return new GambleSpin(var7, target, 1 + random.nextInt(9000), millis);
   }

   static List<String> line(List<String> pool, String result, Gamble.Outcome outcome, Random random) {
      List<String> rest = others(pool, result, random);
      int odd = random.nextInt(3);
      List<String> line = new ArrayList<>();

      for (int i = 0; i < 3; i++) {
         line.add(switch (outcome) {
            case JACKPOT -> result;
            case WIN -> i == odd ? (String)rest.getFirst() : result;
            case BUST -> i == odd ? result : (String)rest.get(i % rest.size());
         });
      }

      return line;
   }

   private static List<String> others(List<String> pool, String result, Random random) {
      List<String> others = new ArrayList<>(pool.stream().distinct().filter(item -> !item.equals(result)).toList());
      Collections.shuffle(others, random);
      if (others.isEmpty()) {
         others.add(result);
      }

      return others;
   }

   static double travel(double x) {
      if (x <= 0.0) {
         return 0.0;
      } else if (x >= 1.0) {
         return 1.0;
      } else {
         return x < 0.12 ? x * x / 0.24 / 0.3984615384615384 : (0.06 + (1.0 - Math.pow((1.0 - x) / 0.88, 2.6)) * 0.88 / 2.6) / 0.3984615384615384;
      }
   }

   double at(double elapsed) {
      return this.landing * travel(elapsed / this.millis);
   }

   double speed(double elapsed) {
      return (this.at(elapsed + 8.0) - this.at(elapsed - 8.0)) / 16.0;
   }

   boolean done(long elapsed) {
      return elapsed >= this.millis;
   }

   String result() {
      return this.strip.get(this.target);
   }
}
