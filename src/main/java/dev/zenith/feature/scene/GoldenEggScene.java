package dev.zenith.feature.scene;

import dev.zenith.feature.price.Tracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;

import static dev.zenith.feature.scene.CoreScene.rnd;
import static java.lang.Math.*;

/** Seven golden drops wind up an orrery. All coordinates are in stage pixels. */
final class GoldenEggScene {
    static final int HIT = 3_240, SETTLE = 4_200, LENGTH = 6_440;
    private static final int LOCK = 2_410;
    private static final int[] SEATS = {1_090, 1_670, 2_250};
    private static final int[] BEATS = {340, 1_090, 1_670, 2_250, LOCK, HIT, SETTLE};
    private static final int GOLD = 0xFFD139, WHITE = 0xFFFDE5, HONEY = 0xFF970D, EMBER = 0xFF5205;
    private record Art(Identifier id, int w, int h) {
        Art(String key, int w, int h) { this(CoreScene.tex("aurum_" + key), w, h); }
        Art(String key, int w) { this(key, w, w); }
    }
    private static final Art LIGHT = new Art("light", 192), GLINT = new Art("glint", 192),
            BEAD = new Art("bead", 192), WAVE = new Art("wave", 512), RAYS = new Art("rays", 1024),
            SUN = new Art("sun", 1024), VIGNETTE = new Art("vignette", 512), TITLE = new Art("title", 1000, 224);
    private static final Art[] DIAL = {new Art("dial0", 1024), new Art("dial1", 1024), new Art("dial2", 1024)};
    private static final Art[] VEIN = {new Art("vein0", 1024, 384), new Art("vein1", 1024, 384), new Art("vein2", 1024, 384)};
    private final GuiGraphicsExtractor g;
    private final CoreScene.Stage stage;
    private final double t, dt, light, gather, pulse, exit, cy;
    private final float fade;

    static float opacity(long t) { return (float) (1 - ease(t, 5_660, LENGTH)); }

    private GoldenEggScene(GuiGraphicsExtractor g, long ms, int w, int h) {
        this.g = g;
        stage = new CoreScene.Stage(w, h, h / 360f);
        t = ms;
        dt = t - HIT;
        fade = opacity(ms);
        exit = ease(t, 5_810, 6_380);
        light = ease(t, 0, 540);
        gather = ease(t, 2_550, 3_048);
        double sum = 0;
        for (int beat : BEATS) sum += strike(beat, 410);
        pulse = sum;
        cy = 180 - 23 * ease(t, 2_750, 3_800) + 2 * sin(dt * .004) * ease(dt, 100, 670);
    }

    static void draw(GuiGraphicsExtractor g, Font font, String heading, String item, ItemStack stack,
                     long ms, int w, int h) {
        if (ms >= 0 && ms < LENGTH && w > 0 && h > 0)
            new GoldenEggScene(g, ms, w, h).frame(font, heading, item, stack);
    }

    private void frame(Font font, String heading, String item, ItemStack stack) {
        double squeeze = ease(t, 1_650, 3_057) * (1 - ease(dt, -40, 550));
        int w = stage.width(), h = stage.height();
        g.nextStratum();
        g.fill(0, 0, w, h, color(0x110609, .95 - .32 * light + .23 * squeeze - .14 * ease(dt, 0, 940)));
        img(VIGNETTE, w*.5, h*.5, w * (1.13 - .13 * squeeze), h, 0, 0xFFFFFF, .91);
        center();
        lamp(0, 0, 840, 0xB63A00, light * (.43 + pulse * .32) * (1 - .73 * squeeze));
        dust();
        veins();
        if (dt < 0) {
            square(RAYS, 0, 0, 730, t*.0004, light * (.34 + .4*pulse) * (1 - gather));
            dials();
            travelers();
            ignition();
        } else {
            corona();
            shower(false);
        }
        CoreScene.pop(g);
        if (dt >= 0) {
            model(stack);
            center();
            shower(true);
            // Continue the contracting point of light through the release, even with flashes off.
            double glint = 1-out(dt,0,335);
            lamp(0,0,272*glint,WHITE,glint);
            img(LIGHT,0,0,944*glint,48,0,WHITE,glint);
            spark(0,0,310*glint,glint);
            CoreScene.pop(g);
            CoreScene.push(g, stage);
            title(font, heading, item);
            CoreScene.pop(g);
        }
        // Let the light recede above the halo so the gold price has contrast.
        if (dt > 350) {
            CoreScene.push(g, stage);
            img(LIGHT,320,35,526,126,0,0x1A0705,.97*ease(dt,350,936));
            CoreScene.pop(g);
        }
        border();
        double flare = ease(dt, -82, 0) * (1 - out(dt, 0, 385));
        if (flare > 0 && !Minecraft.getInstance().options.hideLightningFlash().get()) {
            g.nextStratum();
            g.fill(0, 0, w, h, color(0xFFF6C1, flare * .93));
        }
    }

    private void center() {
        CoreScene.push(g, stage);
        g.pose().translate(320, (float)cy);
    }

    private void dust() {
        double pinch = gather * (1 - out(dt, 0, 870));
        for (int i = 0; i < 186; ++i) {
            if (i%32 == 0) g.nextStratum();
            double a = TAU*rnd(i,11) + t*.00015*(i%3-1) + .8*pinch;
            double radius = (48 + 353*rnd(i,38)) * (1 - .86*pinch);
            double x = radius*cos(a), y = radius*sin(a)*.71 + 17*cos(i + t*.0018);
            double tw = pow(.5 + .5*sin(i*15 + t*(.003 + .002*rnd(i,45))), 3);
            double k = light*(.19 + .81*tw)*(1 - .8*ease(dt, 340, 740)*ease(y, 76, 104)*(1-ease(abs(x), 96, 155)));
            double r = .38 + 1.65*pow(rnd(i,84), 3);
            if (i%6 == 0) spark(x, y, 8 + 12*tw, k);
            else {
                if (i%4 == 0) lamp(x, y, 16*r, HONEY, .48*k);
                diamond(x, y, r, i%3 == 0 ? WHITE : GOLD, k);
            }
        }
    }

    // The coil grows through curved, forked channels. The brighter crop travels on each beat.
    private void veins() {
        double k = light*(1 - .94*ease(t, 2_555, 3_060) + .86*ease(dt, -80, 90) - .92*ease(dt, 180, 1_430));
        if (k <= .005) return;
        var p = g.pose();
        for (int i = 0; i < 11; i++) {
            int n = i%3;
            if (n == 0) g.nextStratum();
            p.pushMatrix();
            p.rotate((float)(i*TAU/11 + .064*sin(t*.002+i*21) + .22*gather + .1));
            p.scale((float)((1.08 + .22*rnd(i,5))/3), (float)((.86 + .17*sin(i+t*.003))/3));
            double end = 341*out(t, 262 + rnd(i,16)*210, 1_745 + rnd(i,99)*430);
            strip(VEIN[n], 0, end, k*(.44 + .12*cos(t*.004+i)));
            for (int beat : BEATS) {
                double x = (t - beat - 110*rnd(i,53))*(beat == HIT ? 1.13 : .49);
                if (x <= 0 || x > 443) continue;
                strip(VEIN[n], x-99, min(end,x), k*.38);
                strip(VEIN[n], x-43, min(end,x), k*.93);
                if (x > end) continue;
                double y = 14*sin(.032*x+n*2)+5*cos(.076*x+n)+1.4*sin(.17*x+n)+.4*sin(.37*x);
                lamp(3*x, 3*y, 225, EMBER, .8*k);
                lamp(3*x, 3*y, 94, GOLD, .95*k);
                spark(3*x, 3*y, 40, k);
            }
            p.popMatrix();
        }
    }

    private void strip(Art tex, double a, double b, double opacity) {
        int start = max(0, (int)(a*3)), span = (int)(b*3)-start;
        if (span > 0) g.blit(RenderPipelines.GUI_TEXTURED, tex.id, start, -192, start, 0, span, 384,
                span, 384, tex.w, tex.h, color(0xFFFFFF, opacity));
    }

    private void dials() {
        var p = g.pose();
        double open = 1 - ease(t, 2_936, 3_082);
        if (open <= 0) return;
        for (int i = 2; i >= 0; i--) {
            int start = 220 + i*335, end = SEATS[i];
            double a = ease(t, start, start+390)*open;
            if (a <= 0) continue;
            double arrive = out(t, start, end), flat = ease(t,start+145,end);
            double dir = i == 1 ? -1 : 1;
            double r = (64 + 28*i)*(.21 + .79*arrive + .054*strike(end,246) + .042*strike(LOCK,314))*(1-.96*gather);
            double angle = dir*(1-flat)*1.7 + i*PI/3;
            double twist = dir*(-3.5*(1-arrive)-.67*(1-ease(t,end,LOCK))+1.64*gather);
            g.nextStratum();
            p.pushMatrix();
            p.rotate((float)angle);
            p.scale(1, (float)(.26 + .74*flat));
            square(WAVE, 0, 0, r*2.35, 0, a*(.46+.4*pulse));
            square(DIAL[i], 0, 0, r*1024/388, twist, a);
            for (int j = 0; j < 3; j++) {
                double head = (j*TAU/3 - PI/2) - angle + twist;
                for (int m = 0; m < 12; m++) {
                    double phi = head-dir*.042*m;
                    double tail = 1-m/12.;
                    lamp(r*cos(phi), r*sin(phi), (11+25*tail)*r/110, m==0 ? WHITE : HONEY, .81*a*tail);
                }
                spark(r*cos(head), r*sin(head), r*.38, a);
            }
            p.popMatrix();
        }
        double locked = ease(t, 2_134, LOCK) * open;
        if (locked > 0) {
            g.nextStratum();
            double radius = (134 + 7*strike(LOCK,315))*(1-.96*gather);
            for (int i=0;i<12;i++) {
                p.pushMatrix();
                p.rotate((float)(i*TAU/12+1.64*gather));
                double length=(i%3==0 ? 20 : 8)*locked*(1-gather);
                diamond(radius, 0, length*.61, HONEY, locked);
                diamond(radius, 0, length*.31, WHITE, locked);
                line(radius-length,0,radius+length,0,.9,WHITE,.9*locked);
                spark(radius,0,25*locked,locked);
                p.popMatrix();
            }
        }
    }

    // Clockwise from the helmet. A common angle keeps every socket one seventh of a turn apart.
    private record Satellite(String name, int beat, int pixels) {}
    private static final Satellite[] ORBIT = {
            new Satellite("Golden Dragon Helmet", 2, 36),
            new Satellite("Golden Fragment", 0, 31),
            new Satellite("Golden Dragon Chestplate", 1, 28),
            new Satellite("Golden Droplet", 1, 40),
            new Satellite("Golden Dragon Boots", 2, 29),
            new Satellite("Golden Dragon Leggings", 0, 27),
            new Satellite("Midas Jewel", 2, 31)
    };

    private static double orbit(int i, double ms) {
        return -PI/2 + TAU*i/ORBIT.length - 3.65*(1-ease(ms,-350,SEATS[2])) + 1.64*ease(ms,2_550,3_048);
    }

    private static double radius(int i, double ms) {
        int at = SEATS[ORBIT[i].beat];
        return (121 + 31*(1-ease(ms, at-1_005, at)))*(1-.99*ease(ms,2_550,3_048));
    }

    private void travelers() {
        for (int i = 0; i < ORBIT.length; ++i) {
            Satellite satellite = ORBIT[i];
            int at = SEATS[satellite.beat];
            double k = ease(t, at-1_005, at-660)*(1-ease(t,2_730,2_998));
            if (k <= 0) continue;
            double r = radius(i,t), angle = orbit(i,t);
            double x = r*cos(angle), y = r*sin(angle);
            double size = k*(1+.16*strike(at,300));
            g.nextStratum();
            double px=x, py=y;
            for (int j=1;j<=24;j++) {
                double ms = t - j*10;
                double a = orbit(i,ms), b = radius(i,ms);
                double tx=b*cos(a), ty=b*sin(a);
                double trail = (1-j/25.)*k*min(1,hypot(tx-px,ty-py)*.7);
                if (trail>.01) {
                    line(px,py,tx,ty,5*trail,HONEY,.58*trail);
                    line(px,py,tx,ty,1.8*trail,WHITE,.87*trail);
                    lamp(tx,ty,38*trail,EMBER,.66*trail);
                    if (j%3==1) square(BEAD,tx+sin(i+j)*5,ty+cos(i+j)*6,6*trail,0,k);
                }
                px=tx; py=ty;
            }
            lamp(x, y, 115*size, HONEY, .83*k);
            lamp(x, y, 66*size, 0x310C00, .93*k);
            square(WAVE,x,y,46*size,0,k);
            square(DIAL[0],x,y,51*size,angle,k);
            g.nextStratum();
            ItemStack item = satellite.name.equals("Golden Droplet") ? new ItemStack(Items.GOLD_NUGGET) : Tracker.itemFor(satellite.name);
            if (item == null || item.isEmpty()) square(BEAD, x, y, 22*size, angle, k);
            else CoreScene.item(g, item, (float)x, (float)y, (float)(satellite.pixels*size), (float)(.19*sin(t*.006+i) - .32*(1-k)));
            spark(x+13*size,y-12*size,24*size,k);
            double flash = strike(at,410);
            lamp(x,y,96,WHITE,.62*flash);
            square(WAVE,x,y,89*out(t,at,at+370),0,flash);
        }
    }

    private void ignition() {
        g.nextStratum();
        double descent = ease(t,0,340), y = -173*(1-descent);
        double fire = ease(t, 2_920, HIT), lock = strike(LOCK, 457);
        double size = 8 + 11*light + 8*pulse + 12*lock + 19*gather + 72*pow(fire,5);
        if (descent < 1) {
            img(LIGHT,0,y-51,15,242,0,HONEY,1-descent);
            square(BEAD,0,y,15,0,1-descent);
        }
        lamp(0,y,size*10,EMBER,.93);
        lamp(0,y,size*5,GOLD,.74+.23*pulse);
        lamp(0,y,size*2,WHITE,1);
        spark(0,y,4*size,1);
        img(LIGHT,0,y,size*9+411*fire,6+fire*19,0,WHITE,.56+.42*fire);
        if (gather>0) {
            for (int i=0;i<56;i++) {
                double a = TAU*rnd(i,4), z = 1-ease(t,2_580+240*rnd(i,6),3_166);
                double r = 324*z*rnd(i,54), q=r+z*57;
                line(r*cos(a),r*sin(a),q*cos(a),q*sin(a),.8,GOLD,.95*gather*z);
            }
        }
    }

    private void corona() {
        double wake = out(dt,0,700), kick = 1-out(dt,0,1_340);
        double beat = strike(SETTLE,530);
        double r = wake*(66 + 3*beat + 2*sin(dt*.005))*(1-.54*exit);
        g.nextStratum();
        lamp(0,0,684,EMBER,.91);
        square(RAYS,0,0,934 + 376*kick,.00029*dt,1 + .2*beat);
        square(RAYS,0,0,715,-.00019*dt,.84);
        lamp(0,0,370,HONEY,.88);
        for (int i=0;i<3;i++) {
            double p = progress(dt,i*80,840+151*i);
            if (p>0 && p<1) square(WAVE,0,0,20+964*out(p,0,1),0,1-p);
        }
        square(SUN,0,0,r*4,dt*.00026,wake);
        square(DIAL[2],0,0,2.52*r,-dt*.00037,.95*wake);
        square(WAVE,0,0,2.15*r,0,.91*wake);
        lamp(0,0,262+294*kick,GOLD,.9);
        lamp(0,0,169+249*kick,WHITE,.86);
        img(LIGHT,0,0,818,25+22*kick,0,WHITE,.45+.3*kick);
        for (int i=0;i<8;i++) {
            double a=dt*.00026+TAU*i/8;
            spark(1.54*r*cos(a),1.54*r*sin(a),24+12*cos(dt*.004+i*7),wake);
        }
        // Ripples reflect the floating egg.
        double k = ease(dt,360,915)*(1-exit), y = 74-2*sin(dt*.004);
        img(LIGHT,0,y,324*k,47,0,HONEY,.9*k);
        img(LIGHT,0,y,159*k,18,0,WHITE,k);
        img(WAVE,0,y,175*k,20,0,WHITE,k);
        for (int i=0;i<3;i++) {
            double u=(dt/1_950+i/3.)%1;
            img(WAVE,0,y,(76+201*u)*k,6+29*u,0,GOLD,.93*k*sin(PI*u));
        }
        for (int i=0;i<41;i++) {
            double a=TAU*rnd(i,93)+.001*dt, u=(rnd(i,77)+.0009*dt)%1;
            double x=cos(a)*(52+52*rnd(i,313));
            diamond(x,y+8*sin(a)-u*(8+24*rnd(i,31)),1.2,i%2==0 ? GOLD : WHITE,k*sin(PI*u));
        }
    }

    private void model(ItemStack stack) {
        double rise=out(dt,0,283), settle=ease(dt,217,960);
        double size=rise*(103-29*settle)*(1-exit);
        if (size*stage.u() < 1) return;
        if (stack==null || stack.isEmpty()) stack=new ItemStack(Items.DRAGON_EGG);
        double spin=TAU*(1-out(dt,0,970)) + .45 + .28*sin(dt*.0028);
        double roll=.26*(1-settle)*cos(dt*.012);
        g.nextStratum();
        SceneItem.draw(g,stack,stage.x(320),stage.y((float)(cy-10*(rise-settle)-2)),(float)size*stage.u(),
                (float)spin,.14f,(float)roll);
    }

    private void shower(boolean front) {
        if (dt >= 2_600) return;
        int count=0;
        for (int i=0;i<245;i++) {
            if ((i%6==0)!=front) continue;
            double u=progress(dt,rnd(i,22)*170,860+1_740*rnd(i,29));
            if (u<=0 || u>=1) continue;
            if (count++%28==0) g.nextStratum();
            double a=TAU*rnd(i,59);
            double r=(62+306*rnd(i,1))*out(u,0,.93)*(front?1.34:1);
            double x=r*cos(a), y=.88*r*sin(a)-56*sin(PI*u)+u*u*(70+151*rnd(i,2));
            double k=(1-ease(u,.41,1))*ease(u,0,.03)*(1-.97*ease(dt,335,715)*ease(y,83,108)*(1-ease(abs(x),102,182)));
            if (front) k *= .25+.75*ease(hypot(x,y),30,81);
            double s=(1.2+6*pow(rnd(i,44),3))*(front?1.6:1)*(1-.72*u);
            if (i%4==0) {
                lamp(x,y,9*s,HONEY,.62*k);
                img(BEAD,x,y,s*1.7,s*(1.7+2*(1-out(u,0,.35))),a+PI/2,0xFFFFFF,k);
            } else if (i%5==0) spark(x,y,s*6,k);
            else {
                var p=g.pose();
                p.pushMatrix();
                p.translate((float)x,(float)y);
                p.rotate((float)(i+u*7));
                double w=s*(.13+.87*abs(cos(i+u*11)));
                p.scale((float)w,(float)s);
                CoreScene.fill(g,-.5f,-.5f,1,1,color(i%3==0?GOLD:HONEY,k));
                CoreScene.fill(g,-.5f,-.5f,1,.38f,color(WHITE,k*.91));
                p.popMatrix();
            }
            if (dt<403 && i%4==1) {
                double q=1-ease(dt,0,403);
                line(x,y,x+q*144*cos(a),y+q*144*sin(a),1.25,WHITE,k*q);
            }
        }
    }

    private void title(Font font, String heading, String item) {
        double k=out(dt,330,850);
        if (k<=0) return;
        g.nextStratum();
        img(LIGHT,320,287,611,170,0,0x1A0610,.99*k);
        img(LIGHT,320,282,459,87,0,0x260D01,.89*k);
        String name = item.toUpperCase(Locale.ROOT);
        if (name.equals("GOLDEN EGG")) {
            var p=g.pose();
            for (int i=0;i<10;i++) {
                if (i==6) continue;
                double u = out(dt,350+i*32,712+i*32);
                if (u <= 0) break;
                double sweep=exp(-pow((dt-1_024-i*49)/105,2));
                double x=320 + (i-4.5)*26 + (i<6 ? 3:-3);
                double y=281+17*(1-u);
                lamp(x,y,88,HONEY,(.23+.48*sweep)*u);
                p.pushMatrix();
                p.translate((float)x,(float)y);
                p.scale(.319f, .369f);
                glyph(i,0,u);
                if (sweep>.005) glyph(i,112,sweep*u);
                p.popMatrix();
            }
            double p1=progress(dt,960,1540);
            spark(190+260*p1,268,37,sin(PI*p1));
        } else {
            CoreScene.centered(g,font,name,320,(float)(268+14*(1-k)),min(3.3f,269f/max(1,font.width(name))),color(GOLD,k));
        }
        double a=out(dt,878,1_234);
        float sub=min(1.27f,152f/max(1,font.width(heading)));
        double gap=max(53,font.width(heading)*sub*.5+7);
        for (int side=-1;side<=1;side+=2) {
            double x=320+side*gap;
            for (int j=0;j<20;j++) line(x+side*3*j*a,316,x+side*3*(j+1)*a,316,.87,GOLD,a*(1-j*.05));
            diamond(x,316,3*a,GOLD,a);
            spark(320+side*(137+4*k),281,31+8*sin(dt*.006+side),k);
        }
        CoreScene.centered(g,font,heading,320,(float)(311+7*(1-a)),sub,color(0xFFDF84,a));
    }

    private void glyph(int i,int row,double opacity) {
        g.blit(RenderPipelines.GUI_TEXTURED,TITLE.id,-50,-56,100*i,row,100,112,100,112,1000,224,color(0xFFFFFF,opacity));
    }

    private void border() {
        double a = ease(t,180,1_207)*(.61+.32*pulse)*(1-.75*gather+.75*ease(dt,0,580));
        if (a*fade<.004) return;
        CoreScene.push(g,stage);
        double w=stage.width()/(2*stage.u())-6;
        for (int sign=-1;sign<=1;sign+=2) {
            for (int dir=-1;dir<=1;dir+=2) {
                double x=320+w*sign, y=180+174*dir;
                line(x-sign*22,y,320,y,.58,HONEY,.84*a);
                line(x,y-dir*22,x,180,.58,HONEY,.84*a);
                line(x-sign*22,y,x,y-dir*22,1.2,GOLD,a);
                line(x-sign*52,y-dir*4,x-sign*17,y-dir*4,.72,GOLD,a);
                line(x-sign*4,y-dir*52,x-sign*4,y-dir*17,.72,GOLD,a);
                diamond(x-sign*11,y-dir*11,4,GOLD,a);
                diamond(x-sign*5,y-dir*5,2,GOLD,a);
                spark(x-sign*11,y-dir*11,27,a);
                spark(x-sign*(23+(w-23)*(.5+.5*sin(t*.002+dir*sign))),y,16,a);
            }
        }
        CoreScene.pop(g);
    }

    private void line(double x,double y,double x2,double y2,double width,int tint,double a) {
        CoreScene.line(g,(float)x,(float)y,(float)x2,(float)y2,(float)width,color(tint,a));
    }
    private void diamond(double x,double y,double size,int tint,double a) {
        if (a*fade>.004) CoreScene.diamond(g,(float)x,(float)y,(float)size,color(tint,a));
    }
    private void lamp(double x,double y,double size,int tint,double a) {
        img(LIGHT,x,y,size,size,0,tint,a);
    }
    private void spark(double x,double y,double size,double a) {
        lamp(x,y,size*2,HONEY,a*.8);
        img(GLINT,x,y,size,size,0,0xFFFFFF,a);
    }
    private void square(Art art,double x,double y,double size,double angle,double a) {
        img(art,x,y,size,size,angle,0xFFFFFF,a);
    }
    private void img(Art art,double x,double y,double w,double h,double angle,int tint,double a) {
        if (a*fade>.004) CoreScene.sprite(g,art.id,art.w,art.h,(float)x,(float)y,(float)w,(float)h,(float)angle,color(tint,a));
    }
    private int color(int rgb,double a) { return SceneFx.alpha(rgb,(float)(a*fade)); }
    private double strike(double at,double span) { return ease(t,at-60,at)*(1-out(t,at,at+span)); }
    private static double progress(double v,double lo,double hi) { return clamp((v-lo)/(hi-lo),0.,1.); }
    private static double ease(double v,double lo,double hi) {
        double u=progress(v,lo,hi);
        return u*u*(3-2*u);
    }
    private static double out(double v,double lo,double hi) { return SceneFx.outCubic((float)progress(v,lo,hi)); }
}
