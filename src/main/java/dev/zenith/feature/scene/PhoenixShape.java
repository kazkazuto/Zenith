package dev.zenith.feature.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The voxel phoenix from the video, as a point cloud (1 unit = 1 voxel).
 * Body/head/crest/tail points are in body space; wing points are in wing space
 * (relative to the shoulder pivot) so the wings can fold and flap.
 * Facing +Z (towards the viewer), +X = viewer's right, +Y = up.
 */
final class PhoenixShape {

    public static final class Pt {
        public final float x, y, z;
        public final boolean wing;
        public final int rgb;
        public float appear;    // seconds into the effect when this voxel ignites

        Pt(float x, float y, float z, boolean wing, int rgb) {
            this.x = x; this.y = y; this.z = z; this.wing = wing; this.rgb = rgb;
        }
    }

    public static final float PIVOT_X = 2.6f, PIVOT_Y = 2.0f, PIVOT_Z = -0.3f;

    static final int YEL = 0xFFEC78, GOLD = 0xFFC024, ORG = 0xFF7814, RED = 0xDE2C14, CRIM = 0x960E14, BLK = 0x1A0E0E;

    public static final List<Pt> POINTS = build();

    private static List<Pt> build() {
        List<Pt> pts = new ArrayList<>();
        // body (front shell only — particles don't need the inside)
        for (int x = -3; x <= 3; x++)
            for (int y = -5; y <= 5; y++) {
                double e = Math.pow(x / 3.4, 2) + Math.pow(y / 5.1, 2);
                if (e > 1) continue;
                float z = (float) (3.2 * Math.sqrt(Math.max(0, 1 - e)));
                int c = grad((4 - y) / 9.0, YEL, GOLD, ORG, RED);
                pts.add(new Pt(x, y, z, false, c));
            }
        // neck + head
        for (int x = -2; x <= 2; x++)
            for (int y = 5; y <= 10; y++) {
                double d = Math.pow(x / 2.5, 2) + Math.pow((y - 8) / 2.5, 2);
                if (y <= 6 && Math.abs(x) <= 1) d = 0;
                if (d > 1) continue;
                pts.add(new Pt(x, y, 3f, false, y >= 10 ? grad(0.5, GOLD, ORG) : YEL));
            }
        pts.add(new Pt(-1, 9, 3.6f, false, BLK));            // eyes
        pts.add(new Pt(1, 9, 3.6f, false, BLK));
        pts.add(new Pt(0, 8, 4.2f, false, YEL));             // beak
        pts.add(new Pt(0, 7, 4.6f, false, ORG));
        pts.add(new Pt(0, 6, 4.8f, false, RED));
        // crest plumes
        float[][] plumes = {{0, 9}, {-1, 7}, {1, 7}, {-2, 5}, {2, 5}};
        for (float[] pl : plumes)
            for (float s = 0; s < pl[1]; s += 0.5f) {
                float u = s / pl[1];
                pts.add(new Pt(pl[0] * (1 + 0.1f * s), 10.5f + 0.9f * s - 0.02f * s * s, 1.0f - 0.5f * s,
                    false, grad(u, GOLD, ORG, RED)));
            }
        // tail feathers
        for (int k = -3; k <= 3; k++) {
            float L = 16 - Math.abs(k) * 2.0f;
            for (float s = 0; s < L; s += 0.6f) {
                float u = s / L;
                float x = k * 0.5f + k * 0.3f * s, y = -5 - 0.78f * s + 0.01f * s * s, z = -2.5f - 0.6f * s;
                int w = u > 0.55f ? 1 : 0;
                for (int dx = -w; dx <= w; dx++) {
                    int c = (w == 1 && dx == 0 && u > 0.6f && u < 0.9f) ? YEL : grad(u, GOLD, ORG, RED, CRIM);
                    pts.add(new Pt(x + dx, y, z, false, c));
                }
            }
        }
        // right wing (left wing is mirrored at runtime)
        int S = 19;
        for (int x = 0; x <= S; x++) {
            double xf = x / (double) S;
            double ytop = 5.2 * Math.sin(Math.PI / 2 * Math.min(xf / 0.42, 1)) - Math.max(0, xf - 0.42) * S * 0.30;
            double chord = (4.5 + 8.5 * Math.pow(xf, 0.8)) * (1 - 0.55 * Math.pow(Math.max(0, (xf - 0.86) / 0.14), 2));
            double ybot = ytop - chord;
            for (int y = (int) Math.floor(ybot); y <= (int) Math.floor(ytop + 0.5); y++) {
                if (y < ybot) continue;
                double u = (ytop - y) / chord;
                if (xf > 0.45 && u > 0.58 && x % 2 == 1) continue;       // separated primary feathers
                double uu = Math.min(1, u * 0.85 + xf * 0.28);
                pts.add(new Pt(x, y, 0.5f, true, grad(uu, YEL, GOLD, ORG, RED, CRIM)));
            }
        }
        // ignition order: centre first, wing tips and tail last (as in the video)
        Random r = new Random(5);
        double max = 0;
        double[] dist = new double[pts.size()];
        for (int i = 0; i < pts.size(); i++) {
            Pt p = pts.get(i);
            double px = p.wing ? p.x + PIVOT_X : p.x, py = p.wing ? p.y + PIVOT_Y : p.y;
            dist[i] = Math.sqrt(px * px + (py - 1) * (py - 1) + p.z * p.z);
            max = Math.max(max, dist[i]);
        }
        for (int i = 0; i < pts.size(); i++) {
            pts.get(i).appear = (float) (2.15 + 1.55 * dist[i] / max + r.nextGaussian() * 0.08);
        }
        return pts;
    }

    static int grad(double u, int... stops) {
        u = Math.max(0, Math.min(1, u)) * (stops.length - 1);
        int i = Math.min((int) u, stops.length - 2);
        double f = u - i;
        int a = stops[i], b = stops[i + 1];
        int r = (int) (((a >> 16) & 255) * (1 - f) + ((b >> 16) & 255) * f);
        int g = (int) (((a >> 8) & 255) * (1 - f) + ((b >> 8) & 255) * f);
        int bl = (int) ((a & 255) * (1 - f) + (b & 255) * f);
        return (r << 16) | (g << 8) | bl;
    }

    private PhoenixShape() {}
}
