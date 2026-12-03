set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil|fabric-api|fabric-rendering' | tr '\n' ':')"
echo "=========== Minecraft"; javap -p -cp "$CP" net.minecraft.client.Minecraft | grep -iE "session|services|getUser|profile|authenticat"
echo "=========== User"; javap -p -cp "$CP" net.minecraft.client.User
echo "=========== MinecraftSessionService"; javap -p -cp "$CP" com.mojang.authlib.minecraft.MinecraftSessionService
echo "=========== Services"; javap -p -cp "$CP" net.minecraft.client.Minecraft | grep -iE "services"; javap -p -cp "$CP" com.mojang.authlib.minecraft.client.MinecraftClient 2>&1 | head -5
echo "=========== STBImage"; javap -p -cp "$CP" org.lwjgl.stb.STBImage | grep -E "stbi_load_from_memory|stbi_image_free"
echo "=========== GuiGraphicsExtractor entity"; javap -p -cp "$CP" net.minecraft.client.gui.GuiGraphicsExtractor | grep -iE " entity|blit\(|enableScissor"
echo "=========== EquipmentSlot / DyedItemColor"; javap -p -cp "$CP" net.minecraft.world.item.component.DyedItemColor | head -20
echo "=========== HumanoidRenderState"; javap -p -cp "$CP" net.minecraft.client.renderer.entity.state.HumanoidRenderState | grep -iE "equip|Stack"
echo "=========== LivingEntityRenderState"; javap -p -cp "$CP" net.minecraft.client.renderer.entity.state.LivingEntityRenderState | grep -iE "equip|Stack|bodyRot|ageInTicks|isInvisible"
echo "=========== EntityRenderState"; javap -p -cp "$CP" net.minecraft.client.renderer.entity.state.EntityRenderState | head -30
