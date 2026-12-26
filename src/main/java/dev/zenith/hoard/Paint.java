package dev.zenith.hoard;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

final class Paint {
   static final int WHITE = -1;
   static final int INK = -14018032;
   static final int CREAM = -728132;
   static final int GOLD = -15814;
   static final int MUTED = -5203332;
   static final int RED = -1748164;
   static final int GREEN = -8662935;
   static final int CHIP = -7351297;
   static final int MULT = -38315;
   static final int[] TIER = new int[]{-1514278, -9840550, -10777345, -4825857, -21982, -40240, -46534};
   private static final String[] SCALE = new String[]{"", "K", "M", "B", "T", "Qa", "Qi", "Sx", "Sp", "Oc", "No", "Dc", "Ud", "Dd"};
   private static final Map<String, Identifier> TEXTURES = new HashMap<>();
   private static final int LAYER = 28;
   static GuiGraphicsExtractor g;
   static Font font;
   static float unit;
   static float left;
   static float top;
   static float pixels;
   static float fade = 1.0F;
   private static int drawn;

   private Paint() {
   }

   static void begin(GuiGraphicsExtractor graphics, Font with, int width, int height) {
      g = graphics;
      font = with;
      unit = Math.min(height / 360.0F, width / 640.0F);
      left = (width - 640.0F * unit) / 2.0F;
      top = (height - 360.0F * unit) / 2.0F;
      pixels = unit * Minecraft.getInstance().getWindow().getGuiScale();
      drawn = 0;
      fade = 1.0F;
      g.pose().pushMatrix();
      g.pose().translate(left, top);
      g.pose().scale(unit, unit);
   }

   static void end() {
      g.pose().popMatrix();
   }

   static void layer() {
      g.nextStratum();
      drawn = 0;
   }

   private static void count() {
      if (++drawn >= 28) {
         layer();
      }
   }

   static int tint(int color) {
      return fade >= 1.0F ? color : alpha(color, (color >>> 24) / 255.0F * fade);
   }

   static int alpha(int color, float a) {
      return Math.round(Math.clamp(a, 0.0F, 1.0F) * 255.0F) << 24 | color & 16777215;
   }

   static int mix(int a, int b, float t) {
      t = Math.clamp(t, 0.0F, 1.0F);
      int out = 0;

      for (int shift = 0; shift < 32; shift += 8) {
         out |= Math.round((a >>> shift & 0xFF) + ((b >>> shift & 0xFF) - (a >>> shift & 0xFF)) * t) << shift;
      }

      return out;
   }

   static Identifier texture(String path) {
      return TEXTURES.computeIfAbsent(path, key -> Identifier.fromNamespaceAndPath("zenith", "textures/hoard/" + key + ".png"));
   }

   static void image(String path, float x, float y, int w, int h) {
      image(path, x, y, w, h, -1);
   }

   static void image(String path, float x, float y, int w, int h, int color) {
      part(path, x, y, w, h, 0, 0, w, h, color);
   }

   static void part(String path, float x, float y, int w, int h, int u, int v, int tw, int th, int color) {
      color = tint(color);
      if (color >>> 24 != 0 && w > 0 && h > 0) {
         count();
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(x, y);
         g.blit(RenderPipelines.GUI_TEXTURED, texture(path), 0, 0, u, v, w, h, w, h, tw, th, color);
         pose.popMatrix();
      }
   }

   static void sprite(String path, float cx, float cy, int w, int h, float sx, float sy, float turn, int color) {
      Matrix3x2fStack pose = g.pose();
      pose.pushMatrix();
      pose.translate(cx, cy);
      if (turn != 0.0F) {
         pose.rotate(turn);
      }

      pose.scale(sx, sy);
      image(path, -w / 2.0F, -h / 2.0F, w, h, color);
      pose.popMatrix();
   }

   static void icon(String id, float x, float y, float size) {
      icon(id, x, y, size, -1);
   }

   static void icon(String id, float x, float y, float size, int color) {
      sprite("icon/" + id.toLowerCase(Locale.ROOT), x + size / 2.0F, y + size / 2.0F, 32, 32, size / 32.0F, size / 32.0F, 0.0F, color);
   }

   static void nine(String path, int size, int edge, float x, float y, int w, int h, int color) {
      nine(path, size, size, edge, x, y, w, h, color);
   }

   static void nine(String path, int tw, int th, int edge, float x, float y, int w, int h, int color) {
      int inside = tw - edge * 2;
      int down = th - edge * 2;
      int py = 0;

      while (py < h) {
         boolean topEdge = py < edge;
         boolean bottomEdge = py >= h - edge;
         int ph = !topEdge && !bottomEdge ? Math.min(down, h - edge - py) : edge;
         int v = topEdge ? 0 : (bottomEdge ? th - edge : edge);
         int px = 0;

         while (px < w) {
            boolean leftEdge = px < edge;
            boolean rightEdge = px >= w - edge;
            int pw = !leftEdge && !rightEdge ? Math.min(inside, w - edge - px) : edge;
            part(path, x + px, y + py, pw, ph, leftEdge ? 0 : (rightEdge ? tw - edge : edge), v, tw, th, color);
            px += pw;
         }

         py += ph;
      }
   }

   static void rect(float x, float y, float w, float h, int color) {
      color = tint(color);
      if (color >>> 24 != 0 && !(w <= 0.0F) && !(h <= 0.0F)) {
         count();
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(x, y);
         pose.scale(w, h);
         g.fill(0, 0, 1, 1, color);
         pose.popMatrix();
      }
   }

   static void outline(float x, float y, float w, float h, float thick, int color) {
      rect(x, y, w, thick, color);
      rect(x, y + h - thick, w, thick, color);
      rect(x, y + thick, thick, h - thick * 2.0F, color);
      rect(x + w - thick, y + thick, thick, h - thick * 2.0F, color);
   }

   static void line(float x0, float y0, float x1, float y1, float thick, int color) {
      float dx = x1 - x0;
      float dy = y1 - y0;
      float length = (float)Math.sqrt(dx * dx + dy * dy);
      if (!(length < 0.3F)) {
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(x0, y0);
         pose.rotate((float)Math.atan2(dy, dx));
         rect(0.0F, -thick / 2.0F, length, thick, color);
         pose.popMatrix();
      }
   }

   static float crisp(float scale) {
      return Math.max(1, Math.round(scale * pixels)) / pixels;
   }

   static float width(String text, float scale) {
      return font.width(text) * crisp(scale);
   }

   static void text(String text, float x, float y, float scale, int color) {
      text(text, x, y, scale, color, 0.0F, true);
   }

   static void center(String text, float x, float y, float scale, int color) {
      text(text, x, y, scale, color, 0.5F, true);
   }

   static void right(String text, float x, float y, float scale, int color) {
      text(text, x, y, scale, color, 1.0F, true);
   }

   static void text(String text, float x, float y, float scale, int color, float align, boolean shadow) {
      color = tint(color);
      if (color >>> 24 >= 8 && !text.isEmpty()) {
         count();
         scale = crisp(scale);
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(Math.round((x - font.width(text) * scale * align) * pixels) / pixels, Math.round(y * pixels) / pixels);
         pose.scale(scale, scale);
         g.text(font, text, 0, 0, color, shadow);
         pose.popMatrix();
      }
   }

   static void fit(String text, float x, float y, float most, float scale, int color, float align, boolean shadow) {
      text(text, x, y, fitting(text, most, scale), color, align, shadow);
   }

   static float fitting(String text, float most, float scale) {
      while (width(text, scale) > most && scale * pixels > 1.5F) {
         scale -= 1.0F / pixels;
      }

      return scale;
   }

   static float wrap(String text, float x, float y, float most, float scale, int color, float align, boolean shadow) {
      scale = crisp(scale);
      float line = 10.0F * scale;

      for (FormattedText row : font.splitIgnoringLanguage(FormattedText.of(text), Math.max(20, (int)(most / scale)))) {
         text(row.getString(), x, y, scale, color, align, shadow);
         y += line;
      }

      return y;
   }

   static int rows(String text, float most, float scale) {
      return font.splitIgnoringLanguage(FormattedText.of(text), Math.max(20, (int)(most / crisp(scale)))).size();
   }

   static void clip(float x, float y, float w, float h) {
      g.enableScissor(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
   }

   static void unclip() {
      layer();
      g.disableScissor();
   }

   static String money(double value) {
      if (value < 0.0) {
         return "-" + money(-value);
      } else {
         int scale;
         for (scale = 0; value >= 999.5 && scale < SCALE.length - 1; scale++) {
            value /= 1000.0;
         }

         if (scale == 0) {
            return String.valueOf(Math.round(value));
         } else {
            String text = String.format(Locale.ROOT, value >= 100.0 ? "%.0f" : (value >= 10.0 ? "%.1f" : "%.2f"), value);
            return (text.contains(".") ? text.replaceAll("\\.?0+$", "") : text) + (scale > 4 ? " " : "") + SCALE[scale];
         }
      }
   }

   static String number(double value) {
      if (Math.abs(value) >= 10000.0) {
         return money(value);
      } else {
         String text = String.format(Locale.ROOT, "%.2f", value);
         return text.replaceAll("\\.?0+$", "");
      }
   }

   static float ease(float t) {
      t = 1.0F - Math.clamp(t, 0.0F, 1.0F);
      return 1.0F - t * t * t;
   }

   static float back(float t) {
      t = Math.clamp(t, 0.0F, 1.0F) - 1.0F;
      return 1.0F + 2.4F * t * t * t + 1.4F * t * t;
   }

   static float part(long now, long from, long length) {
      return Math.clamp((float)(now - from) / (float)length, 0.0F, 1.0F);
   }
}
