package com.wwaypoints.legacy.world.level.block.state.properties;


import java.util.function.Function;

/**
 * 1.8.9 stand-in for Mojang's block-state {@code Property}: the few wWaypoints reads, each with how to read it from a
 * 1.8.9 state.
 */
public final class Property<T> {
	public static final Property<Integer> LAYERS = new Property<>("layers", 1, state -> {
		if (state.getBlock() instanceof net.minecraft.block.SnowLayerBlock) return state.get(net.minecraft.block.SnowLayerBlock.LAYERS);
		return null;
	});

	/** Buttons face out of the block they're on; levers name the side ("up_x") they stand on. */
	public static final Property<AttachFace> FACE = new Property<>("face", AttachFace.WALL, state -> {
		net.minecraft.block.Block block = state.getBlock();
		if (block instanceof net.minecraft.block.ButtonBlock) {
			net.minecraft.util.math.Direction facing = state.get(net.minecraft.block.ButtonBlock.FACING);
			return facing == net.minecraft.util.math.Direction.UP ? AttachFace.FLOOR
				: facing == net.minecraft.util.math.Direction.DOWN ? AttachFace.CEILING : AttachFace.WALL;
		}
		if (block instanceof net.minecraft.block.LeverBlock) {
			net.minecraft.block.LeverBlock.Facing facing = state.get(net.minecraft.block.LeverBlock.FACING);
			if (facing == net.minecraft.block.LeverBlock.Facing.UP_X || facing == net.minecraft.block.LeverBlock.Facing.UP_Z) return AttachFace.FLOOR;
			if (facing == net.minecraft.block.LeverBlock.Facing.DOWN_X || facing == net.minecraft.block.LeverBlock.Facing.DOWN_Z) return AttachFace.CEILING;
			return AttachFace.WALL;
		}
		return null;
	});

	/** No waterlogging before 1.13. */
	public static final Property<Boolean> WATERLOGGED = new Property<>("waterlogged", false, state -> false);

	private final String name;
	private final T fallback;
	private final Function<net.minecraft.block.state.BlockState, T> reader;

	private Property(String name, T fallback, Function<net.minecraft.block.state.BlockState, T> reader) {
		this.name = name;
		this.fallback = fallback;
		this.reader = reader;
	}

	public String getName() {
		return name;
	}

	/** The value in a 1.8.9 state, or a neutral default when that state has no such property. */
	public T read(net.minecraft.block.state.BlockState state) {
		try {
			T value = reader.apply(state);
			return value != null ? value : fallback;
		} catch (IllegalArgumentException e) {
			return fallback;
		}
	}
}
