package dev.zenith.hoard;

import com.google.gson.JsonArray;
import java.util.List;
import java.util.Map;

final class Snap {
   int prestige;
   int stage;
   int eyes;
   int nights;
   int nightsNeeded;
   int nightsTotal;
   int overtime;
   String phase;
   int debt;
   int candle;
   int notch;
   double due;
   double owed;
   double expected;
   double purse;
   double bank;
   double interest;
   int fell;
   int fragments;
   int rollPrice;
   int slots;
   String event;
   int gold;
   int midas;
   int dark;
   double heat;
   double heatCap;
   double heatPay;
   double mana;
   double manaCap;
   double luck;
   double lastWin;
   double stake;
   int alias;
   int aliasTo;
   int holsters;
   int pulls;
   boolean used;
   String pet;
   int wheel;
   int wheelSpins;
   int scales;
   int scalesEver;
   long playedMs;
   long falls;
   long scratched;
   int nightFalls;
   int nightTickets;
   int handle;
   double biggestWin;
   boolean awarded;
   boolean nextFree;
   long busy;
   int[] grid;
   int[] lineup;
   int[] asked;
   int pointed;
   long quiet;
   int[][] side;
   List<String> hosts;
   List<String> boons;
   List<String> choices;
   List<String> weapons;
   Map<String, Integer> cost;
   double[] worth;
   JsonArray[] shop;
   JsonArray[] worn;
   JsonArray[] tickets;
   Snap.Slip slip;
   Snap.Lot lot;

   boolean shopOpen() {
      return this.phase.equals("play") && this.slip == null || this.phase.equals("out") || this.phase.equals("fell");
   }

   static final class Lot {
      String kind;
      String id;
      int bid;
      int leader;
      boolean over;
      boolean[] still;
   }

   static final class Slip {
      String id;
      boolean gold;
      boolean free;
      boolean done;
      boolean scales;
      double price;
      double won;
      int strikes;
      int step;
      int boost;
      double[][] cells;

      boolean open(int cell) {
         return this.cells[cell][0] == 1.0;
      }

      boolean peeked(int cell) {
         return this.cells[cell][0] == 2.0;
      }

      int code(int cell) {
         return (int)this.cells[cell][1];
      }

      double pay(int cell) {
         return this.cells[cell][2];
      }
   }
}
