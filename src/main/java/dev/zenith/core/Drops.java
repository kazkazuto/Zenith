package dev.zenith.core;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Drops {
   private static final Pattern DROP = Pattern.compile("^[A-Z][A-Z ]*DROP!\\s*(.+)$");
   private static final Pattern ADVENT = Pattern.compile("^Advent Calendar: (.+?) claimed from day \\d+!$");
   private static final Pattern BONUS = Pattern.compile("^BONUS! You received (.+?)!?$");
   private static final Pattern ROLL = Pattern.compile("^\\[Debug\\]\\s+(.+?)\\s+·\\s+(Roll|Table|Spawn)\\s+[\\d.]+/\\d+\\s*·?\\s*(.*)$");
   private static final Pattern ROLL_STAT = Pattern.compile("(?i)^(MF|PL|Luck|Chance|Base|Range)\\b.*|^\\d+ item odds.*");
   private static final String TABLE_NAME = "DragonLootDrop";
   private static final Pattern TRAILING = Pattern.compile("\\s*\\([^()]*\\)\\s*$");
   private static final Pattern PREFIX_COUNT = Pattern.compile("^([\\d,]+)\\s*[x×]\\s+(.+)$");
   private static final Pattern SUFFIX_COUNT = Pattern.compile("^(.+?)\\s+[x×]([\\d,]+)$");
   private static final Pattern HELD_PET = Pattern.compile("^\\[Lvl \\d+\\]\\s*(.+)$");
   public static final List<String> TIERS = List.of("RARE", "EPIC", "LEGENDARY", "RNGESUS");
   private static final Pattern TIER = Pattern.compile("^([A-Z][A-Z ]*?)\\s*DROP!.*");
   private static final Pattern SENTENCE = Pattern.compile(".*[!?:].*|.*\\.$");
   private static final Pattern STAT = Pattern.compile("^[^\\p{L}\\p{N}◆(\\[].*");

   private Drops() {
   }

   public static String tier(String line) {
      Matcher m = TIER.matcher(line.trim());
      return m.matches() && !Chat.fromPlayer(line.trim()) ? m.group(1).trim() : "";
   }

   public static int tierRank(String tier) {
      String t = tier == null ? "" : tier.trim().toUpperCase(Locale.ROOT);
      if (t.equals("CRAZY RARE") || t.equals("INSANE")) {
         t = "RNGESUS";
      }

      return TIERS.indexOf(t);
   }

   public static Drops.Drop parse(String line) {
      String l = line.trim();
      Matcher m;
      if ((m = BONUS.matcher(l)).matches()) {
         return item(m.group(1), Drops.Source.BONUS);
      } else if ((m = ADVENT.matcher(l)).matches()) {
         // Starts with "Advent Calendar:", which no player name does; it has a colon, so it must come before the player check.
         return item(m.group(1), Drops.Source.ADVENT);
      } else if (Chat.fromPlayer(l)) {
         return null;
      } else {
         return (m = DROP.matcher(l)).matches() ? item(m.group(1), Drops.Source.ANNOUNCEMENT) : null;
      }
   }

   public static Drops.Roll roll(String line) {
      Matcher m = ROLL.matcher(line.trim());
      if (m.matches() && !m.group(2).equals("Spawn")) {
         for (String segment : m.group(3).split("\\s+·\\s+")) {
            String s = segment.trim();
            if (!s.isEmpty() && !ROLL_STAT.matcher(s).matches()) {
               int semi = s.indexOf(59);
               String note = semi < 0 ? "" : s.substring(semi + 1).trim();
               if (semi >= 0) {
                  s = s.substring(0, semi).trim();
               }

               boolean hit = !s.matches("(?i).*\\bmiss$") && !note.matches("(?i).*\\bmiss$");
               s = s.replaceFirst("(?i)\\s+(hit|miss)$", "").trim();
               if (!s.isEmpty() && !s.equalsIgnoreCase("nothing") && !s.equals("DragonLootDrop")) {
                  return new Drops.Roll(m.group(1), s, hit);
               }

               return null;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   public static Drops.Drop item(String text) {
      return item(text, Drops.Source.ANNOUNCEMENT);
   }

   public static Drops.Drop item(String text, Drops.Source source) {
      String item = text.trim();

      Matcher t;
      while ((t = TRAILING.matcher(item)).find() && !item.substring(0, t.start()).isBlank()) {
         item = item.substring(0, t.start());
      }

      if (item.startsWith("(") && item.endsWith(")") && item.indexOf(40, 1) < 0) {
         item = item.substring(1, item.length() - 1);
      }

      item = item.replaceFirst("^\\[Lvl \\d+\\]\\s*", "");
      int count = 1;
      Matcher c;
      if ((c = PREFIX_COUNT.matcher(item)).matches()) {
         count = Integer.parseInt(c.group(1).replace(",", ""));
         item = c.group(2);
      } else if ((c = SUFFIX_COUNT.matcher(item)).matches()) {
         count = Integer.parseInt(c.group(2).replace(",", ""));
         item = c.group(1);
      }

      item = item.trim();
      return !item.isEmpty() && count > 0 ? new Drops.Drop(item, count, source) : null;
   }

   public static Drops.Drop listed(String line, Predicate<String> known) {
      String text = line.trim();
      if (SENTENCE.matcher(text).matches()) {
         return null;
      } else {
         Drops.Drop d = item(text);
         if (d != null && !notAnItem(d.item())) {
            boolean counted = PREFIX_COUNT.matcher(text).matches() || SUFFIX_COUNT.matcher(text).matches();
            return !counted && !known.test(d.item()) ? null : d;
         } else {
            return null;
         }
      }
   }

   public static boolean notAnItem(String name) {
      String n = name.trim();
      return SENTENCE.matcher(n).matches() || STAT.matcher(n).matches();
   }

   public static boolean isDrop(String held, String dropped) {
      Matcher pet = HELD_PET.matcher(held.trim());
      return !pet.matches() ? same(held, dropped) : same(pet.group(1), dropped) || same(pet.group(1) + " Pet", dropped);
   }

   public static boolean same(String a, String b) {
      return a.trim().toLowerCase(Locale.ROOT).equals(b.trim().toLowerCase(Locale.ROOT));
   }

   public record Drop(String item, int count, Drops.Source source) {
      public Drop(String item, int count) {
         this(item, count, Drops.Source.ANNOUNCEMENT);
      }
   }

   public record Roll(String mob, String item, boolean hit) {
   }

   public static enum Source {
      ANNOUNCEMENT,
      BONUS,
      /** A day's prize from the Advent Calendar. */
      ADVENT,
      SUMMARY;
   }
}
