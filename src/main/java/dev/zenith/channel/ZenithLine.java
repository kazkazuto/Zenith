package dev.zenith.channel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public record ZenithLine(String type, JsonObject data) {
   private static final String PREFIX = "[Zenith] ";
   private static final Pattern DATA = Pattern.compile("^\\[Zenith] \\w+ [{\\[]");

   public static boolean marked(String text) {
      return DATA.matcher(text).find();
   }

   public static ZenithLine parse(String text) {
      if (!marked(text)) {
         return null;
      } else {
         int split = text.indexOf(32, "[Zenith] ".length());
         if (split < 0) {
            return null;
         } else {
            try {
               JsonElement json = JsonParser.parseString(text.substring(split + 1));
               return json.isJsonObject() ? new ZenithLine(text.substring("[Zenith] ".length(), split), json.getAsJsonObject()) : null;
            } catch (RuntimeException var3) {
               return null;
            }
         }
      }
   }

   public String text(String key) {
      JsonElement value = this.data.get(key);
      return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
   }

   public double number(String key) {
      JsonElement value = this.data.get(key);

      try {
         return value != null && value.isJsonPrimitive() ? value.getAsDouble() : 0.0;
      } catch (NumberFormatException var4) {
         return 0.0;
      }
   }

   public int count(String key) {
      return (int)this.number(key);
   }

   public boolean flag(String key) {
      JsonElement value = this.data.get(key);
      return value != null && value.isJsonPrimitive() && value.getAsBoolean();
   }

   public Map<String, Integer> counts(String key) {
      Map<String, Integer> out = new LinkedHashMap<>();
      if (this.data.get(key) instanceof JsonObject amounts) {
         for (String id : amounts.keySet()) {
            out.put(id, new ZenithLine(this.type, amounts).count(id));
         }
      }

      return out;
   }
}
