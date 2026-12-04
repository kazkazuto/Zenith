set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil|fabric-api|fabric-rendering|fabric-gametest|fabric-client-gametest' | tr '\n' ':')"
echo "=== ScrollWheelHandler"; javap -p -c -cp "$CP" net.minecraft.client.ScrollWheelHandler
echo "=== MouseHandler.onScroll"; javap -p -c -cp "$CP" net.minecraft.client.MouseHandler | sed -n '/void onScroll/,/^$/p' | head -150
echo "=== SubmitNodeCollector"; javap -p -cp "$CP" net.minecraft.client.renderer.SubmitNodeCollector 
echo "=== CustomGeometryRenderer"; javap -p -cp "$CP" 'net.minecraft.client.renderer.SubmitNodeStorage$CustomGeometrySubmit' 'net.minecraft.client.renderer.feature.CustomFeatureRenderer' 2>&1 | head -30
echo "=== VertexConsumer"; javap -p -cp "$CP" com.mojang.blaze3d.vertex.VertexConsumer
echo "=== PoseStack\$Pose"; javap -p -cp "$CP" 'com.mojang.blaze3d.vertex.PoseStack$Pose'
echo "=== RenderTypes"; javap -p -cp "$CP" net.minecraft.client.renderer.rendertype.RenderTypes | grep -i "entity"
echo "=== TestInput"; for j in $(find ~/.gradle/caches -name '*fabric-client-gametest*.jar' | grep -v sources | head -3); do unzip -l $j | grep -i "TestInput"; done
find ~/.gradle/caches -name '*.jar' | grep -iE "gametest" | head
