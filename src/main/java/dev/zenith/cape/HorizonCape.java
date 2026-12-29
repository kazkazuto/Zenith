package dev.zenith.cape;

import java.util.concurrent.CompletableFuture;

/** A four-point star rising above a violet horizon. Built once on first use. */
final class HorizonCape implements CapeSource {
    private static final CompletableFuture<HorizonCape> IMAGE=CompletableFuture.supplyAsync(HorizonCape::new);
    static HorizonCape get() { return IMAGE.getNow(null); }
    private final int[] classic=weave(CLASSIC_H), extended=weave(LONG_H);
    public int frames() { return 1; }
    public int durationMs(int i) { return 1000; }
    public int[] frame(boolean longer,int i) { return longer?extended:classic; }
    private static int[] weave(int h) {
        int[] px=new int[h*WIDTH];
        var random=new java.util.Random(720);
        for(int y=0;y<h;y++) for(int x=0;x<WIDTH;x++) {
            double u=(x-99.5)/100,v=y/(double)h;
            double ray=Math.sqrt(Math.abs(u)) + Math.sqrt(Math.abs(v-.42)*2);
            double arc=Math.abs(v-.82-.12*u*u);
            double light=.35*Math.exp(-3*(u*u+4*(v-.42)*(v-.42)))+.8*Math.exp(-arc*24)+Math.exp(-Math.abs(ray-.82)*18);
            int r=(int)Math.min(255,19+light*128),g=(int)Math.min(255,8+light*65),b=(int)Math.min(255,46+light*212);
            int color=0xff000000|b<<16|g<<8|r;
            if(ray<.74 || arc<.006 || random.nextDouble()<.0015) color=0xffffeaff;
            if(x<4 || x>=WIDTH-4 || y>=h-5) color=0xffff91c7;
            px[y*WIDTH+x]=color;
        }
        return px;
    }
}
