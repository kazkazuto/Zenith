set +e
echo "== jars"
find ~/.gradle/caches /home/runner/work -name "*.jar" 2>/dev/null | grep -iE "minecraft|fabric-(rendering|api-base|lifecycle)" | grep -v sources | head -40
MC=$(find ~/.gradle/caches /home/runner/work -name "*.jar" 2>/dev/null | grep -iE "minecraft-(merged|client)" | grep -v sources | head -1)
[ -z "$MC" ] && MC=$(find ~/.gradle/caches /home/runner/work -path "*26.1.2*" -name "*.jar" 2>/dev/null | grep -v sources | xargs ls -S 2>/dev/null | head -1)
echo "MC=$MC"
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib' | tr '\n' ':')"
echo "== classes"
unzip -l "$MC" | grep -iE "model/HumanoidModel|model/player/PlayerModel|PlayerModel\.class|AvatarRenderState|PlayerRenderState|AvatarRenderer|PlayerRenderer|geom/ModelPart.class|inventory/InventoryScreen.class|animal/.*Cat.class|/Wolf.class|EnderDragon.class|DynamicTexture|NativeImage.class|state/EntityRenderState|state/LivingEntityRenderState|state/HumanoidRenderState|GuiGraphicsExtractor.class|client/Camera.class|SoundEvents.class|TextureManager.class|EntityRenderDispatcher.class|RenderType.class|RenderTypes.class|LevelRenderer.class|SubmitNodeCollector.class|feature/.*Renderer.class$" | awk '{print $4}'
for c in net.minecraft.client.model.HumanoidModel net.minecraft.client.model.geom.ModelPart net.minecraft.client.model.Model net.minecraft.client.renderer.entity.state.EntityRenderState net.minecraft.client.renderer.entity.state.LivingEntityRenderState net.minecraft.client.renderer.entity.state.AvatarRenderState net.minecraft.client.renderer.entity.state.HumanoidRenderState net.minecraft.client.renderer.entity.LivingEntityRenderer net.minecraft.client.gui.screens.inventory.InventoryScreen net.minecraft.client.gui.GuiGraphicsExtractor net.minecraft.client.Camera net.minecraft.client.renderer.texture.DynamicTexture net.minecraft.client.renderer.texture.TextureManager com.mojang.blaze3d.platform.NativeImage net.minecraft.client.renderer.entity.EntityRenderDispatcher; do
  echo "== $c"; javap -cp "$CP" -p "$c" 2>&1 | grep -vE "lambda\$" | head -150
done
for c in $(unzip -l "$MC" | awk '{print $4}' | grep -E "model/(player/)?PlayerModel.class|AvatarRenderer.class|PlayerRenderer.class|world/entity/animal/.*/?Cat.class|world/entity/animal/.*/?Wolf.class" | sed 's/\.class$//; s#/#.#g'); do echo "== $c"; javap -cp "$CP" -p "$c" 2>&1 | grep -iE "class|public|setupAnim|head|scale|baby|Baby|setAge|Variant" | head -60; done
echo "== sounds"; javap -cp "$CP" -p net.minecraft.sounds.SoundEvents | grep -iE "COD_FLOP|CAT_PURR|CAT_AMBIENT|WOLF_AMBIENT|FIREWORK|PLAYER_LEVELUP|NOTE_BLOCK_(BELL|PLING|CHIME)|ITEM_PICKUP|AMETHYST|SLIME_SQUISH|CHICKEN_EGG|PUFFER" 
echo "== fabric rendering"; for j in $(find ~/.gradle/caches -name "fabric-rendering*.jar" -o -name "fabric-renderer*.jar" | grep -v sources); do echo "-- $j"; unzip -l $j | awk '{print $4}' | grep -iE "\.class$" | grep -iE "event|render" | head -50; done
