package com.wwaypoints.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wwaypoints.protocol.WaypointsFeature;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class ServerFeaturePolicyTest {
	@AfterEach
	void resetPolicy() {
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
		assertEquals(4, WaypointsFeature.values().length);
		assertEquals(0x01, WaypointsFeature.ENTIRE_MOD.mask());
		assertEquals(0x02, WaypointsFeature.SNEAK_MODIFICATIONS.mask());
		assertEquals(0x04, WaypointsFeature.SIGN_MODIFICATIONS.mask());
		assertEquals(0x08, WaypointsFeature.WTRAPPING.mask());
		for (int mask = 0; mask < 64; mask++) {
			assertTrue(ServerFeaturePolicy.apply(new WaypointsPolicyPayload(mask)));
			assertEquals((mask & 0x01) == 0, ServerFeaturePolicy.allowsMod());
			assertEquals((mask & 0x03) == 0, ServerFeaturePolicy.allows(WaypointsFeature.SNEAK_MODIFICATIONS));
			assertEquals((mask & 0x05) == 0, ServerFeaturePolicy.allows(WaypointsFeature.SIGN_MODIFICATIONS));
			assertEquals((mask & 0x09) == 0, ServerFeaturePolicy.allows(WaypointsFeature.WTRAPPING));
		}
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
