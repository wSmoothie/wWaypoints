package com.wwaypoints.legacy.world.level;

import com.wwaypoints.legacy.client.Player;
import com.wwaypoints.legacy.core.BlockPos;
import com.wwaypoints.legacy.core.Direction;
import com.wwaypoints.legacy.resources.ResourceLocation;
import com.wwaypoints.legacy.world.level.block.state.BlockState;
import com.wwaypoints.legacy.world.phys.BlockHitResult;
import com.wwaypoints.legacy.world.phys.HitResult;
import com.wwaypoints.legacy.world.phys.Vec3;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 1.8.9 stand-in for Mojang's {@code Level}, over a 1.8.9 world. */
public class Level {
	protected final World world;
	// labels and highlights ask for the same blocks every frame; cleared each client tick. Client thread only.
	private final Map<BlockPos, BlockState> states = new HashMap<>();

	protected Level(World world) {
		this.world = world;
	}

	public World unwrap() {
		return world;
	}

	public com.wwaypoints.legacy.world.level.biome.BiomeManager getBiomeManager() {
		long seed = world.getSeed();
		if (seed == 0L && world.isClient) {
			// 1.8.9 servers never send the seed (newer ones send its hash), so a joined world is told apart by its
			// spawn point instead; it stays put unless an op moves it
			net.minecraft.util.math.BlockPos spawn = world.getSpawnPoint();
			if (spawn != null) seed = spawn.toLong() * 0x9E3779B97F4A7C15L + 0x1L;
		}
		return new com.wwaypoints.legacy.world.level.biome.BiomeManager(seed);
	}

	public boolean isClientSide() {
		return world.isClient;
	}

	public BlockState getBlockState(BlockPos pos) {
		BlockState state = states.get(pos);
		if (state == null) {
			net.minecraft.util.math.BlockPos legacy = toLegacy(pos);
			state = BlockState.at(world.getBlockState(legacy), world, legacy);
			states.put(pos.immutable(), state);
		}
		return state;
	}

	public void startTick() {
		states.clear();
	}

	/** Whether the chunk is really there. 1.8.9's client cache answers yes everywhere and hands out an empty chunk instead. */
	public boolean hasChunkAt(BlockPos pos) {
		net.minecraft.util.math.BlockPos legacy = toLegacy(pos);
		if (!world.isChunkLoaded(legacy)) return false;
		return !world.isClient || !world.getChunk(legacy).isEmpty();
	}

	public boolean isLoaded(BlockPos pos) {
		return hasChunkAt(pos);
	}

	public long getGameTime() {
		return world.getTime();
	}

	public long getDayTime() {
		return world.getTimeOfDay();
	}

	public int getMinBuildHeight() {
		return 0;
	}

	public int getMaxBuildHeight() {
		return 256;
	}

	public int getMinY() {
		return 0;
	}

	public int getMaxY() {
		return 255;
	}

	/** The dimension, named the way newer versions do ({@code minecraft:overworld}, {@code the_nether}, {@code the_end}). */
	public DimensionKey dimension() {
		int id = world.dimension.getId();
		String path = switch (id) {
			case -1 -> "the_nether";
			case 1 -> "the_end";
			case 0 -> "overworld";
			default -> "dimension_" + id;
		};
		return new DimensionKey(ResourceLocation.withDefaultNamespace(path));
	}

	public List<Player> players() {
		List<Player> players = new ArrayList<>();
		for (net.minecraft.entity.living.player.PlayerEntity player : world.players) players.add(new Player(player));
		return players;
	}

	/** Casts a ray like Mojang's; 1.8.9 always stops at block outlines, and at liquids when asked to. */
	public BlockHitResult clip(ClipContext context) {
		Vec3 from = context.getFrom();
		Vec3 to = context.getTo();
		boolean liquids = context.fluid() != ClipContext.Fluid.NONE;
		// COLLIDER passes through blocks without a collision box (tall grass, flowers), like Mojang's; OUTLINE hits them
		boolean collider = context.block() == ClipContext.Block.COLLIDER;
		net.minecraft.world.HitResult hit = world.rayTrace(new Vec3d(from.x, from.y, from.z), new Vec3d(to.x, to.y, to.z), liquids, collider, false);
		HitResult converted = HitResult.of(hit);
		if (converted instanceof BlockHitResult block) return block;
		Vec3 direction = to.subtract(from);
		return new MissResult(to, nearest(direction));
	}

	private static Direction nearest(Vec3 direction) {
		double ax = Math.abs(direction.x);
		double ay = Math.abs(direction.y);
		double az = Math.abs(direction.z);
		if (ax >= ay && ax >= az) return direction.x > 0 ? Direction.WEST : Direction.EAST;
		if (ay >= az) return direction.y > 0 ? Direction.DOWN : Direction.UP;
		return direction.z > 0 ? Direction.NORTH : Direction.SOUTH;
	}

	protected static net.minecraft.util.math.BlockPos toLegacy(BlockPos pos) {
		return new net.minecraft.util.math.BlockPos(pos.getX(), pos.getY(), pos.getZ());
	}

	/** Mojang's {@code ResourceKey<Level>}. */
	public record DimensionKey(ResourceLocation location) {
		public ResourceLocation identifier() {
			return location;
		}
	}

	/** Mojang's {@code BlockHitResult.miss}: a block result whose type is MISS. */
	private static final class MissResult extends BlockHitResult {
		MissResult(Vec3 location, Direction direction) {
			super(location, direction, BlockPos.containing(location.x, location.y, location.z), false);
		}

		@Override
		public Type getType() {
			return Type.MISS;
		}
	}
}
