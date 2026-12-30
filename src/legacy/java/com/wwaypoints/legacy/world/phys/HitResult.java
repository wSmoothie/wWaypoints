package com.wwaypoints.legacy.world.phys;

/** 1.8.9 stand-in for Mojang's {@code HitResult}: what the crosshair points at. */
public class HitResult {
	public enum Type {
		MISS,
		BLOCK,
		ENTITY
	}

	protected final Vec3 location;
	private final Type type;

	protected HitResult(Vec3 location, Type type) {
		this.location = location;
		this.type = type;
	}

	public Type getType() {
		return type;
	}

	public Vec3 getLocation() {
		return location;
	}

	/** Converts 1.8.9's crosshair target. */
	public static HitResult of(net.minecraft.world.HitResult hit) {
		if (hit == null) return null;
		Vec3 location = hit.facePos == null ? Vec3.ZERO : Vec3.of(hit.facePos);
		return switch (hit.type) {
			case BLOCK -> {
				net.minecraft.util.math.BlockPos pos = hit.getPos();
				yield new BlockHitResult(location, LegacyDirections.of(hit.face),
					new com.wwaypoints.legacy.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()), false);
			}
			case ENTITY -> new HitResult(location, Type.ENTITY);
			default -> new HitResult(location, Type.MISS);
		};
	}
}
