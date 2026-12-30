package com.wwaypoints.legacy.client;

import com.mojang.authlib.GameProfile;
import com.wwaypoints.legacy.resources.ResourceLocation;
import net.minecraft.resource.Identifier;

/** 1.8.9 stand-in for Mojang's tab-list {@code PlayerInfo}: the profile, ping and skin of a listed player. */
public final class PlayerInfo {
	private final net.minecraft.client.network.PlayerInfo info;

	PlayerInfo(net.minecraft.client.network.PlayerInfo info) {
		this.info = info;
	}

	public static PlayerInfo of(net.minecraft.client.network.PlayerInfo info) {
		return info == null ? null : new PlayerInfo(info);
	}

	/** A listing built from a profile, like Mojang's constructor. */
	public PlayerInfo(GameProfile profile, boolean ignoredSecureChat) {
		this(new net.minecraft.client.network.PlayerInfo(profile));
	}

	public GameProfile getProfile() {
		return info.getProfile();
	}

	public int getLatency() {
		return info.getPing();
	}

	/** The name the tab list shows, when the server set one. */
	public com.wwaypoints.legacy.network.chat.Component getTabListDisplayName() {
		net.minecraft.text.Text name = info.getDisplayName();
		return name == null ? null : LegacyText.fromLegacy(name);
	}

	public ResourceLocation getSkinLocation() {
		Identifier id = info.getSkinTexture();
		return id == null ? null : ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath());
	}
}
