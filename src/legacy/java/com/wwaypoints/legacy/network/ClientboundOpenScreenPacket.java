package com.wwaypoints.legacy.network;

/**
 * Placeholder for Mojang's open-screen packet on 1.8.9, so Hoplite code that names it compiles. Hoplite only runs on
 * newer versions, and nothing creates one here.
 */
public final class ClientboundOpenScreenPacket {
	private ClientboundOpenScreenPacket() {
	}

	public int getContainerId() {
		return -1;
	}
}
