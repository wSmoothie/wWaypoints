package com.wwaypoints.legacy.client;

import net.minecraft.client.sound.instance.SimpleSoundInstance;
import net.minecraft.resource.Identifier;

/** Sounds the shared GUI code plays, through 1.8.9's sound manager. */
public final class LegacySounds {
	private LegacySounds() {
	}

	public static void playClick() {
		net.minecraft.client.Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.of(new Identifier("gui.button.press"), 1.0F));
	}
}
