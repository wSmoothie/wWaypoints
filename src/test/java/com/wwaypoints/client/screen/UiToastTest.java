package com.wwaypoints.client.screen;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiToastTest {
	@BeforeEach void startClean() { UiToast.clear(); }
	@AfterEach void clear() { UiToast.installNativeSink(null); UiToast.clear(); }

	@Test void classicNoticesIgnoreTheOneClientSinkWhileMatchOneClientIsOff() {
		java.util.List<String> sent = new java.util.ArrayList<>();
		UiToast.installNativeSink(new UiToast.NativeSink() {
			@Override public void show(String topic, UiToast toast) { sent.add(toast.text()); }
			@Override public void clear(String topic) {}
			@Override public void clearAll() {}
		});
		UiToast.post("classic", UiToast.Level.GOOD, 1_000L);
		// Without OneClient's native windows the classic card stack keeps every notice.
		assertTrue(sent.isEmpty());
		assertEquals("classic", UiToast.current(1_100L).text());
	}

	@Test void theNewestNoticeReplacesTheOldOne() {
		UiToast.post("first", UiToast.Level.WARN, 1_000L);
		UiToast.post("second", UiToast.Level.GOOD, 1_100L);
		UiToast toast = UiToast.current(1_200L);
		assertNotNull(toast);
		// Notices on the same topic replace stale state.
		assertEquals("second", toast.text());
		assertEquals(UiToast.Level.GOOD, toast.level());
	}

	@Test void aNoticeExpiresOnItsOwn() {
		UiToast.post("done", UiToast.Level.GOOD, 0L);
		assertNotNull(UiToast.current(UiToast.DEFAULT_LIFETIME_MS - 1));
		assertNull(UiToast.current(UiToast.DEFAULT_LIFETIME_MS));
		// Expiry must not resurrect on a later read.
		assertNull(UiToast.current(UiToast.DEFAULT_LIFETIME_MS + 5_000));
	}

	@Test void aNoticeCanAskForMoreTimeButNeverForLess() {
		UiToast.postFor(UiToast.DEFAULT_LIFETIME_MS + 5_000, "a", "Restart", "Long", UiToast.Level.WARN, UiToast.Icon.INFO, 0L);
		assertNotNull(UiToast.current(UiToast.DEFAULT_LIFETIME_MS + 4_999));
		UiToast.postFor(1L, "a", "Restart", "Short", UiToast.Level.WARN, UiToast.Icon.INFO, 0L);
		assertEquals(UiToast.DEFAULT_LIFETIME_MS, UiToast.current(1L).lifetimeMs());
	}

	@Test void explicitPreviewsWorkWhileMutedWithoutChangingPreferences() {
		var config = new com.wwaypoints.client.ModConfig();
		var preferences = config.notificationPreferences;
		for (var category : com.wwaypoints.client.NotificationPreferences.Category.values()) {
			preferences.setEnabled(category, false);
		}
		preferences.popupDurationSeconds = 9;
		com.wwaypoints.client.NotificationPreferences.bind(config);
		try {
			UiToast.preview("Party preview", "Sample", UiToast.Level.WARN, UiToast.Icon.PARTY, 100L);
			assertEquals("Sample", UiToast.current(101L).text());
			assertEquals(9_000L, UiToast.current(101L).lifetimeMs());
			UiToast.post("party", "Party", "Muted", UiToast.Level.WARN, UiToast.Icon.PARTY, 102L);
			assertEquals(1, UiToast.visible(103L).size());
			UiToast.preview("Next preview", "Replacement", UiToast.Level.GOOD, UiToast.Icon.INFO, 104L);
			assertEquals(1, UiToast.visible(105L).size());
			assertEquals("Replacement", UiToast.current(105L).text());
			assertTrue(preferences.hiddenCategories.containsAll(java.util.List.of(
				com.wwaypoints.client.NotificationPreferences.Category.values())));
			assertNull(UiToast.current(104L + preferences.durationMillis()));
		} finally {
			com.wwaypoints.client.NotificationPreferences.bind(null);
		}
	}

	@Test void allSeveritiesShareTheConfiguredDuration() {
		for (UiToast.Level level : UiToast.Level.values()) {
			UiToast.post(level.name(), "Title", "Sample", level, UiToast.Icon.INFO, 0L);
		}
		assertEquals(3, UiToast.visible(2_999L).size());
		assertTrue(UiToast.visible(3_000L).isEmpty());
	}

	@Test void blankTextIsNotPosted() {
		UiToast.post("  ", UiToast.Level.BAD, 0L);
		UiToast.post(null, UiToast.Level.BAD, 0L);
		assertNull(UiToast.current(1L));
	}

	@Test void unrelatedTopicsSurviveReplacementAndSelectiveClearing() {
		UiToast.post("restrictions", "W Utilities", "Restricted", UiToast.Level.WARN, UiToast.Icon.RESTRICTION, 1_000L);
		UiToast.post("invitations", "Invitation", "First", UiToast.Level.GOOD, UiToast.Icon.INVITATION, 1_100L);
		UiToast.post("invitations", "Invitation", "Second", UiToast.Level.GOOD, UiToast.Icon.INVITATION, 1_200L);
		assertEquals(java.util.List.of("Second", "Restricted"), UiToast.visible(1_300L).stream().map(UiToast::text).toList());
		UiToast.clear("restrictions");
		assertEquals("Second", UiToast.current(1_300L).text());
		assertEquals(1, UiToast.visible(1_300L).size());
	}

	@Test void topicsExpireIndependentlyAndSnapshotsRemainStable() {
		UiToast.post("invitations", "Invitation", "Waiting", UiToast.Level.GOOD, UiToast.Icon.INVITATION, 0L);
		UiToast.post("restrictions", "W Utilities", "Restricted", UiToast.Level.WARN, UiToast.Icon.RESTRICTION, 1_000L);
		var snapshot = UiToast.visible(1_001L);
		assertEquals("Restricted", UiToast.current(UiToast.DEFAULT_LIFETIME_MS).text());
		assertEquals(2, snapshot.size());
		assertNull(UiToast.current(UiToast.DEFAULT_LIFETIME_MS + 1_000L));
	}

	@Test void burstsKeepOnlyFourRecentTopics() {
		for (int i = 0; i < 10; i++) UiToast.post("topic-" + i, "Title", "notice-" + i,
			UiToast.Level.GOOD, UiToast.Icon.INFO, i);
		assertEquals(java.util.List.of("notice-9", "notice-8", "notice-7", "notice-6"),
			UiToast.visible(10L).stream().map(UiToast::text).toList());
	}

	@Test void iconsAreExistingNativeSixteenPixelAssets() throws Exception {
		for (UiToast.Icon icon : UiToast.Icon.values()) {
			var path = java.nio.file.Path.of("src/client/resources/assets/wwaypoints", icon.asset());
			var image = javax.imageio.ImageIO.read(path.toFile());
			assertNotNull(image, icon.asset());
			assertEquals(16, image.getWidth(), icon.asset());
			assertEquals(16, image.getHeight(), icon.asset());
		}
	}

	@Test void textWidthAdaptsToSmallScreens() {
		assertEquals(194, UiToastRenderer.contentWidth(320));
		assertEquals(124, UiToastRenderer.contentWidth(160));
		assertEquals(1, UiToastRenderer.contentWidth(0));
	}

	@Test void ordinaryCardsMatchVanillaMultilineSizeAndLongTextStillFits() {
		assertEquals(230, UiToastRenderer.panelWidth(320));
		assertEquals(160, UiToastRenderer.panelWidth(160));
		assertEquals(56, UiToastRenderer.panelHeight(21));
		assertEquals(56, UiToastRenderer.panelHeight(46));
		assertEquals(100, UiToastRenderer.panelHeight(90));
	}

	@Test void aRestrictionListKeepsItsParagraphGapAndFitsTheStandardCard() {
		var text = net.minecraft.util.FormattedCharSequence.codepoint('x', net.minecraft.network.chat.Style.EMPTY);
		var layout = UiToastTextLayout.of(java.util.List.of(text, net.minecraft.util.FormattedCharSequence.EMPTY, text, text), 9);
		assertEquals(java.util.List.of(0, 9, 13, 25), layout.offsets());
		assertEquals(34, layout.height());
		assertEquals(56, UiToastRenderer.panelHeight(9 + 3 + layout.height()));
	}

	@Test void cardsStartBelowVanillaToastsIncludingMultilineSlotReservations() {
		assertEquals(6, UiToastRenderer.stackTop(0));
		assertEquals(38, UiToastRenderer.stackTop(32));
		assertEquals(102, UiToastRenderer.stackTop(96));
		assertEquals(166, UiToastRenderer.stackTop(160));
		assertEquals(6, UiToastRenderer.stackTop(-1));
	}

	@Test void fadeIsOpaqueThroughTheMiddleAndInvisibleAtTheEnds() {
		assertEquals(0, UiToastRenderer.alphaFor(0f));
		assertEquals(255, UiToastRenderer.alphaFor(0.5f));
		assertEquals(0, UiToastRenderer.alphaFor(1f));
		for (float p = 0f; p <= 1f; p += 0.05f) {
			int alpha = UiToastRenderer.alphaFor(p);
			assertTrue(alpha >= 0 && alpha <= 255, "alpha out of range at " + p + ": " + alpha);
		}
	}

	@Test void fadeScalesAColoursOwnAlphaRatherThanReplacingIt() {
		// POPUP_PANEL_BG is 0xF0-opaque; at half fade it must not become opaque.
		int faded = UiToastRenderer.withAlpha(0xF0101010, 128);
		assertEquals(0x10, faded & 0xFF, "the colour channels must survive");
		int alpha = (faded >>> 24) & 0xFF;
		assertTrue(alpha < 0xF0, "fade must reduce the original alpha, got " + alpha);
		assertEquals(0xF0, (UiToastRenderer.withAlpha(0xF0101010, 255) >>> 24) & 0xFF);
	}
}
