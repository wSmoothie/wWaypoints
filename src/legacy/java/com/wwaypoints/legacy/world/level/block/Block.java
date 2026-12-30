package com.wwaypoints.legacy.world.level.block;

import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.world.item.Item;
import com.wwaypoints.legacy.world.level.block.state.BlockState;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1.8.9 stand-in for Mojang's {@code Block}, wrapping the game's block. The wrapper's class follows the block's kind
 * (a door is a {@link DoorBlock}, glass a {@link HalfTransparentBlock}, ...) so the shared code's {@code instanceof}
 * checks work.
 */
public class Block {
	private static final Map<net.minecraft.block.Block, Block> WRAPPED = new ConcurrentHashMap<>();

	private final net.minecraft.block.Block block;

	protected Block(net.minecraft.block.Block block) {
		this.block = block;
	}

	public static Block of(net.minecraft.block.Block block) {
		return WRAPPED.computeIfAbsent(block, Block::wrap);
	}

	private static Block wrap(net.minecraft.block.Block block) {
		if (block instanceof net.minecraft.block.StainedGlassBlock) return new StainedGlassBlock(block);
		if (block instanceof net.minecraft.block.SlimeBlock) return new SlimeBlock(block);
		if (block instanceof net.minecraft.block.TransparentBlock) return new HalfTransparentBlock(block);
		if (block instanceof net.minecraft.block.StainedGlassPaneBlock) return new StainedGlassPaneBlock(block);
		if (block instanceof net.minecraft.block.PlantBlock) return new BushBlock(block);
		if (block instanceof net.minecraft.block.DoorBlock) return new DoorBlock(block);
		if (block instanceof net.minecraft.block.TrapdoorBlock) return new TrapDoorBlock(block);
		if (block instanceof net.minecraft.block.FenceGateBlock) return new FenceGateBlock(block);
		if (block instanceof net.minecraft.block.ButtonBlock) return new ButtonBlock(block);
		if (block instanceof net.minecraft.block.LeverBlock) return new LeverBlock(block);
		if (block instanceof net.minecraft.block.NoteBlock) return new NoteBlock(block);
		if (block instanceof net.minecraft.block.RepeaterBlock) return new RepeaterBlock(block);
		if (block instanceof net.minecraft.block.ComparatorBlock) return new ComparatorBlock(block);
		if (block instanceof net.minecraft.block.EnderChestBlock) return new EnderChestBlock(block);
		if (block instanceof net.minecraft.block.SlabBlock) return new SlabBlock(block);
		if (block instanceof net.minecraft.block.AbstractPressurePlateBlock) return new BasePressurePlateBlock(block);
		if (block instanceof net.minecraft.block.SnowLayerBlock) return new SnowLayerBlock(block);
		return new Block(block);
	}

	public net.minecraft.block.Block unwrap() {
		return block;
	}

	/**
	 * The block's item, like Mojang's. 1.8.9 only maps blocks that have a block item; beds, doors, cake, signs, cauldrons,
	 * sugar cane and the like name theirs through the pick-block hook instead, which most of them answer without looking at
	 * the world.
	 */
	public Item asItem() {
		net.minecraft.item.Item item = net.minecraft.item.Item.byBlock(block);
		if (item == null) {
			try {
				net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
				if (minecraft != null && minecraft.world != null) item = block.getPickItem(minecraft.world, net.minecraft.util.math.BlockPos.ORIGIN);
			} catch (RuntimeException ignored) {
				// a block that needs its own block entity to answer (flower pot, skull) keeps no item
			}
		}
		return Item.of(item);
	}

	public BlockState defaultBlockState() {
		return BlockState.of(block.defaultState(), null, null);
	}

	public Component getName() {
		return Component.literal(block.getName());
	}

	public String getDescriptionId() {
		return block.getTranslationKey();
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Block that && that.block == block;
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(block);
	}
}
