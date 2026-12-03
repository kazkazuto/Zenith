set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil' | tr '\n' ':')"
cd /tmp && mkdir -p x && cd x && unzip -o -q "$MC" net/minecraft/client/gui/screens/inventory/InventoryScreen.class net/minecraft/client/model/HumanoidModel.class net/minecraft/client/renderer/entity/EnderDragonRenderer.class net/minecraft/client/gui/render/pip/GuiEntityRenderer.class 'net/minecraft/client/renderer/state/gui/pip/GuiEntityRenderState.class'
echo "== INV"; javap -p -c -cp "$CP" net/minecraft/client/gui/screens/inventory/InventoryScreen.class | awk '/public static void extractEntityInInventoryFollowsMouse/{f=1} /private static .*EntityRenderState extractRenderState/{f=1} f{print} /^$/{f=0}' | grep -vE "^\s+[0-9]+: (aload|iload|fload|dup|pop|astore|fstore|istore)" | head -200
echo "== HUM ctor"; javap -p -c -cp "$CP" net/minecraft/client/model/HumanoidModel.class | awk '/public net.minecraft.client.model.HumanoidModel\(net.minecraft.client.model.geom.ModelPart, java.util.function.Function/{f=1} f{print} /return/{if(f)exit}' | grep -E "getChild|putfield|ldc" 
echo "== HUM setupAnim"; javap -p -c -cp "$CP" net/minecraft/client/model/HumanoidModel.class | awk '/public void setupAnim\(T\)/{f=1} f{print} /return/{if(f)exit}' | head -20
echo "== DRAGON"; javap -p -cp "$CP" net/minecraft/client/renderer/entity/EnderDragonRenderer.class
echo "== GuiEntityRenderState"; javap -p -cp "$CP" 'net/minecraft/client/renderer/state/gui/pip/GuiEntityRenderState.class'
