package com.wwaypoints.legacy.world.level.storage;

/** 1.8.9 stand-in for Mojang's {@code LevelResource}: a path inside a world's save folder. */
public record LevelResource(String path) {
	public static final LevelResource ROOT = new LevelResource("");
	public static final LevelResource LEVEL_DATA_FILE = new LevelResource("level.dat");
}
