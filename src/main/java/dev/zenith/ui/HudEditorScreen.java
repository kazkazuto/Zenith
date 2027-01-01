package dev.zenith.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.zenith.Config;
import dev.zenith.feature.StatBars;
import dev.zenith.feature.TopBar;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class HudEditorScreen extends Screen {
   private final Screen parent;
   private Hud.Element dragging;
   private Hud.Element pulling;
   private int side;
   private int pullX;
   private int pullY;
   private int[] pullSize;
   private int[] pullBox;
   private static final int LEFT = 0;
   private static final int RIGHT = 1;
   private static final int TOP = 2;
   private static final int BOTTOM = 3;
   private int grabX;
   private int grabY;
   private String carried;
   private int[] slot;
   private int carriedX;
   private int guideX = -1;
   private int guideY = -1;
   private final Set<Hud.Element> selected = new LinkedHashSet<>();
   private int boxX = -1;
   private int boxY = -1;
   private int boxToX;
   private int boxToY;
   private static final int REACH = 5;
   private static final int MARGIN = 4;
   private static final int NEAR = 24;
   private static final int GAP = 1;

   public HudEditorScreen(Screen parent) {
      super(Component.literal("Zenith HUD"));
      this.parent = parent;
   }

   private boolean shown(Hud.Element e) {
      return e.available() && e.switchedOn() && (!Config.get().hudOnlyShown || e.keepInEditor() || e.size(false) != null);
   }

   private static String filterLabel() {
      return Config.get().hudOnlyShown ? "Show everything" : "Hide what's not on screen";
   }

   protected void init() {
      this.addRenderableWidget(Button.builder(Component.literal(filterLabel()), b -> {
         Config.get().hudOnlyShown = !Config.get().hudOnlyShown;
         b.setMessage(Component.literal(filterLabel()));
      }).bounds(this.width / 2 - 80, this.height / 2 + 10, 160, 20).build());
      this.addRenderableWidget(Button.builder(Component.literal(gridLabel()), b -> {
         Config.get().hudGrid = !Config.get().hudGrid;
         b.setMessage(Component.literal(gridLabel()));
      }).bounds(this.width / 2 - 80, this.height / 2 + 58, 160, 20).build());
      if (StatBars.numbersOnBars() != null) {
         this.addRenderableWidget(Button.builder(Component.literal(numbersLabel()), b -> {
            StatBars.toggleNumbersOnBars();
            b.setMessage(Component.literal(numbersLabel()));
         }).bounds(this.width / 2 - 80, this.height / 2 + 34, 160, 20).build());
      }
   }

   private static String gridLabel() {
      return "Grid: " + (Config.get().hudGrid ? "On" : "Off");
   }

   private static String numbersLabel() {
      return "Numbers on the bars: " + (Boolean.TRUE.equals(StatBars.numbersOnBars()) ? "On" : "Off");
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
      super.extractRenderState(g, mouseX, mouseY, partialTick);
      Draw.rect(g, 0, 0, this.width, this.height, 1711276032);
      if (Config.get().hudGrid) {
         for (int x = 0; x < this.width; x += 20) {
            Draw.rect(g, x, 0, 1, this.height, 285212671);
         }

         for (int y = 0; y < this.height; y += 20) {
            Draw.rect(g, 0, y, this.width, 1, 285212671);
         }
      }

      int line = this.height / 2 - 2;

      for (String text : Draw.wrap(
            this.font, "Drag to move · scroll to resize · pull a bar's handles to stretch it · right-click to reset · Esc when done", this.width - 8
         )
         .reversed()) {
         int var10003 = this.width / 2;
         line -= 12;
         Draw.textCentered(g, this.font, text, var10003, line, Theme.MUTED);
      }

      Draw.textCentered(g, this.font, "Drag across empty space to pick several and move them together", this.width / 2, this.height / 2 - 2, Theme.MUTED);
      if (BarLayout.active()) {
         int top = BarLayout.top();
         int tall = BarLayout.height();
         g.nextStratum();
         Draw.rect(g, 0, top, this.width, tall, -14868176);
         BarLayout.redraw(g);
         Draw.rect(g, 0, top == 0 ? tall : top - 1, this.width, 1, Theme.accent());
         Draw.textCentered(g, this.font, BarLayout.name() + " · drop pieces here, drag to reorder", this.width / 2, top == 0 ? tall + 4 : top - 12, Theme.MUTED);
      }

      if (this.guideX >= 0) {
         Draw.rect(g, Math.min(this.guideX, this.width - 1), 0, 1, this.height, Theme.accent(this.guideX, 0));
      }

      if (this.guideY >= 0) {
         Draw.rect(g, 0, Math.min(this.guideY, this.height - 1), this.width, 1, Theme.accent(0, this.guideY));
      }

      Hud.Element named = null;

      for (Hud.Element e : Hud.elements()) {
         if (this.shown(e) && (!BarLayout.active() || !BarLayout.docked(e))) {
            int[] b = Hud.draw(g, e, true);
            if (b != null) {
               boolean over = this.dragging == e || this.selected.contains(e) || Draw.inside(mouseX, mouseY, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4);
               Draw.roundOutline(g, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4, 3, over ? Theme.accent(b[0], b[1]) : 1627389951);
               if (this.dragging == e
                  || this.dragging == null && this.boxX < 0 && Draw.inside(mouseX, mouseY, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4) && named == null) {
                  named = e;
               }
            }
         }
      }

      if (named != null) {
         String label = named.name()
            + (Math.abs(Hud.scale(named) - 1.0F) > 0.001F ? " · " + Math.round(Hud.scale(named) * 100.0F) + "%" : "")
            + (named.fades() ? " · box " + Math.round(Hud.opacity(named) * 100.0F) + "% · Ctrl+scroll" : "");
         int w = this.font.width(label) + 8;
         int x = Math.clamp((long)(mouseX + 8), 2, Math.max(2, this.width - w - 2));
         int y = mouseY + 22 > this.height ? mouseY - 18 : mouseY + 10;
         g.nextStratum();
         Draw.round(g, x, y, w, 14, 4, -267382764);
         Draw.text(g, this.font, label, x + 4, y + 3, Theme.TEXT);
      }

      Hud.Element held = this.pulling != null ? this.pulling : (this.dragging == null && this.boxX < 0 ? this.handled(mouseX, mouseY) : null);
      if (held != null) {
         int[] b = Hud.box(held, true, this.width, this.height);
         if (b != null) {
            for (int i = 0; i < 4; i++) {
               int[] h = handle(b, i);
               boolean on = this.pulling != null ? this.side == i : Draw.inside(mouseX, mouseY, h[0] - 1, h[1] - 1, h[2] + 2, h[3] + 2);
               Draw.rect(g, h[0] - 1, h[1] - 1, h[2] + 2, h[3] + 2, -15724524);
               Draw.rect(g, h[0], h[1], h[2], h[3], on ? -1 : Theme.accent(h[0], h[1]));
            }
         }
      }

      int[] bin = this.bin();
      if (bin != null) {
         boolean over = Draw.inside(mouseX, mouseY, bin[0], bin[1], bin[2], bin[3]);
         Draw.round(g, bin[0], bin[1], bin[2], bin[3], 6, over ? -257414614 : -534375402);
         Draw.roundOutline(g, bin[0], bin[1], bin[2], bin[3], 6, over ? -32640 : -2130750123);
         Draw.textCentered(g, this.font, "\ud83d\uddd1 Trash: turn it off", bin[0] + bin[2] / 2, bin[1] + 8, over ? -1 : -28528);
      }

      if (this.boxX >= 0) {
         int x = Math.min(this.boxX, this.boxToX);
         int y = Math.min(this.boxY, this.boxToY);
         int w = Math.abs(this.boxToX - this.boxX);
         int h = Math.abs(this.boxToY - this.boxY);
         Draw.rect(g, x, y, w, h, 822083583);
         Draw.roundOutline(g, x, y, Math.max(1, w), Math.max(1, h), 0, Theme.accent(x, y));
      }

      if (this.slot != null) {
         Draw.rect(g, Math.clamp((long)this.slot[2], 1, this.width - 3), BarLayout.top(), 2, BarLayout.height(), -1);
         if (this.carried != null) {
            Draw.rect(g, this.carriedX - 6, mouseY - 1, 12, 2, Theme.accent());
         }
      }
   }

   private int[] bin() {
      boolean can = this.carried != null || this.dragging != null && this.selected.size() <= 1 && this.dragging.removable();
      if (can && BarLayout.active()) {
         int w = 140;
         int h = 24;
         return new int[]{this.width / 2 - w / 2, BarLayout.top() == 0 ? BarLayout.height() + 18 : BarLayout.top() - h - 18, w, h};
      } else {
         return null;
      }
   }

   private Hud.Element under(double mx, double my) {
      for (Hud.Element e : Hud.elements()) {
         if (this.shown(e) && (!BarLayout.active() || !BarLayout.docked(e))) {
            int[] b = Hud.box(e, true, this.width, this.height);
            if (b != null && Draw.inside(mx, my, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4)) {
               return e;
            }
         }
      }

      return null;
   }

   private static int[] handle(int[] b, int side) {
      int midX = b[0] + b[2] / 2 - 3;
      int midY = b[1] + b[3] / 2 - 3;

      return switch (side) {
         case 0 -> new int[]{b[0] - 8, midY, 5, 6};
         case 1 -> new int[]{b[0] + b[2] + 3, midY, 5, 6};
         case 2 -> new int[]{midX, b[1] - 8, 6, 5};
         default -> new int[]{midX, b[1] + b[3] + 3, 6, 5};
      };
   }

   private Hud.Element handled(double mx, double my) {
      for (Hud.Element e : Hud.elements()) {
         if (this.sideAt(e, mx, my) >= 0) {
            return e;
         }
      }

      Hud.Element ex = this.under(mx, my);
      return ex != null && ex.stretch() != null ? ex : null;
   }

   private int sideAt(Hud.Element e, double mx, double my) {
      if (this.shown(e) && e.stretch() != null && (!BarLayout.active() || !BarLayout.docked(e))) {
         int[] b = Hud.box(e, true, this.width, this.height);
         if (b == null) {
            return -1;
         } else {
            for (int i = 0; i < 4; i++) {
               int[] h = handle(b, i);
               if (Draw.inside(mx, my, h[0] - 1, h[1] - 1, h[2] + 2, h[3] + 2)) {
                  return i;
               }
            }

            return -1;
         }
      } else {
         return -1;
      }
   }

   private void pull(double mx, double my) {
      float scale = Hud.scale(this.pulling);
      int dx = Math.round((float)(mx - this.pullX) / scale);
      int dy = Math.round((float)(my - this.pullY) / scale);
      int w = this.pullSize[0];
      int h = this.pullSize[1];
      if (this.side == 0) {
         w -= dx;
      }

      if (this.side == 1) {
         w += dx;
      }

      if (this.side == 2) {
         h -= dy;
      }

      if (this.side == 3) {
         h += dy;
      }

      this.pulling.stretch(w, h);
      int[] size = this.pulling.size(true);
      if (size != null) {
         int newW = Math.round(size[0] * scale);
         int newH = Math.round(size[1] * scale);
         int x = this.side == 0 ? this.pullBox[0] + this.pullBox[2] - newW : this.pullBox[0];
         int y = this.side == 2 ? this.pullBox[1] + this.pullBox[3] - newH : this.pullBox[1];
         Hud.move(this.pulling, x, y, this.width, this.height);
      }
   }

   private boolean ctrlDown() {
      Window window = Minecraft.getInstance().getWindow();
      return InputConstants.isKeyDown(window, 341) || InputConstants.isKeyDown(window, 345);
   }

   public boolean mouseScrolled(double mx, double my, double dx, double dy) {
      Hud.Element e = this.under(mx, my);
      if (e != null && dy != 0.0) {
         if (this.ctrlDown()) {
            Hud.fade(e, dy > 0.0 ? 1 : -1);
         } else {
            Hud.resize(e, dy > 0.0 ? 1 : -1);
         }

         return true;
      } else {
         return super.mouseScrolled(mx, my, dx, dy);
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      BarLayout.Placed part = BarLayout.at(event.x(), event.y());
      if (part != null) {
         if (event.button() == 1) {
            if (part.id().startsWith("el:")) {
               BarLayout.undock(part.id().substring(3));
            } else {
               BarLayout.resetOrder();
            }
         } else {
            this.carried = part.id();
            this.carriedX = (int)event.x();
         }

         return true;
      } else {
         if (event.button() == 0) {
            for (Hud.Element stretchable : Hud.elements()) {
               int at = this.sideAt(stretchable, event.x(), event.y());
               if (at >= 0) {
                  this.pulling = stretchable;
                  this.side = at;
                  this.pullX = (int)event.x();
                  this.pullY = (int)event.y();
                  this.pullSize = stretchable.stretch();
                  this.pullBox = Hud.box(stretchable, true, this.width, this.height);
                  this.selected.clear();
                  return true;
               }
            }
         }

         Hud.Element e = this.under(event.x(), event.y());
         if (e == null) {
            if (super.mouseClicked(event, doubleClick)) {
               return true;
            } else {
               this.selected.clear();
               if (event.button() == 0) {
                  this.boxX = this.boxToX = (int)event.x();
                  this.boxY = this.boxToY = (int)event.y();
               }

               return true;
            }
         } else {
            if (!this.selected.contains(e)) {
               this.selected.clear();
            }

            if (event.button() == 1) {
               Hud.reset(e);
               return true;
            } else {
               int[] b = Hud.box(e, true, this.width, this.height);
               this.dragging = e;
               this.grabX = (int)event.x() - b[0];
               this.grabY = (int)event.y() - b[1];
               return true;
            }
         }
      }
   }

   public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
      if (this.pulling != null) {
         this.pull(event.x(), event.y());
         return true;
      } else if (this.carried != null) {
         this.carriedX = (int)event.x();
         this.slot = BarLayout.over(event.y()) ? BarLayout.slot(this.carried, event.x(), this.width) : null;
         return true;
      } else if (this.boxX >= 0) {
         this.boxToX = (int)event.x();
         this.boxToY = (int)event.y();
         this.selected.clear();

         for (Hud.Element e : Hud.elements()) {
            if (this.shown(e) && (!BarLayout.active() || !BarLayout.docked(e))) {
               int[] b = Hud.box(e, true, this.width, this.height);
               if (b != null
                  && b[0] < Math.max(this.boxX, this.boxToX)
                  && b[0] + b[2] > Math.min(this.boxX, this.boxToX)
                  && b[1] < Math.max(this.boxY, this.boxToY)
                  && b[1] + b[3] > Math.min(this.boxY, this.boxToY)) {
                  this.selected.add(e);
               }
            }
         }

         return true;
      } else if (this.dragging == null) {
         return super.mouseDragged(event, dx, dy);
      } else {
         int x = (int)event.x() - this.grabX;
         int y = (int)event.y() - this.grabY;
         this.guideX = -1;
         this.guideY = -1;
         int[] b = Hud.box(this.dragging, true, this.width, this.height);
         if (b != null && !event.hasShiftDown()) {
            List<int[]> others = new ArrayList<>();

            for (Hud.Element ex : Hud.elements()) {
               if (ex != this.dragging && !this.selected.contains(ex) && this.shown(ex)) {
                  int[] o = Hud.box(ex, true, this.width, this.height);
                  if (o != null) {
                     others.add(o);
                  }
               }
            }

            int[] to = snapped(x, y, b[2], b[3], this.width, this.height, others);
            x = to[0];
            this.guideX = to[1];
            y = to[2];
            this.guideY = to[3];
         }

         if (b != null && this.selected.size() > 1) {
            this.moveSelected(x - b[0], y - b[1]);
            return true;
         } else {
            Hud.move(this.dragging, x, y, this.width, this.height);
            this.slot = BarLayout.over(event.y()) && Hud.dockable(this.dragging) ? BarLayout.slot("el:" + this.dragging.id(), event.x(), this.width) : null;
            return true;
         }
      }
   }

   private void moveSelected(int dx, int dy) {
      Map<Hud.Element, int[]> boxes = new LinkedHashMap<>();

      for (Hud.Element e : this.selected) {
         int[] b = Hud.box(e, true, this.width, this.height);
         if (b != null) {
            boxes.put(e, b);
            dx = Math.clamp((long)dx, Math.min(0, -b[0]), Math.max(0, this.width - b[2] - b[0]));
            dy = Math.clamp((long)dy, Math.min(0, -b[1]), Math.max(0, this.height - b[3] - b[1]));
         }
      }

      for (Entry<Hud.Element, int[]> one : boxes.entrySet()) {
         Hud.move(one.getKey(), one.getValue()[0] + dx, one.getValue()[1] + dy, this.width, this.height);
      }
   }

   /** Lines a box up with the screen and the ones near it: {x, its guide line, y, its guide line}; no guide is -1. */
   static int[] snapped(int x, int y, int w, int h, int screenW, int screenH, List<int[]> others) {
      int[] sx = snap(x, w, screenW, others.stream().filter(o -> o[0] < x + w + NEAR && o[0] + o[2] > x - NEAR).toList(), 0);
      int[] sy = snap(y, h, screenH, others.stream().filter(o -> o[1] < y + h + NEAR && o[1] + o[3] > y - NEAR).toList(), 1);
      return new int[]{sx[0], sx[1], sy[0], sy[1]};
   }

   private static int[] snap(int at, int size, int screen, List<int[]> others, int axis) {
      int[] best = new int[]{at, -1, 6};
      closer(best, at, (screen - size) / 2, screen / 2);
      closer(best, at, 4, 4);
      closer(best, at, screen - 4 - size, screen - 4);

      for (int[] o : others) {
         int start = o[axis];
         int length = o[axis + 2];
         closer(best, at, start + (length - size) / 2, start + length / 2);
         closer(best, at, start + length + 1, start + length + 1);
         closer(best, at, start - 1 - size, start - 1);

         for (int line : new int[]{start, start + length}) {
            closer(best, at, line, line);
            closer(best, at, line - size, line);
         }
      }

      return new int[]{best[0], best[1]};
   }

   private static void closer(int[] best, int at, int to, int line) {
      int d = Math.abs(to - at);
      if (d < best[2]) {
         best[0] = to;
         best[1] = line;
         best[2] = d;
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      this.pulling = null;
      int[] bin = this.bin();
      if (bin != null && Draw.inside((int)event.x(), (int)event.y(), bin[0], bin[1], bin[2], bin[3])) {
         if (this.carried == null) {
            this.dragging.turnOff();
         } else if (this.carried.startsWith("el:")) {
            Hud.Element e = Hud.byId(this.carried.substring(3));
            BarLayout.undock(this.carried.substring(3));
            if (e != null) {
               e.turnOff();
            }
         } else {
            TopBar.trash(this.carried);
         }

         Config.save();
      } else if (this.carried != null) {
         if (this.slot != null) {
            BarLayout.drop(this.carried, this.slot);
         } else if (this.carried.startsWith("el:")) {
            Hud.Element e = Hud.byId(this.carried.substring(3));
            BarLayout.undock(this.carried.substring(3));
            if (e != null) {
               Hud.move(e, (int)event.x(), (int)event.y(), this.width, this.height);
            }
         } else {
            TopBar.loosen(this.carried, (int)event.x(), (int)event.y(), this.width, this.height);
         }
      } else if (this.dragging != null && this.slot != null) {
         if (this.dragging.id().startsWith("bar.")) {
            TopBar.rehook(this.dragging.id());
            BarLayout.drop(this.dragging.id(), this.slot);
         } else {
            BarLayout.drop("el:" + this.dragging.id(), this.slot);
         }
      }

      this.carried = null;
      this.boxX = -1;
      this.slot = null;
      this.dragging = null;
      this.guideX = -1;
      this.guideY = -1;
      return super.mouseReleased(event);
   }

   public void onClose() {
      Config.save();
      if (this.minecraft != null) {
         this.minecraft.setScreen(this.parent);
      }
   }
}
