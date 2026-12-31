package com.wwaypoints.legacy.texture;

import com.wwaypoints.legacy.resources.ResourceLocation;
import net.minecraft.resource.Identifier;

/** 1.8.9 stand-in for Mojang's {@code TextureManager}: registering, binding and releasing textures by id. */
public final class TextureManager {
	private final net.minecraft.client.render.texture.TextureManager manager;

	public TextureManager(net.minecraft.client.render.texture.TextureManager manager) {
		this.manager = manager;
	}

	private static Identifier legacy(ResourceLocation id) {
		return new Identifier(id.getNamespace(), id.getPath());
	}

	public void register(ResourceLocation id, DynamicTexture texture) {
		manager.register(legacy(id), texture.unwrap());
	}

	public void release(ResourceLocation id) {
		Identifier location = legacy(id);
		manager.close(location);
		((com.wwaypoints.legacy.mixin.TextureManagerAccessor) manager).wwaypoints$textures().remove(location);
	}

	public void bindForSetup(ResourceLocation id) {
		manager.bind(legacy(id));
	}

	public void bind(ResourceLocation id) {
		manager.bind(legacy(id));
	}

	public net.minecraft.client.render.texture.TextureManager unwrap() {
		return manager;
	}
}
