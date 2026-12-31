package com.wwaypoints.client;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.compat.LoaderPlatform;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class WorldContextTickTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final String NETHER = "minecraft:the_nether";
	private static final List<String> STATE = List.of("config", "currentWorldId", "currentDimensionId", "activeDimensionId");
	private final Object[] previous = new Object[STATE.size()];
	private final WaypointStorage.WorldLocation previousLocation = WaypointStorage.getActiveLocation();
	private final WaypointStorage.WorldLocation home = new WaypointStorage.WorldLocation(ModPaths.WorldKind.SINGLEPLAYER, "Home");
	@TempDir Path directory;

	@BeforeEach
	void joinTheNether() throws Exception {
		WaypointStorage.flushPendingSaves();
		ModPaths.setGameDirOverrideForTests(directory);
		SaveMigration.resetForTests();
		for (int i = 0; i < previous.length; i++) previous[i] = field(STATE.get(i)).get(null);
		field("config").set(null, new ModConfig());
		field("currentWorldId").set(null, "sp_Home");
		field("currentDimensionId").set(null, NETHER);
		field("activeDimensionId").set(null, NETHER);
		WaypointStorage.setActiveLocation(home);
		WaypointsClient.waypointManager.replaceAll(List.of(waypoint("fortress")), Map.of());
	}

	@AfterEach
	void restore() throws Exception {
		WaypointStorage.flushPendingSaves();
		WaypointsClient.waypointManager.replaceAll(List.of(), Map.of());
		for (int i = 0; i < previous.length; i++) field(STATE.get(i)).set(null, previous[i]);
		WaypointStorage.setActiveLocation(previousLocation);
		SaveMigration.resetForTests();
		ModPaths.setGameDirOverrideForTests(null);
	}

	@Test
	void theTitleScreenNeitherSwitchesDimensionNorSaves() throws Exception {
		long before = WaypointsClient.waypointSaveSequence();

		tickWithoutWorld();

		assertEquals(before, WaypointsClient.waypointSaveSequence());
		assertEquals(NETHER, WaypointsClient.getCurrentDimensionId());
		assertEquals(NETHER, WaypointsClient.getActiveDimensionId());
		assertEquals(List.of("fortress"), WaypointsClient.waypointManager.getWaypoints().stream().map(Waypoint::getId).toList());
	}

	@Test
	void leavingTheNetherSavesItOnceAndTheTitleScreenSavesNothing() throws Exception {
		assumeSharingCanStart();
		long before = WaypointsClient.waypointSaveSequence();

		WaypointsClient.handleWorldDisconnect();
		tickWithoutWorld();
		tickWithoutWorld();
		WaypointStorage.flushPendingSaves();

		assertEquals(before + 1, WaypointsClient.waypointSaveSequence());
		assertEquals(NETHER, WaypointsClient.getActiveDimensionId());
		assertFalse(Files.exists(ModPaths.worldsDir().resolve("sp_Home")), "a save without a world lands in the old folder");
		WaypointStorage.setActiveLocation(home);
		assertEquals(List.of("fortress"), savedIds(NETHER));
	}

	@Test
	void aDisconnectBeforeTheFirstJoinSavesNothing() throws Exception {
		assumeSharingCanStart();
		WaypointStorage.clearActiveLocation();
		long before = WaypointsClient.waypointSaveSequence();

		WaypointsClient.handleWorldDisconnect();

		assertEquals(before, WaypointsClient.waypointSaveSequence());
	}

	@Test
	void changingDimensionInAWorldStillSavesTheOldOneAndLoadsTheNewOne() throws Exception {
		assumeSharingCanStart();
		WaypointStorage.saveByDimensionId("sp_Home", OVERWORLD, List.of(waypoint("base")), Map.of(), Map.of(), Map.of(),
			Set.of(), Set.of(), List.of());
		var change = WaypointsClient.class.getDeclaredMethod("switchActiveDimension", String.class);
		change.setAccessible(true);

		change.invoke(null, OVERWORLD);

		assertEquals(OVERWORLD, WaypointsClient.getActiveDimensionId());
		assertEquals(List.of("base"), WaypointsClient.waypointManager.getWaypoints().stream().map(Waypoint::getId).toList());
		assertEquals(List.of("fortress"), savedIds(NETHER));
	}

	/** Saving reads the party folder, whose service needs the loader's config folder. NeoForge's test loader has one. */
	private static void assumeSharingCanStart() {
		Path folder = null;
		try {
			folder = LoaderPlatform.configFolder();
		} catch (RuntimeException | LinkageError noLoader) {
			// Handled by the assumption.
		}
		assumeTrue(folder != null, "This test runtime has no loader config folder");
	}

	private static void tickWithoutWorld() throws Exception {
		var tick = WaypointsClient.class.getDeclaredMethod("tickWorldContext", Minecraft.class);
		tick.setAccessible(true);
		tick.invoke(null, (Object) null);
	}

	private static List<String> savedIds(String dimension) {
		return WaypointStorage.loadByDimensionId("sp_Home", dimension).waypoints().stream().map(Waypoint::getId).toList();
	}

	private static Field field(String name) throws ReflectiveOperationException {
		Field field = WaypointsClient.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static Waypoint waypoint(String id) {
		return new Waypoint(id, BlockPos.ZERO, id, 0xFFFFFF, "minecraft:stone", false, Waypoint.Type.NORMAL);
	}
}
