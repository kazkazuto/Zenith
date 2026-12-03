set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil|fabric-api|fabric-rendering' | tr '\n' ':')"
for c in net.minecraft.client.ScrollWheelHandler net.minecraft.client.MouseHandler net.minecraft.client.gui.Font net.minecraft.client.gui.font.FontManager net.minecraft.network.chat.FontDescription net.minecraft.client.gui.screens.Screen net.minecraft.client.renderer.GameRenderer net.minecraft.client.gui.GuiGraphicsExtractor; do echo "=========== $c"; javap -p -cp "$CP" $c 2>&1 | grep -iE "scroll|class|Font\(|createFont|getFontSet|fontSets|blur|Blur|Resource|constructor|FontDescription|FontSet|public static|background|text\(" | head -60; done
echo "=========== Inventory"; javap -p -cp "$CP" net.minecraft.world.entity.player.Inventory | grep -iE "selected|scroll"
echo "=========== Options"; javap -p -cp "$CP" net.minecraft.client.Options | grep -iE "blur|menuBackground"
