set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil' | tr '\n' ':')"
jp() { echo "== $*"; javap -cp "$CP" "$@" 2>&1 | grep -v 'lambda\$' ; }
jp -p net.minecraft.world.entity.player.PlayerSkin
jp -p net.minecraft.world.entity.player.PlayerModelType
jp -p 'net.minecraft.core.ClientAsset$Texture' 'net.minecraft.core.ClientAsset$ResourceTexture' 'net.minecraft.core.ClientAsset$DownloadedTexture' net.minecraft.core.ClientAsset
unzip -l "$MC" | awk '{print $4}' | grep -iE "ClientAsset|PlayerSkinWidget|ModelLayers.class|EntityModelSet.class"
jp -p -c net.minecraft.client.renderer.entity.EntityRenderDispatcher | awk '/EntityRenderer<\?, \? super S> getRenderer\(S\)/{f=1} f{print} /areturn/{if(f){c++; if(c>3)exit}}' | grep -E "invoke|instanceof|getfield|checkcast"
jp -p -c net.minecraft.client.gui.components.PlayerSkinWidget | grep -E "skin:|bakeLayer|PlayerModel|ModelLayers|invokevirtual.*GuiGraphicsExtractor" | head
jp -p net.minecraft.client.Minecraft | grep -iE "EntityModels|getEntityModels"
jp -p net.minecraft.client.model.geom.ModelLayers | grep -E "PLAYER(_SLIM)?;"
jp -p net.minecraft.client.renderer.entity.state.ArmedEntityRenderState | head -30
jp -p net.minecraft.client.renderer.entity.EntityRenderer | grep -E "createRenderState|extractRenderState"
