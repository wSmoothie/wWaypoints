package com.wwaypoints.legacy.client;

import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;

/** 1.8.9 stand-in for Mojang's {@code LocalPlayer}, over 1.8.9's client player. */
public final class LocalPlayer extends Player {
	public final ClientPacketListener connection;

	LocalPlayer(LocalClientPlayerEntity player) {
		super(player);
		this.connection = new ClientPacketListener(player.networkHandler, player);
	}

	@Override
	public LocalClientPlayerEntity unwrap() {
		return (LocalClientPlayerEntity) player;
	}
}
