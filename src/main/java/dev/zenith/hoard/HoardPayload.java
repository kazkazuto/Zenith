package dev.zenith.hoard;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.nio.charset.StandardCharsets;

record HoardPayload(byte[] bytes) implements CustomPacketPayload
{
	static final int LARGEST = 1 << 20;
	static final Type<HoardPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("dragsim", "hoard"));
	static final StreamCodec<FriendlyByteBuf, HoardPayload> CODEC = StreamCodec.of((buffer, payload) -> buffer.writeBytes(payload.bytes), buffer -> {
		byte[] bytes = new byte[buffer.readableBytes()];
		buffer.readBytes(bytes);
		return new HoardPayload(bytes);
	});

	static HoardPayload of(JsonObject message)
	{
		return new HoardPayload(message.toString().getBytes(StandardCharsets.UTF_8));
	}

	JsonObject json()
	{
		return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
	}

	@Override
	public Type<HoardPayload> type()
	{
		return TYPE;
	}
}
