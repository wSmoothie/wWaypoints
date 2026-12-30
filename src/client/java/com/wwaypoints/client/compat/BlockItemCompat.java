package com.wwaypoints.client.compat;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;

/** The item a block state shows as. 1.8.9 keeps variants (red wool, birch planks) in the state, not the block. */
public final class BlockItemCompat {
	private BlockItemCompat() {
	}

	public static Item item(BlockState state) {
		//? if ornithe {
		/*return state.legacyItem();
		*///?} else
		return state.getBlock().asItem();
	}
}
