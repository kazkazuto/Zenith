package dev.zenith.testmode;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class TestScreen extends Screen {
   private static final int HEAD = 40;
   private static final int ROW = 18;
   private static final int GAP = 3;
   private static float scroll;
   private final List<TestScreen.Hit> hits = new ArrayList<>();
   private int px;
   private int py;
   private int pw;
   private int ph;
   private int tall;

   public TestScreen() {
      super(Component.literal("Zenith test mode"));
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
      super.extractRenderState(g, mx, my, partialTick);
      Theme.refresh();
      this.hits.clear();
      this.pw = Math.min(420, this.width - 20);
      this.ph = this.height - 24;
      this.px = (this.width - this.pw) / 2;
      this.py = 12;
      Draw.round(g, this.px, this.py, this.pw, this.ph, 6, Theme.PANEL | -268435456);
      Draw.text(g, this.font, "§lTest mode", this.px + 10, this.py + 8, Theme.TEXT);
      Draw.text(g, this.font, Draw.fit(this.font, "Only you see these. Nothing is sent or counted.", this.pw - 130), this.px + 10, this.py + 20, Theme.MUTED);
      int right = this.button(g, this.px + this.pw - 8, "Run all", -11870592, mx, my, TestMode::all);
      if (TestMode.running()) {
         this.button(g, right, "Stop", -495247, mx, my, TestMode::stop);
      }

      Draw.rect(g, this.px + 1, this.py + 40 - 4, this.pw - 2, 1, Theme.LINE);
      int top = this.py + 40;
      int bottom = this.py + this.ph - 6;
      int columns = this.pw < 300 ? 1 : 2;
      int wide = (this.pw - 16 - 3 * (columns - 1)) / columns;
      scroll = Math.clamp(scroll, 0.0F, (float)Math.max(0, this.tall - (bottom - top)));
      g.enableScissor(this.px, top, this.px + this.pw, bottom);
      int y = top - Math.round(scroll);
      int start = y;
      int column = 0;
      String group = "";
      Test over = null;

      for (Test test : Tests.ALL) {
         if (!test.group().equals(group)) {
            if (column != 0) {
               y += 21;
            }

            column = 0;
            group = test.group();
            Draw.text(g, this.font, "§l" + group, this.px + 8, y + 5, -7639809);
            y += 17;
         }

         int x = this.px + 8 + column * (wide + 3);
         if (y + 18 > top && y < bottom) {
            boolean hover = my >= top && my < bottom && Draw.inside(mx, my, x, y, wide, 18);
            boolean now = test.id().equals(TestMode.current());
            if (hover) {
               over = test;
            }

            Draw.round(g, x, y, wide, 18, 4, now ? Anim.withAlpha(-7639809, 0.35F) : (hover ? Theme.CARD_HOVER : Theme.CARD));
            Draw.text(g, this.font, Draw.fit(this.font, test.name(), wide - 24), x + 6, y + 5, Theme.TEXT);
            if (TestMode.RAN.contains(test.id())) {
               Draw.textRight(g, this.font, "§a✔", x + wide - 6, y + 5, -11870592);
            }

            this.hits.add(new TestScreen.Hit(x, Math.max(y, top), wide, Math.min(y + 18, bottom) - Math.max(y, top), () -> TestMode.one(test)));
         }

         column = (column + 1) % columns;
         if (column == 0) {
            y += 21;
         }
      }

      if (column != 0) {
         y += 21;
      }

      this.tall = y - start;
      g.disableScissor();
      if (over != null) {
         Draw.tooltip(g, this.font, over.look(), mx, my, this.width, this.height);
      }
   }

   private int button(GuiGraphicsExtractor g, int right, String text, int colour, int mx, int my, Runnable click) {
      int w = this.font.width(text) + 14;
      int x = right - w;
      int y = this.py + 7;
      Draw.round(g, x, y, w, 16, 4, Anim.withAlpha(colour, Draw.inside(mx, my, x, y, w, 16) ? 0.55F : 0.3F));
      Draw.textCentered(g, this.font, text, x + w / 2, y + 4, Theme.TEXT);
      this.hits.add(new TestScreen.Hit(x, y, w, 16, click));
      return x - 6;
   }

   public boolean mouseScrolled(double x, double y, double dx, double dy) {
      scroll -= (float)dy * 24.0F;
      return true;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      for (TestScreen.Hit hit : List.copyOf(this.hits)) {
         if (Draw.inside(event.x(), event.y(), hit.x, hit.y, hit.w, hit.h)) {
            hit.click.run();
            return true;
         }
      }

      return super.mouseClicked(event, doubleClick);
   }

   private record Hit(int x, int y, int w, int h, Runnable click) {
   }
}
