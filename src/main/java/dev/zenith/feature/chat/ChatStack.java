package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ChatComponentAccess;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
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
   private final IntSetting window = this.add(
      new IntSetting("window", "Stacking window", "Maximum time between matching messages, even if other chat appears between them.", 10, 1, 60, " s")
   );
   private final Map<GuiMessage, ChatStack.Stack> stacks = new IdentityHashMap<>();
   private int joinedAt;

   public ChatStack() {
      super("chatStack", "Stack Messages", "Recent repeats become one line with a count.", Category.CHAT, true);
   }

   @Override
   public void init() {
      ClientPlayConnectionEvents.JOIN.register((Join)(handler, sender, client) -> {
         this.joinedAt = client.gui.getGuiTicks();
         this.stacks.clear();
      });
      Chat.after(this::stack);
   }

   private boolean stack(Chat.Line line) {
      String text = line.text();
      if (this.enabled() && text.length() >= 3) {
         boolean ability = isAbility(text);
         if (ability && this.hideAbility.on()) {
            return true;
         } else if (ability || this.every.on() && !text.chars().noneMatch(Character::isLetterOrDigit)) {
            String key = key(text);
            Gui gui = Minecraft.getInstance().gui;
            ChatComponent chat = gui.getChat();
            ChatComponentAccess access = (ChatComponentAccess)chat;
            List<GuiMessage> messages = access.zenith$messages();
            int oldest = Math.max(this.joinedAt, gui.getGuiTicks() - this.window.get() * 20);

            for (int i = 0; i < messages.size(); i++) {
               GuiMessage previous = messages.get(i);
               if (previous.addedTime() < oldest) {
                  break;
               }

               if (previous.source() == GuiMessageSource.SYSTEM_SERVER) {
                  ChatStack.Stack existing = this.stacks.computeIfAbsent(previous, m -> new ChatStack.Stack(key(Text.plain(m.content())), 1));
                  if (key.equals(existing.key())) {
                     int count = existing.count() + 1;
                     String suffix = " (x" + count + ")";
                     MutableComponent replacement = Component.empty().append(line.component()).append(Component.literal(suffix).withStyle(ChatFormatting.GRAY));
                     messages.remove(i);
                     forget(access, chat, previous);
                     GuiMessage head = messages.isEmpty() ? null : messages.getFirst();
                     chat.addServerSystemMessage(replacement);
                     this.stacks.remove(previous);
                     this.stacks.keySet().removeIf(m -> m.addedTime() < oldest);
                     if (!messages.isEmpty()) {
                        GuiMessage added = messages.getFirst();
                        if (added != head && added.source() == GuiMessageSource.SYSTEM_SERVER && Text.plain(added.content()).endsWith(suffix)) {
                           this.stacks.put(added, new ChatStack.Stack(key, count));
                        }
                     }

                     return true;
                  }
               }
            }

            return false;
         } else {
            return false;
         }
      } else {
         return false;
      }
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

   private record Stack(String key, int count) {
   }
}
