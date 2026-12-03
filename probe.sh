set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil' | tr '\n' ':')"
jp() { echo "== $*"; javap -cp "$CP" "$@" 2>&1 | grep -v 'lambda\$' ; }
jp -p -c net.minecraft.client.gui.screens.inventory.InventoryScreen | sed -n '/extractEntityInInventoryFollowsMouse/,/^$/p;/EntityRenderState extractRenderState/,/^$/p' | head -260
jp -p -c net.minecraft.client.model.HumanoidModel | sed -n '/HumanoidModel(net.minecraft.client.model.geom.ModelPart, java.util.function.Function/,/return/p' | head -60
jp -p -c net.minecraft.client.model.EntityModel | head -60
jp -p net.minecraft.world.entity.EntityType | grep -E " create\(| spawn\(" 
jp -p net.minecraft.world.entity.EntitySpawnReason | grep "public static final"
jp -p net.minecraft.world.entity.AgeableMob | grep -iE "baby|setAge"
jp -p net.minecraft.world.entity.WalkAnimationState
jp -p net.minecraft.client.renderer.entity.state.EnderDragonRenderState
jp -p net.minecraft.client.renderer.entity.state.CatRenderState
jp -p net.minecraft.client.renderer.entity.state.WolfRenderState
jp -p net.minecraft.client.KeyMapping | grep -E "MAP|ALL|static|click\(|set\(|resetMapping"
jp -p net.minecraft.client.renderer.RenderPipelines | grep -E "GUI_TEXTURED[ ;]"
jp -p net.minecraft.client.Minecraft | grep -iE "EntityRenderDispatcher|TextureManager|gameRenderer|getDeltaTracker| level;|gameDirectory"
jp -p net.minecraft.client.renderer.GameRenderer | grep -iE "getMainCamera|Camera"
jp -p net.minecraft.world.entity.LivingEntity | grep -E "yBodyRot|yHeadRot|walkAnimation|setYBodyRot|setYHeadRot"
jp -p net.minecraft.world.entity.Entity | grep -E "public void setYRot|public void setXRot|tickCount|public void setPos\(double|setOldPos|public void setInvisible|public void setNoGravity|public int getId|setId\("
jp -p net.minecraft.world.entity.animal.feline.Cat | grep -iE "variant|collar"
jp -p net.minecraft.world.entity.TamableAnimal | grep -iE "public .*(tame|sit|InSittingPose|OrderedToSit)"
jp -p net.minecraft.world.entity.boss.enderdragon.EnderDragon | grep -iE "flap|public float|public int|phase"
