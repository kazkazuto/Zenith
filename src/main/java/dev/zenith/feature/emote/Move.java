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
    private Move(String id,String label,float[] frames) {
        this.id=id; this.label=label; this.frames=frames;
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
    public int duration() { return frames.length/SIZE*1000/60; }

    public void sample(long age,float[] out) {
        float frame=Math.clamp(age,0,duration()-1)*.06f;
        int a=(int)frame*SIZE,b=Math.min(a+SIZE,frames.length-SIZE);
        float t=frame-(int)frame;
        for(int i=0;i<2;i++) out[i]=frames[a+i]+t*(frames[b+i]-frames[a+i]);
        out[2]=frames[a+2]+t*(float)Math.IEEEremainder(frames[b+2]-frames[a+2],2*Math.PI);
        for(int i=3;i<SIZE;i+=4) {
            float dot=0,len=0;
            for(int k=i;k<i+4;k++) dot+=frames[a+k]*frames[b+k];
            float sign=dot<0?-1:1;
            for(int k=i;k<i+4;k++) {
                out[k]=(1-t)*frames[a+k]+sign*t*frames[b+k];
                len+=out[k]*out[k];
            }
            float inv=1/(float)Math.sqrt(len);
            for(int k=i;k<i+4;k++) out[k]*=inv;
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
    public static void hand(AvatarRenderState state,boolean right,PoseStack stack) {
        float[] p=pose(state);
        if(p==null) return;
        float x=(right?-1:1)/16f;
        stack.translate(x,.25f,0);
        stack.mulPose(rotation(p,right?15:23));
        stack.translate(-x,-.25f,0);
    }
}
