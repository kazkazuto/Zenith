package dev.zenith.hoard;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.Identifier;

record HoardPayload(byte[] bytes) implements CustomPacketPayload {
   static final int LARGEST = 1048576;
   static final Type<HoardPayload> TYPE = new Type(Identifier.fromNamespaceAndPath("dragsim", "hoard"));
   static final StreamCodec<FriendlyByteBuf, HoardPayload> CODEC = StreamCodec.of((buffer, payload) -> buffer.writeBytes(payload.bytes), buffer -> {
      byte[] bytes = new byte[buffer.readableBytes()];
      buffer.readBytes(bytes);
      return new HoardPayload(bytes);
   });

   static HoardPayload of(JsonObject message) {
      return new HoardPayload(message.toString().getBytes(StandardCharsets.UTF_8));
   }

   JsonObject json() {
      return JsonParser.parseString(new String(this.bytes, StandardCharsets.UTF_8)).getAsJsonObject();
   }

   public Type<HoardPayload> type() {
      return TYPE;
   }
}
