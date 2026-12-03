set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil|fabric-api|fabric-rendering' | tr '\n' ':')"
for c in net.minecraft.client.renderer.texture.DynamicTexture com.mojang.blaze3d.platform.NativeImage net.minecraft.client.model.geom.builders.LayerDefinition net.minecraft.client.model.geom.builders.CubeListBuilder net.minecraft.client.model.geom.builders.PartDefinition net.minecraft.client.model.geom.PartPose net.minecraft.client.renderer.texture.TextureManager net.minecraft.client.model.player.PlayerModel net.minecraft.client.model.HumanoidModel net.minecraft.client.model.Model net.minecraft.client.model.geom.builders.MeshDefinition net.minecraft.client.renderer.SubmitNodeCollector net.minecraft.client.renderer.entity.layers.RenderLayer; do
echo "=========== $c"; javap -p -cp "$CP" $c 2>&1 | head -80; done
