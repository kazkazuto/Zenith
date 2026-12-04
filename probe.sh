set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil|fabric-api|fabric-rendering|fabric-gametest|fabric-client-gametest' | tr '\n' ':')"
echo "=== SCROLLTAIL"; javap -p -c -cp "$CP" net.minecraft.client.MouseHandler | sed -n '/void onScroll/,/^$/p' | sed -n '/346: goto/,$p'
echo "=== Inventory setSel"; javap -p -cp "$CP" net.minecraft.world.entity.player.Inventory | grep -i select
