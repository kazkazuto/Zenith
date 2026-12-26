package dev.zenith.hoard;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Catalog {
   List<Catalog.Symbol> symbols;
   List<Catalog.Pattern> patterns;
   List<String> tiers;
   List<Catalog.Talisman> talismans;
   List<Catalog.Host> hosts;
   List<Catalog.Stage> stages;
   List<Catalog.Weapon> weapons;
   List<Catalog.Pet> pets;
   List<Catalog.Node> tree;
   List<Catalog.Picture> boons;
   List<Catalog.Picture> events;
   List<Catalog.Picture> wheel;
   List<Catalog.Feat> feats;
   List<Catalog.Ticket> tickets;
   long[] collection;
   long[] mastery;
   double[] scarce;
   int notches;
   int ticketNotches;
   int[] prices;
   long notchMs;
   private transient Map<String, Catalog.Thing> byId;

   Catalog index() {
      this.byId = new HashMap<>();

      for (List<? extends Catalog.Thing> things : List.of(this.talismans, this.hosts, this.weapons, this.pets)) {
         for (Catalog.Thing thing : things) {
            this.byId.put(thing.id, thing);
         }
      }

      for (Catalog.Ticket ticket : this.tickets) {
         this.byId.put("ticket:" + ticket.id, ticket);
      }

      for (Catalog.Node node : this.tree) {
         this.byId.put("tree:" + node.id, node);
      }

      for (Catalog.Picture boon : this.boons) {
         this.byId.put("boon:" + boon.id, boon);
      }

      for (Catalog.Picture event : this.events) {
         this.byId.put("event:" + event.id, event);
      }

      for (Catalog.Feat feat : this.feats) {
         this.byId.put("feat:" + feat.id, feat);
      }

      return this;
   }

   Catalog.Talisman talisman(String id) {
      return this.byId.get(id) instanceof Catalog.Talisman talisman ? talisman : null;
   }

   Catalog.Host host(String id) {
      return this.byId.get(id) instanceof Catalog.Host host ? host : null;
   }

   Catalog.Weapon weapon(String id) {
      return this.byId.get(id) instanceof Catalog.Weapon weapon ? weapon : null;
   }

   Catalog.Pet pet(String id) {
      return this.byId.get(id) instanceof Catalog.Pet pet ? pet : null;
   }

   Catalog.Ticket ticket(String id) {
      return (Catalog.Ticket)this.byId.get("ticket:" + id);
   }

   Catalog.Node node(String id) {
      return (Catalog.Node)this.byId.get("tree:" + id);
   }

   Catalog.Picture boon(String id) {
      return (Catalog.Picture)this.byId.get("boon:" + id);
   }

   Catalog.Picture event(String id) {
      return (Catalog.Picture)this.byId.get("event:" + id);
   }

   Catalog.Feat feat(String id) {
      return (Catalog.Feat)this.byId.get("feat:" + id);
   }

   Catalog.Stage stage(int stage) {
      return this.stages.get(Math.clamp((long)stage, 1, 10) - 1);
   }

   int collected(int symbol, long lines) {
      return level(this.collection, Math.round(lines / this.scarce[symbol]));
   }

   static int level(long[] table, long value) {
      int level = 0;

      while (level < table.length && value >= table[level]) {
         level++;
      }

      return level;
   }

   static final class Feat extends Catalog.Thing {
      String key;
      long goal;
      int scales;
   }

   static final class Host extends Catalog.Thing {
      List<String> hello;
      List<String> paid;
      List<String> fell;
      List<String> big;
   }

   static final class Node extends Catalog.Thing {
      int max;
      int cost;
      int col;
      int row;
      String needs;
   }

   static final class Pattern extends Catalog.Thing {
      double pays;
   }

   static final class Pet extends Catalog.Thing {
      int from;
   }

   static final class Picture extends Catalog.Thing {
      String icon;
      int weight;
   }

   static final class Stage extends Catalog.Thing {
      String rule;
      String ticket;
      String toy;
      int nights;
   }

   static final class Symbol extends Catalog.Thing {
      double value;
   }

   static final class Talisman extends Catalog.Thing {
      int tier;
      int from;
   }

   static class Thing {
      String id = "";
      String name = "";
      String text = "";
   }

   static final class Ticket extends Catalog.Thing {
      int from;
      int cells;
      boolean choices;
      boolean stop;
   }

   static final class Weapon extends Catalog.Thing {
      String ability;
      String aim;
      int from;
   }
}
