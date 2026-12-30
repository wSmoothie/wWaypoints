package com.wwaypoints.legacy.world.level.biome;

import com.wwaypoints.client.mixin.BiomeManagerAccessor;

/**
 * 1.8.9 stand-in for Mojang's {@code BiomeManager}, only for the seed-derived value wWaypoints uses to tell worlds
 * apart. 1.8.9 clients know the real seed in singleplayer and 0 on servers.
 */
public final class BiomeManager implements BiomeManagerAccessor {
	private final long seed;

	public BiomeManager(long seed) {
		this.seed = seed;
	}

	@Override
	public long wwaypoints$biomeZoomSeed() {
		return seed;
	}
}
