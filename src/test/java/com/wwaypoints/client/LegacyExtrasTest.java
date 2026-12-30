package com.wwaypoints.client;

//? if ornithe {
/*import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyExtrasTest {
	@Test
	void aConfigWithExtrasOnKeepsTheChoiceButTurnsNothingOn() {
		ModConfig config = ConfigStorage.fromJson("{\"extrasEnabled\":true,\"nickHider\":true,\"signGuiPopup\":false}");
		assertFalse(ExtraFeatures.enabled(config));
		assertFalse(ServerFeaturePolicy.suppressesSignEditor(config));
		assertTrue(ConfigStorage.fromJson(ConfigStorage.toSettingsJson(config)).extrasEnabled);
	}
}
*///?}
