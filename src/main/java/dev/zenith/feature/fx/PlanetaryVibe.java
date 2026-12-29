package dev.zenith.feature.fx;

import static dev.zenith.feature.fx.GlowAtlas.Shape.*;
import static java.lang.Math.*;

/** Orbital clock runs across two dance phrases, independent of the dancer's heading. */
final class PlanetaryVibe {
    private static final double TAU=2*PI, PERIOD=19.74;
    private static final int ICE=0x76EEFF;
    private static double[] orbit(double a,double r,int tilt) {
        double x=r*cos(a);
        return new double[]{x,1.16+tilt*.39*x,.88*r*sin(a)};
    }
    static void draw(Glow g,double t) {
        double alpha=clamp(min((t-.045)*6,(39.6-t)*4),0,1);
        if(alpha<=0) return;
        double phase=t*TAU/PERIOD;
        for(int sign:new int[]{1,-1}) {
            for(int j=0;j<3;j++) {
                double radius=1.13-j*.105;
                int color=g.own(ICE,(j==0?.64:.21)*alpha,0);
                g.ribbon(64,true,u->orbit(TAU*u,radius,sign),u->.011,u->color);
            }
        }
        planet(g,phase+.36,1.13,1,.298,0xA4F7FF,alpha,true);
        planet(g,PI-phase-.69,1.13,-1,.252,0x279FFF,alpha,false);
        planet(g,PI-phase*2+.90,.78,-1,.194,0x35DDE8,alpha,false);
        planet(g,phase*2+1.42,.68,1,.105,0xFFBC75,alpha,false);
        planet(g,phase*3+2.79,.63,-1,.066,0x62D8FF,alpha,false);

        int count=g.sparkles(90);
        for(int i=0;i<count;i++) {
            double a=i*2.39996+.035*t, r=.54+.72*abs(sin(i*41.8));
            double k=.5+.5*sin(t*3+i*91.1);
            g.dot(SPARK,r*cos(a),1.03+.65*sin(i*114.6+.12*t),r*sin(a),.014+.041*k*k,g.own(ICE,alpha*k*.83,.44));
        }
        double burst=t%PERIOD;
        if(burst<1.35) {
            double u=burst/1.35, expansion=1-pow(1-u,4);
            for(int i=0;i<g.sparkles(58);i++) {
                double a=2.39996*i,r=expansion*(.32+.96*abs(sin(83.246*i)));
                g.dot(SPARK,r*cos(a),1.16+.68*expansion*sin(i*i*13.468+.61),r*sin(a),.144*(1-u),g.own(0x49FFE7,alpha*(1-u),.42));
            }
            g.shine(0,1,.32,1.7,g.own(0x00FFEF,alpha*(1-u)*(1-u),0));
        }
    }
    private static void planet(Glow g,double a,double radius,int tilt,double size,int color,double alpha,boolean rings) {
        double[] p=orbit(a,radius,tilt);
        double x=p[0],y=p[1],z=p[2];
        g.shine(x,y,z,size*1.58,g.own(ICE,.42*alpha,0));
        g.dot(rings?PLANET:CLOUDS,x,y,z,size,g.own(color,alpha,0),-.36*tilt);
        g.dot(RING,x,y,z,size*1.22,g.own(ICE,.8*alpha,.21));
        g.dot(SPARK,x+size*.28,y+size*.32,z,size*.36,g.own(ICE,.9*alpha,.75));
        if(rings) {
            g.ribbon(38,true,u->{
                double dx=size*.93*cos(TAU*u);
                return new double[]{x+dx,y+.37*dx,z+size*.87*sin(TAU*u)};
            },u->.031,u->g.own(ICE,alpha,.51));
        }
    }
}
