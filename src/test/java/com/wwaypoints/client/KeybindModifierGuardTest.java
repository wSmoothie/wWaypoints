package com.wwaypoints.client;

import com.wwaypoints.client.KeybindModifierGuard.Action;
import com.wwaypoints.client.KeybindModifierGuard.Modifier;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The modifier guard resolves its chord prefixes through vanilla's key-name registry rather than
 * hard-coded key codes, because 26.3 moved from GLFW codes to SDL scancodes. If one of those names
 * ever stops resolving the guard would quietly stop blocking that modifier, so the names are
 * pinned here.
 */
class KeybindModifierGuardTest {
	//? if >=1.21.9 {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
		Identifier.fromNamespaceAndPath("wwaypoints", "modifier_guard_test")
	);
	//?} else
	//private static final String CATEGORY = "key.categories.wwaypoints.modifier_guard_test";

	@BeforeEach
	@AfterEach
	void clearPendingPresses() {
		KeyMapping.releaseAll();
		KeybindModifierGuard.reset();
	}

	private static final String[] MODIFIER_NAMES = {
		"key.keyboard.left.control",
		"key.keyboard.right.control",
		"key.keyboard.left.alt",
		"key.keyboard.right.alt",
		"key.keyboard.left.win",
		"key.keyboard.right.win"
	};

	@Test
	void everyBlockingModifierNameResolvesToADistinctKey() {
		Set<Integer> values = new LinkedHashSet<>();
		for (String name : MODIFIER_NAMES) {
			InputConstants.Key key = InputConstants.getKey(name);
			assertNotEquals(
				InputConstants.UNKNOWN,
				key,
				"vanilla no longer knows '" + name + "'; the modifier guard would stop blocking it"
			);
			assertTrue(values.add(key.getValue()), "duplicate key value for " + name);
		}
		assertEquals(MODIFIER_NAMES.length, values.size());
	}

	@Test
	void shiftIsNotABlockingModifier() {
		// Sneak plus quick-create is existing wWaypoints behaviour (floating-waypoint removal and
		// sneak-scoped creation), so shift must never be treated as a chord prefix.
		for (String name : MODIFIER_NAMES) {
			assertNotEquals("key.keyboard.left.shift", name);
			assertNotEquals("key.keyboard.right.shift", name);
		}
	}

	@Test
	void toggleSneakAcceptsModifiedPressesButIgnoresRepeatsUntilRelease() {
		InputConstants.Key key = InputConstants.getKey("key.keyboard.b");
		KeyMapping toggle = mapping("key.wwaypoints.test.modified_toggle", key);

		press(toggle, key, key, true);
		press(toggle, key, key, true);
		assertTrue(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));
		assertFalse(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));

		KeybindModifierGuard.recordRelease(key);
		press(toggle, key, key, true);
		assertTrue(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));
		assertFalse(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));
	}

	@Test
	void modifierChangesDuringHoldCannotProduceAnotherToggle() {
		InputConstants.Key key = InputConstants.getKey("key.keyboard.b");
		KeyMapping toggle = mapping("key.wwaypoints.test.changing_modifiers", key);

		press(toggle, key, key, true);
		press(toggle, key, key, false);
		press(toggle, key, key, true);
		assertTrue(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));
		assertFalse(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));

		KeybindModifierGuard.recordRelease(key);
		press(toggle, key, key, false);
		assertTrue(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));
	}

	@Test
	void otherActionsStillRejectModifiedPressesAndDrainThemBeforeAcceptedPresses() {
		InputConstants.Key key = InputConstants.getKey("key.keyboard.j");
		InputConstants.Key toggleKey = InputConstants.getKey("key.keyboard.b");
		KeyMapping action = mapping("key.wwaypoints.test.guarded_action", key);

		press(action, key, toggleKey, true);
		assertFalse(KeybindModifierGuard.consumeClick(action, Action.STANDARD));
		assertFalse(action.consumeClick());

		press(action, key, toggleKey, true);
		press(action, key, toggleKey, false);
		assertTrue(KeybindModifierGuard.consumeClick(action, Action.STANDARD));
		assertFalse(KeybindModifierGuard.consumeClick(action, Action.STANDARD));
	}

	@Test
	void focusResetClearsRepeatSuppressionAndStalePressDecisions() {
		InputConstants.Key key = InputConstants.getKey("key.mouse.left");
		KeyMapping toggle = mapping("key.wwaypoints.test.mouse_toggle", key);

		press(toggle, key, key, true);
		press(toggle, key, key, false);
		KeyMapping.releaseAll();
		KeybindModifierGuard.reset();
		assertFalse(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));

		press(toggle, key, key, true);
		assertTrue(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));
		assertFalse(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));
	}

	@Test
	void typingPressesAreDiscardedEvenAfterTheEditorLosesFocus() {
		InputConstants.Key key = InputConstants.getKey("key.keyboard.j");
		KeyMapping action = mapping("key.wwaypoints.test.editor_typing", key);
		press(action, key, null, false, true);
		KeybindModifierGuard.recordRelease(key);
		assertFalse(KeybindModifierGuard.consumeClick(action, Action.STANDARD));
		assertFalse(action.consumeClick());

		press(action, key, null, false);
		assertTrue(KeybindModifierGuard.consumeClick(action, Action.STANDARD));
	}

	@Test
	void typingBlocksToggleSneakIncludingItsModifierException() {
		InputConstants.Key key = InputConstants.getKey("key.keyboard.b");
		KeyMapping toggle = mapping("key.wwaypoints.test.editor_toggle", key);
		press(toggle, key, key, true, true);
		press(toggle, key, key, false, true);
		assertFalse(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));
		KeybindModifierGuard.recordRelease(key);
		press(toggle, key, key, true);
		assertTrue(KeybindModifierGuard.consumeClick(toggle, Action.FRESH_PRESS));
	}

	@Test
	void aKeyPressedWhileTypingCannotBecomeAHeldCreateActionOnBlur() {
		InputConstants.Key key = InputConstants.getKey("key.keyboard.j");
		KeyMapping action = mapping("key.wwaypoints.test.editor_held", key);
		press(action, key, null, false, true);
		assertTrue(KeybindModifierGuard.keyboardCaptured(action));
		assertTrue(KeybindModifierGuard.blockingModifierDown(key));
		assertFalse(KeybindModifierGuard.drainClicks(action));
		assertTrue(KeybindModifierGuard.keyboardCaptured(action));
		KeybindModifierGuard.recordRelease(key);
		assertFalse(KeybindModifierGuard.keyboardCaptured(action));
	}

	@Test
	void focusResetClearsCapturedKeyMetadata() {
		InputConstants.Key key = InputConstants.getKey("key.keyboard.j");
		KeyMapping action = mapping("key.wwaypoints.test.editor_reset", key);
		press(action, key, null, false, true);
		KeyMapping.releaseAll();
		KeybindModifierGuard.reset();
		assertFalse(KeybindModifierGuard.keyboardCaptured(action));
		press(action, key, null, false);
		assertTrue(KeybindModifierGuard.consumeClick(action, Action.STANDARD));
	}

	@Test
	void onlyQuickCreateAcceptsTheConfiguredSneakModifierAtPressTime() {
		var ctrl = InputConstants.getKey("key.keyboard.left.control");
		var key = InputConstants.getKey("key.keyboard.j");
		var sneak = mapping("key.wwaypoints.test.sneak", ctrl);
		var create = mapping("key.wwaypoints.test.preset", key);
		var modifier = KeybindModifierGuard.classifyModifiers(key.getValue(), sneak, value -> value == ctrl.getValue());
		assertEquals(Modifier.SNEAK_ONLY, modifier);
		KeybindModifierGuard.recordPress(key, null, modifier, false);
		queueClick(create);
		KeybindModifierGuard.recordRelease(ctrl);
		assertTrue(KeybindModifierGuard.drainClicks(create, Action.QUICK_CREATE));

		KeybindModifierGuard.recordPress(key, null, modifier, false);
		queueClick(create);
		assertFalse(KeybindModifierGuard.consumeClick(create, Action.STANDARD));
		KeybindModifierGuard.recordPress(key, null, modifier, true);
		queueClick(create);
		assertTrue(KeybindModifierGuard.blocksQuickCreate(create));
		KeybindModifierGuard.recordRelease(key);
		assertFalse(KeybindModifierGuard.drainClicks(create, Action.QUICK_CREATE));
	}

	@Test
	void extraModifiersAndTheOppositeControlKeyStillBlockPainting() {
		int left = InputConstants.getKey("key.keyboard.left.control").getValue();
		int right = InputConstants.getKey("key.keyboard.right.control").getValue();
		int alt = InputConstants.getKey("key.keyboard.left.alt").getValue();
		int key = InputConstants.getKey("key.keyboard.j").getValue();
		var sneak = mapping("key.wwaypoints.test.hold", InputConstants.getKey("key.keyboard.left.control"));
		assertEquals(Modifier.OTHER, KeybindModifierGuard.classifyModifiers(key, sneak, v -> v == left || v == alt));
		assertEquals(Modifier.OTHER, KeybindModifierGuard.classifyModifiers(key, sneak, v -> v == right));
		assertEquals(Modifier.NONE, KeybindModifierGuard.classifyModifiers(left, sneak, v -> v == left));
		sneak.setKey(InputConstants.getKey("key.keyboard.left.shift"));
		assertEquals(Modifier.OTHER, KeybindModifierGuard.classifyModifiers(key, sneak, v -> v == left));
	}

	private static void press(KeyMapping mapping, InputConstants.Key key, InputConstants.Key toggleKey, boolean modified) {
		press(mapping, key, toggleKey, modified, false);
	}

	private static void press(KeyMapping mapping, InputConstants.Key key, InputConstants.Key toggleKey,
							  boolean modified, boolean captured) {
		// Unit tests do not apply mixins; supply the native hook's input explicitly.
		KeybindModifierGuard.recordPress(key, toggleKey, modified ? Modifier.OTHER : Modifier.NONE, captured);
		queueClick(mapping);
	}

	private static void queueClick(KeyMapping mapping) {
		// Native loader dispatch needs a real Minecraft instance to poll active modifiers.
		// This test supplies that decision above; inject only the native click it would queue.
		try {
			var clicks = KeyMapping.class.getDeclaredField("clickCount");
			clicks.setAccessible(true);
			clicks.setInt(mapping, clicks.getInt(mapping) + 1);
		} catch (ReflectiveOperationException error) {
			throw new AssertionError("Cannot queue native key press fixture", error);
		}
	}

	private static KeyMapping mapping(String name, InputConstants.Key key) {
		return new KeyMapping(name, key.getType(), key.getValue(), CATEGORY);
	}
}
