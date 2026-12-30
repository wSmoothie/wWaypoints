package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.resources.ResourceLocation;
import net.minecraft.resource.Identifier;

import java.io.IOException;
import java.util.Optional;

/** 1.8.9 stand-in for Mojang's {@code ResourceManager}: whether a resource exists in the loaded packs. */
public final class ResourceManager {
	private final net.minecraft.client.resource.manager.ResourceManager manager;

	ResourceManager(net.minecraft.client.resource.manager.ResourceManager manager) {
		this.manager = manager;
	}

	public Optional<net.minecraft.client.resource.Resource> getResource(ResourceLocation id) {
		try {
			return Optional.ofNullable(manager.getResource(new Identifier(id.getNamespace(), id.getPath())));
		} catch (IOException e) {
			return Optional.empty();
		}
	}
}
