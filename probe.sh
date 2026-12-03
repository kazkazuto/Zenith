set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil|fabric-api|fabric-rendering' | tr '\n' ':')"
echo "=========== Font\$Provider"; javap -p -cp "$CP" 'net.minecraft.client.gui.Font$Provider'
echo "=========== createFont"; javap -p -c -cp "$CP" net.minecraft.client.gui.font.FontManager | sed -n '/public net.minecraft.client.gui.Font createFont/,/public net.minecraft.client.gui.Font createFontFilterFishy/p' | head -40
echo "=========== getFontSetRaw"; javap -p -c -cp "$CP" net.minecraft.client.gui.font.FontManager | sed -n '/FontSet getFontSetRaw/,/getSpriteFont/p' | head -30
echo "=========== FontDescription\$Resource"; javap -p -cp "$CP" 'net.minecraft.network.chat.FontDescription$Resource'
echo "=========== Minecraft font"; javap -p -cp "$CP" net.minecraft.client.Minecraft | grep -iE "font"
echo "=========== FontSet"; javap -p -cp "$CP" net.minecraft.client.gui.font.FontSet | head -20
echo "=========== GlyphSource"; javap -p -cp "$CP" net.minecraft.client.gui.GlyphSource
