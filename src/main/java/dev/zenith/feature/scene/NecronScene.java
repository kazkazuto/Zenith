package dev.zenith.feature.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;

import static dev.zenith.feature.scene.CoreScene.rnd;
import static dev.zenith.feature.scene.SceneFx.alpha;
import static java.lang.Math.*;

/**
 * Necron's Handle. One instance describes one frame, with no simulation between frames.
 * Distances are on the 640 x 360 stage, relative to the moving center of the seal.
 */
final class NecronScene {
    static final int HIT = 3_000, SETTLE = HIT + 910, LENGTH = 5_800;
    private static final int LOCK = 2_320;
    private static final int[] START = {0, 350, 790};
    private static final int[] BEATS = {170, 780, 1_400, 1_940, LOCK, HIT, 3_940};
    private static final int[] BENDS = {3, 6, 11, 14, 19};
    private static final int WHITE = 0xF4FFF3, ICE = 0xC1FFBF, LEAF = 0x83FF32, MINT = 0x39FFA0, GOLD = 0xFFDF76;
    private static final String NAME = "NECRON'S HANDLE";

    private record Sprite(Identifier id, int w, int h, int tint) {
        Sprite(String name, int w, int h) {
            this(CoreScene.tex("necron_" + name), w, h, 0xFFFFFF);
        }

        Sprite tinted(int rgb) {
            return new Sprite(id, w, h, rgb);
        }
    }

    private static final Sprite FIELD = new Sprite("field", 1280, 720);
    private static final Sprite RAYS = new Sprite("rays", 1024, 1024), WAVE = new Sprite("wave", 1024, 1024);
    private static final Sprite BUBBLE = new Sprite("bubble", 96, 96), GEL = new Sprite("gel", 96, 96);
    private static final Sprite STRAND = new Sprite("strand", 96, 192), TITLE = new Sprite("title", 960, 160);
    private static final Sprite GLOW = new Sprite("glow", 128, 128);
    private static final Sprite JADE = GLOW.tinted(0x00D858), LIME = GLOW.tinted(0x9EFF23),
            SEAFOAM = GLOW.tinted(0x75FFC2), AMBER = GLOW.tinted(0xFFB323), SHADE = GLOW.tinted(0x00190F);
    private static final Sprite[] RINGS = new Sprite[3], VEINS = new Sprite[BENDS.length];

    static {
        for (int i = 0; i < RINGS.length; i++) RINGS[i] = new Sprite("ring_" + i, 1024, 1024);
        for (int i = 0; i < VEINS.length; i++) VEINS[i] = new Sprite("vein_" + i, 1080, 540);
    }

    private final GuiGraphicsExtractor g;
    private final double t, after, pulse, pull;
    private final float fade;

    private NecronScene(GuiGraphicsExtractor g, long since) {
        this.g = g;
        t = since;
        after = since - HIT;
        fade = opacity(since);
        pull = ease(t, 2_530, 2_890);
        double strength = 0;
        for (int beat : BEATS) strength += impulse(beat, 390);
        pulse = strength;
    }

    static float opacity(float t) {
        return (float) (1 - ease(t, 5_100, LENGTH));
    }

    static void draw(GuiGraphicsExtractor g, Font font, String heading, String item, ItemStack stack,
                     long since, int width, int height) {
        if (since < 0 || since >= LENGTH || width <= 0 || height <= 0) return;
        new NecronScene(g, since).frame(font, heading, item, stack, width, height);
    }

    private void frame(Font font, String heading, String item, ItemStack stack, int width, int height) {
        var stage = new CoreScene.Stage(width, height, height / 360f);
        // The field PNG carries the 40% veil and soft corners. Release the pre-scene dark behind the seal.
        g.nextStratum();
        sprite(FIELD, width / 2., height / 2., width, height, 0, 1 - .16 * ease(t, 3_260, 4_560));
        double compression = pull * (1 - ease(t, 2_880, HIT));
        double dark = .93 * (1 - ease(t, 0, 400)) + .18 * compression;
        if (dark > 0) g.fill(0, 0, width, height, color(0, dark));

        double shake = 3 * (1 - out(after, 0, 315)) * ease(after, 0, 38);
        float cx = (float) (320 + shake * sin(after * .063));
        float cy = (float) (177 - 18 * ease(t, 2_460, 3_370) + shake * cos(after * .057));
        CoreScene.push(g, stage);
        square(SHADE, 320, 163, 423, 0, .72 * compression);
        g.pose().translate(cx, cy);
        necronBack();
        CoreScene.pop(g);

        // Picture-in-picture coordinates are in GUI pixels. Its renderer does not use the GUI pose.
        if (after >= 0) {
            handle(stage, stack, cx, cy);
            CoreScene.push(g, stage);
            g.pose().translate(cx, cy);
            necronFront(font, heading, item);
            CoreScene.pop(g);
        }
        border(stage);
        double flash = ease(t, HIT - 70, HIT) * (1 - out(after, 0, 290));
        if (flash > 0 && !Minecraft.getInstance().options.hideLightningFlash().get()) {
            g.nextStratum();
            g.fill(0, 0, width, height, color(0xD9FFB0, .92 * flash));
        }
    }

    private void necronBack() {
        double appear = ease(t, 0, 440);
        square(JADE, 0, 0, 478, 0, appear * (.42 + .28 * pulse));
        veins(appear);
        dust(appear, pull * (1 - out(after, 0, 730)));
        g.nextStratum();
        if (after < 0) {
            double light = appear * (1 - pull);
            square(RAYS, 0, 0, 810, t * .00035, light * (.31 + .21 * pulse + .47 * ease(t, 1_850, 2_450)));
            square(SHADE, 0, 0, 290, 0, light * .88);
            rings(ease(t, 0, 174));
        } else {
            blast();
            spray(false);
        }
    }

    private void necronFront(Font font, String heading, String item) {
        double sweep = progress(after, 770, 1_170);
        double k = sin(PI * sweep), d = 52 - 104 * sweep;
        star(d * .74, d, 14 * k, k, true);
        spray(true);
        title(font, heading, item);
    }

    // Each vein is a stationary branching texture with a moving crop and a traveling, brighter band.
    private void veins(double appear) {
        double cut = appear * (1 - .87 * ease(t, 2_430, 2_870) + .63 * ease(t, 2_930, 3_060)
                - .74 * ease(t, 3_100, 4_650));
        var pose = g.pose();
        for (int i = 0; i < 12; i++) {
            if (i % 4 == 0) g.nextStratum();
            int id = i % VEINS.length;
            double angle = i * TAU / 12 + .11 + .15 * (rnd(i, 12) - .5) + .035 * sin(t * .003 + i) + .075 * pull;
            pose.pushMatrix();
            pose.rotate((float) angle);
            // Flip the UVs, not the quad's winding. A negative pose scale would be back-face culled.
            boolean mirror = i % 2 != 0;
            int sign = mirror ? -1 : 1;
            pose.scale((float) ((1.07 + .1 * rnd(i, 5)) / 3), (float) ((.78 + .15 * sin(t * .005 + i)) / 3));
            double start = 120 + rnd(i, 23) * 165;
            double end = 360 * out(t, start, start + 1_230);
            if (end > 0 && end < 358) {
                double y = sign * 3 * bend(end, BENDS[id]);
                square(JADE, end * 3, y, 225, 0, .68 * appear);
                square(LIME, end * 3, y, 82, 0, .68 * appear);
                pose.pushMatrix();
                pose.translate((float) (end * 3), (float) y);
                pose.scale(.25f, .25f);
                region(GEL, -48, -48, 0, 0, 96, 96, mirror, 0xFFFFFF, .96 * appear);
                pose.popMatrix();
            }
            strip(VEINS[id], 0, end, mirror, cut * (.35 + .08 * cos(i + t * .004)));
            for (int beat : BEATS) {
                double x = (t - beat - 60 * rnd(i, 28)) * (beat == HIT ? 1.18 : .68);
                if (x <= 0 || x > 465) continue;
                strip(VEINS[id], x - 95, min(x, end), mirror, .22 * cut);
                strip(VEINS[id], x - 48, min(x, end), mirror, .55 * cut);
                if (x > 355 || x > end) continue;
                double y = sign * 3 * bend(x, BENDS[id]);
                square(JADE, x * 3, y, 196, 0, .78 * cut);
                square(LIME, x * 3, y, 71, 0, .83 * cut);
                square(GLOW, x * 3, y, 29, 0, .86 * cut);
            }
            pose.popMatrix();
        }
    }

    private void strip(Sprite image, double start, double end, boolean mirror, double a) {
        int left = max(0, (int) (start * 3)), right = min(image.w, (int) (end * 3));
        if (left < right) region(image, left, -270, left, 0, right - left, 540, mirror, 0xFFFFFF, a);
    }

    // Same centerline as the PNG generator, so the pulses follow the bends exactly.
    private static double bend(double x, int id) {
        return (sin(x * .041 + id * 3) * 10 + sin(x * .086 + id) * 4 + cos(x * .021 + id) * 12
                + cos(x * .192 + id * 4) * 1.6 + sin(x * .49 + id) * .51) * ease(x, 0, 100);
    }

    private void dust(double appear, double contraction) {
        for (int i = 0; i < 195; i++) {
            if (i % 24 == 0) g.nextStratum();
            double angle = TAU * rnd(i, 35) + t * .00017 * (i % 2 == 0 ? 1 : -1) + contraction * .42;
            double d = (42 + 343 * rnd(i, 55)) * (1 - .87 * contraction) + max(0, after) * .017;
            double x = d * cos(angle), y = d * sin(angle) * .84 - 18 * sin(i + t * .002);
            double a = appear * (.37 + .63 * pow(.5 + .5 * sin(t * .006 + i * 31), 2)) * (.82 + .25 * pulse);
            double size = .48 + 1.37 * pow(rnd(i, 44), 2);
            if (i % 7 == 0) star(x, y, 1 + size * 2.1, a * .68, i % 3 == 0);
            else {
                if (i % 3 == 0) square(JADE, x, y, 15 * size, 0, a * .35);
                gem(x, y, size * .75, size, i % 4 == 0 ? LEAF : ICE, a);
            }
        }
        g.nextStratum();
        for (int i = 0; i < 44; i++) {
            double angle = rnd(i, 36) * TAU, r = 109 + rnd(i, 83) * 234;
            double x = cos(angle) * r + 6 * sin(i * 32 + t * .003);
            double y = sin(angle) * r + 42 - t * (.008 + rnd(i, 33) * .018);
            double size = 2 + pow(rnd(i, 93), 3) * 14;
            sprite(BUBBLE, x, y, size, size * (1 + .08 * sin(i + t * .01)), 0, appear * (.48 + .36 * sin(i + t * .0025)));
        }
    }

    // Work outside-in so each strand has both ring radii and disappears beneath the inner rim.
    private void rings(double appear) {
        double outer = 0, lock = impulse(LOCK, 370), swell = ease(t, 2_330, 2_550);
        for (int n = 2; n >= 0; n--) {
            int seat = BEATS[n + 1];
            double p = progress(t, START[n], seat);
            double a = appear * ease(p, 0, .52) * (1 - ease(t, 2_790, 2_930));
            if (a <= 0) continue;
            g.nextStratum();
            double r = (59 + 32 * n) * (1 + .98 * pow(1 - p, 3)
                    + .038 * sin(PI * progress(t, seat - 90, seat + 155)) + .07 * swell + .05 * pulse - .045 * lock)
                    * (1 - .962 * pull);
            double twist = 1 - ease(t, seat - 90, LOCK), direction = n == 1 ? -1 : 1;
            double phase = direction * (-(4.2 - n * .44) * (1 - p) * (1 - p) - (.6 + n * .36) * twist - .67 * pull * pull);
            if (n < 2) bridges(n, r, outer, phase);
            outer = r;
            square(WAVE, 0, 0, 2.275 * r, phase, a * (.5 + .36 * pulse));
            drips(r, n, phase, a);
            g.nextStratum();
            square(RINGS[n], 0, 0, r * 1024 / 420, phase, a);
            double bright = impulse(seat, 320) + lock + .6 * pull;
            square(WAVE, 0, 0, 2.275 * r, phase, bright * a);
            for (int j = 0; j < 4; j++) {
                double angle = phase + j * PI / 2, x = r * cos(angle), y = r * sin(angle);
                square(LIME, x, y, r * .48, 0, a * (.55 + .4 * bright));
                star(x, y, r * (.04 + .16 * bright), a * (.52 + .45 * bright), false);
                if (n == 2) {
                    gem(1.16 * x, 1.16 * y, 2.3, 3.1, ICE, a);
                    square(JADE, 1.17 * x, 1.17 * y, 20, 0, a);
                }
            }
            // Two lights on each rim brake onto opposite sockets at the lock.
            for (int j = 0; j < 2; j++) {
                g.nextStratum();
                double head = phase + PI * j + direction * (t - LOCK) * .0036 * (1 - ease(t, 2_070, LOCK));
                double d = r * (n == 1 ? 1.037 : 1.067);
                for (int i = 0; i < 14; i++) {
                    double angle = head - direction * .029 * i, tail = 1 - i / 14.;
                    square(i < 2 ? GLOW : LIME, d * cos(angle), d * sin(angle), d * (.13 + .15 * tail), 0, a * tail * .63);
                }
                star(d * cos(head), d * sin(head), r * .09, a, false);
            }
        }
        lockAndCollapse(appear);
    }

    private void bridges(int n, double inner, double outer, double phase) {
        double stretch = ease(t, 790 + n * 440, 1_150 + n * 440) * (1 - ease(t, 2_350, 2_690));
        if (stretch <= 0) return;
        for (int j = 0; j < 6; j++) {
            double start = TAU * (j + .31) / 6 + .21 * n + .21 * sin(t * .003 + j * 2) + phase * .34;
            double swing = sin(t * .006 + 2 * j + n);
            double end = start + (.25 + .14 * n) * swing * (1 - ease(t, 2_090, 2_300));
            double a = stretch * (.78 + .21 * cos(j + t * .005));
            double w = (9.5 + 2.2 * cos(j * 2.4)) * (1 - .33 * abs(swing));
            double x = (inner + 4) * cos(start), y = (inner + 4) * sin(start);
            double x2 = (outer - 5) * cos(end), y2 = (outer - 5) * sin(end);
            double distance = hypot(x2 - x, y2 - y), angle = atan2(y - y2, x - x2) + PI / 2;
            if (a < .01 || distance < 1) continue;
            double mx = (x + x2) / 2, my = (y + y2) / 2;
            sprite(JADE, mx, my, 4 * w, distance * 1.8, angle, a * .5);
            sprite(STRAND, mx, my, w * 2.1, distance, angle, a);
            sprite(STRAND, mx, my, w * 1.96, distance, angle + PI, a);
            square(BUBBLE, x, y, w * 1.29, 0, a);
            square(GEL, x2, y2, w * 1.4, angle, a);
        }
    }

    private void drips(double r, int n, double phase, double a) {
        for (int i = 0; i < 8; i++) {
            int id = i + n * 17;
            double angle = .26 + (PI - .52) * (i + .2 + .56 * rnd(id, 63)) / 8 + .07 * sin(phase + i);
            double x = r * cos(angle), y = r * sin(angle);
            double p = ((t + 1_500 * rnd(id, 31)) / (630 + rnd(id, 28) * 790)) % 1;
            double height = (12 + rnd(id, 23) * 32) * (1 - pull), w = (4 + rnd(id, 84) * 6) * (1 - pull);
            double depth = height * (.09 + .91 * p * p), dx = 2 * cos(i + t * .006) * p;
            double length = depth * (1 - ease(p, .8, .99));
            sprite(STRAND, x + dx * .5, y + length * .5, w * 2.9, length + 1, -atan2(dx, length), a * .92);
            double size = w * (.25 + .75 * ease(p, 0, .5)) * (1 - ease(p, .82, 1));
            sprite(GEL, x + dx, y + depth, size, size * (1.1 + p * .5), -.15 * dx, a);
            if (p < .29) {
                double fall = p / .29;
                sprite(GEL, x + dx, y + height * (.69 + fall * 1.45), w * (1 - fall), w * (1.22 - fall), 0, a * (1 - fall));
            }
        }
    }

    private void lockAndCollapse(double appear) {
        g.nextStratum();
        double latch = ease(t, 2_120, LOCK) * (1 - ease(t, 2_490, 2_790));
        if (latch > 0) {
            double x = 151 - 12 * latch;
            for (int i = 0; i < 4; i++) {
                g.pose().pushMatrix();
                g.pose().rotate((float) (i * PI / 2));
                line(20, 0, x, 0, 1, ICE, latch);
                sprite(LIME, x * .51, 0, x * 1.34, 22, 0, latch);
                gem(x, 0, 10, 5, LEAF, latch);
                gem(x, 0, 6, 3, WHITE, latch);
                star(x, 0, 19, latch, false);
                g.pose().popMatrix();
            }
        }
        double pin = ease(t, 2_620, 2_890), release = ease(t, 2_880, HIT);
        square(JADE, 0, 0, 144 + 82 * pulse + 140 * pin, 0, appear * (.62 + .31 * pulse));
        square(LIME, 0, 0, 55 + 74 * pulse + 135 * release, 0, appear * .8);
        star(0, 0, 7 + 10 * pulse + pin * 6 + 30 * release, appear, false);
        sprite(GLOW, 0, 0, 70 + 110 * pulse + 470 * release, 3 + 4 * pulse + 11 * release, 0, appear * (.6 + release));
        sprite(SEAFOAM, 0, 0, 9 + 10 * release, 390, 0, pin * .73);
        double a = ease(t, 2_440, 2_740) * (1 - ease(t, 2_860, 2_990));
        if (a <= 0) return;
        for (int i = 0; i < 54; i++) {
            if (i % 24 == 0) g.nextStratum();
            double angle = rnd(i, 122) * TAU;
            double d = (56 + 270 * rnd(i, 432)) * pow(1 - progress(t, 2_480 + rnd(i, 96) * 220, 2_980), 1.45);
            double end = d * (1.09 + .4 * rnd(i, 453));
            line(d * cos(angle), d * sin(angle), end * cos(angle), end * sin(angle),
                    .5 + rnd(i, 23), i % 3 == 0 ? WHITE : LEAF, a * .72);
        }
    }

    private void blast() {
        double kick = 1 - out(after, 0, 1_100), halo = out(after, 0, 780);
        for (int i = 0; i < 3; i++) {
            double p = progress(after, i * 63, 690 + i * 162);
            if (p > 0 && p < 1) square(WAVE, 0, 0, (53 + 960 * out(p, 0, 1)) * (1 - .18 * i), 0, (1 - p) * .98);
        }
        double r = (78 + 4 * sin(after * .003) + 9 * impulse(3_940, 480)) * out(after, 0, 460);
        square(RINGS[2], 0, 0, r * 2.44, .22 + after / 4_100, .59 * halo);
        square(RINGS[1], 0, 0, r * 1.94, -.2 - after / 2_600, .36 * halo);
        square(WAVE, 0, 0, r * 2.28, 0, .89 * halo);
        square(JADE, 0, 0, 435, 0, .71);
        square(RAYS, 0, 0, 790 + 200 * kick, after * .00034, .76 + .72 * kick);
        square(RAYS, 0, 0, 580, -after * .00024, .55 + .39 * kick);
        square(LIME, 0, 0, 259 + 104 * kick, 0, .75 + .12 * pulse);
        square(GLOW, 0, 0, 141 + 190 * kick, 0, .64 + .45 * kick);
        sprite(SEAFOAM, 0, 0, 625, 28 + 45 * kick, 0, .57 + .28 * kick);
        for (int j = 0; j < 4; j++) {
            double angle = .22 + after / 4_100 + j * PI / 2;
            star(r * cos(angle), r * sin(angle), 6 + 2.5 * sin(j + after * .006), halo, false);
        }
        double a = 1 - progress(after, 40, 420);
        if (a <= 0) return;
        for (int i = 0; i < 72; i++) {
            if (i % 24 == 0) g.nextStratum();
            double angle = rnd(i, 320) * TAU, d = 28 + (135 + 296 * rnd(i, 512)) * out(after, 0, 670);
            double end = d + 20 + 139 * rnd(i, 727);
            line(d * cos(angle), d * sin(angle), end * cos(angle), end * sin(angle),
                    .6 + 1.2 * rnd(i, 82), i % 3 == 0 ? WHITE : LEAF, a * .83);
        }
    }

    private void spray(boolean near) {
        if (after >= 2_450) return;
        int count = 0;
        var pose = g.pose();
        for (int i = 0; i < 212; i++) {
            if (near != (i % 5 == 0)) continue;
            double angle = rnd(i, 9) * TAU, life = progress(after, rnd(i, 76) * 100, 790 + rnd(i, 23) * 1_660);
            if (life <= 0 || life >= 1) continue;
            double v = out(life, 0, .8), r = (60 + rnd(i, 63) * 307) * (near ? 1.19 : 1);
            double x = cos(angle) * (15 + r * v), y = sin(angle) * (.76 * r * v + 15) - 33 * v + life * life * (80 + 155 * rnd(i, 78));
            // Fade particles that would cross the rising name.
            double a = (1 - ease(life, .44, 1)) * ease(life, 0, .055)
                    * (1 - .94 * ease(after, 350, 740) * ease(y, 79, 112) * (1 - ease(abs(x), 103, 156)));
            if (a * fade < .004) continue;
            if (count++ % 16 == 0) g.nextStratum();
            double z = (.75 + 3.6 * pow(rnd(i, 8), 2)) * (near ? 1.52 : 1) * (1 - .55 * life);
            pose.pushMatrix();
            pose.translate((float) x, (float) y);
            pose.rotate((float) angle);
            if (i % 4 == 0) {
                double size = z * 3.8, stretch = 1.9 * pow(1 - v, 3) + 1 + .16 * sin(22 * life + i);
                square(JADE, 0, 0, size * 2.2, 0, a * .6);
                sprite(i % 8 == 0 ? BUBBLE : GEL, 0, 0, size * .8, stretch * size, -PI / 2, a);
            } else if (i % 7 == 0) {
                star(0, 0, z * 2, a, true);
            } else {
                int c = i % 3 == 0 ? GOLD : i % 3 == 1 ? LEAF : MINT;
                square(i % 3 == 0 ? AMBER : JADE, 0, 0, z * 6, 0, a * .49);
                pose.rotate((float) (i + 7 * life));
                pose.scale((float) z, (float) z);
                g.fill(-1, -1, 1, 1, color(c, a));
                CoreScene.fill(g, -1, -1, 2, .65f, color(WHITE, a * .74));
            }
            pose.popMatrix();
        }
    }

    private void handle(CoreScene.Stage stage, ItemStack stack, float cx, float cy) {
        double exit = ease(t, 5_250, 5_740);
        double size = (116 * out(after, 0, 220) - 45 * ease(t, HIT + 200, SETTLE)) * (1 - exit);
        if (size <= .1) return;
        // A late inventory sync must not leave the seal empty. Prefer the actual server model as soon as it arrives.
        if (stack == null || stack.isEmpty()) stack = new ItemStack(Items.STICK);
        double yaw = TAU * (1 - out(after, 0, 790)) + .22 * sin(after * .003);
        double pitch = .16, roll = .13 + .075 * sin(after * .003);
        // The study spans 14 units at size / 10. The fixed stick spans 13 texels at 2 * size / 16.
        // Its occupied texels are offset half a pixel from center on both axes.
        double modelSize = size * (14. * 8 / (10 * 13));
        double x = cx, y = cy + 2.3 * sin(after * .004) - 3 * exit;
        if (stack.is(Items.STICK)) {
            double halfPixel = modelSize / 16;
            double dx = -halfPixel * (cos(roll) + sin(roll)), dy = halfPixel * (cos(roll) - sin(roll));
            x -= dx * cos(yaw) + dy * sin(pitch) * sin(yaw);
            y -= dy * cos(pitch);
        }
        float pixels = (float) modelSize * stage.u();
        if (pixels < .5f) return;
        g.nextStratum();
        // SceneItem flips the vertical axis, hence the signs of pitch and roll.
        SceneItem.draw(g, stack, stage.x((float) x), stage.y((float) y), pixels, (float) yaw, (float) -pitch, (float) -roll);
    }

    private void title(Font font, String heading, String item) {
        if (after < 340 || fade <= .01f) return;
        g.nextStratum();
        double k = out(after, 440, 1_150);
        sprite(SHADE, 0, 126, 440, 121, 0, k * .97);
        String name = item.toUpperCase(Locale.ROOT).replace('\u2019', '\'');
        if (NAME.equals(name)) {
            nameLetters();
        } else {
            // The theme selector also accepts renamed drops. Keep their actual name.
            double rise = out(after, 340, 850);
            float scale = min(3.08f, 264f / max(1, font.width(name)));
            CoreScene.centered(g, font, name, 0, (float) (106 + 11 * (1 - rise)), scale, color(ICE, rise));
        }

        double tier = out(after, 940, 1_240);
        float tierScale = min(1.18f, 190f / max(1, font.width(heading)));
        float gap = max(59, font.width(heading) * tierScale * .5f + 7);
        g.nextStratum();
        if (tier > 0) CoreScene.centered(g, font, heading, 0, (float) (142 + 6 * (1 - tier)), tierScale, color(0x86FFAC, tier));
        double a = ease(after, 865, 1_200);
        for (int side = -1; side <= 1; side += 2) {
            if (a > 0) {
                for (int j = 0; j < 20; j++) {
                    line(side * (gap + j * 2.4 * a), 146, side * (gap + (j + 1) * 2.4 * a), 146, .78, MINT, a * (1 - j * .05));
                }
                gem(gap * side, 146, 2.1, 2.5, ICE, a);
            }
            star(142 * side, 117, 4.5 + 2 * sin(side + after * .005), k * .83, false);
            gem(side * 151, 117, 1, 1.5, LEAF, k * .8);
        }
        double sweep = progress(after, 955, 1_440);
        star(-123 + 241 * sweep, 106, 9, sin(PI * sweep), false);
    }

    // One moving cell per letter. Row two is just the face of the letter, lit as the glint passes.
    private void nameLetters() {
        var pose = g.pose();
        float x = -42;
        for (int i = 0; i < NAME.length(); i++) {
            double rise = out(after, 340 + i * 27, 610 + i * 27);
            if (rise <= 0) break;
            double glint = exp(-pow((after - 955 - i * 34) / 89, 2));
            pose.pushMatrix();
            pose.translate(x * 3.08f, (float) (106 + 11 * (1 - rise)));
            pose.scale(3.08f, 3.08f);
            square(LIME, 2.5, 3.5, 19, 0, .16 * rise + .28 * glint);
            pose.scale(.125f, .125f);
            region(TITLE, -12, -8, i * 64, 0, 64, 80, false, 0xFFFFFF, rise);
            region(TITLE, -12, -8, i * 64, 80, 64, 80, false, WHITE, rise * glint);
            pose.popMatrix();
            x += switch (NAME.charAt(i)) { case '\'' -> 3; case ' ' -> 4; default -> 6; };
        }
    }

    // Use the real window edges on wider and narrower displays.
    private void border(CoreScene.Stage stage) {
        double a = ease(t, 230, 980) * (.45 + .55 * pulse);
        if (fade * a < .004) return;
        var pose = g.pose();
        float halfWidth = stage.width() / (2 * stage.u()) - 5;
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dy = -1; dy <= 1; dy += 2) {
                g.nextStratum();
                pose.pushMatrix();
                pose.translate(stage.width() / 2f + dx * halfWidth * stage.u(), stage.y(180 + dy * 175));
                pose.scale(stage.u(), stage.u());
                line(-dx * 12, 0, -dx * halfWidth, 0, .64, MINT, a * .52);
                line(0, -dy * 12, 0, -dy * 175, .64, MINT, a * .52);
                line(0, -dy * 12, -dx * 12, 0, .98, LEAF, a);
                line(-dx * 7, -dy * 16, -dx * 16, -dy * 7, .78, MINT, a);
                line(-dx * 16, -dy * 7, -dx * 44, -dy * 7, .7, MINT, a * .7);
                line(-dx * 7, -dy * 16, -dx * 7, -dy * 44, .7, MINT, a * .7);
                gem(-dx * 4, -dy * 4, 2.4, 2.4, ICE, a);
                gem(-dx * 44, -dy * 7, 1.5, 1.5, LEAF, a);
                gem(-dx * 7, -dy * 44, 1.5, 1.5, LEAF, a);
                star(-dx * halfWidth * (1 - t % 2_100 / 2_100), 0, 3, a, false);
                pose.popMatrix();
            }
        }
    }

    private int color(int rgb, double a) {
        return alpha(rgb, (float) (a * fade));
    }

    private void sprite(Sprite image, double x, double y, double w, double h, double angle, double a) {
        if (a * fade < .004 || w <= 0 || h <= 0) return;
        CoreScene.sprite(g, image.id, image.w, image.h, (float) x, (float) y, (float) w, (float) h,
                (float) angle, color(image.tint, a));
    }

    private void square(Sprite image, double x, double y, double size, double angle, double a) {
        sprite(image, x, y, size, size, angle, a);
    }

    private void region(Sprite image, int x, int y, int u, int v, int w, int h, boolean mirror, int tint, double a) {
        if (a * fade < .004) return;
        g.blit(RenderPipelines.GUI_TEXTURED, image.id, x, y, u, mirror ? v + h : v, w, h, w, mirror ? -h : h,
                image.w, image.h, color(tint, a));
    }

    private void line(double x0, double y0, double x1, double y1, double width, int rgb, double a) {
        CoreScene.line(g, (float) x0, (float) y0, (float) x1, (float) y1, (float) width, color(rgb, a));
    }

    private void gem(double x, double y, double rx, double ry, int rgb, double a) {
        if (a * fade < .004) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) x, (float) y);
        pose.scale((float) (rx * .70710678), (float) (ry * .70710678));
        pose.rotate((float) (PI / 4));
        g.fill(-1, -1, 1, 1, color(rgb, a));
        pose.popMatrix();
    }

    private void star(double x, double y, double w, double a, boolean warm) {
        if (w <= 0 || a * fade < .004) return;
        square(warm ? AMBER : LIME, x, y, w * 5, 0, a * .78);
        square(GLOW, x, y, w * 1.3, 0, a);
        gem(x, y, w, .11 * w, warm ? GOLD : ICE, a);
        gem(x, y, w * .12, w * 1.28, WHITE, a);
    }

    private static double progress(double value, double start, double end) {
        return clamp((value - start) / (end - start), 0., 1.);
    }

    private static double ease(double value, double start, double end) {
        double p = progress(value, start, end);
        return p * p * (3 - 2 * p);
    }

    private static double out(double value, double start, double end) {
        return SceneFx.outCubic((float) progress(value, start, end));
    }

    private double impulse(double beat, double span) {
        return ease(t, beat - 65, beat) * (1 - out(t, beat, beat + span));
    }
}
