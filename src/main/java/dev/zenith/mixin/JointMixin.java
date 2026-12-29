package dev.zenith.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zenith.feature.emote.*;
import java.util.*;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Intercept just posed limbs before renderer optimizations can batch a rigid cube.
@Mixin(value=ModelPart.class,priority=1100)
abstract class JointMixin implements Move.Joint {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Shadow @Final private Map<String,ModelPart> children;
    @Unique private Bend zenith$joint;
    @Unique private boolean zenith$posed;

    @Override public void zenith$bend(float[] p,int i,float y) {
        if(zenith$joint==null) zenith$joint=new Bend();
        zenith$joint.set(p,i,y);
        zenith$posed=true;
    }
    @Inject(method="resetPose",at=@At("HEAD"),require=0)
    private void zenith$clear(CallbackInfo ci) { zenith$posed=false; }

    @Inject(method="render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",at=@At("HEAD"),cancellable=true,require=0)
    private void zenith$draw(PoseStack stack,VertexConsumer out,int light,int overlay,int color,CallbackInfo ci) {
        if(!zenith$posed) return;
        ci.cancel();
        ModelPart self=(ModelPart)(Object)this;
        if(!self.visible) return;
        stack.pushPose();
        self.translateAndRotate(stack);
        if(!self.skipDraw) for(var cube:cubes) zenith$joint.draw(cube,stack.last(),out,light,overlay,color);
        for(var child:children.values()) child.render(stack,out,light,overlay,color);
        stack.popPose();
    }
}
