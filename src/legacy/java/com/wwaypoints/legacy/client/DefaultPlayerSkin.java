package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.resources.ResourceLocation;
import net.minecraft.client.resource.skin.DefaultSkinUtils;
import net.minecraft.resource.Identifier;

import java.util.UUID;

/** 1.8.9 stand-in for Mojang's {@code DefaultPlayerSkin}: Steve or Alex, by UUID like the game picks. */
public final class DefaultPlayerSkin {
	private DefaultPlayerSkin() {
	}

	public static ResourceLocation getDefaultSkin(UUID uuid) {
		Identifier id = uuid == null ? DefaultSkinUtils.getDefaultSkin() : DefaultSkinUtils.getDefaultSkin(uuid);
		return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath());
	}

	public static ResourceLocation get(UUID uuid) {
		return getDefaultSkin(uuid);
	}

	public static ResourceLocation getDefaultSkin() {
		return getDefaultSkin(null);
	}
}
