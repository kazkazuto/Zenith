package dev.zenith.feature.fx;

import dev.zenith.feature.emote.Move;
import org.joml.Vector3f;
import static dev.zenith.feature.fx.GlowAtlas.Shape.*;
import static java.lang.Math.*;

/** Clip-time cues in player space. No world particles to clean up on stop, pause or seek. */
final class StageEffects {
    private static final int AQUA=0x16FFEB, BLUE=0x19B7FF, PINK=0xFF52C8;
    static void draw(Glow g,Move.Frame frame,double t) {
        switch(frame.move().id()) {
            case "mine" -> kiss(g,frame,t);
            case "mystery" -> magic(g,frame,t*60%438);
            case "snowmix" -> snow(g,frame,t);
            case "mikubeam" -> beam(g,frame,t%10);
            case "mikumiku" -> stage(g,t%12);
            case "sixseven" -> numbers(g,t*60%334);
        }
    }
    private static double gate(double t,double start,double end,double fade) {
        return clamp(min(t-start,end-t)/fade,0,1);
    }
    private static void ring(Glow g,double x,double y,double z,double r,double tilt,double width,int rgb,double alpha) {
        if(alpha<=0) return;
        int c=g.own(rgb,alpha,.26);
        g.ribbon(40,true,u->new double[]{x+r*cos(TAU*u),y+tilt*r*cos(TAU*u),z+r*sin(TAU*u)},u->width,u->c);
    }
    private static void sparkle(Glow g,double x,double y,double z,double size,int rgb,double alpha) {
        g.shine(x,y,z,size*1.6,g.own(rgb,.65*alpha,0));
        g.dot(SPARK,x,y,z,size,g.own(rgb,alpha,.8));
    }
    private static void trail(Glow g,Move.Frame f,boolean right,double length,double alpha,int rgb) {
        if(alpha<=0) return;
        int samples=g.pieces(16);
        var points=new Vector3f[samples+1];
        float[] p=new float[Move.SIZE];
        for(int i=0;i<=samples;i++) {
            f.move().sample(f.age()-round(length*i/samples),p);
            points[i]=Move.wrist(p,right);
        }
        g.ribbon(16,false,u->{
            var v=points[(int)round(u*samples)];
            return new double[]{v.x,v.y,v.z+.09};
        },u->.057*(1-u),u->g.own(rgb,(1-u)*alpha,.42));
        var v=points[0];
        sparkle(g,v.x,v.y,v.z+.085,.24,rgb,alpha);
    }
    private static void magic(Glow g,Move.Frame f,double k) {
        double hand=gate(k,5,106,7)+gate(k,298,425,9);
        trail(g,f,true,175,hand,BLUE);
        trail(g,f,false,210,gate(k,42,99,6)+gate(k,180,227,5)+gate(k,348,414,6),BLUE);
        if(k>35 && k<101) {
            var wrist=Move.wrist(f.pose(),k<52);
            double a=gate(k,35,101,10);
            g.dot(ORB,wrist.x,wrist.y,wrist.z+.14,.18,g.own(0xA4FEFF,a,.82));
            g.shine(wrist.x,wrist.y,wrist.z+.14,.48,g.own(BLUE,a,0));
            g.dot(RING,wrist.x,wrist.y,wrist.z+.14,.26+.065*sin(k*.3),g.own(AQUA,.68*a,0));
        }
        double waist=gate(k,111,201,9)+gate(k,247,286,6);
        double legs=gate(k,137,155,6)+gate(k,159,188,7)+gate(k,219,247,7)+gate(k,274,297,5);
        double x=-f.pose()[0]*.0586;
        for(int i=0;i<3;i++) {
            double h=.94+.13*sin(.18*k+i*.68);
            ring(g,x,h,0,.48-i*.04,.12*sin(.16*k),.017,BLUE,waist*(1-i*.22));
            for(int s=-1;s<=1;s+=2) {
                if(k>210 && s>0) continue;
                ring(g,x+s*(k<205?.36:.25),.43+.13*sin(.18*k)+i*.102,0,.178,.21*s,.017,BLUE,legs*(1-.28*i));
            }
        }
        double arc=gate(k,181,223,6)+gate(k,294,347,8);
        if(arc>0) {
            for(int i=0;i<12;i++) {
                double a=(k-i*.62)*.108;
                double px=k<230?-.57+.39*cos(a):.32+.34*cos(a);
                sparkle(g,px,1.81+.32*sin(a),.46,.15-i*.008,BLUE,arc*(1-i*.07));
            }
        }
        double flash=gate(k,330,351,10);
        if(flash>0) sparkle(g,.58,1.87,.43,.68,BLUE,flash);
    }
    private static void kiss(Glow g,Move.Frame f,double t) {
        double k=t*60;
        if(k<165) {
            double a=gate(k,101,162,15);
            g.dot(HEART,0,1.53,.54,.56*a,g.own(0xFF0B36,a,0));
            g.shine(0,1.54,.54,.73,g.own(0xFF1743,.38*a,0));
            return;
        }
        double u=(k-165)%466;
        for(int i=0;i<16;i++) {
            boolean right=i>=8;
            double v=(u-(right?401:376)-(i%8)*2.3)/48;
            if(v<0) v+=466./48;
            if(v>=1) continue;
            double x=(right?1:-1)*(.21+v*1.13), y=1.42+.37*v+.074*sin(i*8+4*v);
            double alpha=gate(v,0,1,.16);
            g.dot(HEART,x,y,.46+v*.15,.23-.09*v,g.own(0xFF0638,alpha,.07),.31*sin(i*7));
            sparkle(g,x+.09,y+.05,.5+v*.16,.084,PINK,alpha);
        }
    }
    private static void snow(Glow g,Move.Frame f,double t) {
        double k=t*60%622;
        for(int i=0;i<g.sparkles(44);i++) {
            double a=i*2.39996+.54*t, h=(i*.618+t*.28)%1;
            double r=.61+.54*abs(sin(3.1*i));
            double alpha=gate(h,0,1,.18)*(.68+.3*cos(4*t+i));
            double x=r*cos(a),z=r*sin(a),y=.04+h*2.58;
            if(z>.1 && abs(x)<.42) alpha*=.15;
            g.dot(i%3==0?SNOW:SPARK,x,y,z,i%3==0?.26:.071,g.own(0xA6EFFF,alpha,.57),a);
            g.shine(x,y,z,.26,g.own(BLUE,.52*alpha,0));
        }
        for(int i=0;i<19;i++) {
            double x=(i-9)*.13;
            g.plane(GLOW,x,.76,-.76,.27,0,0,0,1.32+.31*sin(i+t*3),0,
                g.own(i%4==0?0x926BFF:BLUE,.29+.12*sin(5*t+i*.5),0));
        }
        double leap=gate(k,0,82,10);
        if(leap>0) for(int side=-1;side<=1;side+=2) {
            int sign=side;
            double h=2.45+.14*sin(k*.13);
            g.ribbon(52,false,u->{
                double a=TAU*u+k*.062, r=.12+.68*sin(PI*u);
                return new double[]{sign*r*cos(a),h*u,sign*r*sin(a)};
            },u->.018,u->g.own(AQUA,leap*sin(PI*u),.5));
            double flash=gate(k,21,69,12), x=side*(.17+.006*abs(k-46));
            g.dot(SNOW,x,h,.06,.4,g.own(0xAEFCFF,flash,.65),sign*t*3);
            sparkle(g,x,h,.08,.34,BLUE,flash);
        }
        double swirl=gate(k,99,159,11)+gate(k,470,554,10);
        if(swirl>0) g.ribbon(48,false,u->{
            double a=TAU*u+7*t;
            return new double[]{.7*cos(a),2.25*u,.7*sin(a)};
        },u->.019,u->g.own(AQUA,swirl*sin(PI*u),.46));
        trail(g,f,true,286,.64,0x6EDDFF);
        trail(g,f,false,286,.64,0x6EDDFF);
        ring(g,0,.035,0,.64+.15*sin(t*6),0,.021,BLUE,.73);
    }
    // Outlined, slanted digits. Coordinates are in a small upright grid.
    private static final int[][] DIGITS={
        {},{2,2,5,0,5,10},{0,2,2,0,5,0,7,2,7,4,0,10,7,10},
        {0,0,7,0,3,5,6,5,7,7,6,9,4,10,1,10,0,9},{},{},
        {7,1,5,0,3,0,1,2,0,7,1,9,3,10,5,10,7,8,7,6,5,5,2,5,0,7},{0,0,7,0,3,10}
    };
    private static void digit(Glow g,int n,double x,double y,double scale,double alpha,boolean gold) {
        if(alpha<=0) return;
        int[] p=DIGITS[n];
        g.shine(x,y,0,1.02*scale,g.own(gold?0xFF3516:AQUA,.84*alpha,0));
        for(int layer=0;layer<2;layer++) {
            double size=(layer==0?.122:.084)*scale;
            for(int i=2;i<p.length;i+=2) {
                int steps=2*max(abs(p[i]-p[i-2]),abs(p[i+1]-p[i-1]));
                for(int j=0;j<=steps;j++) {
                    double u=(double)j/steps;
                    double h=(p[i+1]*u+p[i-1]*(1-u))*.1;
                    double dx=(3.5-(p[i]*u+p[i-2]*(1-u)))*.045+(h-.5)*.098;
                    int color=layer==0?0xFFFFFF:gold?0xFFFA29:AQUA;
                    if(gold && layer==1) color=0xFFFB1C-((int)(h*h*113)<<8);
                    g.dot(DISC,x+dx*scale,y+(.5-h)*.52*scale,.013*layer,size,g.own(color,alpha,0));
                }
            }
        }
    }
    private static void numbers(Glow g,double k) {
        double alpha=gate(k,8,172,15);
        if(alpha<=0) return;
        for(int s=-1;s<=1;s+=2) {
            double pop=1+.13*exp(-pow((k-24)/7,2));
            double y=2.01+s*.051*sin(k*.166);
            digit(g,s>0?6:7,.55*s,y,pop*alpha,alpha,true);
            double flash=exp(-pow((k-15)/6,2))+exp(-pow((k-163)/6,2));
            g.shine(.55*s,y,.08,.98,g.own(0xFFF5DD,flash,.5));
            for(int i=0;i<8;i++) sparkle(g,.55*s+.35*cos(i*5),y+.32*sin(i*5),.09,.115,
                0xFFCC33,flash+alpha*.51*max(0,cos(k*.17+i)));
        }
    }
    private static void equalizer(Glow g,double t,double alpha,boolean circular) {
        int count=g.pieces(38);
        for(int i=0;i<count;i++) {
            double a=TAU*i/count, h=.14+.7*pow(.5+.5*sin(11*t+i*3)*cos(i*.45+5*t),2);
            double x=circular?1.06*cos(a):(i*2./count-1)*1.24,z=circular?1.06*sin(a):-.82;
            double power=alpha*(circular && z>0?.26:.68);
            if(circular && abs(x)<.6 && z>0) continue;
            int rgb=!circular && i%7==1?PINK:AQUA;
            double y=circular?h*.5:1.08+.78*sin(i*3.4+3*t);
            g.plane(SOLID,x,y,z,.027,0,0,0,h*.5,0,g.own(rgb,power,0));
            g.shine(x,y,z,.38,g.own(rgb,power*.52,0));
        }
        ring(g,0,.034,0,1.07,0,.036,AQUA,alpha);
        ring(g,0,.04,0,.73+.07*sin(11*t),0,.019,BLUE,alpha);
    }
    private static void rays(Glow g,double t,double alpha) {
        for(int i=0;i<16;i++) {
            double a=TAU*i/16+t*.28;
            int color=g.own(i%6==0?PINK:AQUA,alpha*.46,.2);
            g.ribbon(5,false,u->new double[]{u*1.43*cos(a),1.38+u*1.14*sin(a),-.47},
                u->.105*u,u->Glow.fade(color,1-u));
        }
    }
    private static void beam(Glow g,Move.Frame f,double t) {
        for(int n=1;n<=3;n++) {
            double u=t-(n-1)*1.16;
            if(u<0 || u>1.12) continue;
            digit(g,n,0,2.17,.47,gate(u,0,1.12,.12),false);
            g.dot(RING,0,2.17,0,.6+.23*u,g.own(AQUA,clamp(1-u*1.8,0,1),.4));
            sparkle(g,0,2.17,.02,.66,AQUA,exp(-pow((u-.06)/.096,2)));
        }
        double energy=gate(t,3.8,9.97,.44);
        if(energy<=0) return;
        equalizer(g,t,energy,true);
        double flash=exp(-pow((t-5.08)/.114,2));
        g.shine(0,1.46,.32,2.15,g.own(AQUA,flash,.65));
        ring(g,0,.07,0,.36+1.1*clamp((t-5)/.48,0,1),0,.085,AQUA,gate(t,5,5.56,.12));
        double burst=gate(t,5.01,9.74,.32);
        if(burst<=0) return;
        rays(g,t,burst);
        double star=gate(t,5.37,8.86,.29);
        g.shine(0,1.39,-.68,2.87,g.own(AQUA,burst*.82,0));
        g.dot(STAR,0,1.39,-.65,2.18,g.own(AQUA,.43*star,0));
        g.dot(LED_STAR,0,1.39,-.63,2.16,g.own(0xD2FF22,star,.11));
        for(int s=-1;s<=1;s+=2) for(int i=0;i<3;i++) {
            double x=s*(.78+i*.23),y=1.05+i*.36+.09*sin(t*5+i);
            g.shine(x,y,-.25,.6,g.own(AQUA,burst*.55,0));
            g.dot(STAR_FRAME,x,y,-.21,.41,g.own(AQUA,burst,.37),.31*s);
        }
        shards(g,t,burst);
        double strength=gate(t,5.03,5.91,.14)+gate(t,6.08,8.31,.19);
        if(strength<=0) return;
        // Follow the two-handed turn instead of reversing when a wrist crosses center.
        double yaw=f.pose()[2];
        for(int s=-1;s<=1;s+=2) {
            Vector3f v=Move.wrist(f.pose(),s>0);
            double angle=yaw+s*.11, dx=.91*sin(angle), dz=.91*cos(angle);
            for(int i=0;i<3;i++) {
                double tilt=.17*(i-1)+.048*cos(t*10+i*1.45);
                g.ribbon(18,false,u->new double[]{v.x+u*dx,v.y+u*tilt+.013*sin(24*u-22*t),v.z+.04+u*dz},
                    u->.03*(1-u*.72),u->g.own(AQUA,(1-u*.74)*strength,.58));
                for(int j=0;j<6;j++) {
                    double u=(j+(t*5+i*.32)%1)/6;
                    g.dot(SOLID,v.x+u*dx,v.y+u*tilt,v.z+.05+u*dz,.026,
                        g.own(AQUA,(1-u)*strength,.92),PI/4);
                }
            }
            sparkle(g,v.x,v.y,v.z+.06,.38,AQUA,strength);
        }
    }
    private static void shards(Glow g,double t,double alpha) {
        int count=g.pieces(28);
        for(int i=0;i<count;i++) {
            double h=(i*.618+t*.53)%1,x=cos(i*5.3+t)*1.32;
            g.dot(SOLID,x,.45+2*h,-.37,.044,g.own(i%3==0?PINK:AQUA,alpha*sin(PI*h),.35),i+4*t);
        }
    }
    private static void stage(Glow g,double t) {
        double alpha=gate(t,.51,9.61,.59);
        if(alpha>0) {
            double pulse=.5+.5*sin(13*t);
            for(int i=0;i<14;i++) {
                double h=.42+.14*i;
                g.plane(GLOW,0,h,-.95,2.24,0,0,0,.26,0,g.own(BLUE,alpha*(.39+.18*sin(i-5*t)),0));
            }
            ring(g,0,.032,0,.83,0,.024,AQUA,alpha);
            ring(g,0,.04,0,.66,0,.019,PINK,alpha);
            ring(g,0,.043,0,.35+.04*pulse,0,.015,AQUA,alpha);
            int bars=g.pieces(52);
            for(int i=0;i<bars;i++) {
                double a=TAU*i/bars, h=.019+.067*pow(.5+.5*cos(i*3+t*12),2);
                g.plane(SOLID,.8*cos(a),.045+h,.8*sin(a),-.014*sin(a),0,.014*cos(a),
                    0,h,0,g.own(i%6==0?PINK:AQUA,alpha,.44));
            }
            double chorus=gate(t,3.7,9.5,.55);
            if(chorus>0) {
                rays(g,t,chorus);
                shards(g,t,chorus);
                equalizer(g,t,chorus*.57,false);
            }
            for(int s=-1;s<=1;s+=2) for(int i=0;i<2;i++) {
                double x=s*.98,y=.86+i*.96,r=(.89-i*.33)+.081*pulse;
                g.dot(DISC,x,y,-.74,r,g.own(0x123D79,.67*alpha,0));
                for(int k=0;k<4;k++)
                    g.dot(RING,x,y,-.71,r*(1-.21*k),g.own(k%2==1?AQUA:BLUE,.77*alpha,.18));
                g.dot(DIAL,x,y,-.7,r*.9,g.own(AQUA,alpha,.25),s*.63*t);
                g.shine(x,y,-.68,r*1.55,g.own(BLUE,.85*alpha,0));
                if(i==0) g.dot(DIAMOND_FRAME,x,y,-.63,r*.83,g.own(AQUA,alpha,.44),s*.12*sin(t*4));
            }
            double wink=gate(t,2.12,3.46,.15);
            if(wink>0) {
                double y=2.31+.04*sin(11*t),size=.94*sqrt(wink);
                g.shine(0,y,-.06,1.28,g.own(BLUE,.88*wink,0));
                g.dot(DISC,0,y,-.04,size*1.21,g.own(0x017EAC,.48*wink,0));
                g.dot(DIAL,0,y,0,size,g.own(AQUA,wink,.25),t*.7);
                g.dot(WINK,0,y,.02,size,g.own(AQUA,wink,.53),.06*sin(t*8));
                for(int i=0;i<8;i++) {
                    double a=i*TAU/8+t, r=.54+.06*sin(i+t*9);
                    g.dot(SOLID,r*cos(a),y+r*sin(a),.01,.039,g.own(i%2==0?PINK:AQUA,wink,.12),a);
                }
            }
        }
        double ball=gate(t,9.29,9.99,.19);
        if(ball>0) {
            double r=.99*ball;
            for(int i=0;i<g.pieces(168);i++) {
                double y=1-2.*i/g.pieces(168),a=2.4*i+t*6;
                double d=sqrt(1-y*y),dx=d*cos(a),dz=d*sin(a);
                int color=i%7==0?0xFFFBA9:i%3==0?BLUE:AQUA;
                g.plane(SOLID,dx*r,1.08+y*r,dz*r,-.105*sin(a),0,.105*cos(a),0,.068,0,g.own(color,.83*ball,.1));
            }
            g.shine(0,1.04,0,2.52,g.own(AQUA,ball,0));
        }
        double orbit=gate(t,10.83,12,.18);
        if(orbit>0) {
            ring(g,0,1.2,0,.94,.52*cos(t*12),.035,AQUA,orbit);
            ring(g,0,.02,0,.74,0,.027,BLUE,orbit);
        }
    }
}
