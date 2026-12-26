package dev.zenith.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.testmode.TestMode;
import java.io.Closeable;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

public final class DiscordPresence {
   public static final String DEFAULT_APP_ID = "356875570916753438";
   public static final String INVITE = "https://discord.gg/YWFrpePsDZ";
   /** Discord keeps a picture by its address for good, so a new logo needs a new file name. */
   public static final String LOGO = "https://raw.githubusercontent.com/kazkazuto/zenith-data/main/zenith-polaris.png";
   private static final String USING = "Using Zenith mod";
   private static final String OLD_APP_ID = "1578798600920633454";
   private static DiscordPresence.Link link;
   private static long started;
   private static long lastTry;
   private static long lastSent;
   private static String lastState = "";
   private static final long GAP = 15000L;
   private static int ticks;

   private DiscordPresence() {
   }

   public static void init() {
      started = System.currentTimeMillis() / 1000L;
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> tick());
      Runtime.getRuntime().addShutdownHook(new Thread(DiscordPresence::close));
   }

   private static String appId() {
      String id = Config.get().discordAppId;
      return id != null && !id.isBlank() && !id.trim().equals("1578798600920633454") ? id.trim() : "356875570916753438";
   }

   private static void tick() {
      Config c = Config.get();
      if (c.discordPresence && !appId().isEmpty()) {
         if (++ticks % 20 == 0) {
            long now = System.currentTimeMillis();
            if (link == null) {
               if (now - lastTry >= 20000L) {
                  lastTry = now;
                  String id = appId();
                  Thread t = new Thread(() -> connect(id), "Zenith Discord");
                  t.setDaemon(true);
                  t.start();
               }
            } else if (now - lastSent >= 15000L) {
               JsonObject activity = activity();
               String state = activity.toString();
               if (!state.equals(lastState) || now - lastSent > 60000L) {
                  lastState = state;
                  lastSent = now;
                  DiscordPresence.Link l = link;
                  Thread t = new Thread(() -> send(l, activity), "Zenith Discord");
                  t.setDaemon(true);
                  t.start();
               }
            }
         }
      } else {
         close();
      }
   }

   public static String line(String template) {
      Minecraft mc = Minecraft.getInstance();
      if (template.isBlank()) {
         return "";
      } else {
         String s = template.replace("{where}", where()).replace("{name}", mc.getUser().getName());
         if (s.indexOf(123) >= 0 && mc.player == null) {
            return "";
         } else {
            s = Status.fill(mc, s).trim();
            return s.length() < 2 ? "" : (s.length() > 128 ? s.substring(0, 128) : s);
         }
      }
   }

   public static String image(String choice) {
      if (choice.equals("head")) {
         return "https://mc-heads.net/avatar/" + Minecraft.getInstance().getUser().getProfileId().toString().replace("-", "") + "/256";
      } else {
         return choice.startsWith("https://") && choice.length() <= 256 ? choice : null;
      }
   }

   private static void button(JsonArray into, String label, String url) {
      if (!label.isBlank() && url.startsWith("https://") && url.length() <= 512) {
         JsonObject b = new JsonObject();
         b.addProperty("label", label.length() > 32 ? label.substring(0, 32) : label);
         b.addProperty("url", url);
         into.add(b);
      }
   }

   public static String[] lines() {
      Config c = Config.get();
      String details = TestMode.discord() != null ? TestMode.discord() : (c.rpcAfk && Afk.active() ? Afk.presence() : line(c.rpcLine1));
      String state = line(c.rpcLine2);
      if (c.rpcZenith) {
         if (details.isEmpty()) {
            details = "Using Zenith mod";
         } else if (state.isEmpty()) {
            state = "Using Zenith mod";
         }
      }

      return new String[]{details, state};
   }

   public static String title() {
      String t = line(Config.get().rpcTitle);
      return t.isEmpty() ? "Minecraft" : t;
   }

   private static JsonObject activity() {
      Config c = Config.get();
      JsonObject activity = new JsonObject();
      if (!c.rpcTitle.isBlank() && !line(c.rpcTitle).isEmpty()) {
         activity.addProperty("name", line(c.rpcTitle));
      }

      String[] lines = lines();
      String details = lines[0];
      String state = lines[1];
      if (!details.isEmpty()) {
         activity.addProperty("details", details);
      }

      if (!state.isEmpty()) {
         activity.addProperty("state", state);
      }

      if (c.rpcTimer) {
         JsonObject time = new JsonObject();
         time.addProperty("start", started);
         activity.add("timestamps", time);
      }

      JsonObject assets = new JsonObject();
      String large = image(c.rpcLargeImage);
      String small = image(c.rpcSmallImage);
      if (large == null && c.rpcLargeImage.equals("game") && !appId().equals("356875570916753438")) {
         large = "minecraft";
      }

      String hover = line(c.rpcLargeText);
      if (c.rpcZenith && c.rpcLargeImage.equals("game")) {
         large = LOGO;
         if (hover.isEmpty()) {
            hover = "Using Zenith mod";
         }
      } else if (c.rpcZenith && small == null) {
         small = LOGO;
         assets.addProperty("small_text", "Using Zenith mod");
      }

      if (large != null) {
         assets.addProperty("large_image", large);
         if (!hover.isEmpty()) {
            assets.addProperty("large_text", hover);
         }
      }

      if (small != null) {
         assets.addProperty("small_image", small);
      }

      if (assets.size() > 0) {
         activity.add("assets", assets);
      }

      JsonArray buttons = new JsonArray();
      if (c.rpcInvite) {
         button(buttons, "Zenith Discord", "https://discord.gg/YWFrpePsDZ");
      }

      button(buttons, c.rpcButton1, c.rpcUrl1);
      if (!c.rpcInvite) {
         button(buttons, c.rpcButton2, c.rpcUrl2);
      }

      if (!buttons.isEmpty()) {
         activity.add("buttons", buttons);
      }

      return activity;
   }

   private static String where() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return "In the menus";
      } else if (mc.hasSingleplayerServer()) {
         return "Singleplayer";
      } else {
         ServerData server = mc.getCurrentServer();
         if (server != null && Config.get().discordShowServer) {
            String ip = server.ip.toLowerCase(Locale.ROOT);
            return ip.contains("dragsim") ? "Playing on DragSim" : "Multiplayer";
         } else {
            return "Multiplayer";
         }
      }
   }

   private static synchronized void connect(String id) {
      if (link == null) {
         try {
            DiscordPresence.Link l = DiscordPresence.Link.open();
            if (l == null) {
               return;
            }

            JsonObject hello = new JsonObject();
            hello.addProperty("v", 1);
            hello.addProperty("client_id", id);
            l.write(0, hello.toString());
            l.read();
            link = l;
            lastState = "";
         } catch (Exception var3) {
            Zenith.LOG.debug("Discord isn't reachable", var3);
         }
      }
   }

   private static synchronized void send(DiscordPresence.Link l, JsonObject activity) {
      if (l == link) {
         try {
            JsonObject args = new JsonObject();
            args.addProperty("pid", ProcessHandle.current().pid());
            args.add("activity", activity);
            JsonObject msg = new JsonObject();
            msg.addProperty("cmd", "SET_ACTIVITY");
            msg.add("args", args);
            msg.addProperty("nonce", UUID.randomUUID().toString());
            l.write(1, msg.toString());
            if (l.read().contains("\"evt\":\"ERROR\"") && activity.has("name")) {
               JsonObject plain = activity.deepCopy();
               plain.remove("name");
               args.add("activity", plain);
               l.write(1, msg.toString());
               l.read();
            }
         } catch (Exception var5) {
            Zenith.LOG.debug("Lost Discord", var5);
            close();
         }
      }
   }

   public static synchronized void close() {
      if (link != null) {
         try {
            link.close();
         } catch (Exception var1) {
         }

         link = null;
      }
   }

   private interface Link extends Closeable {
      void writeBytes(byte[] var1) throws IOException;

      void readFully(byte[] var1) throws IOException;

      default void write(int op, String json) throws IOException {
         byte[] body = json.getBytes(StandardCharsets.UTF_8);
         ByteBuffer b = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
         b.putInt(op).putInt(body.length).put(body);
         this.writeBytes(b.array());
      }

      default String read() throws IOException {
         byte[] head = new byte[8];
         this.readFully(head);
         ByteBuffer h = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
         int op = h.getInt();
         int len = h.getInt();
         if (len >= 0 && len <= 1048576) {
            byte[] body = new byte[len];
            this.readFully(body);
            if (op == 2) {
               throw new IOException("Discord closed: " + new String(body, StandardCharsets.UTF_8));
            } else {
               return new String(body, StandardCharsets.UTF_8);
            }
         } else {
            throw new IOException("bad frame");
         }
      }

      static DiscordPresence.Link open() {
         boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

         for (int i = 0; i < 10; i++) {
            try {
               if (windows) {
                  final RandomAccessFile f = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
                  return new DiscordPresence.Link() {
                     @Override
                     public void writeBytes(byte[] b) throws IOException {
                        f.write(b);
                     }

                     @Override
                     public void readFully(byte[] b) throws IOException {
                        f.readFully(b);
                     }

                     @Override
                     public void close() throws IOException {
                        f.close();
                     }
                  };
               }

               for (Path dir : socketDirs()) {
                  Path p = dir.resolve("discord-ipc-" + i);
                  if (Files.exists(p)) {
                     final SocketChannel ch = SocketChannel.open(StandardProtocolFamily.UNIX);
                     ch.connect(UnixDomainSocketAddress.of(p));
                     return new DiscordPresence.Link() {
                        @Override
                        public void writeBytes(byte[] b) throws IOException {
                           ByteBuffer buf = ByteBuffer.wrap(b);

                           while (buf.hasRemaining()) {
                              ch.write(buf);
                           }
                        }

                        @Override
                        public void readFully(byte[] b) throws IOException {
                           ByteBuffer buf = ByteBuffer.wrap(b);

                           while (buf.hasRemaining()) {
                              if (ch.read(buf) < 0) {
                                 throw new IOException("closed");
                              }
                           }
                        }

                        @Override
                        public void close() throws IOException {
                           ch.close();
                        }
                     };
                  }
               }
            } catch (IOException var6) {
            }
         }

         return null;
      }

      private static List<Path> socketDirs() {
         List<Path> out = new ArrayList<>();

         for (String env : new String[]{"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
            String v = System.getenv(env);
            if (v != null && !v.isEmpty()) {
               out.add(Path.of(v));
            }
         }

         out.add(Path.of("/tmp"));
         List<Path> all = new ArrayList<>();

         for (Path d : out) {
            all.add(d);
            all.add(d.resolve("app/com.discordapp.Discord"));
            all.add(d.resolve("snap.discord"));
         }

         return all;
      }
   }
}
