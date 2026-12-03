set +e
MC=$(find ~/.gradle/caches -name "minecraft-merged-deobf-26.1.2.jar" | head -1)
CP="$MC:$(find ~/.gradle/caches -name '*.jar' | grep -E 'joml|blaze3d|lwjgl|brigadier|datafixer|guava|authlib|fastutil' | tr '\n' ':')"
mkdir -p /tmp/x && cd /tmp/x && unzip -o -q "$MC" 'net/minecraft/client/*'
echo "== who reads gamma"
for f in $(grep -rl "gamma" net/minecraft/client --include=*.class | head -20); do echo "-- $f"; javap -p -c -cp "$CP" "$f" 2>/dev/null | grep -nE "gamma|darknessScale|brightness|Math.min|clamp|putFloat|Gamma" | head -12; done
echo "== OptionInstance"; javap -p -cp "$CP" net.minecraft.client.OptionInstance | grep -E "get\(|set\(|value"
echo "== Options gamma"; javap -p -cp "$CP" net.minecraft.client.Options | grep -iE "gamma"
