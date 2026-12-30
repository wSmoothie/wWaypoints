package com.wwaypoints.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wwaypoints.protocol.WaypointsFeature;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class ServerFeaturePolicyTest {
	private final Supplier<Object> liveConnections = ServerFeaturePolicy.connections;

	@AfterEach
	void resetPolicy() {
		ServerFeaturePolicy.onDisconnect(null);
		ServerFeaturePolicy.connections = liveConnections;
		ServerFeaturePolicy.reset();
	}

	@Test
	void defaultsToUnrestrictedAndUsesProtocolVersionOne() {
		assertEquals(1, WaypointsPolicyPayload.PROTOCOL_VERSION);
		assertTrue(ServerFeaturePolicy.allowsMod());
		for (WaypointsFeature feature : WaypointsFeature.values()) {
			assertTrue(ServerFeaturePolicy.allows(feature));
		}
	}

	@Test
	void appliesIndependentFeatureBitsAndIgnoresUnassignedMasks() {
		assertEquals(3, WaypointsFeature.values().length);
		assertEquals(0x01, WaypointsFeature.ENTIRE_MOD.mask());
		assertEquals(0x02, WaypointsFeature.SNEAK_MODIFICATIONS.mask());
		assertEquals(0x04, WaypointsFeature.SIGN_MODIFICATIONS.mask());
		for (int mask = 0; mask < 64; mask++) {
			assertTrue(ServerFeaturePolicy.apply(new WaypointsPolicyPayload(mask)));
			assertEquals((mask & 0x01) == 0, ServerFeaturePolicy.allowsMod());
			assertEquals((mask & 0x03) == 0, ServerFeaturePolicy.allows(WaypointsFeature.SNEAK_MODIFICATIONS));
			assertEquals((mask & 0x05) == 0, ServerFeaturePolicy.allows(WaypointsFeature.SIGN_MODIFICATIONS));
		}
	}

	@Test
	void signSuppressionHonorsPolicyWithoutChangingSavedPreference() {
		ModConfig config = new ModConfig();
		config.extrasEnabled = true;
		config.signGuiPopup = false;
		assertTrue(ServerFeaturePolicy.suppressesSignEditor(config));
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(0x3a));
		assertTrue(ServerFeaturePolicy.suppressesSignEditor(config));
		for (int mask : new int[] {0x04, 0x01}) {
			ServerFeaturePolicy.apply(new WaypointsPolicyPayload(mask));
			assertFalse(ServerFeaturePolicy.suppressesSignEditor(config));
			assertFalse(config.signGuiPopup);
		}
		ServerFeaturePolicy.reset();
		assertTrue(ServerFeaturePolicy.suppressesSignEditor(config));
		config.signGuiPopup = true;
		assertFalse(ServerFeaturePolicy.suppressesSignEditor(config));
		assertFalse(ServerFeaturePolicy.suppressesSignEditor(null));
	}

	@Test
	void integrationSwitchAddsToServerPolicyAndClearsOnReset() {
		ServerFeaturePolicy.setIntegrationModDisabled(true);
		assertFalse(ServerFeaturePolicy.allowsMod());
		assertTrue(ServerFeaturePolicy.integrationDisablesMod());
		// the server's own policy can't lift it, and lifting it doesn't lift the server's
		assertTrue(ServerFeaturePolicy.apply(new WaypointsPolicyPayload(0)));
		assertFalse(ServerFeaturePolicy.allowsMod());
		assertTrue(ServerFeaturePolicy.apply(new WaypointsPolicyPayload(WaypointsFeature.ENTIRE_MOD.mask())));
		ServerFeaturePolicy.setIntegrationModDisabled(false);
		assertFalse(ServerFeaturePolicy.allowsMod());
		assertTrue(ServerFeaturePolicy.apply(new WaypointsPolicyPayload(0)));
		assertTrue(ServerFeaturePolicy.allowsMod());

		ServerFeaturePolicy.setIntegrationModDisabled(true);
		ServerFeaturePolicy.reset();
		assertTrue(ServerFeaturePolicy.allowsMod());
		assertFalse(ServerFeaturePolicy.integrationDisablesMod());
	}

	@Test
	void restrictionsThatArriveBeforeTheJoinTickSurviveIt() {
		ServerFeaturePolicy.connections = () -> "server";
		ServerFeaturePolicy.setIntegrationModDisabled(true);
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(WaypointsFeature.SIGN_MODIFICATIONS.mask()));
		ServerFeaturePolicy.setChatCoordinatesOverride(false);
		ServerFeaturePolicy.setDeathWaypointLimitOverride(2);

		ServerFeaturePolicy.onJoin();
		assertTrue(ServerFeaturePolicy.integrationDisablesMod());
		assertEquals(0x05, ServerFeaturePolicy.disabledMask());
		assertEquals(2, ServerFeaturePolicy.deathWaypointLimitOnCreate(new ModConfig()));

		ServerFeaturePolicy.onDisconnect("server");
		assertTrue(ServerFeaturePolicy.allowsMod());
		assertTrue(ServerFeaturePolicy.allowsChatCoordinates());
	}

	@Test
	void restrictionsSentBeforeTheConnectionIsKnownLastUntilTheNextJoin() {
		Object[] connection = {null};
		ServerFeaturePolicy.connections = () -> connection[0];
		ServerFeaturePolicy.setIntegrationModDisabled(true);
		connection[0] = "server";
		ServerFeaturePolicy.onJoin();
		assertTrue(ServerFeaturePolicy.integrationDisablesMod());
		ServerFeaturePolicy.onJoin();
		assertTrue(ServerFeaturePolicy.allowsMod());
	}

	@Test
	void reloadingTheWorldOnOneConnectionKeepsItsRestrictions() {
		ServerFeaturePolicy.connections = () -> "server";
		ServerFeaturePolicy.onJoin();
		ServerFeaturePolicy.setIntegrationModDisabled(true);
		ServerFeaturePolicy.onWorldReload();
		ServerFeaturePolicy.onJoin();
		assertTrue(ServerFeaturePolicy.integrationDisablesMod());
	}

	@Test
	void sameTickSwitchKeepsOnlyTheNextServersRestrictions() {
		Object[] connection = {"old"};
		ServerFeaturePolicy.connections = () -> connection[0];
		ServerFeaturePolicy.onJoin();
		ServerFeaturePolicy.setIntegrationModDisabled(true);
		ServerFeaturePolicy.setChatCoordinatesOverride(false);

		connection[0] = "new";
		ServerFeaturePolicy.setDeathWaypointsOverride(false);
		ServerFeaturePolicy.onDisconnect("old");
		ServerFeaturePolicy.onJoin();

		assertTrue(ServerFeaturePolicy.allowsChatCoordinates());
		assertEquals(Boolean.FALSE, ServerFeaturePolicy.deathWaypointsOverride());
	}

	@Test
	void joinClearsRestrictionsFromAnotherOrAnEarlierJoin() {
		Object[] connection = {"proxy"};
		ServerFeaturePolicy.connections = () -> connection[0];
		ServerFeaturePolicy.onJoin();
		ServerFeaturePolicy.setIntegrationModDisabled(true);
		ServerFeaturePolicy.onJoin();
		assertTrue(ServerFeaturePolicy.allowsMod());

		ServerFeaturePolicy.setIntegrationModDisabled(true);
		connection[0] = "other";
		ServerFeaturePolicy.onJoin();
		assertTrue(ServerFeaturePolicy.allowsMod());
	}

	@Test
	void deathWaypointOverrideFollowsTheServerThenThePlayerAgain() {
		ModConfig config = new ModConfig();
		config.deathWaypoints = true;
		assertTrue(ServerFeaturePolicy.createsDeathWaypoints(config));
		ServerFeaturePolicy.setDeathWaypointsOverride(false);
		assertFalse(ServerFeaturePolicy.createsDeathWaypoints(config));
		assertTrue(config.deathWaypoints);
		config.deathWaypoints = false;
		ServerFeaturePolicy.setDeathWaypointsOverride(true);
		assertTrue(ServerFeaturePolicy.createsDeathWaypoints(config));
		assertFalse(ServerFeaturePolicy.createsDeathWaypoints(null));
		ServerFeaturePolicy.setDeathWaypointsOverride(null);
		assertFalse(ServerFeaturePolicy.createsDeathWaypoints(config));
		ServerFeaturePolicy.setDeathWaypointsOverride(true);
		ServerFeaturePolicy.reset();
		assertNull(ServerFeaturePolicy.deathWaypointsOverride());
		assertFalse(ServerFeaturePolicy.createsDeathWaypoints(config));
	}

	@Test
	void chatCoordinateOverrideOnlySwitchesLinksOffUntilReset() {
		assertTrue(ServerFeaturePolicy.allowsChatCoordinates());
		ServerFeaturePolicy.setChatCoordinatesOverride(false);
		assertFalse(ServerFeaturePolicy.allowsChatCoordinates());
		ServerFeaturePolicy.setChatCoordinatesOverride(true);
		assertTrue(ServerFeaturePolicy.allowsChatCoordinates());
		ServerFeaturePolicy.setIntegrationModDisabled(true);
		assertFalse(ServerFeaturePolicy.allowsChatCoordinates());
		ServerFeaturePolicy.setChatCoordinatesOverride(false);
		ServerFeaturePolicy.reset();
		assertTrue(ServerFeaturePolicy.allowsChatCoordinates());
	}

	@Test
	void deathWaypointLimitOverrideOnlyLowersThePlayersLimit() {
		ModConfig config = new ModConfig();
		config.deathWaypointLimit = 8;
		assertEquals(8, ServerFeaturePolicy.deathWaypointLimitOnCreate(config));
		ServerFeaturePolicy.setDeathWaypointLimitOverride(3);
		assertEquals(3, ServerFeaturePolicy.deathWaypointLimitOnCreate(config));
		ServerFeaturePolicy.setDeathWaypointLimitOverride(20);
		assertEquals(8, ServerFeaturePolicy.deathWaypointLimitOnCreate(config));
		ServerFeaturePolicy.setDeathWaypointLimitOverride(-5);
		assertEquals(1, ServerFeaturePolicy.deathWaypointLimitOnCreate(config));
		assertEquals(8, config.deathWaypointLimit);
		ServerFeaturePolicy.reset();
		assertEquals(8, ServerFeaturePolicy.deathWaypointLimitOnCreate(config));
		assertEquals(8, ServerFeaturePolicy.deathWaypointLimitOnCreate(null));
	}

	@Test
	void entireModBitOverridesAllFeatureBits() {
		assertTrue(ServerFeaturePolicy.apply(new WaypointsPolicyPayload(WaypointsFeature.ENTIRE_MOD.mask())));
		for (WaypointsFeature feature : WaypointsFeature.values()) {
			assertFalse(ServerFeaturePolicy.allows(feature));
		}
	}

	@Test
	void rejectsMalformedAndUnsupportedPayloadsWithoutReplacingLastPolicy() {
		assertTrue(ServerFeaturePolicy.apply(new WaypointsPolicyPayload(WaypointsFeature.SIGN_MODIFICATIONS.mask())));
		assertFalse(ServerFeaturePolicy.apply(new WaypointsPolicyPayload(99, 0, true)));
		assertFalse(ServerFeaturePolicy.apply(new WaypointsPolicyPayload(1, 0, false)));
		assertFalse(ServerFeaturePolicy.allows(WaypointsFeature.SIGN_MODIFICATIONS));
	}

	@Test
	void notifiesIntegrationListenersOnApplyAndRestrictedReset() {
		AtomicInteger changes = new AtomicInteger();
		ServerFeaturePolicy.addListener(changes::incrementAndGet);

		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(WaypointsFeature.ENTIRE_MOD.mask()));
		ServerFeaturePolicy.reset();

		assertEquals(2, changes.get());
	}

	@Test
	void oneClientSwitchTurnsFeaturesOffWithoutCountingAsAServerBan() throws ReflectiveOperationException {
		var enabled = com.wwaypoints.client.screen.OneConfigSettingsEntry.class.getDeclaredField("enabled");
		enabled.setAccessible(true);
		try {
			enabled.setBoolean(null, false);
			assertFalse(ServerFeaturePolicy.allowsMod());
			assertTrue(ServerFeaturePolicy.serverAllowsMod());
			ServerFeaturePolicy.apply(new WaypointsPolicyPayload(1));
			assertFalse(ServerFeaturePolicy.serverAllowsMod());
		} finally {
			enabled.setBoolean(null, true);
		}
		assertFalse(ServerFeaturePolicy.allowsMod());
		assertFalse(ServerFeaturePolicy.serverAllowsMod());
	}
}
