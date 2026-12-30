package com.wwaypoints.legacy.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.wwaypoints.legacy.resources.ResourceLocation;
import net.minecraft.resource.Identifier;

import java.util.Map;

/** 1.8.9 stand-in for Mojang's {@code SkinManager}: a profile's skin texture, downloaded by 1.8.9's skin manager. */
public final class SkinManager {
	private final net.minecraft.client.resource.skin.SkinManager skins;

	SkinManager(net.minecraft.client.resource.skin.SkinManager skins) {
		this.skins = skins;
	}

	/** The profile's skin when its textures are known (registering the download), else its default skin. */
	public ResourceLocation getInsecureSkinLocation(GameProfile profile) {
		Map<MinecraftProfileTexture.Type, MinecraftProfileTexture> textures = skins.getTextures(profile);
		MinecraftProfileTexture skin = textures == null ? null : textures.get(MinecraftProfileTexture.Type.SKIN);
		if (skin == null) return DefaultPlayerSkin.getDefaultSkin(profile.getId());
		Identifier id = skins.register(skin, MinecraftProfileTexture.Type.SKIN);
		return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), id.getPath());
	}
}
