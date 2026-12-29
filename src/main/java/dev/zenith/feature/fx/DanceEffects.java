package dev.zenith.feature.fx;

import dev.zenith.feature.emote.Move;
import static dev.zenith.feature.fx.GlowAtlas.Shape.*;
import static java.lang.Math.*;

/** Every emission is keyed to clip time so pausing and seeking also freeze and rewind the particles. */
final class DanceEffects {
    static void draw(Glow g,Move.Frame frame) {
        double t=frame.age()*.001;
        switch(frame.move().id()) {
            case "planetary_vibe" -> PlanetaryVibe.draw(g,t);
            case "poki" -> selfie(g,t%9.6);
            case "truelove" -> love(g,frame.move(),t);
            default -> StageEffects.draw(g,frame,t);
        }
    }
    private static double smooth(double u) {
        u=clamp(u,0,1);
        return u*u*(3-2*u);
    }
    private static void star(Glow g,double x,double y,double z,double size,double alpha,double seed,double t) {
        double pulse=.7+.3*sin(seed+16*t);
        int rgb=sin(seed*5)>.35?0x87DAFF:0xFF7FD7;
        g.shine(x,y,z,size*1.75,g.own(rgb,.38*alpha,0));
        g.dot(SPARK,x,y,z,size*pulse,g.own(rgb,alpha,.84),.45*sin(seed+t*3));
    }
    private static void love(Glow g,Move move,double t) {
        double period=460./60,phase=t%period;
        if(phase>.85 && phase<1.97 || phase>4.44 && phase<7.24) {
            float[] pose=new float[Move.SIZE];
            // Use fixed sample times, independent of render rate, to leave a trail in space.
            for(int i=(int)(t*42);i>=0 && i>t*42-21;i--) {
                double birth=i/42.,b=birth%period,age=(t-birth)*2;
                if(!(b>.85 && b<1.47 || b>4.44 && b<6.74)) continue;
                move.sample(round(birth*1000),pose);
                for(int side=0;side<2;side++) {
                    double seed=i*7.77+side*2.8;
                    var v=Move.wrist(pose,side==0);
                    star(g,v.x+.085*cos(seed),v.y+.12*age+.056*sin(seed),v.z+.055,
                        .08+.065*abs(sin(3*seed)),1-age*age,seed,t);
                }
            }
            double u=(phase-6.06)/.53;
            if(u>=0 && u<1) for(int i=0;i<18;i++) {
                double a=i*2.4,r=(.12+.28*abs(sin(i)))*sqrt(u);
                star(g,.79+r*cos(a),1.05+r*sin(a),.25+.17*cos(4*a),.16,1-u,a,t);
            }
        }
        if(t<7.22) return;
        double u=(t-7.22)%period;
        if(u>1.29) return;
        double drift=smooth((u-.52)/.77),reveal=smooth(u/.39);
        for(int i=0;i<88;i++) {
            double a=i*PI/44,seed=i*23.17,progress=abs(a-PI)/PI;
            double alpha=smooth(8*(reveal-progress+.08))*(1-drift);
            if(alpha<=0) continue;
            double x=.83*pow(sin(a),3),y=.044*(13*cos(a)-5*cos(2*a)-2*cos(3*a)-cos(4*a));
            double spread=.042+.18*drift;
            star(g,x*(1+.23*drift)+spread*sin(seed),1.635+y+spread*cos(seed)+.16*drift,
                .36+.13*sin(2*seed),.085+.108*abs(cos(seed*3)),alpha,seed,t);
        }
    }
    private static void selfie(Glow g,double t) {
        if(t<7.53 || t>9.55) return;
        double up=smooth((t-7.53)/.43),exit=smooth((t-9.21)/.26);
        double x=.25+.24*up+.031*sin(8*t),y=1.14+.78*up+.21*exit+.023*sin(12*t),z=.49+.11*up;
        double alpha=up*(1-exit);
        double a=.25+(1-up)*PI*2+.12*sin(5*t)+exit*PI;
        var p=new Phone(g,x,y,z,a,alpha);
        p.panel(SOLID,0,0,-.014,.166,.298,0x171A2B);
        p.panel(SOLID,0,0,.001,.166,.298,0x69748D);
        p.panel(SOLID,0,0,.003,.151,.283,0x20243B);
        p.panel(RING,0,-.015,.006,.091,.091,0x4595FF);
        p.panel(DISC,.009,-.01,.007,.033,.033,0x93E6FF);
        for(double cy:new double[]{.101,.059}) {
            p.panel(DISC,.043,cy,.008,.04,.04,0x8995AB);
            p.panel(DISC,.043,cy,.009,.028,.028,0x080D21);
        }
        p.panel(DISC,0,.101,.008,.016,.016,0xFAFADE);
        for(int i=0;i<17;i++) {
            double q=i*2.4,d=(t*2.5+i*.137)%1;
            star(g,x+.14*cos(q),y-.42*d+.1*sin(q),z-.04+.14*sin(q),.073,(1-d)*alpha,q,t);
        }
        double flash=exp(-pow((t-8.82)/.071,2));
        g.shine(x,y+.1,z+.03,.86,g.own(0xE6EFFF,flash,0));
        g.dot(SPARK,x,y+.1,z+.04,.48,g.own(0xFFFFFF,flash,0));
    }
    private record Phone(Glow g,double x,double y,double z,double turn,double alpha) {
        void panel(GlowAtlas.Shape shape,double u,double v,double depth,double w,double h,int rgb) {
            double c=cos(turn),s=sin(turn);
            g.plane(shape,x+c*u+s*depth,y+v,z-s*u+c*depth,c*w/2,0,-s*w/2,0,h/2,0,g.own(rgb,alpha,0));
        }
    }
}
