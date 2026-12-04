set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil|fabric-api|fabric-rendering' | tr '\n' ':')"
echo "=== SNC"; javap -p -cp "$CP" net.minecraft.client.renderer.SubmitNodeCollector | grep -iE "custom|model"
echo "=== CustomGeometry"; javap -p -cp "$CP" 'net.minecraft.client.renderer.SubmitNodeCollector$CustomGeometryRenderer'
echo "=== VC"; javap -p -cp "$CP" com.mojang.blaze3d.vertex.VertexConsumer
echo "=== Pose"; javap -p -cp "$CP" 'com.mojang.blaze3d.vertex.PoseStack$Pose' | head -30
echo "=== RenderTypes"; javap -p -cp "$CP" net.minecraft.client.renderer.rendertype.RenderTypes | grep -iE "entityCutout|entitySolid|entityTranslucent"
echo "=== CapeLayer"; javap -p -c -cp "$CP" net.minecraft.client.renderer.entity.layers.CapeLayer | sed -n '1,120p'
echo "=== PlayerCapeModel"; javap -p -cp "$CP" net.minecraft.client.model.player.PlayerCapeModel
echo "=== ModelPart.Cube/Vertex"; javap -p -cp "$CP" 'net.minecraft.client.model.geom.ModelPart$Cube' 'net.minecraft.client.model.geom.ModelPart' | head -60
