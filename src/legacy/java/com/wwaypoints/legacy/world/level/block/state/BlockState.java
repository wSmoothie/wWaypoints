package com.wwaypoints.legacy.world.level.block.state;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.wwaypoints.legacy.core.BlockPos;
import com.wwaypoints.legacy.tags.TagKey;
import com.wwaypoints.legacy.world.level.Level;
import com.wwaypoints.legacy.world.level.block.Block;
import com.wwaypoints.legacy.world.level.block.state.properties.Property;
import com.wwaypoints.legacy.world.level.material.FluidState;
import com.wwaypoints.legacy.world.phys.AABB;
import com.wwaypoints.legacy.world.phys.shapes.CollisionContext;
import com.wwaypoints.legacy.world.phys.shapes.Shapes;
import com.wwaypoints.legacy.world.phys.shapes.VoxelShape;
import net.minecraft.util.math.Box;

import java.util.Objects;

/**
 * 1.8.9 stand-in for Mojang's {@code BlockState}, wrapping the game's state. Shapes come from 1.8.9's outline and
 * collision boxes, which are in world coordinates there and block-local here.
 */
public final class BlockState {
	// What 1.8.9 works out from the world for a block. Labels and highlights ask every frame, so an answer is kept until
	// the next client tick or until the block there changes. Client thread only.
	private static final Map<net.minecraft.util.math.BlockPos, Derived> DERIVED = new HashMap<>();
	// one instance per distinct shape: the shared renderer tells shapes apart by identity
	private static final Map<List<AABB>, VoxelShape> SHAPES = new HashMap<>();

	private static final class Derived {
		private final net.minecraft.block.state.BlockState state;
		private final net.minecraft.world.World world;
		private VoxelShape shape;
		private VoxelShape collisionShape;
		private com.wwaypoints.legacy.world.item.Item item;

		private Derived(net.minecraft.block.state.BlockState state, net.minecraft.world.World world) {
			this.state = state;
			this.world = world;
		}
	}

	private final net.minecraft.block.state.BlockState state;
	// where the state was read, when known: a double plant's upper half names its plant only through the half below,
	// and a skull its kind and a banner its colour only through the block entity
	private final net.minecraft.world.World world;
	private final net.minecraft.util.math.BlockPos pos;

	private BlockState(net.minecraft.block.state.BlockState state, net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos) {
		this.state = state;
		this.world = world;
		this.pos = pos;
	}

	/** A state read from the world at {@code pos}. */
	public static BlockState at(net.minecraft.block.state.BlockState state, net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos) {
		return new BlockState(state, world, pos);
	}

	public static BlockState of(net.minecraft.block.state.BlockState state, Object ignoredLevel, Object ignoredPos) {
		return new BlockState(state, null, null);
	}

	public static BlockState of(net.minecraft.block.state.BlockState state) {
		return new BlockState(state, null, null);
	}

	public net.minecraft.block.state.BlockState unwrap() {
		return state;
	}

	/** Forgets the kept shapes and items, so neighbour and block entity changes show. Called once per client tick. */
	public static void startTick() {
		DERIVED.clear();
		SHAPES.clear();
	}

	private Derived derived(net.minecraft.world.World in, net.minecraft.util.math.BlockPos at) {
		Derived derived = DERIVED.get(at);
		if (derived == null || derived.state != state || derived.world != in) {
			derived = new Derived(state, in);
			DERIVED.put(at, derived);
		}
		return derived;
	}

	private static VoxelShape shared(VoxelShape shape) {
		VoxelShape known = SHAPES.putIfAbsent(shape.toAabbs(), shape);
		return known != null ? known : shape;
	}

	public Block getBlock() {
		return Block.of(state.getBlock());
	}

	/** The item for this exact state, variant included: 1.8.9 keeps colours and wood types in the dropped metadata. */
	public com.wwaypoints.legacy.world.item.Item legacyItem() {
		if (world == null || pos == null) return findItem();
		Derived derived = derived(world, pos);
		if (derived.item == null) derived.item = findItem();
		return derived.item;
	}

	private com.wwaypoints.legacy.world.item.Item findItem() {
		// glowing ore is a block of its own without an item
		com.wwaypoints.legacy.world.item.Item base = (state.getBlock() == net.minecraft.block.Blocks.LIT_REDSTONE_ORE
			? Block.of(net.minecraft.block.Blocks.REDSTONE_ORE) : getBlock()).asItem();
		if (base.unwrap() == null) return base;
		int meta = variantMeta(state.getBlock(), state);
		if (state.getBlock() instanceof net.minecraft.block.SkullBlock && world != null && pos != null) {
			// a skull's kind lives in its block entity; its metadata is only the facing
			meta = state.getBlock().getPickItemMetadata(world, pos);
		}
		if (state.getBlock() instanceof net.minecraft.block.BannerBlock && world != null && pos != null
			&& world.getBlockEntity(pos) instanceof net.minecraft.block.entity.BannerBlockEntity banner) {
			// so is a banner's base colour (dye metadata: 0 is black)
			meta = banner.getBase();
		}
		if (meta < 0 && state.getBlock() instanceof net.minecraft.block.DoublePlantBlock && world != null && pos != null) {
			// an upper half: its plant is the lower half's
			net.minecraft.block.state.BlockState below = world.getBlockState(pos.down());
			if (below.getBlock() instanceof net.minecraft.block.DoublePlantBlock) meta = variantMeta(below.getBlock(), below);
		}
		return meta < 0 ? base : com.wwaypoints.legacy.world.item.Item.of(base.unwrap(), meta);
	}

	// The item metadata that names this state's variant. Usually the dropped metadata; the exceptions drop something else
	// (tall grass and infested blocks drop nothing, podzol drops dirt, dark oak leaves carry 4 + variant) or keep it in the
	// raw state.
	private static int variantMeta(net.minecraft.block.Block block, net.minecraft.block.state.BlockState state) {
		if (block instanceof net.minecraft.block.TallPlantBlock || block instanceof net.minecraft.block.DirtBlock
			|| block instanceof net.minecraft.block.InfestedBlock) {
			return block.getMetadataFromState(state);
		}
		if (block instanceof net.minecraft.block.DoublePlantBlock) {
			// the upper half doesn't know its plant without the block below it (see legacyItem)
			int raw = block.getMetadataFromState(state);
			return (raw & 8) != 0 ? -1 : raw & 7;
		}
		// its drop's colour is only known when picking it
		if (block instanceof net.minecraft.block.CocoaBlock) return net.minecraft.item.DyeColor.BROWN.getMetadata();
		if (block instanceof net.minecraft.block.Leaves2Block) return block.getDropItemMetadata(state) & 3;
		return block.getDropItemMetadata(state);
	}

	public boolean isAir() {
		return state.getBlock() instanceof net.minecraft.block.AirBlock;
	}

	public FluidState getFluidState() {
		return FluidState.of(state.getBlock());
	}

	public boolean is(Block block) {
		return block != null && block.unwrap() == state.getBlock();
	}

	public boolean is(TagKey tag) {
		return tag.contains(state.getBlock());
	}

	public <T> T getValue(Property<T> property) {
		return property.read(state);
	}

	public boolean canBeReplaced() {
		return state.getBlock().getMaterial().isReplaceable();
	}

	public boolean canOcclude() {
		return state.getBlock().isOpaque();
	}

	public VoxelShape getShape(Level level, BlockPos pos) {
		return getShape(level, pos, CollisionContext.empty());
	}

	/**
	 * The block's shape, like Mojang's outline shape. 1.8.9's selection box is a single box (a full cube for stairs), so
	 * where the block has collision boxes their union is used, cut to the selection box's height (a fence's 1.5-block
	 * collision becomes its 1-block post and arms, as in newer versions).
	 */
	public VoxelShape getShape(Level level, BlockPos pos, CollisionContext context) {
		if (level == null || isAir()) return Shapes.empty();
		net.minecraft.util.math.BlockPos legacy = toLegacy(pos);
		Derived derived = derived(level.unwrap(), legacy);
		if (derived.shape == null) derived.shape = shared(findShape(level, pos, legacy));
		return derived.shape;
	}

	private VoxelShape findShape(Level level, BlockPos pos, net.minecraft.util.math.BlockPos legacy) {
		net.minecraft.block.Block block = state.getBlock();
		block.updateShape(level.unwrap(), legacy);
		Box outline = block.getOutlineShape(level.unwrap(), legacy);
		// their collision boxes are lower than what the player sees
		if (block instanceof net.minecraft.block.SnowLayerBlock || block instanceof net.minecraft.block.SoulSandBlock
			|| block instanceof net.minecraft.block.CactusBlock) return local(outline, pos);
		List<Box> boxes = collisionBoxes(level, legacy);
		if (boxes.isEmpty() || outline == null) return local(outline, pos);
		// the selection box leaves out the rod and the eye
		boolean taller = block instanceof net.minecraft.block.BrewingStandBlock || block instanceof net.minecraft.block.EndPortalFrameBlock;
		VoxelShape shape = Shapes.empty();
		for (Box box : boxes) {
			double top = taller ? box.maxY : Math.min(box.maxY, outline.maxY);
			if (top <= box.minY) continue;
			shape = Shapes.or(shape, local(new Box(box.minX, box.minY, box.minZ, box.maxX, top, box.maxZ), pos));
		}
		return shape.isEmpty() ? local(outline, pos) : shape;
	}

	public VoxelShape getCollisionShape(Level level, BlockPos pos) {
		return getCollisionShape(level, pos, CollisionContext.empty());
	}

	/** Every collision box of the block (stairs have two, fences reach 1.5 blocks up). */
	public VoxelShape getCollisionShape(Level level, BlockPos pos, CollisionContext context) {
		if (level == null || isAir()) return Shapes.empty();
		net.minecraft.util.math.BlockPos legacy = toLegacy(pos);
		Derived derived = derived(level.unwrap(), legacy);
		if (derived.collisionShape == null) {
			VoxelShape shape = Shapes.empty();
			for (Box box : collisionBoxes(level, legacy)) shape = Shapes.or(shape, local(box, pos));
			derived.collisionShape = shared(shape);
		}
		return derived.collisionShape;
	}

	private List<Box> collisionBoxes(Level level, net.minecraft.util.math.BlockPos pos) {
		List<Box> boxes = new ArrayList<>();
		// everything within the block and the 0.5 above it that a fence or wall uses
		Box area = new Box(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1.5, pos.getZ() + 1);
		state.getBlock().addCollisions(level.unwrap(), pos, state, area, boxes, null);
		return boxes;
	}

	private static VoxelShape local(Box box, BlockPos pos) {
		if (box == null) return Shapes.empty();
		AABB local = new AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ).move(-pos.getX(), -pos.getY(), -pos.getZ());
		return Shapes.create(local);
	}

	private static net.minecraft.util.math.BlockPos toLegacy(BlockPos pos) {
		return new net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ());
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof BlockState that && Objects.equals(that.state, state);
	}

	@Override
	public int hashCode() {
		return Objects.hashCode(state);
	}

	@Override
	public String toString() {
		return String.valueOf(state);
	}
}
