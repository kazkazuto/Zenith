package dev.zenith.feature.price;

import dev.zenith.Zenith;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.*;

/** The recap as a picture to share. Drawn off the game thread from a finished copy, never from the live session. */
public final class RecapImage {
    private static final int WIDTH = 1200, PAD = 48, INNER = WIDTH-PAD*2;
    private static final Color TEXT = new Color(0xF4F6FF), MUTED = new Color(0xA9B1C9), GOOD = new Color(0x4ADE80), BAD = new Color(0xF87171), GOLD = new Color(0xFFD385);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMMM d, yyyy  ·  h:mm a",Locale.US);

    /** Everything the picture says, settled on the game thread. */
    public record Card(String name, long start, boolean coins, List<PlaySession.Line> tiles, boolean loss, List<PlaySession.Line> highlights,
                       List<PlaySession.Line> drops, int moreDrops, List<PlaySession.Line> kills, int accent, int from, int to) {}

    public static Card card(PlaySession s, double least, boolean name, boolean coins, int accent, int from, int to) {
        List<PlaySession.Line> tiles = new ArrayList<>();
        tiles.add(new PlaySession.Line("Played",PlaySession.time(s.played),""));
        if (s.afk >= 60_000) tiles.add(new PlaySession.Line("AFK",PlaySession.time(s.afk),""));
        if (coins && !s.empty()) {
            tiles.add(new PlaySession.Line("Profit",PlaySession.signed(s.profit()),""));
            if (Double.isFinite(s.hourly())) tiles.add(new PlaySession.Line("Per hour",PlaySession.signed(s.hourly()),""));
        }
        var notable = s.notable(least);
        List<PlaySession.Line> drops = notable.stream().limit(8).map(d -> new PlaySession.Line(d.getKey(),
            coins && d.getValue().value > 0 ? PriceMath.coins(d.getValue().value) : "","×"+String.format(Locale.US,"%,d",d.getValue().count))).toList();
        List<PlaySession.Line> kills = s.ranked().stream().limit(6)
            .map(k -> new PlaySession.Line(k.getKey(),String.format(Locale.US,"%,d",k.getValue()),"")).toList();
        return new Card(name ? s.name : "",s.start,coins,tiles,s.profit() < 0,s.highlights(least,coins),drops,Math.max(0,notable.size()-8),kills,accent,from,to);
    }

    private static Font font(int style, int size) { return new Font(Font.SANS_SERIF,style,size); }
    private static String fit(Graphics2D g, String text, int width) {
        if (g.getFontMetrics().stringWidth(text) <= width) return text;
        while (!text.isEmpty() && g.getFontMetrics().stringWidth(text+"…") > width) text = text.substring(0,text.length()-1);
        return text.strip()+"…";
    }
    private static void put(Graphics2D g, String text, int x, int y, int width, Color color, Font font) {
        g.setFont(font); g.setColor(color); g.drawString(fit(g,text,width),x,y);
    }
    private static int right(Graphics2D g, String text, int right, int y, Color color, Font font) {
        g.setFont(font); g.setColor(color);
        int w = g.getFontMetrics().stringWidth(text);
        g.drawString(text,right-w,y);
        return w;
    }
    private static void box(Graphics2D g, int x, int y, int w, int h) {
        g.setColor(new Color(0x5C060A16,true)); g.fillRoundRect(x,y,w,h,22,22);
        g.setColor(new Color(0x1FFFFFFF,true)); g.drawRoundRect(x,y,w,h,22,22);
    }

    public static BufferedImage draw(Card c) {
        Color accent = new Color(c.accent & 0xFFFFFF);
        int column = (INNER-24)/2;
        boolean side = !c.drops.isEmpty() || !c.kills.isEmpty();
        int left = c.highlights.isEmpty() ? 0 : 58+c.highlights.size()*62;
        int drops = c.drops.isEmpty() ? 0 : 58+c.drops.size()*38+(c.moreDrops > 0 ? 32 : 0);
        int kills = c.kills.isEmpty() ? 0 : 58+c.kills.size()*38;
        // Kills go under whichever column is shorter.
        boolean under = left > 0 && (drops > left || drops == 0);
        int one = left+(under && kills > 0 ? kills+(left > 0 ? 24 : 0) : 0), two = drops+(!under && kills > 0 ? kills+(drops > 0 ? 24 : 0) : 0);
        int body = 282, height = body+Math.max(one,two)+(side || left > 0 ? 28 : 0)+44;
        BufferedImage out = new BufferedImage(WIDTH,height,BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setPaint(new GradientPaint(0,0,new Color(c.from & 0xFFFFFF),0,height,new Color(c.to & 0xFFFFFF)));
        g.fillRect(0,0,WIDTH,height);
        g.setPaint(new RadialGradientPaint(new Point(WIDTH-120,0),620,new float[]{0,1},new Color[]{new Color(accent.getRed(),accent.getGreen(),accent.getBlue(),70),new Color(accent.getRed(),accent.getGreen(),accent.getBlue(),0)}));
        g.fillRect(0,0,WIDTH,height);

        put(g,"Session Recap",PAD,84,700,TEXT,font(Font.BOLD,44));
        String when = DAY.format(Instant.ofEpochMilli(c.start).atZone(ZoneId.systemDefault()));
        put(g,c.name.isEmpty() ? when : c.name+"  ·  "+when,PAD,120,900,MUTED,font(Font.PLAIN,22));
        try (var in = RecapImage.class.getResourceAsStream("/assets/zenith/icon.png")) {
            BufferedImage icon = in == null ? null : javax.imageio.ImageIO.read(in);
            if (icon != null) g.drawImage(icon,WIDTH-PAD-72,46,72,72,null);
        } catch (java.io.IOException e) { Zenith.LOG.debug("No icon for the recap",e); }

        int n = c.tiles.size(), each = (INNER-18*(n-1))/n;
        for (int i = 0; i < n; i++) {
            var t = c.tiles.get(i);
            int x = PAD+i*(each+18);
            box(g,x,148,each,106);
            put(g,t.label(),x+22,182,each-40,MUTED,font(Font.PLAIN,20));
            boolean money = t.label().equals("Profit") || t.label().equals("Per hour");
            put(g,t.value(),x+22,230,each-40,money ? c.loss ? BAD : GOOD : TEXT,font(Font.BOLD,38));
        }
        int y = body, x = PAD, w = left > 0 && two > 0 ? column : INNER;
        if (left > 0) {
            head(g,"Highlights",x,y,w,left,accent);
            int row = y+58;
            for (var h : c.highlights) {
                put(g,h.label(),x+22,row+14,w-44,MUTED,font(Font.PLAIN,17));
                g.setFont(font(Font.PLAIN,18));
                int note = Math.min(g.getFontMetrics().stringWidth(h.note()),(w-60)/2);
                put(g,h.value(),x+22,row+40,w-60-note,TEXT,font(Font.BOLD,22));
                put(g,h.note(),x+w-22-note,row+40,note+2,MUTED,font(Font.PLAIN,18));
                row += 62;
            }
            y += left+24;
        }
        int x2 = left > 0 ? PAD+column+24 : PAD, y2 = body;
        if (drops > 0) {
            int dw = left > 0 ? column : INNER;
            head(g,"Notable drops",x2,y2,dw,drops,accent);
            rows(g,c.drops,x2,y2+58,dw,GOLD);
            if (c.moreDrops > 0) put(g,"and "+c.moreDrops+" more",x2+22,y2+58+c.drops.size()*38+18,dw-44,MUTED,font(Font.PLAIN,18));
            y2 += drops+24;
        }
        if (kills > 0) {
            int kx = under ? x : x2, ky = under ? y : y2, kw = left > 0 && two > 0 ? column : INNER;
            head(g,"Kills",kx,ky,kw,kills,accent);
            rows(g,c.kills,kx,ky+58,kw,TEXT);
        }
        right(g,"Zenith for DragSim",WIDTH-PAD,height-24,MUTED,font(Font.PLAIN,17));
        g.dispose();
        return out;
    }
    private static void head(Graphics2D g, String title, int x, int y, int w, int h, Color accent) {
        box(g,x,y,w,h);
        put(g,title,x+22,y+38,w-44,accent,font(Font.BOLD,22));
    }
    private static void rows(Graphics2D g, List<PlaySession.Line> rows, int x, int y, int w, Color color) {
        for (var r : rows) {
            int used = right(g,r.value(),x+w-22,y+18,color,font(Font.BOLD,21));
            g.setFont(font(Font.PLAIN,18));
            int note = r.note().isEmpty() ? 0 : g.getFontMetrics().stringWidth(r.note())+12;
            put(g,r.label(),x+22,y+18,w-60-used-note,TEXT,font(Font.PLAIN,21));
            int at = x+22+g.getFontMetrics().stringWidth(fit(g,r.label(),w-60-used-note));
            if (note > 0) put(g,r.note(),at+12,y+18,note,MUTED,font(Font.PLAIN,18));
            y += 38;
        }
    }

    /** Writes the card; false when it couldn't. Not for the game thread. */
    public static boolean write(Card card, File to) {
        try {
            to.getAbsoluteFile().getParentFile().mkdirs();
            return javax.imageio.ImageIO.write(draw(card),"png",to);
        } catch (Exception | LinkageError | AWTError e) {
            Zenith.LOG.error("Could not draw the recap",e);
            return false;
        }
    }
    private RecapImage() {}
}
