package dev.zenith.feature.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 60 Hz. Root XY in model pixels, yaw in radians, then ten XYZW rotations.
 * Body, head, right/left arm and right/left leg. Each limb has a relative lower joint. */
public final class Move {
    public static final int SIZE=43;
    private static volatile List<Move> catalog=List.of();
    private static volatile Map<String,Move> network=Map.of();
    private static final Set<UUID> CRY_FOR_ME=Set.of(
        UUID.fromString("be538b66-cb0b-4454-a242-cfd7bde60d4e"),
        UUID.fromString("cbc11b0b-288f-485c-a46e-0d3c716f9d74"));
    static boolean allowed(String id,UUID user) {
        return !"cryforme".equals(id) || (user!=null && CRY_FOR_ME.contains(user));
    }
    public boolean available() { return allowed(id,Minecraft.getInstance().getUser().getProfileId()); }
    public static List<Move> all() { return catalog; }
    public String command() { return id.equals("motion")?"scenario":id; }
    public boolean effects() { return page()==1 || id.equals("planetary_vibe") || id.equals("truelove") || id.equals("poki"); }
    public boolean traversal() { return id.equals("motion") || id.equals("billybounce"); }
    public int page() {
        return switch(id) {
            case "mystery","mine","mikubeam","snowmix","mikumiku","sixseven" -> 1;
            default -> 0;
        };
    }
    public static List<Move> page(int index) { return all().stream().filter(m->m.page()==index).toList(); }
    private final String id,label;
    private final float[] frames;
    private final Vector3f[] hands;
    private Move(String id,String label,float[] frames) {
        this.id=id; this.label=label; this.frames=frames;
        hands=id.equals("mystery")?prepareMystery(frames):null;
    }

    // Correct the short reaches in the capture before caching both wrist paths.
    // The trail renderer can then sample subframes without rebuilding whole poses.
    private static Vector3f[] prepareMystery(float[] frames) {
        var points=new Vector3f[438*2];
        var p=new float[SIZE];
        for(int k=0;k<438;k++) {
            int offset=(438+k)*SIZE;
            System.arraycopy(frames,offset,p,0,SIZE);
            reach(p,19,k,60,11,-.54f,1.4f,.47f);
            reach(p,19,k,209,14,-.91f,1.52f,.34f);
            reach(p,11,k,333,23,.54f,1.65f,.46f);
            reach(p,19,k,333,22,.40f,1.58f,.51f);
            System.arraycopy(p,0,frames,offset,SIZE);
            points[2*k]=wrist(p,true);
            points[2*k+1]=wrist(p,false);
        }
        return points;
    }
    private static void reach(float[] p,int i,int k,int peak,int width,float x,float y,float z) {
        if(Math.abs(k-peak)>=width) return;
        float w=.46f*(1+(float)Math.cos(Math.PI*(k-peak)/width));
        var shoulder=rotation(p,3).transform(new Vector3f(i==11?-5:5,-10-raise(p,i),0));
        var target=new Vector3f(x,y,z).mul(-16/.9375f).sub(p[0],p[1]-12,0).rotateY(-p[2]).sub(shoulder);
        var arm=rotation(p,i);
        var direction=arm.transform(rotation(p,i+4).transform(new Vector3f(0,6,0)).add(0,4,0));
        var correction=new Quaternionf().rotationTo(direction,target);
        var q=new Quaternionf().slerp(correction,w).mul(arm).normalize();
        p[i]=q.x; p[i+1]=q.y; p[i+2]=q.z; p[i+3]=q.w;
    }
    public Vector3f mysteryHand(double frame,boolean right) {
        int k=(int)Math.floor(frame);
        int i=Math.floorMod(k,438)*2+(right?0:1);
        return new Vector3f(hands[i]).lerp(hands[(i+2)%hands.length],(float)(frame-k));
    }

    static void load() {
        UUID profile=Minecraft.getInstance().getUser().getProfileId();
        CompletableFuture.runAsync(()->{
            var moves=new ArrayList<Move>();
            moves.add(read("motion","Scenario",1971));
            moves.add(read("planetary_vibe","Planetary Vibe",2376));
            moves.add(read("poki","Poki",2309));
            moves.add(read("drake","Drake",2121));
            moves.add(read("switchway","Switchway",1838));
            moves.add(read("imakittykitty","I'm a Kitty Kitty",2407));
            moves.add(read("billybounce","Billy Bounce",2028));
            moves.add(read("truelove","True Love",1859));
            moves.add(read("cryforme","Cry For Me",1801));
            moves.add(read("mystery","Mystery",1805));
            moves.add(read("mine","Mine",1801));
            moves.add(read("mikubeam","Miku Beam",1801));
            moves.add(read("snowmix","Snow Mix",1801));
            moves.add(read("mikumiku","Miku Miku",1801));
            moves.add(read("sixseven","Six Seven",1801));
            moves.removeIf(Objects::isNull);
            var clips=new HashMap<String,Move>();
            for(Move move:moves) clips.put(move.id,move);
            network=Map.copyOf(clips);
            catalog=moves.stream().filter(move->allowed(move.id,profile)).toList();
        });
    }
    private static Move read(String id,String label,int count) {
        try(var stream=Move.class.getResourceAsStream("/assets/zenith/"+id+".bin")) {
            if(stream==null) return null;
            var in=new DataInputStream(new BufferedInputStream(stream));
            float[] data=new float[count*SIZE];
            for(int i=0;i<data.length;i++) {
                data[i]=in.readFloat();
                if(!Float.isFinite(data[i])) throw new IOException("Invalid pose");
            }
            if(in.read()!=-1) throw new IOException("Unexpected clip size");
            if(id.equals("sixseven")) {
                // Last 14 frames ease back into the hand lift before the next phrase.
                for(int i=489;i<=503;i++) {
                    float u=(i-489)/14f;
                    interpolate(data,i*SIZE,(i-150)*SIZE,u*u*(3-2*u),data,i*SIZE);
                }
            }
            return new Move(id,label,data);
        } catch(IOException e) {
            System.getLogger("Zenith").log(System.Logger.Level.ERROR,"Loading "+label,e);
            return null;
        }
    }
    // Keep Scenario's original network ID for earlier testers.
    public static Move get(String id) {
        String key=id.toLowerCase(Locale.ROOT).replace("_","").replace(" ","").replace("'","");
        if(key.equals("scenario")) key="motion";
        if(key.equals("planetary")) key="planetaryvibe";
        for(Move move:catalog) if(move.id.replace("_","").equals(key)) return move;
        return null;
    }
    public String id() { return id; }
    public String label() { return label; }
    // A spectator can render a restricted move without gaining a local command or wheel slot.
    static Move remote(String id) { return network.get(id); }
    // Mystery's song comes back around after four 22/3 s phrases, a little before the capture ends.
    public int duration() { return (id.equals("mystery")?1760:frames.length/SIZE)*1000/60; }
    /** How often the sound starts over, in ms. Six Seven repeats one phrase, everything else plays its whole song. */
    double soundPeriod() { return id.equals("sixseven")?duration()/(double)repeats():duration(); }

    // Fit complete phrases inside the existing multiplayer renewal interval.
    int repeats() { return switch(id) { case "sixseven" -> 12; case "mystery" -> 4; default -> 1; }; }
    public double phase(long age) {
        int period=duration();
        return Math.floorMod(age*repeats(),period)/(double)period;
    }

    public void sample(long age,float[] out) {
        float frame=Math.clamp(age,0,duration()-1)*.06f;
        // Use interior takes to avoid the idle stance at the start of the recording.
        if(id.equals("mystery")) frame=(float)(438+438*phase(age));
        if(id.equals("sixseven")) frame=(float)(334+19+150*phase(age));
        int a=(int)frame*SIZE,b=Math.min(a+SIZE,frames.length-SIZE);
        interpolate(frames,a,b,frame-(int)frame,out,0);
    }

    private static void interpolate(float[] frames,int a,int b,float t,float[] out,int offset) {
        for(int i=0;i<2;i++) out[offset+i]=frames[a+i]+t*(frames[b+i]-frames[a+i]);
        out[offset+2]=frames[a+2]+t*(float)Math.IEEEremainder(frames[b+2]-frames[a+2],2*Math.PI);
        for(int i=3;i<SIZE;i+=4) {
            float dot=0,len=0;
            for(int k=i;k<i+4;k++) dot+=frames[a+k]*frames[b+k];
            float sign=dot<0?-1:1;
            for(int k=i;k<i+4;k++) {
                float v=(1-t)*frames[a+k]+sign*t*frames[b+k];
                out[offset+k]=v;
                len+=v*v;
            }
            float inv=1/(float)Math.sqrt(len);
            for(int k=i;k<i+4;k++) out[offset+k]*=inv;
        }
    }
    // The renderer submits and draws at different times. Sample once for all layers.
    public record Frame(Move move,long age,float[] pose) {
        public Frame(Move move,long age) {
            this(move,Math.floorMod(age,(long)move.duration()),new float[SIZE]);
            move.sample(age(),pose);
        }
    }
    public interface Snapshot {
        void zenith$frame(Frame frame);
        Frame zenith$frame();
    }
    public static final class Preview extends AvatarRenderState {
        public Frame frame;
        public boolean thumbnail;
    }
    public static Frame frame(AvatarRenderState state) {
        if(state instanceof Preview p) return p.frame;
        return state instanceof Snapshot s?s.zenith$frame():Emotes.pose(state.id);
    }
    private static float[] pose(AvatarRenderState state) {
        Frame f=frame(state);
        return f==null?null:f.pose;
    }
    public static void root(AvatarRenderState state,PoseStack stack) {
        Frame f=state instanceof Preview preview?preview.frame:Emotes.pose(state.id);
        if(state instanceof Snapshot snapshot) snapshot.zenith$frame(f);
        if(f==null) return;
        float[] p=f.pose;
        stack.translate(p[0]/16f,p[1]/16f,0);
        stack.mulPose(Axis.YP.rotation(p[2]));
    }
    private static Quaternionf rotation(float[] p,int i) {
        return new Quaternionf(p[i],p[i+1],p[i+2],p[i+3]);
    }
    private static void rotate(ModelPart part,Quaternionf q,Vector3f tmp) {
        q.getEulerAnglesZYX(tmp);
        part.xRot=tmp.x; part.yRot=tmp.y; part.zRot=tmp.z;
    }
    private static void anchor(ModelPart part,Quaternionf body,Vector3f tmp,float x,float y) {
        body.transform(tmp.set(x,y,0));
        part.x=tmp.x; part.y=12+tmp.y; part.z=tmp.z;
    }
    private static float raise(float[] p,int i) {
        float up=2*(p[i]*p[i]+p[i+2]*p[i+2])-1;
        return Math.max(0,up)*1.55f;
    }
    public interface Joint {
        void zenith$bend(float[] pose,int index,float pivot);
    }
    private static void bend(ModelPart part,float[] p,int i,float y) {
        if((Object)part instanceof Joint joint) joint.zenith$bend(p,i,y);
    }
    public static void apply(AvatarRenderState state,HumanoidModel<?> m) {
        float[] p=pose(state);
        if(p==null) return;
        var tmp=new Vector3f();
        var body=rotation(p,3);
        rotate(m.body,body,tmp); rotate(m.head,rotation(p,7),tmp);
        anchor(m.body,body,tmp,0,-12); anchor(m.head,body,tmp,0,-12);
        // Let the shoulders rise on overhead reaches to keep the sleeve clear of the face.
        anchor(m.rightArm,body,tmp,-5,-10-raise(p,11));
        anchor(m.leftArm,body,tmp,5,-10-raise(p,19));
        rotate(m.rightArm,rotation(p,11),tmp); rotate(m.leftArm,rotation(p,19),tmp);
        rotate(m.rightLeg,rotation(p,27),tmp); rotate(m.leftLeg,rotation(p,35),tmp);
        bend(m.rightArm,p,15,4); bend(m.leftArm,p,23,4);
        bend(m.rightLeg,p,31,6); bend(m.leftLeg,p,39,6);
        if(m instanceof PlayerModel skin) {
            bend(skin.rightSleeve,p,15,4); bend(skin.leftSleeve,p,23,4);
            bend(skin.rightPants,p,31,6); bend(skin.leftPants,p,39,6);
        }
    }
    // Sample in the effect layer's coordinate system, including the actual elbow and shoulder pivots.
    public static Vector3f wrist(float[] p,boolean right) {
        int i=right?11:19;
        var upper=rotation(p,i);
        var v=rotation(p,3).transform(new Vector3f(right?-5:5,-10-raise(p,i),0));
        v.add(upper.transform(new Vector3f(0,4,0)));
        v.add(upper.mul(rotation(p,i+4)).transform(new Vector3f(0,6,0)));
        return v.rotateY(p[2]).add(p[0],p[1]-12,0).mul(-.9375f/16);
    }
    /** Point along the articulated leg, measured from the hip in model pixels. */
    public static Vector3f leg(float[] p,boolean right,float distance) {
        int i=right?27:35;
        var upper=rotation(p,i);
        var v=upper.transform(new Vector3f(0,Math.min(6,distance),0));
        if(distance>6) v.add(upper.mul(rotation(p,i+4)).transform(new Vector3f(0,distance-6,0)));
        v.x+=right?-1.9f:1.9f;
        return v.rotateY(p[2]).add(p[0],p[1]-12,0).mul(-.9375f/16);
    }
    public static void hand(AvatarRenderState state,boolean right,PoseStack stack) {
        float[] p=pose(state);
        if(p==null) return;
        float x=(right?-1:1)/16f;
        stack.translate(x,.25f,0);
        stack.mulPose(rotation(p,right?15:23));
        stack.translate(-x,-.25f,0);
    }
}
