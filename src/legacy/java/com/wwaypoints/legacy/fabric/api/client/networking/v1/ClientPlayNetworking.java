package com.wwaypoints.legacy.fabric.api.client.networking.v1;

import com.wwaypoints.legacy.client.ClientPacketListener;
import com.wwaypoints.legacy.client.Minecraft;
import com.wwaypoints.legacy.resources.ResourceLocation;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.c2s.play.CustomPayloadC2SPacket;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stand-in for Fabric API's (pre-1.20.5) client networking on Ornithe: plugin-channel receivers. The 1.8.9
 * custom-payload mixin hands matching packets here, and the channels are announced to the server with REGISTER on join.
 */
public final class ClientPlayNetworking {
	private static final Map<String, PlayChannelHandler> RECEIVERS = new ConcurrentHashMap<>();

	private ClientPlayNetworking() {
	}

	public static boolean registerGlobalReceiver(ResourceLocation channel, PlayChannelHandler handler) {
		return RECEIVERS.putIfAbsent(channel.toString(), handler) == null;
	}

	/** True when the packet was for one of these channels (and has been handled). */
	public static boolean receive(String channel, PacketByteBuf data) {
		PlayChannelHandler handler = RECEIVERS.get(channel);
		if (handler == null) return false;
		Minecraft client = Minecraft.getInstance();
		handler.receive(client, client.getConnection(), data, null);
		return true;
	}

	/** Tells the server which channels this client listens on (Bukkit and BungeeCord look for this). */
	static void sendRegistrations(ClientPacketListener connection) {
		if (RECEIVERS.isEmpty()) return;
		byte[] names = String.join("\0", RECEIVERS.keySet()).getBytes(StandardCharsets.UTF_8);
		PacketByteBuf buffer = new PacketByteBuf(Unpooled.buffer());
		buffer.writeBytes(names);
		connection.unwrap().sendPacket(new CustomPayloadC2SPacket("REGISTER", buffer));
	}

	@FunctionalInterface
	public interface PlayChannelHandler {
		void receive(Minecraft client, ClientPacketListener handler, PacketByteBuf buffer, Object responseSender);
	}
}
