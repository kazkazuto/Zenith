package dev.zenith.testmode;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class Script {
   static final long LINGER = 25000L;
   final List<Script.Step> steps = new ArrayList<>();
   final List<Runnable> after = new ArrayList<>();
   Runnable always = () -> {};
   long linger = 25000L;
   long at;

   Script run(Runnable step) {
      this.steps.add(new Script.Step(this.at, step));
      return this;
   }

   Script pause(int ms) {
      this.at += ms;
      return this;
   }

   Script lasts(int ms) {
      this.linger = ms;
      return this;
   }

   Script always(Runnable tick) {
      this.always = tick;
      return this;
   }

   Script after(Runnable cleanup) {
      this.after.add(cleanup);
      return this;
   }

   Script use(String feature, String... settings) {
      this.set(feature, "enabled", true);

      for (String setting : settings) {
         this.set(feature, setting, true);
      }

      return this;
   }

   Script set(String feature, String setting, Object value) {
      return this.run(() -> TestMode.hold(feature, setting, json(value)));
   }

   Script config(String... switches) {
      return this.run(() -> {
         for (String name : switches) {
            TestMode.hold(name);
         }
      });
   }

   Script at(Area.Place place) {
      return this.run(() -> TestMode.pretend(place));
   }

   Script chat(String line) {
      return this.chat(() -> line);
   }

   Script chat(Supplier<String> line) {
      return this.run(() -> Chat.local(Component.literal(line.get())));
   }

   Script data(String type, Object... pairs) {
      return this.run(() -> tell(type, pairs));
   }

   static void tell(String type, Object... pairs) {
      JsonObject data = new JsonObject();

      for (int i = 0; i + 1 < pairs.length; i += 2) {
         data.add(pairs[i].toString(), json(pairs[i + 1]));
      }

      Chat.local(Component.literal("[Zenith] " + type + " " + data));
   }

   Script kill(String mob, String name) {
      return this.data("kill", "mob", mob, "name", name, "level", 1, "area", "test", "damage", 1);
   }

   Script drop(String mob, String item, int count) {
      return this.drop(mob, item, count, "NONE");
   }

   Script drop(String mob, String item, int count, String tier) {
      return this.data("drop", "mob", mob, "item", item.toLowerCase().replace(' ', '_'), "name", item, "count", count, "drop", tier);
   }

   Script rare(String mob, String item, String tier, String colour) {
      return this.drop(mob, item, 1, tier).chat("§6§l" + tier.replace('_', ' ') + "! §r" + colour + item + " §b(+240% ✯ Magic Find)");
   }

   Script open(Supplier<Screen> screen) {
      return this.run(() -> TestMode.open(Minecraft.getInstance(), screen.get()));
   }

   private static JsonElement json(Object value) {
      return (JsonElement)(switch (value) {
         case JsonElement json -> json;
         case Number number -> new JsonPrimitive(number);
         case Boolean bool -> new JsonPrimitive(bool);
         default -> new JsonPrimitive(value.toString());
      });
   }

   record Step(long at, Runnable run) {
   }
}
