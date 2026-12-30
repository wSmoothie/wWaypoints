package com.wwaypoints.legacy.world.level;

import com.wwaypoints.legacy.world.phys.Vec3;

/** 1.8.9 stand-in for Mojang's {@code ClipContext}: a ray and what it should stop at. */
public final class ClipContext {
	public enum Block {
		COLLIDER,
		OUTLINE,
		VISUAL,
		FALLDAMAGE_RESETTING
	}

	public enum Fluid {
		NONE,
		SOURCE_ONLY,
		ANY,
		WATER
	}

	private final Vec3 from;
	private final Vec3 to;
	private final Block block;
	private final Fluid fluid;

	public ClipContext(Vec3 from, Vec3 to, Block block, Fluid fluid, Object entity) {
		this.from = from;
		this.to = to;
		this.block = block;
		this.fluid = fluid;
	}

	public Vec3 getFrom() {
		return from;
	}

	public Vec3 getTo() {
		return to;
	}

	public Block block() {
		return block;
	}

	public Fluid fluid() {
		return fluid;
	}
}
