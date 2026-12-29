package dev.zenith.feature.fx;

import dev.zenith.feature.emote.Move;
import org.joml.Vector3f;

import static dev.zenith.feature.fx.GlowAtlas.Shape.*;
import static java.lang.Math.*;

/** Mystery's 438-frame choreography, in player space. Detached sparks follow
 * their own arcs. Attached lights use the same pose as the player renderer. */
final class Mystery {
    private static final int ICE=0x37DFFF, BLUE=0x008DFF;

    private static double fade(double k,double a,double b,double edge) {
        double u=clamp(min(k-a,b-k)/edge,0,1);
        return u*u*(3-2*u);
    }

    private static void light(Glow g,Vector3f p,double size,double a) {
        if(a<=0 || size<=0) return;
        g.shine(p.x,p.y,p.z,size*3.6,g.own(BLUE,a,0));
        g.dot(DISC,p.x,p.y,p.z,size*1.21,g.own(ICE,a,0));
        g.dot(DISC,p.x,p.y,p.z,size,g.own(ICE,a,.94));
    }

    private static void streak(Glow g,int n,Glow.Path path,Glow.Width width,double a) {
        if(a<=0) return;
        double halo=g.halo, near=g.near;
        g.halo*=.64;
        g.ribbon(n,false,path,width,u->g.own(BLUE,a,.19));
        g.halo=0;
        g.near+=.012;
        g.ribbon(n,false,path,u->width.at(u)*.62,u->g.own(ICE,a,.97));
        g.near=near;
        g.halo=halo;
    }

    private static void burst(Glow g,Vector3f p,double u,int count,double radius) {
        if(u<0 || u>=1) return;
        for(int i=0;i<count;i++) {
            double angle=i*2.4, d=radius*(1-pow(1-u,3))*(.6+.4*sin(i*37));
            var q=new Vector3f(p).add((float)(d*cos(angle)),(float)(d*sin(angle)-.27*u*u),(float)(.16*u*cos(i)));
            light(g,q,(.06+.08*cos(i*8)*cos(i*8))*(1-u),1-u*u);
        }
    }

    private static Vector3f hand(Move.Frame f,double k,boolean right) {
        return f.move().mysteryHand(k,right).add(0,.045f,.105f);
    }

    private static void sweep(Glow g,Move.Frame f,double k,boolean right,double a,double size) {
        if(a<=0) return;
        int n=g.pieces(12);
        Vector3f[] path=new Vector3f[n+1];
        for(int i=0;i<=n;i++) path[i]=hand(f,k-i*5.5/n,right);
        for(int side=-1;side<=1;side+=2) {
            double dx=side*.035;
            streak(g,12,u->{
                var p=path[(int)round(u*n)];
                return new double[]{p.x+dx*(.3+u),p.y,p.z};
            },u->.061*(1-u*u),a);
        }
        light(g,path[0],size,a);
        for(int i=1;i<=3;i++) light(g,path[i*n/3],size*(.5-i*.095),a*.85);
    }

    private static void orbit(Glow g,Vector3f p,double radius,double tilt,double k,double a) {
        if(a<=0) return;
        double head=k*.51;
        streak(g,32,u->{
            double angle=head-u*TAU*min(1,a*1.32);
            return new double[]{p.x+radius*cos(angle),p.y+radius*(tilt*cos(angle)+.12*sin(angle)),p.z+radius*sin(angle)};
        },u->.081*(1-.49*u),a);
        light(g,new Vector3f(p).add((float)(radius*cos(head)),(float)(radius*(tilt*cos(head)+.12*sin(head))),(float)(radius*sin(head))),.065,a);
    }

    private static void rings(Glow g,float[] pose,double k) {
        double waist=fade(k,111,135,5)+fade(k,145,166,5)+fade(k,173,190,5)+fade(k,248,279,6);
        double x=-pose[0]*.9375/16, y=(12-pose[1])*.9375/16;
        if(waist>0) {
            double stacks=fade(k,155,188,6)+fade(k,251,269,5);
            for(int i=0;i<3;i++) {
                double h=y+.19+.065*sin(k*.32)+(1-i)*.094*stacks;
                orbit(g,new Vector3f((float)x,(float)h,0),.345+i*.023,.1*sin(k*.32),k+i*4,waist*(i==1?1:stacks));
            }
        }
        double first=fade(k,132,150,4), second=fade(k,161,180,4);
        for(boolean right : new boolean[]{true,false}) {
            double step=right?0:fade(k,230,253,5)+fade(k,276,297,5);
            double a=first+second+step;
            if(a<=0) continue;
            float d=(float)clamp(first>0?10-(k-138)*.65:second>0?(k-160)*.71:10-abs(k-(k<260?239:287))*.58,1,11);
            var center=Move.leg(pose,right,d);
            var axis=Move.leg(pose,right,d+1).sub(center).normalize();
            orbit(g,center,.226,clamp(axis.x*1.4,-.75,.75),k,a);
            if(second+step>0) orbit(g,center.add(axis.mul(.083f)),.203,axis.x,k-4,.72*a);
        }
    }

    // Two tapered streaks along each ballistic flight, including the foot rebound.
    private static void flight(Glow g,double k,double start,double end,Vector3f from,Vector3f to,double lift) {
        double a=fade(k,start,end+4,3);
        if(a<=0) return;
        double t=(k-start)/(end-start);
        for(int i=-1;i<=1;i+=2) {
            double side=.033*i;
            streak(g,12,u->{
                double s=clamp(t-u*5/(end-start),0,1);
                return new double[]{from.x+(to.x-from.x)*s+side,from.y+(to.y-from.y)*s+4*s*(1-s)*lift,
                    from.z+(to.z-from.z)*s+.09*sin(PI*s)};
            },u->.068*sin(PI*pow(u,.68)),a);
        }
        if(t>=0 && t<=1) light(g,new Vector3f(from).lerp(to,(float)t).add(0,(float)(4*t*(1-t)*lift),0),.084,a);
    }

    static void draw(Glow g,Move.Frame f,double k) {
        float[] pose=f.pose();
        if(k<54) {
            var finger=Move.wrist(pose,true).add(0,.16f,.09f);
            light(g,finger,.166,fade(k,0,15,4));
            var toe=Move.leg(pose,true,11);
            flight(g,k,9,23,hand(f,9,true),toe,.05);
            double kick=fade(k,18,33,4);
            for(int i=0;i<3 && kick>0;i++) {
                double r=.165-i*.045;
                g.dot(RING,toe.x+.13+i*.055,toe.y+.34,toe.z+.09,r*2.2,g.own(ICE,kick,.58));
            }
            burst(g,toe,(k-23)/15,6,.39);
            flight(g,k,25,45,new Vector3f(toe).add(.08f,0,.13f),hand(f,45,true),.42);
        }
        if(k>42 && k<108) {
            var right=hand(f,50,true);
            flight(g,k,43,50,new Vector3f(right.x,.16f,.25f),right,.28);
            flight(g,k,50,59,right,hand(f,59,false),.12);
            g.dot(RING,right.x,right.y,right.z,.18+.016*(k-49),g.own(ICE,fade(k,49,67,6),.6));
            sweep(g,f,k,false,fade(k,54,106,6),.14+.118*exp(-pow((k-60)/5,2)));
        }
        if(k>110 && k<298) rings(g,pose,k);
        if(k>179 && k<228) {
            var hit=hand(f,209,false);
            flight(g,k,180,209,new Vector3f(-.15f,1.06f,.48f),hit,.72);
            burst(g,hit,(k-208)/20,15,.72);
        }
        if(k>235 && k<251) {
            var ankle=Move.leg(pose,false,11);
            g.shine(ankle.x,.035,ankle.z,.38,g.own(ICE,fade(k,235,251,5),.36));
        }
        if(k>292 && k<356) {
            var center=hand(f,332,true).add(.095f,.12f,.13f);
            flight(g,k,292,319,new Vector3f(-.58f,.2f,.29f),new Vector3f(center).add(.27f,0,0),.68);
            double a=fade(k,315,344,6);
            if(a>0) {
                double turn=(k-315)*.51;
                streak(g,48,u->{
                    double angle=turn-min(turn,TAU*1.86)*u;
                    double r=.34*(1-angle/15);
                    return new double[]{center.x+r*cos(angle),center.y+r*sin(angle),center.z+.08*cos(angle)};
                },u->.062*(1-.62*u),a);
            }
            double flash=fade(k,335,347,5);
            g.shine(center.x,center.y,center.z,1.1,g.own(BLUE,flash,0));
            g.dot(SPARK,center.x,center.y,center.z,.86*flash,g.own(ICE,flash,.95));
            burst(g,center,(k-342)/14,9,.78);
        }
        if(k>340 && k<401) {
            sweep(g,f,k,false,fade(k,341,390,6),.081);
            sweep(g,f,k,true,fade(k,345,400,6),.08);
        }
        if(k>393) {
            var foot=new Vector3f(.72f,.035f,.3f);
            flight(g,k,393,406,hand(f,393,true),foot,0);
            burst(g,foot,(k-405)/10,6,.27);
            flight(g,k,408,424,foot,hand(f,424,false),-.24);
            burst(g,hand(f,424,false),(k-423)/10,5,.25);
            flight(g,k,425,438,hand(f,425,false),hand(f,438,true).add(0,.12f,0),.49);
        }
    }
}
