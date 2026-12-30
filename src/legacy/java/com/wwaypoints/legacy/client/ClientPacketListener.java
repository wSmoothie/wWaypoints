package com.wwaypoints.legacy.client;

import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** 1.8.9 stand-in for Mojang's {@code ClientPacketListener}: commands and the tab list. */
public final class ClientPacketListener {
	private final ClientPlayNetworkHandler handler;
	private final LocalClientPlayerEntity player;

	ClientPacketListener(ClientPlayNetworkHandler handler, LocalClientPlayerEntity player) {
		this.handler = handler;
		this.player = player;
	}

	public Connection getConnection() {
		return handler.getConnection() == null ? null : new Connection(handler.getConnection());
	}

	/** Mojang's {@code Connection}: where the client is connected to. */
	public static final class Connection {
		private final net.minecraft.network.Connection connection;

		Connection(net.minecraft.network.Connection connection) {
			this.connection = connection;
		}

		public java.net.SocketAddress getRemoteAddress() {
			return connection.getAddress();
		}
	}

	public ClientPlayNetworkHandler unwrap() {
		return handler;
	}

	/** One per connection, like Mojang's; a respawn makes a new player and wrapper but keeps the connection. */
	@Override
	public boolean equals(Object other) {
		return other instanceof ClientPacketListener listener && listener.handler == handler;
	}

	@Override
	public int hashCode() {
		return System.identityHashCode(handler);
	}

	/** Sends a command, given without its slash, as 1.8.9 does: as a chat message starting with one. */
	public void sendCommand(String command) {
		player.sendChat("/" + command);
	}

	public void sendChat(String message) {
		player.sendChat(message);
	}

	public Collection<PlayerInfo> getOnlinePlayers() {
		List<PlayerInfo> entries = new ArrayList<>();
		for (net.minecraft.client.network.PlayerInfo info : handler.getOnlinePlayers()) entries.add(new PlayerInfo(info));
		return entries;
	}

	public PlayerInfo getPlayerInfo(UUID id) {
		net.minecraft.client.network.PlayerInfo info = handler.getOnlinePlayer(id);
		return info == null ? null : new PlayerInfo(info);
	}

	public PlayerInfo getPlayerInfo(String name) {
		net.minecraft.client.network.PlayerInfo info = handler.getOnlinePlayer(name);
		return info == null ? null : new PlayerInfo(info);
	}

}
