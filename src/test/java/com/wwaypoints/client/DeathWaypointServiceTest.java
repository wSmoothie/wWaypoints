package com.wwaypoints.client;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeathWaypointServiceTest {
	@Test
	void identifiesFlaggedAndLegacyNamedDeathWaypoints() {
		Waypoint flagged = waypoint("flagged");
		flagged.setDeathWaypoint(true);
		Waypoint latestLegacy = waypoint("latest");
		latestLegacy.setName(DeathWaypointService.LATEST_NAME);
		Waypoint oldLegacy = waypoint("old");
		oldLegacy.setName(DeathWaypointService.OLD_NAME);
		Waypoint normal = waypoint("normal");

		assertTrue(DeathWaypointService.isDeathWaypointLike(flagged));
		assertTrue(DeathWaypointService.isDeathWaypointLike(latestLegacy));
		assertTrue(DeathWaypointService.isDeathWaypointLike(oldLegacy));
		assertFalse(DeathWaypointService.isDeathWaypointLike(normal));
	}

	@Test
	void trimsOldestDeathsButKeepsLatest() {
		Waypoint first = waypoint("first");
		first.setDeathWaypoint(true);
		first.setName("Old");
		Waypoint latest = waypoint("latest");
		latest.setDeathWaypoint(true);
		latest.setName(DeathWaypointService.LATEST_NAME);
		Waypoint newestOld = waypoint("newestOld");
		newestOld.setDeathWaypoint(true);
		newestOld.setName("Old 2");
		WaypointManager manager = manager(first, latest, newestOld);

		assertTrue(DeathWaypointService.trimToLimit(manager, 2));

		assertEquals(List.of("latest", "newestOld"), manager.getInternal().stream().map(Waypoint::getId).toList());
	}

	@Test
	void serverWaypointNamedLikeADeathIsNotCountedOrPruned() {
		Waypoint local = waypoint("local");
		local.setDeathWaypoint(true);
		local.setName(DeathWaypointService.LATEST_NAME);
		Waypoint server = waypoint(ServerWaypointRuntime.idFor("marker"));
		server.setName(DeathWaypointService.LATEST_NAME);
		WaypointManager manager = manager(local, server);

		assertFalse(DeathWaypointService.isDeathWaypointLike(server));
		assertFalse(DeathWaypointService.trimToLimit(manager, 1));
		assertEquals(List.of("local", server.getId()), manager.getInternal().stream().map(Waypoint::getId).toList());

		DeathWaypointService.renameExistingToOld(manager, null);
		assertEquals(DeathWaypointService.LATEST_NAME, server.getName());
		assertFalse(server.isDeathWaypoint());
	}

	@Test
	void visibilityToggleOnlyRestoresAutoHiddenDeaths() {
		Waypoint autoHidden = waypoint("autoHidden");
		autoHidden.setDeathWaypoint(true);
		Waypoint userHidden = waypoint("userHidden");
		userHidden.setDeathWaypoint(true);
		userHidden.setHidden(true);
		Waypoint normal = waypoint("normal");
		WaypointManager manager = manager(autoHidden, userHidden, normal);
		java.util.LinkedHashSet<String> autoHiddenIds = new java.util.LinkedHashSet<>();

		assertTrue(DeathWaypointService.updateVisibility(manager, false, autoHiddenIds));
		assertTrue(autoHidden.isHidden());
		assertTrue(userHidden.isHidden());
		assertFalse(normal.isHidden());
		assertEquals(java.util.Set.of("autoHidden"), autoHiddenIds);

		assertTrue(DeathWaypointService.updateVisibility(manager, true, autoHiddenIds));
		assertFalse(autoHidden.isHidden());
		assertTrue(userHidden.isHidden());
		assertTrue(autoHiddenIds.isEmpty());
	}

	@Test
	void displayNameUsesConfiguredTemplateWithoutChangingStoredSchema() {
		ModConfig config = new ModConfig();
		config.deathWaypointAppearance = new ModConfig.HopliteAppearance();
		config.deathWaypointAppearance.waypointName = "Death <#> is <status>";

		assertEquals("Death 3 is Old", DeathWaypointService.displayName(config, "Old", 3));
		assertEquals("☠ Latest Death", DeathWaypointService.displayName(null, "Latest", 1));
	}

	private static WaypointManager manager(Waypoint... waypoints) {
		WaypointManager manager = new WaypointManager();
		manager.replaceAll(List.of(waypoints), Map.of(), Map.of(), Map.of());
		return manager;
	}

	private static Waypoint waypoint(String id) {
		return new Waypoint(id, BlockPos.ZERO, id, 0xFFFFFF, "", false, Waypoint.Type.NORMAL);
	}
}
