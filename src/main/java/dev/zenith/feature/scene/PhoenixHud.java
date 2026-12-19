package dev.zenith.feature.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2f;

/**
 * The 2D part of the drop, drawn every frame while the effect runs:
 * flashes, then from 8.55 s the spinning PHOENIX head (drawn texel by texel from
 * {@link PhoenixHeadTexture}) with golden rays, and from 9.0 s the blocky "PHOENIX" title.
 * Only fill/fillGradient and the pose stack are used, so no textures or fonts are needed.
 */
final class PhoenixHud {

    // ------------------------------------------------------------------ entry
    static void draw(GuiGraphicsExtractor g, float t, int w, int h) {
        float out = 1 - (float) PhoenixDropEffect.smooth(PhoenixDropEffect.ramp(t, 10.35f, 11.0f));

        // darken the screen edges a little during the build-up
        float vig = 0.35f * (float) PhoenixDropEffect.smooth(PhoenixDropEffect.ramp(t, 0f, 1.5f)) * (t < PhoenixDropEffect.ITEM_REVEAL ? 1 : 0);
        if (vig > 0.01f) {
            g.fillGradient(0, 0, w, h / 4, argb(vig, 0x000000), argb(0, 0x000000));
            g.fillGradient(0, h - h / 4, w, h, argb(0, 0x000000), argb(vig, 0x000000));
        }

        if (t >= PhoenixDropEffect.ITEM_REVEAL) {
            float a = t - PhoenixDropEffect.ITEM_REVEAL;
            float pulse = (float) PhoenixDropEffect.kick(t, PhoenixDropEffect.TEXT_TIME, 2.6);
            g.fill(0, 0, w, h, argb(0.55f * out, 0x0A0202));                       // backdrop
            float headSize = Math.min(w, h) * 0.13f;
            float cx = w / 2f, cy = h * 0.40f + (float) Math.sin(2 * Math.PI * 0.5 * a + Math.PI) * headSize * 0.07f;
            drawRays(g, cx, cy, Math.max(w, h), t, (0.22f + 0.5f * pulse) * out);
            drawGlow(g, cx, cy, headSize, (0.8f + 0.6f * pulse) * out);
            float pop = (float) (0.55 + 0.45 * PhoenixDropEffect.easeOutBack(PhoenixDropEffect.ramp(a, 0, 0.45f), 1.8));
            drawHead(g, cx, cy, headSize * pop, -0.75f + 0.85f * a, 0.42f, out, 0.15f * pulse);
            if (t >= PhoenixDropEffect.TEXT_TIME) drawTitle(g, w, h, t - PhoenixDropEffect.TEXT_TIME, out);
        }

        // flashes (orange pops, white transition into the item reveal, golden pulse at the title)
        if (Minecraft.getInstance().options.hideLightningFlash().get()) return;
        float pop = (float) (0.55 * PhoenixDropEffect.kick(t, 2.0f, 9) + 0.4 * PhoenixDropEffect.kick(t, 4.3f, 10)
            + 0.3 * PhoenixDropEffect.kick(t, 6.3f, 10) + 0.35 * PhoenixDropEffect.kick(t, PhoenixDropEffect.TEXT_TIME, 9));
        if (pop > 0.01f) g.fill(0, 0, w, h, argb(Math.min(0.8f, pop), 0xFFAA3C));
        float white = (float) (PhoenixDropEffect.smooth(PhoenixDropEffect.ramp(t, 8.25f, 8.55f))
            * (1 - PhoenixDropEffect.smooth(PhoenixDropEffect.ramp(t, 8.55f, 8.95f))));
        if (white > 0.01f) g.fill(0, 0, w, h, argb(white, 0xFFECBE));
    }

    // ------------------------------------------------------------------ head
    // faces: texU, texV, origin(x,y,z), U edge(x,y,z), V edge(x,y,z), normal(x,y,z), shade
    private static final float[][] FACES = {
        {8, 8,   -1, 1, 1,    2, 0, 0,   0, -2, 0,   0, 0, 1,   0.92f},   // front
        {0, 8,   -1, 1, -1,   0, 0, 2,   0, -2, 0,  -1, 0, 0,   0.80f},   // right (viewer's left)
        {16, 8,   1, 1, 1,    0, 0, -2,  0, -2, 0,   1, 0, 0,   0.80f},   // left
        {24, 8,   1, 1, -1,  -2, 0, 0,   0, -2, 0,   0, 0, -1,  0.70f},   // back
        {8, 0,   -1, 1, -1,   2, 0, 0,   0, 0, 2,    0, 1, 0,   1.00f},   // top
        {16, 0,  -1, -1, 1,   2, 0, 0,   0, 0, -2,   0, -1, 0,  0.50f},   // bottom
    };

    private static void drawHead(GuiGraphicsExtractor g, float cx, float cy, float half, float yaw, float tilt, float alpha, float bright) {
        if (alpha <= 0.01f) return;
        for (int layer = 0; layer < 2; layer++) {                // 0 = head, 1 = hat overlay
            float scale = layer == 0 ? 1f : 1.125f;
            int texOff = layer == 0 ? 0 : 32;
            for (float[] f : FACES) {
                float[] n = rot(f[11], f[12], f[13], yaw, tilt);
                if (n[2] <= 0.001f) continue;                     // facing away
                float[] o = rot(f[2] * scale, f[3] * scale, f[4] * scale, yaw, tilt);
                float[] u = rot(f[5] * scale, f[6] * scale, f[7] * scale, yaw, tilt);
                float[] v = rot(f[8] * scale, f[9] * scale, f[10] * scale, yaw, tilt);
                // texel (i,j) -> screen: affine map, so each face is one matrix + 64 fills
                Matrix3x2f m = new Matrix3x2f(
                    half * u[0] / 8f, -half * u[1] / 8f,
                    half * v[0] / 8f, -half * v[1] / 8f,
                    cx + half * o[0], cy - half * o[1]);
                g.pose().pushMatrix();
                g.pose().mul(m);
                for (int j = 0; j < 8; j++) {
                    for (int i = 0; i < 8; i++) {
                        int px = PhoenixHeadTexture.get((int) f[0] + texOff + i, (int) f[1] + j);
                        int a = (px >>> 24) & 255;
                        if (a < 128) continue;
                        int rgb = shade(px & 0xFFFFFF, f[14] * (1.05f + bright));
                        g.fill(i, j, i + 1, j + 1, argb(alpha, rgb));
                    }
                }
                g.pose().popMatrix();
            }
        }
    }

    /** rotate by yaw around Y, then tilt around X (top tips towards the viewer). +Z = towards viewer. */
    private static float[] rot(float x, float y, float z, float yaw, float tilt) {
        float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
        float x1 = c * x + s * z, z1 = -s * x + c * z;
        float ct = (float) Math.cos(tilt), st = (float) Math.sin(tilt);
        float y2 = ct * y - st * z1, z2 = st * y + ct * z1;
        return new float[]{x1, y2, z2};
    }

    // ------------------------------------------------------------------ rays + glow
    private static void drawRays(GuiGraphicsExtractor g, float cx, float cy, float len, float t, float inten) {
        if (inten <= 0.01f) return;
        for (int k = 0; k < 16; k++) {
            float ang = (float) (k * Math.PI * 2 / 16 - 0.1 * t);
            float a = inten * (0.7f + 0.3f * (float) Math.sin(k * 3.1 + t * 2));
            int half = 4 + (k % 3) * 3;
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().rotate(ang);
            g.fillGradient(-half, 0, half, (int) len, argb(a, 0xFFC024), argb(0, 0xFF7814));
            g.pose().popMatrix();
        }
    }

    private static void drawGlow(GuiGraphicsExtractor g, float cx, float cy, float size, float inten) {
        CoreScene.sprite(g, CoreScene.GLOW, 64, 64, cx, cy, size * 6, size * 6, 0,
                argb(Math.min(1, inten * .85f), 0xFFA42E));
    }

    // ------------------------------------------------------------------ title
    private static final String[][] FONT = {
        {"P", "11110", "10001", "10001", "11110", "10000", "10000", "10000"},
        {"H", "10001", "10001", "10001", "11111", "10001", "10001", "10001"},
        {"O", "01110", "10001", "10001", "10001", "10001", "10001", "01110"},
        {"E", "11111", "10000", "10000", "11110", "10000", "10000", "11111"},
        {"N", "10001", "11001", "10101", "10011", "10001", "10001", "10001"},
        {"I", "111", "010", "010", "010", "010", "010", "111"},
        {"X", "10001", "10001", "01010", "00100", "01010", "10001", "10001"},
    };
    private static final int[] FACE_GRAD = {0xFFFCC8, 0xFFE26E, 0xFFC428, 0xD6780A, 0xFFAA1E, 0xFFD650};

    private static void drawTitle(GuiGraphicsExtractor g, int w, int h, float a, float out) {
        float appear = (float) PhoenixDropEffect.smooth(PhoenixDropEffect.ramp(a, 0, 0.12f));
        float alpha = appear * out;
        if (alpha <= 0.01f) return;
        float sc = (float) (1.0 + 0.45 * (1 - PhoenixDropEffect.easeOutBack(PhoenixDropEffect.ramp(a, 0, 0.32f), 2.2)));
        int blocks = 39;                                         // 5*6 + 3 letters wide + 6 gaps
        float block = (w * 0.46f) / blocks;                     // gui px per font block
        float cx = w / 2f, cy = h * 0.80f;

        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(sc * block / 8f, sc * block / 8f);       // work in 1/8-block units
        g.pose().translate(-blocks * 4f, -7 * 4f);

        // soft orange glow behind the word
        CoreScene.sprite(g, CoreScene.GLOW, 64, 64, blocks * 4, 28, blocks * 11f, 126, 0, argb(alpha * .65f, 0xFF8914));
        float shine = (a - 0.35f) * 60f - 8f;                    // sweep position in blocks
        for (int pass = 0; pass < 3; pass++) {
            int x0 = 0;
            for (String[] glyph : FONT) {
                int gw = glyph[1].length();
                for (int row = 0; row < 7; row++) {
                    for (int col = 0; col < gw; col++) {
                        if (glyph[row + 1].charAt(col) != '1') continue;
                        int x = (x0 + col) * 8, y = row * 8;
                        if (pass == 0) {                          // dark outline
                            g.fill(x - 1, y - 1, x + 9, y + 11, argb(alpha, 0x2A0800));
                        } else if (pass == 1) {                   // extrusion
                            g.fill(x, y + 2, x + 8, y + 10, argb(alpha, 0x6A2000));
                        } else {                                  // metallic face + bevel + shine
                            int top = gradAt(row / 7f), bot = gradAt((row + 1) / 7f);
                            g.fillGradient(x, y, x + 8, y + 8, argb(alpha, top), argb(alpha, bot));
                            g.fill(x, y, x + 8, y + 1, argb(alpha * 0.45f, 0xFFFFFF));
                            g.fill(x, y + 7, x + 8, y + 8, argb(alpha * 0.35f, 0x000000));
                            float d = Math.abs((x0 + col) + row * 0.4f - shine);
                            if (d < 1.6f) g.fill(x, y, x + 8, y + 8, argb(alpha * 0.6f * (1 - d / 1.6f), 0xFFFFFF));
                        }
                    }
                }
                x0 += gw + 1;
            }
        }
        g.pose().popMatrix();
    }

    private static int gradAt(float u) {
        u = Math.max(0, Math.min(1, u)) * (FACE_GRAD.length - 1);
        int i = Math.min((int) u, FACE_GRAD.length - 2);
        return PhoenixDropEffect.mix(FACE_GRAD[i], FACE_GRAD[i + 1], u - i);
    }

    // ------------------------------------------------------------------ colour utils
    private static int argb(float alpha, int rgb) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static int shade(int rgb, float k) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * k));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * k));
        int b = Math.min(255, (int) ((rgb & 255) * k));
        return (r << 16) | (g << 8) | b;
    }

    private PhoenixHud() {}
}
