package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ChatComponentAccess;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Join;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessage.Line;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class ChatStack extends Feature {
   private static final Pattern COOLDOWN_SECONDS = Pattern.compile("[\\d.]+s");
   private final BoolSetting every = this.add(new BoolSetting("every", "Stack any repeat", "Stack repeated messages and ability notices.", true));
   private final BoolSetting hideAbility = this.add(
      new BoolSetting("hideAbility", "Hide ability messages", "Hide cooldown and \"found nothing\" messages instead of stacking them.", false)
   );
   private static final int MAX_SECONDS = 60;
   private final IntSetting window = this.add(
      new IntSetting("window", "Stacking window", "Maximum time between matching messages, even if other chat appears between them.", 10, 1, MAX_SECONDS, " s")
   );
   // One candidate per normalized message, ordered by arrival. Never retain more
   // candidates than the chat history, even when there are no repeats at all.
   private final LinkedHashMap<String, Stack> stacks = new LinkedHashMap<>();
   private GuiMessage indexedHead;
   private int joinedAt;

   public ChatStack() {
      super("chatStack", "Stack Messages", "Recent repeats become one line with a count.", Category.CHAT, true);
   }

   @Override
   public void init() {
      ClientPlayConnectionEvents.JOIN.register((Join)(handler, sender, client) -> {
         this.joinedAt = client.gui.getGuiTicks();
         reset();
      });
      ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
      Chat.after(this::stack);
   }

   private void reset() {
      indexedHead = null;
      stacks.clear();
   }

   // Index server lines that actually reached Minecraft, including lines added outside
   // Chat.after. A replacement is recorded immediately with its original key and count.
   private void index(List<GuiMessage> messages, int oldest) {
      if (messages.isEmpty()) {
         reset();
         return;
      }
      int added = 0;
      while (added < messages.size()) {
         GuiMessage m = messages.get(added);
         if (m == indexedHead || m.addedTime() < oldest) break;
         added++;
      }
      if (added == messages.size()) stacks.clear();
      while (added > 0) {
         GuiMessage m = messages.get(--added);
         if (m.source() == GuiMessageSource.SYSTEM_SERVER) {
            stacks.putLast(key(Text.plain(m.content())), new Stack(m, 1));
         }
      }
      indexedHead = messages.getFirst();
      while (!stacks.isEmpty() && (stacks.size() > messages.size() || stacks.firstEntry().getValue().message.addedTime() < oldest)) {
         stacks.pollFirstEntry();
      }
   }

   private boolean stack(Chat.Line line) {
      String text = line.text();
      if (!enabled() || text.length() < 3) return false;
      boolean ability = isAbility(text);
      if (ability && hideAbility.on()) return true;
      if (!ability && (!every.on() || !hasLetterOrDigit(text))) return false;

      Gui gui = Minecraft.getInstance().gui;
      ChatComponent chat = gui.getChat();
      ChatComponentAccess access = (ChatComponentAccess)chat;
      List<GuiMessage> messages = access.zenith$messages();
      int now = gui.getGuiTicks();
      index(messages, Math.max(joinedAt, now - MAX_SECONDS * 20));
      String key = key(text);
      Stack existing = stacks.remove(key);
      if (existing == null || existing.message.addedTime() < now - window.get() * 20) return false;

      // Only hits need a position. Check identity in case chat was cleared or trimmed.
      int i = 0;
      while (i < messages.size() && messages.get(i) != existing.message) i++;
      if (i == messages.size()) return false;
      int count = existing.count + 1;
      String suffix = " (x" + count + ")";
      MutableComponent replacement = Component.empty().append(line.component()).append(Component.literal(suffix).withStyle(ChatFormatting.GRAY));
      messages.remove(i);
      forget(access, chat, existing.message);
      GuiMessage head = messages.isEmpty() ? null : messages.getFirst();
      chat.addServerSystemMessage(replacement);
      indexedHead = messages.isEmpty() ? null : messages.getFirst();
      if (indexedHead != null && indexedHead != head && indexedHead.source() == GuiMessageSource.SYSTEM_SERVER
            && Text.plain(indexedHead.content()).endsWith(suffix)) {
         stacks.putLast(key, new Stack(indexedHead, count));
      }
      return true;
   }

   private static boolean hasLetterOrDigit(String text) {
      for (int i = 0; i < text.length(); i++) if (Character.isLetterOrDigit(text.charAt(i))) return true;
      return false;
   }

   private static void forget(ChatComponentAccess access, ChatComponent chat, GuiMessage message) {
      List<Line> lines = access.zenith$lines();
      int from = 0;

      while (from < lines.size() && lines.get(from).parent() != message && lines.get(from).addedTime() >= message.addedTime()) {
         from++;
      }

      int to = from;

      while (to < lines.size() && lines.get(to).parent() == message) {
         to++;
      }

      if (from < access.zenith$scroll()) {
         chat.scrollChat(from - to);
      }

      lines.subList(from, to).clear();
   }

   private static boolean isAbility(String text) {
      return text.startsWith("This ability is on cooldown") || text.equals("Salvation found nothing in its path.");
   }

   private static String key(String text) {
      return isAbility(text) ? COOLDOWN_SECONDS.matcher(text).replaceAll("") : text;
   }

   private record Stack(GuiMessage message, int count) {
   }
}
