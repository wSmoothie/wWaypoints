package com.wwaypoints.client;

import com.wwaypoints.client.addon.AddonHooks;
import com.wwaypoints.client.screen.UiToast;
import com.wwaypoints.protocol.WaypointsPolicyPayload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ServerPolicyFeedbackTest {
	@BeforeEach void installTrapping() { AddonHooks.register(AddonHooks.WTRAPPING); }
	@AfterEach void reset() throws Exception { ServerFeaturePolicy.reset(); UiToast.clear(); removeTrapping(); }

	private static void removeTrapping() throws Exception {
		var addons = AddonHooks.class.getDeclaredField("ADDONS");
		addons.setAccessible(true);
		((java.util.Set<?>) addons.get(null)).clear();
	}

	@Test void trappingRestrictionsStayQuietWithoutTrapping() throws Exception {
		removeTrapping();
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(0x0E));
		assertNull(UiToast.current(System.currentTimeMillis()));
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(0x0F));
		assertEquals("Disabled on this server:\n\n- wWaypoints", UiToast.current(System.currentTimeMillis()).text());
	}

	@Test void disablingAllOfTrappingReplacesItsFeatureList() {
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(0x0E));
		assertEquals("Disabled on this server:\n\n- wTrapping", UiToast.current(System.currentTimeMillis()).text());
	}

	@Test void restrictionNoticeUsesModStyleAndDoesNotRepeatForDuplicateOrUnknownBits() {
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(6));
		UiToast notice = UiToast.current(System.currentTimeMillis());
		assertNotNull(notice);
		assertEquals(UiToast.Level.WARN, notice.level());
		assertEquals("wUtilities", notice.title());
		assertEquals(UiToast.Icon.RESTRICTION, notice.icon());
		assertEquals("Disabled on this server:\n\n- Non-vanilla sneak features\n- Sign-popup suppression", notice.text());
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(6));
		assertSame(notice, UiToast.current(System.currentTimeMillis()));
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(6 | 0x30));
		assertSame(notice, UiToast.current(System.currentTimeMillis()));
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(99, 0, true));
		assertSame(notice, UiToast.current(System.currentTimeMillis()));
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(1));
		assertEquals("Disabled on this server:\n\n- wWaypoints", UiToast.current(System.currentTimeMillis()).text());
		ServerFeaturePolicy.reset();
		assertNull(UiToast.current(System.currentTimeMillis()));
	}

	@Test void resetPreservesAnUnrelatedNotice() {
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(2));
		UiToast.post("Unrelated notice", UiToast.Level.GOOD, System.currentTimeMillis());
		ServerFeaturePolicy.reset();
		assertEquals("Unrelated notice", UiToast.current(System.currentTimeMillis()).text());
		assertEquals(1, UiToast.visible(System.currentTimeMillis()).size());
	}

	@Test void restrictedActionShowsTheStyledNoticeAgainWithoutAClient() {
		ServerFeaturePolicy.apply(new WaypointsPolicyPayload(1));
		UiToast.clear();
		assertTrue(ServerPolicyFeedback.rejectIfDisabled(null));
		assertEquals(UiToast.Icon.RESTRICTION, UiToast.current(System.currentTimeMillis()).icon());
		ServerFeaturePolicy.reset();
		assertFalse(ServerPolicyFeedback.rejectIfDisabled(null));
		assertNull(UiToast.current(System.currentTimeMillis()));
	}

	@Test void localDevRestrictionsUseTheSameNoticeAndKeepServerRestrictions() {
		String property = com.wwaypoints.client.dev.DeveloperPreviewState.ENABLE_PROPERTY;
		String previous = System.getProperty(property);
		try {
			System.setProperty(property, "true");
			ServerFeaturePolicy.apply(new WaypointsPolicyPayload(4));
			ServerFeaturePolicy.setDeveloperRestriction(com.wwaypoints.protocol.WaypointsFeature.SNEAK_MODIFICATIONS, true);
			assertTrue(UiToast.current(System.currentTimeMillis()).text().contains("Non-vanilla sneak features"));
			ServerFeaturePolicy.resetDeveloperRestrictions();
			assertEquals("Disabled on this server:\n\n- Sign-popup suppression", UiToast.current(System.currentTimeMillis()).text());
		} finally {
			if (previous == null) System.clearProperty(property);
			else System.setProperty(property, previous);
		}
	}
}
