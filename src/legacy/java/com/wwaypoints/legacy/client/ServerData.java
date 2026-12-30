package com.wwaypoints.legacy.client;

import net.minecraft.client.options.ServerListEntry;

/** 1.8.9 stand-in for Mojang's {@code ServerData}: the server the player joined. */
public final class ServerData {
	public final String name;
	public final String ip;
	public com.wwaypoints.legacy.network.chat.Component motd;
	private final boolean lan;

	public ServerData(String name, String ip, boolean lan) {
		this.name = name;
		this.ip = ip;
		this.lan = lan;
	}

	/** 1.8.9's LAN browser marks its entries local and passes the world's advertisement as the name, like Mojang's. */
	static ServerData of(ServerListEntry entry) {
		if (entry == null) return null;
		ServerData data = new ServerData(entry.name, entry.ip, entry.isLocal());
		if (entry.motd != null && !entry.motd.isEmpty()) data.motd = com.wwaypoints.legacy.network.chat.Component.literal(entry.motd);
		return data;
	}

	/** A server joined by address, written the way the server list writes it so both use the same waypoints. */
	public static ServerData direct(String address, int port) {
		String ip = port == 25565 ? address : address + ":" + port;
		return new ServerData(ip, ip, false);
	}

	public boolean isLan() {
		return lan;
	}
}
