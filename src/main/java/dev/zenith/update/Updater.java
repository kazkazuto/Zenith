package dev.zenith.update;

import dev.zenith.Changelog;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.ui.Toasts;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.lang.ProcessHandle.Info;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Base64.Encoder;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Join;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.ModOrigin.Kind;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent.OpenUrl;
import net.minecraft.network.chat.ClickEvent.RunCommand;
import net.minecraft.network.chat.HoverEvent.ShowText;
import net.minecraft.util.Util;

public final class Updater {
   public static final String REPO = "kazkazuto/Zenith";
   private static final String API = "https://api.github.com/repos/kazkazuto/Zenith/releases/latest";
   private static volatile Updater.State state = Updater.State.CHECKING;
   private static volatile String latest = "";
   private static volatile String url = "";
   private static volatile String sha256 = "";
   private static volatile String error = "";
   private static final String LATEST_PAGE = "https://github.com/kazkazuto/Zenith/releases/latest";
   private static final long POLL_MS = 60000L;
   private static volatile String seenTag = "";
   private static long lastPoll;
   private static long lastReminder = -1L;
   private static long snoozedUntil;
   private static boolean remindedThisSession;
   private static volatile boolean announce;
   private static int polls;
   private static Object lastLevel;
   private static String autoTried = "";
   private static Process helper;

   private Updater() {
   }

   public static Updater.State state() {
      return state;
   }

   public static String latest() {
      return latest;
   }

   public static String error() {
      return error;
   }

   public static boolean available() {
      return state == Updater.State.AVAILABLE;
   }

   public static void init() {
      cleanOldDownloads();
      check();
      lastPoll = Util.getMillis();
      ClientPlayConnectionEvents.JOIN.register((Join)(handler, sender, mc) -> mc.execute(() -> remind(true)));
      ClientTickEvents.END_CLIENT_TICK.register(Updater::tick);
   }

   private static void tick(Minecraft mc) {
      if (Config.get().updateAuto && state == Updater.State.AVAILABLE && !latest.equals(autoTried)) {
         autoTried = latest;
         update();
      }

      long now = Util.getMillis();
      if (now - lastPoll >= 60000L && state != Updater.State.DOWNLOADING && state != Updater.State.READY && state != Updater.State.CHECKING) {
         lastPoll = now;
         poll();
         if (++polls % 5 == 0 && (state == Updater.State.UP_TO_DATE || state == Updater.State.UNAVAILABLE)) {
            check();
         }
      }

      if (mc.level != lastLevel) {
         boolean changed = lastLevel != null && mc.level != null;
         lastLevel = mc.level;
         if (changed && Config.get().updateRemind == Config.UpdateRemind.LOBBY) {
            remind(false);
         }
      }

      if (Config.get().updateRemind == Config.UpdateRemind.HALF_HOUR && lastReminder >= 0L && now - lastReminder > 1800000L) {
         remind(false);
      }
   }

   private static void poll() {
      HttpClient noRedirects = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8L)).followRedirects(Redirect.NEVER).build();
      HttpRequest request = HttpRequest.newBuilder(URI.create("https://github.com/kazkazuto/Zenith/releases/latest"))
         .timeout(Duration.ofSeconds(10L))
         .header("User-Agent", "Zenith/" + Changelog.VERSION)
         .method("HEAD", BodyPublishers.noBody())
         .build();
      noRedirects.sendAsync(request, BodyHandlers.discarding()).whenComplete((response, e) -> {
         if (e == null && response != null) {
            String where = response.headers().firstValue("location").orElse("");
            int at = where.lastIndexOf("/tag/");
            if (at >= 0) {
               String tag = where.substring(at + 5).replaceFirst("^[vV]", "");
               if (!tag.equals(seenTag)) {
                  if (newer(tag, Changelog.VERSION) <= 0 || state == Updater.State.AVAILABLE && tag.equals(latest)) {
                     seenTag = tag;
                  } else {
                     check();
                  }
               }
            }
         }
      });
   }

   private static HttpClient client() {
      return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8L)).followRedirects(Redirect.NORMAL).build();
   }

   public static void check() {
      if (state != Updater.State.DOWNLOADING && state != Updater.State.READY) {
         state = Updater.State.CHECKING;
         HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/kazkazuto/Zenith/releases/latest"))
            .timeout(Duration.ofSeconds(10L))
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Zenith/" + Changelog.VERSION)
            .GET()
            .build();
         client().sendAsync(request, BodyHandlers.ofString()).whenComplete((response, e) -> {
            if (e == null && response.statusCode() == 200) {
               try {
                  JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
                  String tag = release.get("tag_name").getAsString().replaceFirst("^[vV]", "");
                  String jarUrl = "";
                  String digest = "";
                  String sumUrl = "";

                  for (JsonElement el : release.getAsJsonArray("assets")) {
                     JsonObject a = el.getAsJsonObject();
                     String name = a.get("name").getAsString();
                     if (name.endsWith(".jar") && !name.contains("-sources")) {
                        jarUrl = a.get("browser_download_url").getAsString();
                        if (a.has("digest") && !a.get("digest").isJsonNull()) {
                           digest = a.get("digest").getAsString().replaceFirst("^sha256:", "");
                        }
                     } else if (name.endsWith(".jar.sha256")) {
                        sumUrl = a.get("browser_download_url").getAsString();
                     }
                  }

                  if (newer(tag, Changelog.VERSION) <= 0 || jarUrl.isEmpty()) {
                     if (newer(tag, Changelog.VERSION) <= 0) {
                        seenTag = tag;
                     }

                     state = Updater.State.UP_TO_DATE;
                     if (announce) {
                        announce = false;
                        Minecraft.getInstance().execute(() -> say("§7You're on the newest version (v" + Changelog.VERSION + ")."));
                     }

                     return;
                  }

                  announce = false;
                  seenTag = tag;
                  boolean fresh = !tag.equals(latest);
                  if (digest.isEmpty() && !sumUrl.isEmpty()) {
                     digest = fetchText(sumUrl).trim().split("\\s+")[0];
                  }

                  latest = tag;
                  url = jarUrl;
                  sha256 = digest.toLowerCase(Locale.ROOT);
                  state = Updater.State.AVAILABLE;
                  Minecraft.getInstance().execute(() -> {
                     if (fresh) {
                        remindedThisSession = false;
                        snoozedUntil = 0L;
                        Toasts.show("§dZenith v" + latest + " is out", -7639809);
                     }

                     remind(true);
                  });
               } catch (Exception var11) {
                  if (viaReleasePage()) {
                     return;
                  }

                  state = Updater.State.UNAVAILABLE;
                  error = "couldn't read the release";
                  Zenith.LOG.warn("Update check failed", var11);
               }
            } else {
               String why = e != null ? e.getClass().getSimpleName() : "HTTP " + response.statusCode();
               if (!viaReleasePage()) {
                  state = Updater.State.UNAVAILABLE;
                  error = why;
                  if (announce) {
                     announce = false;
                     Minecraft.getInstance().execute(() -> say("§cCouldn't reach GitHub (" + error + ")."));
                  }
               }
            }
         });
      }
   }

   private static boolean viaReleasePage() {
      try {
         HttpClient noRedirects = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8L)).followRedirects(Redirect.NEVER).build();
         HttpRequest request = HttpRequest.newBuilder(URI.create("https://github.com/kazkazuto/Zenith/releases/latest"))
            .timeout(Duration.ofSeconds(10L))
            .header("User-Agent", "Zenith/" + Changelog.VERSION)
            .GET()
            .build();
         HttpResponse<Void> r = noRedirects.send(request, BodyHandlers.discarding());
         String where = r.headers().firstValue("location").orElse("");
         int at = where.lastIndexOf("/tag/");
         if (at < 0) {
            return false;
         } else {
            String tag = where.substring(at + 5).replaceFirst("^[vV]", "");
            if (newer(tag, Changelog.VERSION) <= 0) {
               seenTag = tag;
               state = Updater.State.UP_TO_DATE;
               if (announce) {
                  announce = false;
                  Minecraft.getInstance().execute(() -> say("§7You're on the newest version (v" + Changelog.VERSION + ")."));
               }

               return true;
            } else {
               String base = "https://github.com/kazkazuto/Zenith/releases/download/v" + tag + "/zenith-" + tag + ".jar";
               String digest = "";

               try {
                  digest = fetchText(base + ".sha256").trim().split("\\s+")[0];
                  if (digest.length() != 64) {
                     return false;
                  }
               } catch (Exception var9) {
                  return false;
               }

               announce = false;
               boolean fresh = !tag.equals(latest);
               seenTag = tag;
               latest = tag;
               url = base;
               sha256 = digest.toLowerCase(Locale.ROOT);
               state = Updater.State.AVAILABLE;
               Minecraft.getInstance().execute(() -> {
                  if (fresh) {
                     remindedThisSession = false;
                     snoozedUntil = 0L;
                     Toasts.show("§dZenith v" + latest + " is out", -7639809);
                  }

                  remind(true);
               });
               return true;
            }
         }
      } catch (Exception var10) {
         return false;
      }
   }

   private static String fetchText(String address) throws Exception {
      HttpRequest r = HttpRequest.newBuilder(URI.create(address)).timeout(Duration.ofSeconds(10L)).header("User-Agent", "Zenith").GET().build();
      return client().send(r, BodyHandlers.ofString()).body();
   }

   public static int newer(String a, String b) {
      String[] x = a.split("[.-]");
      String[] y = b.split("[.-]");

      for (int i = 0; i < Math.max(x.length, y.length); i++) {
         int p = i < x.length ? number(x[i]) : 0;
         int q = i < y.length ? number(y[i]) : 0;
         if (p != q) {
            return Integer.compare(p, q);
         }
      }

      return 0;
   }

   private static int number(String s) {
      try {
         return Integer.parseInt(s.replaceAll("\\D", ""));
      } catch (NumberFormatException var2) {
         return 0;
      }
   }

   private static void remind(boolean first) {
      Minecraft mc = Minecraft.getInstance();
      Config c = Config.get();
      if (state == Updater.State.AVAILABLE && mc.player != null && c.updateNotice) {
         if (!c.updateAuto || latest.equals(autoTried)) {
            long now = Util.getMillis();
            if (now >= snoozedUntil) {
               if (!first) {
                  if (c.updateRemind == Config.UpdateRemind.NEVER || c.updateRemind == Config.UpdateRemind.SESSION) {
                     return;
                  }

                  if (lastReminder >= 0L && now - lastReminder < 60000L) {
                     return;
                  }
               } else if (remindedThisSession && (c.updateRemind == Config.UpdateRemind.SESSION || c.updateRemind == Config.UpdateRemind.NEVER)) {
                  return;
               }

               remindedThisSession = true;
               lastReminder = now;
               String page = "https://github.com/kazkazuto/Zenith/releases/tag/v" + latest;
               Component update = Component.literal("§a§l[Update]")
                  .withStyle(
                     s -> s.withClickEvent(new RunCommand("/z update"))
                        .withHoverEvent(new ShowText(Component.literal("§7Downloads v" + latest + " now.\n§7It installs when you close Minecraft.")))
                  );
               Component changelog = Component.literal("§b[Changelog]")
                  .withStyle(
                     s -> s.withClickEvent(new OpenUrl(URI.create(page)))
                        .withHoverEvent(new ShowText(Component.literal("§7What's new in v" + latest + ", on GitHub")))
                  );
               Component later = Component.literal("§8[Later]")
                  .withStyle(
                     s -> s.withClickEvent(new RunCommand("/z update later")).withHoverEvent(new ShowText(Component.literal("§7No reminders for 30 minutes")))
                  );
               mc.player
                  .sendSystemMessage(
                     Component.literal("§5§lZenith §r§7v§f" + latest + " §7is out (you have v" + Changelog.VERSION + "). ")
                        .append(update)
                        .append(Component.literal(" "))
                        .append(changelog)
                        .append(Component.literal(" "))
                        .append(later)
                  );
            }
         }
      }
   }

   public static void later() {
      snoozedUntil = Util.getMillis() + 1800000L;
      say("§7Okay, I'll remind you in 30 minutes. §8/z update installs it any time.");
   }

   public static void update() {
      Minecraft mc = Minecraft.getInstance();
      if (state == Updater.State.READY) {
         readyMessage();
      } else {
         if (state == Updater.State.FAILED && !url.isEmpty()) {
            state = Updater.State.AVAILABLE;
         }

         if (state == Updater.State.AVAILABLE) {
            Optional<Path> current = ownJar();
            if (current.isEmpty()) {
               say("§cCan't update this copy of Zenith: it isn't running from a jar in the mods folder.");
            } else {
               state = Updater.State.DOWNLOADING;
               Toasts.show("§7Downloading Zenith v" + latest + "…", -7639809);
               Path folder = updateFolder();
               Path target = folder.resolve("zenith-" + latest + ".jar");
               HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2L)).header("User-Agent", "Zenith").GET().build();
               client().sendAsync(request, BodyHandlers.ofInputStream()).whenComplete((response, e) -> {
                  try {
                     if (e != null) {
                        throw e;
                     }

                     if (response.statusCode() != 200) {
                        throw new IllegalStateException("HTTP " + response.statusCode());
                     }

                     Files.createDirectories(folder);
                     Path part = folder.resolve(target.getFileName() + ".part");

                     try (InputStream in = response.body()) {
                        Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                     }

                     if (!sha256.isEmpty() && !sha256.equals(hash(part))) {
                        Files.deleteIfExists(part);
                        throw new IllegalStateException("the download didn't match its checksum");
                     }

                     Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
                     startSwapper(current.get(), target);
                     state = Updater.State.READY;
                     mc.execute(() -> {
                        Toasts.show("§aZenith v" + latest + " ready", -11870592);
                        readyMessage();
                     });
                  } catch (Throwable var12) {
                     state = Updater.State.FAILED;
                     error = var12.getMessage() == null ? var12.getClass().getSimpleName() : var12.getMessage();
                     Zenith.LOG.warn("Update failed", var12);
                     mc.execute(() -> say("§cThe update failed: " + error + ". §7Try again with /z update."));
                  }
               });
            }
         } else {
            if (state != Updater.State.UP_TO_DATE && state != Updater.State.UNAVAILABLE) {
               say("§7Still checking, one moment…");
            } else {
               say("§7Checking for updates…");
               announce = true;
               check();
            }
         }
      }
   }

   private static void readyMessage() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         Component restart = Component.literal("§a§l[Restart now]")
            .withStyle(
               s -> s.withClickEvent(new RunCommand("/z update restart"))
                  .withHoverEvent(new ShowText(Component.literal("§7Closes Minecraft safely, installs v" + latest + " and opens the game again.")))
            );
         Component close = Component.literal("§e[Close game]")
            .withStyle(
               s -> s.withClickEvent(new RunCommand("/z update close"))
                  .withHoverEvent(new ShowText(Component.literal("§7Closes Minecraft safely and installs v" + latest + ".\n§7You open it yourself.")))
            );
         mc.player
            .sendSystemMessage(
               Component.literal("§5[Zenith] §r§aDownloaded v" + latest + ". §7It installs when Minecraft closes. ")
                  .append(restart)
                  .append(Component.literal(" "))
                  .append(close)
            );
      }
   }

   public static void restart() {
      if (state == Updater.State.READY && helper != null && helper.isAlive()) {
         Info info = ProcessHandle.current().info();
         Optional<String> command = info.command();
         Optional<String[]> args = info.arguments();
         boolean can = command.isPresent() && args.isPresent() && args.get().length > 0;
         if (can) {
            try {
               Encoder b64 = Base64.getEncoder();
               PrintWriter out = new PrintWriter(new OutputStreamWriter(helper.getOutputStream(), StandardCharsets.UTF_8));
               out.println("RESTART");
               out.println(b64.encodeToString(System.getProperty("user.dir").getBytes(StandardCharsets.UTF_8)));
               out.println(b64.encodeToString(command.get().getBytes(StandardCharsets.UTF_8)));

               for (String a : args.get()) {
                  out.println(b64.encodeToString(a.getBytes(StandardCharsets.UTF_8)));
               }

               out.flush();
               out.close();
            } catch (Exception var10) {
               Zenith.LOG.warn("Couldn't pass the restart to the helper", var10);
               can = false;
            }
         }

         if (!can) {
            say("§7This launcher doesn't let Zenith reopen the game, so it will just close. Open it again to run v" + latest + ".");
         }

         Minecraft mc = Minecraft.getInstance();
         mc.execute(mc::stop);
      } else {
         say("§cNothing is ready to install. Use the Update button first.");
      }
   }

   public static void close() {
      if (state != Updater.State.READY) {
         say("§cNothing is ready to install. Use the Update button first.");
      } else {
         Minecraft mc = Minecraft.getInstance();
         mc.execute(mc::stop);
      }
   }

   private static void say(String text) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.player.sendSystemMessage(Component.literal("§5[Zenith] §r" + text));
      }
   }

   private static String hash(Path file) throws Exception {
      MessageDigest md = MessageDigest.getInstance("SHA-256");

      try (InputStream in = Files.newInputStream(file)) {
         byte[] buf = new byte[65536];

         int n;
         while ((n = in.read(buf)) > 0) {
            md.update(buf, 0, n);
         }
      }

      return HexFormat.of().formatHex(md.digest());
   }

   private static void startSwapper(Path oldJar, Path newJar) throws Exception {
      String java = ProcessHandle.current().info().command().orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString());
      List<String> cmd = new ArrayList<>(
         List.of(
            java,
            "-Xmx32m",
            "-cp",
            newJar.toString(),
            Swapper.class.getName(),
            String.valueOf(ProcessHandle.current().pid()),
            oldJar.toString(),
            newJar.toString(),
            oldJar.getParent().toString()
         )
      );
      helper = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(updateFolder().resolve("helper.log").toFile()).start();
   }

   private static Path updateFolder() {
      return FabricLoader.getInstance().getGameDir().resolve("zenith-update");
   }

   private static Optional<Path> ownJar() {
      return FabricLoader.getInstance()
         .getModContainer("zenith")
         .<ModOrigin>map(ModContainer::getOrigin)
         .filter(o -> o.getKind() == Kind.PATH)
         .flatMap(o -> o.getPaths().stream().filter(p -> p.toString().endsWith(".jar")).findFirst());
   }

   private static void cleanOldDownloads() {
      Path folder = updateFolder();
      if (Files.isDirectory(folder)) {
         try (Stream<Path> files = Files.list(folder)) {
            files.filter(p -> p.getFileName().toString().matches("zenith-.*\\.jar(\\.part)?")).forEach(p -> {
               String v = p.getFileName().toString().replaceAll("^zenith-|\\.jar(\\.part)?$", "");
               if (newer(v, Changelog.VERSION) <= 0 || p.toString().endsWith(".part")) {
                  try {
                     Files.deleteIfExists(p);
                  } catch (Exception var3) {
                  }
               }
            });
         } catch (Exception var6) {
         }
      }
   }

   public static enum State {
      CHECKING,
      UP_TO_DATE,
      AVAILABLE,
      DOWNLOADING,
      READY,
      FAILED,
      UNAVAILABLE;
   }
}
