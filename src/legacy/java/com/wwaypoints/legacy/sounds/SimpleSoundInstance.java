package com.wwaypoints.legacy.sounds;

import net.minecraft.resource.Identifier;

/** 1.8.9 stand-in for Mojang's {@code SimpleSoundInstance}: UI sounds. */
public final class SimpleSoundInstance {
	private final net.minecraft.client.sound.instance.SimpleSoundInstance sound;

	private SimpleSoundInstance(net.minecraft.client.sound.instance.SimpleSoundInstance sound) {
		this.sound = sound;
	}

	public static SimpleSoundInstance forUI(SoundEvent event, float pitch) {
		return new SimpleSoundInstance(net.minecraft.client.sound.instance.SimpleSoundInstance.of(new Identifier(event.name()), pitch));
	}

	public static SimpleSoundInstance forUI(SoundEvent event, float pitch, float volume) {
		return forUI(event, pitch);
	}

	public net.minecraft.client.sound.instance.SimpleSoundInstance unwrap() {
		return sound;
	}
}
