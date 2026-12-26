package dev.zenith.channel;

final class Link {
   static final long SETTLE = 1500L;
   static final long ANSWER = 3000L;
   static final int TRIES = 5;
   private boolean wanted;
   private boolean on;
   private boolean bossDrops;
   private boolean dungeon;
   private int tries;
   private long due;
   private long asked = -4611686018427387904L;

   void join(boolean wanted, long now) {
      this.wanted = wanted;
      this.on = this.bossDrops = this.dungeon = false;
      this.tries = 0;
      this.due = now + 1500L;
   }

   void leave() {
      this.join(false, 0L);
   }

   void choose(boolean wanted, long now) {
      this.wanted = wanted;
      this.tries = 0;
      this.due = now + 3000L;
      this.asked = now;
      if (!wanted) {
         this.on = false;
      }
   }

   boolean ask(long now) {
      if (this.wanted && !this.on && this.tries < 5 && now >= this.due) {
         this.tries++;
         this.due = now + 3000L;
         this.asked = now;
         return true;
      } else {
         return false;
      }
   }

   boolean status(ZenithLine line) {
      boolean fresh = !this.on;
      this.on = this.wanted && line.flag("on");
      this.bossDrops = this.on && line.flag("bossDrops");
      this.dungeon = this.on && line.flag("dungeon");
      return this.on && fresh;
   }

   boolean refused(String text, long now) {
      return !this.on && this.tries > 0 && now - this.asked < 3000L && text.strip().startsWith("Unknown command");
   }

   boolean on() {
      return this.on;
   }

   boolean bossDrops() {
      return this.bossDrops;
   }

   boolean dungeon() {
      return this.dungeon;
   }
}
