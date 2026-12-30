package com.wwaypoints.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeathWaypointRuntimeLimitTest {
	private static final String DIMENSION = "minecraft:overworld";

	private final WaypointManager manager = new WaypointManager();
	private final ModConfig config = new ModConfig();
	private final DeathWaypointRuntime runtime = new DeathWaypointRuntime(new TestContext());

	@AfterEach
	void resetPolicy() {
		ServerFeaturePolicy.reset();
	}

	@Test
	void serverLimitRemovesOnlyDeathsFromThisVisit() {
		saveDeaths(7);
		config.deathWaypointLimit = 32;
		ServerFeaturePolicy.setDeathWaypointLimitOverride(1);

		die(100);
		die(200);

		for (int i = 0; i < 7; i++) assertNotNull(manager.getById("saved" + i));
		assertNull(manager.getWaypointAt(new BlockPos(100, 64, 0)));
		assertNotNull(manager.getWaypointAt(new BlockPos(200, 64, 0)));
		assertEquals(8, manager.getInternal().size());
	}

	@Test
	void deathsFromAnEarlierVisitCountAsSaved() {
		config.deathWaypointLimit = 32;
		die(100);
		runtime.reset();
		ServerFeaturePolicy.setDeathWaypointLimitOverride(1);
		die(200);
		assertEquals(2, manager.getInternal().size());
	}

	@Test
	void thePlayersOwnLimitStillTrimsSavedDeaths() {
		saveDeaths(7);
		config.deathWaypoints = true;
		config.deathWaypointLimit = 3;
		die(100);
		assertEquals(3, manager.getInternal().size());
		assertNotNull(manager.getWaypointAt(new BlockPos(100, 64, 0)));
	}

	@Test
	void aServerCreatedDeathKeepsSavedOnesWhenThePlayersSettingIsOff() {
		saveDeaths(7);
		config.deathWaypoints = false;
		config.deathWaypointLimit = 3;
		ServerFeaturePolicy.setDeathWaypointsOverride(true);
		for (int x = 100; x < 105; x++) die(x);
		for (int i = 0; i < 7; i++) assertNotNull(manager.getById("saved" + i));
		assertEquals(10, manager.getInternal().size());
	}

	@Test
	void arrivingRemovesOnlyThisVisitsDeathsWhenThePlayersSettingIsOff() {
		saveDeaths(1);
		config.deathWaypoints = false;
		ServerFeaturePolicy.setDeathWaypointsOverride(true);
		die(100);

		assertFalse(runtime.removeReachedDeaths(manager, config, 0.5, 64.5, 50.5));
		assertTrue(runtime.removeReachedDeaths(manager, config, 100.5, 64.5, 0.5));
		assertNotNull(manager.getById("saved0"));
		assertNull(manager.getWaypointAt(new BlockPos(100, 64, 0)));
	}

	private void die(int x) {
		assertTrue(runtime.createAt(new BlockPos(x, 64, 0), DIMENSION));
	}

	private void saveDeaths(int count) {
		List<Waypoint> saved = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			Waypoint waypoint = new Waypoint("saved" + i, new BlockPos(i, 64, 50), "Old", 0xFFFFFF, "", false, Waypoint.Type.NORMAL);
			waypoint.setDeathWaypoint(true);
			saved.add(waypoint);
		}
		manager.replaceAll(saved, Map.of(), Map.of(), Map.of());
	}

	private final class TestContext implements DeathWaypointRuntime.Context {
		@Override public WaypointManager activeManager() { return manager; }
		@Override public ModConfig config() { return config; }
		@Override public String currentWorldId() { return "world"; }
		@Override public String activeDimensionId() { return DIMENSION; }
		@Override public String resolveDimensionId(Minecraft client) { return DIMENSION; }
		@Override public String canonicalizeDimensionId(String raw) { return raw; }
		@Override public boolean syncDeathsFolder(WaypointManager target, boolean enabled) { return false; }
		@Override public void saveWaypoints() { }
		@Override public void saveConfig() { }
	}
}
