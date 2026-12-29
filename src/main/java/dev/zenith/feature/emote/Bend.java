package dev.zenith.feature.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Three shared cross sections round the elbow or knee. Keep the outside of
 * the joint curved and the skin UVs continuous across every section. */
public final class Bend {
    private final Quaternionf lower=new Quaternionf(),half=new Quaternionf();
    private final Quaternionf above=new Quaternionf(),below=new Quaternionf();
    private final Vector3f pos=new Vector3f(),normal=new Vector3f();
    private float pivot;

    public void set(float[] p,int i,float y) {
        lower.set(p[i],p[i+1],p[i+2],p[i+3]);
        half.identity().slerp(lower,.5f);
        above.identity().slerp(lower,.13f);
        below.identity().slerp(lower,.87f);
        pivot=y;
    }
    public void draw(ModelPart.Cube cube,PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int color) {
        float cx=(cube.minX+cube.maxX)*.5f;
        for(var face:cube.polygons) {
            var vs=face.vertices();
            float min=Math.min(vs[0].y(),vs[2].y()),max=Math.max(vs[0].y(),vs[2].y());
            float span=Math.min(2.25f,.65f*Math.min(pivot-min,max-pivot));
            boolean split=span>0;
            for(int band=0;band<(split?4:1);band++) for(int i=0;i<4;i++) {
                var v=vs[i];
                float y=v.y(),u=v.u(),tex=v.v();
                int section=y<=pivot?0:4;
                if(split) {
                    section=band+(y==min?0:1);
                    if(section>0 && section<4) {
                        var end=vs[(i+1)%4];
                        if(end.y()==y) end=vs[(i+3)%4];
                        float cut=pivot+(section-2)*span;
                        float t=(cut-y)/(end.y()-y);
                        u+=t*(end.u()-u); tex+=t*(end.v()-tex);
                        y=cut;
                    }
                }
                pos.set(v.x()-cx,y-pivot,v.z());
                normal.set(face.normal());
                if(section>0) {
                    var rotation=switch(section) { case 1->above; case 2->half; case 3->below; default->lower; };
                    rotation.transform(pos); rotation.transform(normal);
                }
                pos.add(cx,pivot,0).mul(1/16f);
                pose.pose().transformPosition(pos);
                pose.transformNormal(normal,normal);
                out.addVertex(pos.x,pos.y,pos.z,color,u,tex,overlay,light,normal.x,normal.y,normal.z);
            }
        }
    }
}
