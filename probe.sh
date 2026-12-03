set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil|fabric-api|fabric-rendering' | tr '\n' ':')"
mkdir -p /tmp/x && cd /tmp/x && unzip -o -q "$MC" 'net/minecraft/client/*' 'net/minecraft/world/entity/player/*' 'net/minecraft/core/*'
for c in net.minecraft.client.renderer.entity.layers.CapeLayer net.minecraft.client.model.player.PlayerCapeModel net.minecraft.world.entity.player.PlayerSkin net.minecraft.client.renderer.entity.state.AvatarRenderState net.minecraft.client.renderer.entity.layers.WingsLayer; do
echo "=========== $c"; javap -p -c -constants -cp "$CP" $c 2>&1 | head -260; done
echo "== find cape classes"; find net -iname '*cape*' -o -iname '*elytra*' | head -20
echo "== ModelPart"; javap -p -cp "$CP" net.minecraft.client.model.geom.ModelPart | head -60
echo "== AbstractClientPlayer"; javap -p -cp "$CP" net.minecraft.client.player.AbstractClientPlayer | grep -iE "skin|cape|elytra"
echo "== PlayerSkin"; javap -p -cp "$CP" net.minecraft.world.entity.player.PlayerSkin
