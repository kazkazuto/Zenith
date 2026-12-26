package dev.zenith.feature.dungeon;

import dev.zenith.core.Items;
import dev.zenith.ui.Draw;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

public final class TerminalSimScreen extends Screen {
   private static final String[] KINDS = new String[]{"Numbers", "Red Green", "Starts With", "Colors", "Rubix", "Melody", "Random"};
   private static final String[] COLORS = new String[]{
      "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"
   };
   private static final String[] COLOR_ITEMS = new String[]{"wool", "stained_glass", "concrete", "dye", "terracotta", "carpet"};
   private static int kind = 6;
   private static int ping = 150;
   private static int best = -1;
   private final Screen parent;
   private final Random random = new Random();
   private TerminalSimScreen.Sim sim;
   private String result = "";
   private long resultAt;
   private long startedAt;
   private long nextAt;

   public TerminalSimScreen(Screen parent) {
      super(Component.literal("Terminal Simulator"));
      this.parent = parent;
   }

   protected void init() {
      if (this.sim == null) {
         this.fresh();
      }
   }

   private void fresh() {
      int k = kind == 6 ? this.random.nextInt(6) : kind;
      this.sim = new TerminalSimScreen.Sim(k);
      this.startedAt = Util.getMillis();
      this.nextAt = 0L;
   }

   private List<Integer> inner(int r0, int r1, int c0, int c1) {
      List<Integer> out = new ArrayList<>();

      for (int r = r0; r <= r1; r++) {
         for (int c = c0; c <= c1; c++) {
            out.add(r * 9 + c);
         }
      }

      return out;
   }

   private static ItemStack stack(String id) {
      return new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)));
   }

   private static ItemStack count(ItemStack s, int n) {
      s.setCount(n);
      return s;
   }

   public void tick() {
      this.sim.tick();
      long now = Util.getMillis();
      if (this.nextAt == 0L && (this.sim.done || this.sim.failed)) {
         int took = (int)(now - this.startedAt);
         if (this.sim.done && (best < 0 || took < best)) {
            best = took;
         }

         if (this.sim.done) {
            Terminals.INSTANCE.simDone();
         } else {
            Terminals.INSTANCE.wrong();
         }

         this.result = this.sim.done ? String.format(Locale.ROOT, "§aSolved in %.2fs", took / 1000.0) : "§cWrong click: that would have failed the terminal";
         this.resultAt = now;
         this.nextAt = now + (this.sim.done ? 900 : 1500);
      }

      if (this.nextAt != 0L && now >= this.nextAt) {
         this.fresh();
      }
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
   }

   private List<int[]> buttons() {
      List<int[]> out = new ArrayList<>();
      int total = 0;

      for (String k : KINDS) {
         total += this.font.width(k) + 16;
      }

      int pingW = 20 + this.font.width("Ping: 000ms") + 4 + 16;
      boolean oneRow = total + 14 + pingW <= this.width - 16;
      int x = (this.width - (oneRow ? total + 14 + pingW : total)) / 2;
      int y = 6;

      for (int i = 0; i < KINDS.length; i++) {
         int w = this.font.width(KINDS[i]) + 12;
         out.add(new int[]{x, y, w, 16, i});
         x += w + 4;
      }

      if (oneRow) {
         x += 10;
      } else {
         x = (this.width - pingW) / 2;
         y += 20;
      }

      out.add(new int[]{x, y, 16, 16, 100});
      out.add(new int[]{x + pingW - 16, y, 16, 16, 101});
      return out;
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
      this.sim.tick();
      Terminals t = Terminals.INSTANCE;
      List<int[]> bs = this.buttons();
      t.reserveTop = bs.get(bs.size() - 1)[1] + 20;
      t.reserveBottom = 22;
      t.drawCustom(g, this.sim, this.width, this.height, mouseX, mouseY);

      for (int[] b : bs) {
         boolean hover = mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] && mouseY < b[1] + b[3];
         boolean on = b[4] == kind;
         Draw.round(g, b[0], b[1], b[2], b[3], 4, on ? -9748552 : (hover ? -14013900 : -15066592));
         String label = b[4] < 100 ? KINDS[b[4]] : (b[4] == 100 ? "-" : "+");
         Draw.textCentered(g, this.font, label, b[0] + b[2] / 2, b[1] + 4, -1644818);
      }

      int[] minus = bs.get(KINDS.length);
      int[] plus = bs.get(KINDS.length + 1);
      Draw.textCentered(g, this.font, "Ping: " + ping + "ms", (minus[0] + 16 + plus[0]) / 2, minus[1] + 4, -1644818);
      String tip = "Click like in a dungeon, or hold your drop key and sweep the mouse  ·  Esc to go back"
         + (best >= 0 ? String.format(Locale.ROOT, "  ·  Best: §a%.2fs", best / 1000.0) : "");
      int line = this.height - 2;

      for (String text : Draw.wrap(this.font, tip, this.width - 8).reversed()) {
         int var10003 = this.width / 2;
         line -= 12;
         Draw.textCentered(g, this.font, text, var10003, line, -5592406);
      }

      if (!this.result.isEmpty() && Util.getMillis() - this.resultAt < 1500L) {
         int w = this.font.width(this.result) + 16;
         Draw.round(g, (this.width - w) / 2, this.height - 40, w, 18, 5, -535818220);
         Draw.textCentered(g, this.font, this.result, this.width / 2, this.height - 35, -1);
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      for (int[] b : this.buttons()) {
         if (!(event.x() < b[0]) && !(event.x() >= b[0] + b[2]) && !(event.y() < b[1]) && !(event.y() >= b[1] + b[3])) {
            if (b[4] < 100) {
               kind = b[4];
               this.fresh();
            } else {
               ping = Math.clamp((long)(ping + (b[4] == 100 ? -25 : 25)), 0, 500);
            }

            return true;
         }
      }

      Terminals.INSTANCE.reserveTop = this.buttons().get(KINDS.length + 1)[1] + 20;
      Terminals.INSTANCE.reserveBottom = 22;
      if (!this.sim.done && !this.sim.failed) {
         Terminals.INSTANCE.clickCustom(this.sim, this.width, this.height, event.x(), event.y(), event.button());
      }

      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      if (event.key() == 256) {
         this.onClose();
         return true;
      } else if (this.minecraft.options.keyDrop.matches(event)) {
         double mx = this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow());
         double my = this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow());
         if (!this.sim.done && !this.sim.failed) {
            Terminals.INSTANCE.clickCustom(this.sim, this.width, this.height, mx, my, 0);
         }

         return true;
      } else {
         return super.keyPressed(event);
      }
   }

   public void onClose() {
      this.minecraft.setScreen(this.parent);
   }

   public void removed() {
      Terminals.INSTANCE.reserveTop = 0;
      Terminals.INSTANCE.reserveBottom = 0;
   }

   public boolean isPauseScreen() {
      return false;
   }

   public static TerminalSimScreen of(Screen parent, int k, int p) {
      kind = k;
      ping = p;
      return new TerminalSimScreen(parent);
   }

   public void clickHint() {
      List<Terminals.Hint> h = Terminals.INSTANCE.hints(this.sim, this.sim.items);
      if (!h.isEmpty()) {
         Terminals.INSTANCE.clicked(this.sim, h.get(0).slot(), 0, true);
      }
   }

   public final class Sim implements Terminals.View {
      final int kind;
      final List<ItemStack> items;
      final List<long[]> pending;
      String title;
      final Object window;
      int row;
      int mover;
      int dir;
      int target;
      long moved;
      boolean failed;
      boolean done;

      Sim(int kind) {
         Objects.requireNonNull(TerminalSimScreen.this);
         super();
         this.items = new ArrayList<>();
         this.pending = new ArrayList<>();
         this.window = new Object();
         this.row = 1;
         this.mover = 1;
         this.dir = 1;
         this.kind = kind;

         for (int i = 0; i < this.size(); i++) {
            this.items.add(TerminalSimScreen.stack("black_stained_glass_pane"));
         }

         switch (kind) {
            case 0:
               this.numbers();
               break;
            case 1:
               this.redGreen();
               break;
            case 2:
               this.startsWith();
               break;
            case 3:
               this.colors();
               break;
            case 4:
               this.rubix();
               break;
            default:
               this.melody();
         }
      }

      int size() {
         return switch (this.kind) {
            case 0 -> 36;
            case 3, 5 -> 54;
            default -> 45;
         };
      }

      private void numbers() {
         this.title = "Click in order!";
         List<Integer> n = new ArrayList<>();

         for (int i = 1; i <= 14; i++) {
            n.add(i);
         }

         Collections.shuffle(n, TerminalSimScreen.this.random);
         int k = 0;

         for (int r = 1; r <= 2; r++) {
            for (int c = 1; c <= 7; c++) {
               this.items.set(r * 9 + c, TerminalSimScreen.count(TerminalSimScreen.stack("red_stained_glass_pane"), n.get(k++)));
            }
         }
      }

      private void redGreen() {
         this.title = "Correct all the panes!";

         for (int r = 1; r <= 3; r++) {
            for (int c = 2; c <= 6; c++) {
               this.items
                  .set(r * 9 + c, TerminalSimScreen.stack(TerminalSimScreen.this.random.nextInt(3) == 0 ? "lime_stained_glass_pane" : "red_stained_glass_pane"));
            }
         }
      }

      private void startsWith() {
         String letters = "abcdeghilmnoprstw";
         char letter = TerminalSimScreen.this.random.nextInt(4) == 0 ? 110 : letters.charAt(TerminalSimScreen.this.random.nextInt(letters.length()));
         this.title = "What starts with: '" + Character.toUpperCase(letter) + "'?";
         List<Item> yes = new ArrayList<>();
         List<Item> no = new ArrayList<>();

         for (Item it : BuiltInRegistries.ITEM) {
            ItemStack s = new ItemStack(it);
            if (!s.isEmpty() && !BuiltInRegistries.ITEM.getKey(it).getPath().contains("spawn_egg")) {
               (Items.name(s).toLowerCase(Locale.ROOT).startsWith(String.valueOf(letter)) ? yes : no).add(it);
            }
         }

         List<Integer> cells = TerminalSimScreen.this.inner(1, 3, 1, 7);
         Collections.shuffle(cells, TerminalSimScreen.this.random);
         int right = 3 + TerminalSimScreen.this.random.nextInt(3);

         for (int i = 0; i < cells.size(); i++) {
            List<Item> from = i < right ? yes : no;
            this.items.set(cells.get(i), new ItemStack((ItemLike)from.get(TerminalSimScreen.this.random.nextInt(from.size()))));
         }

         if (letter == 'n') {
            this.items.set(cells.get(0), new ItemStack(net.minecraft.world.item.Items.NETHER_STAR));
         }
      }

      private void colors() {
         String color = TerminalSimScreen.COLORS[TerminalSimScreen.this.random.nextInt(TerminalSimScreen.COLORS.length)];
         this.title = "Select all the " + color.replace('_', ' ').toUpperCase(Locale.ROOT) + " items!";
         List<Integer> cells = TerminalSimScreen.this.inner(1, 4, 1, 7);
         Collections.shuffle(cells, TerminalSimScreen.this.random);
         int right = 3 + TerminalSimScreen.this.random.nextInt(4);

         for (int i = 0; i < cells.size(); i++) {
            String c = color;
            if (i >= right) {
               while (c.equals(color)) {
                  c = TerminalSimScreen.COLORS[TerminalSimScreen.this.random.nextInt(TerminalSimScreen.COLORS.length)];
               }
            }

            String id = c + "_" + TerminalSimScreen.COLOR_ITEMS[TerminalSimScreen.this.random.nextInt(TerminalSimScreen.COLOR_ITEMS.length)];
            this.items.set(cells.get(i), TerminalSimScreen.stack(id));
         }
      }

      private void rubix() {
         this.title = "Change all to same color!";

         for (int slot : Terminals.RUBIX) {
            this.items.set(slot, this.rubixPane(TerminalSimScreen.this.random.nextInt(Terminals.WHEEL.size())));
         }
      }

      private void melody() {
         this.title = "Click the button on time!";
         this.target = 1 + TerminalSimScreen.this.random.nextInt(5);
         this.items.set(this.target, TerminalSimScreen.stack("magenta_stained_glass_pane"));
         this.items.set(36 + this.target, TerminalSimScreen.stack("magenta_stained_glass_pane"));
         this.moved = Util.getMillis();
         this.drawMelody();
      }

      private void drawMelody() {
         for (int r = 1; r <= 3; r++) {
            for (int c = 1; c <= 5; c++) {
               String pane = r == this.row
                  ? (c == this.mover ? "lime_stained_glass_pane" : "red_stained_glass_pane")
                  : (r < this.row ? "lime_stained_glass_pane" : "white_stained_glass_pane");
               this.items.set(r * 9 + c, TerminalSimScreen.stack(pane));
            }

            this.items.set(r * 9 + 7, TerminalSimScreen.stack(r == this.row ? "lime_terracotta" : "red_terracotta"));
         }
      }

      ItemStack rubixPane(int color) {
         String c = Terminals.WHEEL.get(color);
         return TerminalSimScreen.stack((c.equals("lime") ? "green" : c) + "_stained_glass_pane");
      }

      @Override
      public String title() {
         return this.title;
      }

      @Override
      public List<ItemStack> items() {
         return this.items;
      }

      @Override
      public void send(int slot, int button) {
         this.pending.add(new long[]{Util.getMillis() + TerminalSimScreen.ping, slot, button});
      }

      @Override
      public Object window() {
         return this.window;
      }

      @Override
      public long ping() {
         return TerminalSimScreen.ping;
      }

      void tick() {
         long now = Util.getMillis();
         if (this.kind == 5 && !this.done && !this.failed && now - this.moved >= 500L) {
            this.moved = now;
            if (this.mover + this.dir < 1 || this.mover + this.dir > 5) {
               this.dir = -this.dir;
            }

            this.mover = this.mover + this.dir;
            this.drawMelody();
         }

         Iterator<long[]> it = this.pending.iterator();

         while (it.hasNext()) {
            long[] p = it.next();
            if (p[0] <= now) {
               it.remove();
               if (!this.done && !this.failed) {
                  this.apply((int)p[1], (int)p[2]);
               }
            }
         }
      }

      private void apply(int slot, int button) {
         if (slot >= 0 && slot < this.items.size()) {
            ItemStack s = this.items.get(slot);
            String id = Terminals.id(s);
            switch (this.kind) {
               case 0:
                  int lowest = Integer.MAX_VALUE;

                  for (ItemStack x : this.items) {
                     if (Terminals.id(x).equals("red_stained_glass_pane")) {
                        lowest = Math.min(lowest, x.getCount());
                     }
                  }

                  if (id.equals("red_stained_glass_pane") && s.getCount() == lowest) {
                     this.items.set(slot, TerminalSimScreen.count(TerminalSimScreen.stack("lime_stained_glass_pane"), s.getCount()));
                  } else if (!id.equals("lime_stained_glass_pane")) {
                     this.failed = true;
                  }
                  break;
               case 1:
                  if (id.equals("red_stained_glass_pane")) {
                     this.items.set(slot, TerminalSimScreen.stack("lime_stained_glass_pane"));
                  } else if (id.equals("lime_stained_glass_pane")) {
                     this.items.set(slot, TerminalSimScreen.stack("red_stained_glass_pane"));
                  }
                  break;
               case 2:
               case 3:
                  if (id.equals("black_stained_glass_pane") || s.isEmpty()) {
                     return;
                  }

                  List<Terminals.Hint> right = Terminals.solve(this.title, this.items);
                  if (right.stream().anyMatch(h -> h.slot() == slot)) {
                     ItemStack picked = s.copy();
                     picked.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                     this.items.set(slot, picked);
                  } else {
                     this.failed = true;
                  }
                  break;
               case 4:
                  int at = Terminals.WHEEL.indexOf(id.replace("_stained_glass_pane", "").replace("green", "lime"));
                  if (at < 0) {
                     return;
                  }

                  this.items.set(slot, this.rubixPane(Math.floorMod(at + (button == 1 ? -1 : 1), Terminals.WHEEL.size())));
                  break;
               default:
                  if (slot != this.row * 9 + 7) {
                     return;
                  }

                  if (this.mover == this.target) {
                     this.row++;
                     if (this.row > 3) {
                        this.done = true;
                     } else {
                        this.mover = 1;
                        this.dir = 1;
                        this.moved = Util.getMillis();
                     }

                     this.drawMelody();
                  }
            }

            if (!this.failed && Terminals.solve(this.title, this.items).isEmpty() && this.kind != 5) {
               this.done = true;
            }
         }
      }
   }
}
