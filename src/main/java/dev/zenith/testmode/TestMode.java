package dev.zenith.testmode;

import com.google.gson.JsonElement;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.channel.ZenithLine;
import dev.zenith.core.Area;
import dev.zenith.core.DragSimOnly;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.Say;
import dev.zenith.core.Staff;
import dev.zenith.feature.price.Tracker;
import dev.zenith.feature.scene.DropScenes;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.setting.Setting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.HudStyle;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.level.saveddata.maps.MapId;

public final class TestMode {
   private static final Set<String> REAL = Set.of("drop", "kill", "slayer_quest", "slayer_boss");
   private static final long BETWEEN = 5000L;
   private static final List<TestMode.Swap<?>> SWAPS = new ArrayList<>();
   private static final ArrayDeque<Test> QUEUE = new ArrayDeque<>();
   static final Set<String> RAN = new HashSet<>();
   private static Test test;
   private static Script script;
   private static int step;
   private static long startedAt;
   private static long endsAt;
   private static boolean several;
   private static Area.Place place;
   private static Screen opened;
   private static String failed = "";

   private TestMode() {
   }

   public static void init() {
      ClientTickEvents.END_CLIENT_TICK.register(TestMode::tick);
   }

   public static boolean running() {
      return test != null;
   }

   public static String failed() {
      return failed;
   }

   public static String current() {
      return test == null ? "" : test.id();
   }

   public static Object world(Object level) {
      return test == null ? level : script;
   }

   public static Area.Place place() {
      return place;
   }

   public static MapId map() {
      return test == null ? null : Props.map;
   }

   public static String discord() {
      return test != null && test.id().equals("discord") ? Tests.AFK : null;
   }

   public static List<String> ids() {
      List<String> out = new ArrayList<>(List.of("all", "next", "stop"));
      Tests.ALL.forEach(t -> out.add(t.id()));
      return out;
   }

   public static void command(String asked) {
      if (!Staff.is()) {
         Say.say("§cTest mode is restricted to staff.");
         return;
      }
      String id = asked.strip().toLowerCase();
      switch (id) {
         case "":
            Minecraft.getInstance().setScreen(new TestScreen());
            break;
         case "stop":
            stop();
            break;
         case "next":
            next();
            break;
         case "all":
            all();
            break;
         default:
            Tests.ALL
               .stream()
               .filter(t -> t.id().equals(id))
               .findFirst()
               .ifPresentOrElse(TestMode::one, () -> Say.say("§7There is no test called §f" + id + "§7. Type §f/z test§7 to see them all."));
      }
   }

   static void one(Test wanted) {
      QUEUE.clear();
      several = false;
      begin(wanted);
   }

   static void all() {
      QUEUE.clear();
      Tests.ALL.stream().filter(t -> !t.yours()).forEach(QUEUE::add);
      several = true;
      next();
   }

   public static void next() {
      Test wanted = QUEUE.poll();
      if (wanted != null) {
         begin(wanted);
      } else {
         boolean finished = several && test != null;
         end();
         if (finished) {
            Say.say("§7Every test has run. The ones under §fScreens§7 in §f/z test§7 need your clicks.");
         }
      }
   }

   public static void stop() {
      QUEUE.clear();
      if (test != null) {
         Say.say("§7Test stopped.");
      }

      end();
   }

   private static void begin(Test wanted) {
      end();
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null) {
         if (mc.screen instanceof TestScreen) {
            mc.setScreen(null);
         }

         failed = "";
         test = wanted;
         DragSimOnly.refresh();
         Tracker.trial(true);
         script = new Script();
         wanted.body().accept(script);
         step = 0;
         startedAt = System.currentTimeMillis();
         endsAt = startedAt + script.at + (several ? Math.min(5000L, script.linger) : script.linger);
         RAN.add(wanted.id());
         Say.say("§dTest: §f" + wanted.name() + "§7. " + wanted.look());
      }
   }

   private static void end() {
      if (test != null) {
         script.after.forEach(Runnable::run);
         Gamble.forget();
         DropScenes.forget();
         Props.clear();
         SWAPS.reversed().forEach(TestMode.Swap::putReal);
         SWAPS.clear();
         Tracker.trial(false);
         if (opened != null && Minecraft.getInstance().screen == opened) {
            Minecraft.getInstance().setScreen(null);
         }

         test = null;
         script = null;
         place = null;
         opened = null;
      }
   }

   private static void tick(Minecraft mc) {
      if (test != null) {
         if (mc.level != null && mc.player != null) {
            long now = System.currentTimeMillis();

            try {
               while (step < script.steps.size() && now - startedAt >= script.steps.get(step).at()) {
                  script.steps.get(step++).run().run();
               }

               script.always.run();
            } catch (RuntimeException var4) {
               failed = test.id() + ": " + var4;
               Zenith.LOG.error("Test {} failed", test.id(), var4);
               Say.say("§cThis test itself broke: §7" + var4.getMessage());
               step = script.steps.size();
               endsAt = Math.min(endsAt, now + 2000L);
            }

            if (opened != null && mc.screen != null) {
               endsAt = Math.max(endsAt, now + 1000L);
            } else if (opened != null && step >= script.steps.size()) {
               endsAt = now;
            }

            if (now >= endsAt) {
               if (several) {
                  next();
               } else {
                  end();
               }
            }
         } else {
            QUEUE.clear();
            end();
         }
      }
   }

   public static void heard(String text) {
      if (test != null) {
         ZenithLine line = ZenithLine.parse(text);
         if (line == null ? text.contains(" DOWN!") : REAL.contains(line.type())) {
            stop();
            Say.say("§7Something real dropped or died, so it counts as normal.");
         }
      }
   }

   public static boolean blocks(String line) {
      if (test == null) {
         return false;
      } else {
         Say.say("§7Test: nothing was sent. For real this sends §f" + line);
         return true;
      }
   }

   static void pretend(Area.Place where) {
      place = where;
   }

   static void open(Minecraft mc, Screen screen) {
      opened = screen;
      mc.setScreen(screen);
   }

   static void hold(String feature, String key, JsonElement value) {
      Feature owner = Features.all()
         .stream()
         .filter(f -> f.id.equals(feature))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no feature " + feature));
      Setting<?> setting = (Setting<?>)(key.equals("enabled")
         ? owner.enabledSetting()
         : owner.settings()
            .stream()
            .filter(s -> s.key.equals(key))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("no setting " + feature + "/" + key)));
      hold(setting, value);
   }

   private static <T> void hold(Setting<T> setting, JsonElement value) {
      T real = setting.get();
      setting.load(value);
      if (!setting.save().equals(value)) {
         throw new IllegalStateException(setting.key + " can't be " + value);
      } else {
         swap(setting::get, setting::set, real, setting.get());
      }
   }

   static void hold(String configSwitch) {
      try {
         Field field = Config.class.getField(configSwitch);
         boolean real = field.getBoolean(Config.get());
         Consumer<Boolean> set = on -> {
            try {
               field.setBoolean(Config.get(), on);
            } catch (IllegalAccessException var3x) {
               throw new IllegalStateException(var3x);
            }
         };
         set.accept(true);
         swap(() -> {
            try {
               return field.getBoolean(Config.get());
            } catch (IllegalAccessException var2x) {
               throw new IllegalStateException(var2x);
            }
         }, set, real, true);
      } catch (ReflectiveOperationException var4) {
         throw new IllegalStateException("no switch " + configSwitch, var4);
      }
   }

   private static <T> void swap(Supplier<T> get, Consumer<T> set, T real, T wanted) {
      if (!Objects.equals(real, wanted)) {
         SWAPS.add(new TestMode.Swap<>(get, set, real, wanted));
      }
   }

   public static <T> T withReal(Supplier<T> action) {
      SWAPS.reversed().forEach(TestMode.Swap::putReal);

      Object var1;
      try {
         var1 = action.get();
      } finally {
         SWAPS.forEach(TestMode.Swap::putWanted);
      }

      return (T)var1;
   }

   public static void banner(GuiGraphicsExtractor g) {
      if (test != null && !(Minecraft.getInstance().screen instanceof ChatScreen)) {
         Font font = Minecraft.getInstance().font;
         long left = Math.max(0L, (endsAt - System.currentTimeMillis() + 999L) / 1000L);
         String title = Draw.fit(font, "§d§lTEST §r§7" + left + "s §f" + test.name(), g.guiWidth() / 2 - 109);
         String help = several ? "§7/z test next §8· §7stop" : "§7/z test stop";
         int w = Math.max(font.width(title), font.width(help)) + 12;
         int x = 2;
         int y = g.guiHeight() - 28;
         HudStyle.panel(g, x, y, w, 26);
         Draw.text(g, font, title, x + 6, y + 4, -1);
         Draw.text(g, font, help, x + 6, y + 14, -1);
      }
   }

   private record Swap<T>(Supplier<T> get, Consumer<T> set, T real, T wanted) {
      void putReal() {
         if (Objects.equals(this.get.get(), this.wanted)) {
            this.set.accept(this.real);
         }
      }

      void putWanted() {
         if (Objects.equals(this.get.get(), this.real)) {
            this.set.accept(this.wanted);
         }
      }
   }
}
