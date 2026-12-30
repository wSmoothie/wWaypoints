package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.world.level.storage.LevelResource;

import java.nio.file.Path;

/** 1.8.9 stand-in for Mojang's {@code IntegratedServer}: the singleplayer world's name, folder and LAN state. */
public final class IntegratedServer {
	private final net.minecraft.server.integrated.IntegratedServer server;

	IntegratedServer(net.minecraft.server.integrated.IntegratedServer server) {
		this.server = server;
	}

	public WorldData getWorldData() {
		net.minecraft.server.world.ServerWorld overworld = server.getWorld(0);
		return overworld == null ? null : new WorldData(overworld.getData().getName());
	}

	/** The world's save folder ({@link LevelResource#ROOT} is the only resource wWaypoints asks for). */
	public Path getWorldPath(LevelResource resource) {
		net.minecraft.server.world.ServerWorld overworld = server.getWorld(0);
		Path root = overworld != null ? overworld.getStorage().getDirectory().toPath()
			: net.minecraft.client.Minecraft.getInstance().gameDir.toPath().resolve("saves").resolve(server.getWorldSaveName());
		return resource.path().isEmpty() ? root : root.resolve(resource.path());
	}

	/** Empty, so callers use {@link #getWorldPath}; 1.8.9 resolves it from the world's storage without a shared cache. */
	public java.util.Optional<Path> getWorldScreenshotFile() {
		return java.util.Optional.empty();
	}

	public boolean isPublished() {
		return server.isPublished();
	}

	/** Mojang's {@code WorldData}: the level name. */
	public record WorldData(String levelName) {
		public String getLevelName() {
			return levelName;
		}
	}
}
