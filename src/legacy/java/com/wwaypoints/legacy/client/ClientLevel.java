package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.world.level.Level;
import net.minecraft.client.world.ClientWorld;

/** 1.8.9 stand-in for Mojang's {@code ClientLevel}. */
public final class ClientLevel extends Level {
	ClientLevel(ClientWorld world) {
		super(world);
	}

	@Override
	public ClientWorld unwrap() {
		return (ClientWorld) world;
	}
}
