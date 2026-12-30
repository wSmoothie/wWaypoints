package com.wwaypoints.legacy.world.level.material;

/** 1.8.9 stand-in for Mojang's {@code FluidState}: which liquid, if any, a block is. */
public record FluidState(Fluid type) {
	public static final FluidState EMPTY = new FluidState(Fluid.EMPTY);

	public static FluidState of(net.minecraft.block.Block block) {
		if (block == net.minecraft.block.Blocks.WATER) return new FluidState(Fluid.WATER);
		if (block == net.minecraft.block.Blocks.FLOWING_WATER) return new FluidState(Fluid.FLOWING_WATER);
		if (block == net.minecraft.block.Blocks.LAVA) return new FluidState(Fluid.LAVA);
		if (block == net.minecraft.block.Blocks.FLOWING_LAVA) return new FluidState(Fluid.FLOWING_LAVA);
		return EMPTY;
	}

	public boolean isEmpty() {
		return type == Fluid.EMPTY;
	}

	public Fluid getType() {
		return type;
	}

	public boolean is(Fluid fluid) {
		return type == fluid;
	}

	public boolean isSource() {
		return type == Fluid.WATER || type == Fluid.LAVA;
	}
}
