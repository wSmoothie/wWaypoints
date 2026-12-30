package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.sounds.SimpleSoundInstance;

/** 1.8.9 stand-in for Mojang's {@code SoundManager}. */
public final class SoundManager {
	SoundManager() {
	}

	public void play(SimpleSoundInstance sound) {
		net.minecraft.client.Minecraft.getInstance().getSoundManager().play(sound.unwrap());
	}
}
