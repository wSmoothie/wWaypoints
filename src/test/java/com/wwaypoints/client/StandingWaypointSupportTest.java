package com.wwaypoints.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StandingWaypointSupportTest {
	@Test
	void edgePlacementDoesNotSnapBackToAdjacentSupport() {
		AABB support = new AABB(0, 0, 0, 1, 1, 1);
		// The footprint overlaps the grass, but the coordinate is over air or a side button.
		for (AABB edge : new AABB[] {
			new AABB(0.8, 1, 0.2, 1.4, 2.8, 0.8),
			new AABB(-0.4, 1, 0.2, 0.2, 2.8, 0.8),
			new AABB(0.2, 1, 0.8, 0.8, 2.8, 1.4),
			new AABB(0.2, 1, -0.4, 0.8, 2.8, 0.2)
		}) {
			assertFalse(StandingWaypointSupport.touchesFeet(edge, 1, BlockPos.ZERO, support, false));
		}
		assertTrue(StandingWaypointSupport.touchesFeet(feet(1), 1, BlockPos.ZERO, support, false));
	}

	// boots the game's block registry, which the 1.8.9 build cannot do in a unit test
	//? if !ornithe {
	@Test
	//? if forge && (=1.20.1 || =1.21 || =1.21.1 || (>=1.21.3 && <=1.21.8))
	//@org.junit.jupiter.api.Disabled("These Forge userdev targets have no transforming JUnit launch; covered by the initialized-client native harness")
	void singleSnowLayerUsesOutlineAndDeeperSnowUsesCollision() {
		net.minecraft.SharedConstants.tryDetectVersion();
		net.minecraft.server.Bootstrap.bootStrap();
		for (int layers = 1; layers <= 8; layers++) {
			var state = net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState()
				.setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, layers);
			boolean covering = StandingWaypointSupport.isFloorControl(state);
			assertEquals(layers == 1, covering);
			var level = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
			var pos = net.minecraft.core.BlockPos.ZERO;
			var shape = covering ? state.getShape(level, pos) : state.getCollisionShape(level, pos);
			double height = (layers - 1) / 8.0;
			assertTrue(shape.toAabbs().stream().anyMatch(box ->
				StandingWaypointSupport.touchesFeet(feet(height), height, pos, box, covering)));
		}
	}
	//?}

	private static AABB feet(double y) {
		return new AABB(0.2, y, 0.2, 0.8, y + 1.8, 0.8);
	}

	@Test
	void supportsThinAndPartialBlocksWithoutHalfBlockRounding() {
		for (double height : new double[] {1.0 / 16, 3.0 / 16, 0.5, 15.0 / 16, 1, 1.5}) {
			assertTrue(StandingWaypointSupport.touchesFeet(feet(height), height, BlockPos.ZERO,
				new AABB(0, 0, 0, 1, height, 1), false));
			assertFalse(StandingWaypointSupport.touchesFeet(feet(height), height, BlockPos.ZERO,
				new AABB(0, -1, 0, 1, 0, 1), false));
		}
	}

	@Test
	void floorControlCanOverlapFeetWithoutRaisingPlayer() {
		AABB plate = new AABB(0.0625, 0, 0.0625, 0.9375, 0.0625, 0.9375);
		assertTrue(StandingWaypointSupport.touchesFeet(feet(0), 0, BlockPos.ZERO, plate, true));
		assertFalse(StandingWaypointSupport.touchesFeet(feet(0), 0, BlockPos.ZERO, plate, false));
		assertFalse(StandingWaypointSupport.touchesFeet(feet(0.5), 0.5, BlockPos.ZERO, plate, true));
	}

	@Test
	void requiresFootprintOverlapAndSurfaceContact() {
		assertFalse(StandingWaypointSupport.touchesFeet(feet(1), 1, BlockPos.ZERO,
			new AABB(0.8, 0, 0, 1, 1, 1), false));
		assertFalse(StandingWaypointSupport.touchesFeet(feet(0.5), 0.5, BlockPos.ZERO,
			new AABB(0, 0, 0, 1, 1, 1), false));
		assertTrue(StandingWaypointSupport.touchesFeet(feet(1 + 1.0e-7), 1 + 1.0e-7, BlockPos.ZERO,
			new AABB(0, 0, 0, 1, 1, 1), false));
	}
}
