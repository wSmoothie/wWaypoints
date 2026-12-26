package com.wwaypoints.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.wwaypoints.client.compat.FlashbackInputCompat;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;

/**
 * Keeps this mod's keybinds from firing on another mod's modifier combination.
 *
 * <p>Vanilla {@link KeyMapping}s ignore modifiers entirely, so a bind on {@code B} also fires for
 * {@code Ctrl+B} and {@code Alt+B}. Mods built on modifier chords — Tweakeroo and MaLiLib being the
 * common case — therefore cannot share a key with wWaypoints without also creating a waypoint.
 *
 * <p>Shift is deliberately not treated as a blocking modifier: sneak plus quick-create is an
 * existing wWaypoints behavior (floating-waypoint removal and sneak-scoped creation), and treating
 * it as a chord prefix would silently remove that. Quick-create also accepts the configured
 * vanilla sneak key on its own, even when it is a chord prefix for other actions.
 * One add-on key (wTrapping's Toggle Sneak) also accepts modifiers so it can be used while sprinting or using
 * other hotkeys; it still requires a fresh press and never consumes or cancels another mod's native input.
 *
 * <p>A modifier held at the moment of the press is what matters, not one held when the tick later
 * drains the click, so presses are recorded from the native click hook and matched on consumption.
 */
public final class KeybindModifierGuard {
	/** Vanilla key names for the chord prefixes other mods build hotkeys from. */
	private static final String[] BLOCKING_MODIFIER_NAMES = {
		"key.keyboard.left.control",
		"key.keyboard.right.control",
		"key.keyboard.left.alt",
		"key.keyboard.right.alt",
		"key.keyboard.left.win",
		"key.keyboard.right.win"
	};

	enum Modifier { NONE, SNEAK_ONLY, OTHER }
	enum Action { STANDARD, QUICK_CREATE, FRESH_PRESS }

	private static final Map<Integer, AtomicInteger> SNEAK_PRESSES = new ConcurrentHashMap<>();
	private static final Map<Integer, AtomicInteger> MODIFIED_PRESSES = new ConcurrentHashMap<>();
	private static final Map<Integer, AtomicInteger> CAPTURED_PRESSES = new ConcurrentHashMap<>();
	private static final Set<Integer> CAPTURED_HELD_KEYS = ConcurrentHashMap.newKeySet();
	private static final ConcurrentLinkedQueue<Boolean> FRESH_PRESSES = new ConcurrentLinkedQueue<>();
	private static InputConstants.Key heldFreshPressKey;
	private static volatile KeyMapping freshPressMapping;

	private static volatile int[] modifierKeyValues;

	private KeybindModifierGuard() {
	}

	public static void setFreshPressMapping(KeyMapping mapping) {
		freshPressMapping = mapping;
	}

	/**
	 * Called from the native key-click hook for every in-game press. Mouse buttons are recorded too,
	 * because a binding on a side button is just as reachable from another mod's chord as a letter
	 * key is. Keyboard and mouse key values do not overlap on either input backend, so one map and
	 * one self-exclusion check cover both.
	 */
	public static void recordPress(InputConstants.Key key) {
		if (key == null) {
			return;
		}
		recordPress(key, KeyInputService.currentKey(freshPressMapping),
			modifierDown(key.getValue()), FlashbackInputCompat.keyboardCaptured());
	}

	static void recordPress(InputConstants.Key key, InputConstants.Key freshPressKey,
							Modifier modifier, boolean captured) {
		if (key == null) return;
		if (captured) {
			// Focus can leave before the tick drains this press; held polls must also wait for release.
			CAPTURED_PRESSES.computeIfAbsent(key.getValue(), value -> new AtomicInteger()).incrementAndGet();
			CAPTURED_HELD_KEYS.add(key.getValue());
		}
		if (key.equals(freshPressKey)) {
			// Native click events include keyboard repeats. Remember each event's decision so
			// a held key cannot toggle again, even when modifiers change before the next tick.
			FRESH_PRESSES.add(!key.equals(heldFreshPressKey));
			heldFreshPressKey = key;
		}
		if (modifier == Modifier.NONE) {
			return;
		}
		var presses = modifier == Modifier.SNEAK_ONLY ? SNEAK_PRESSES : MODIFIED_PRESSES;
		presses.computeIfAbsent(key.getValue(), value -> new AtomicInteger()).incrementAndGet();
	}

	public static void reset() {
		MODIFIED_PRESSES.clear();
		SNEAK_PRESSES.clear();
		CAPTURED_PRESSES.clear();
		CAPTURED_HELD_KEYS.clear();
		FRESH_PRESSES.clear();
		heldFreshPressKey = null;
	}

	public static void recordRelease(InputConstants.Key key) {
		if (key != null) CAPTURED_HELD_KEYS.remove(key.getValue());
		if (key != null && key.equals(heldFreshPressKey)) {
			heldFreshPressKey = null;
		}
	}

	/**
	 * Drains rejected clicks until an accepted press or the end of the queue.
	 * The fresh-press key additionally requires a new press, rather than a held-key repeat.
	 */
	public static boolean consumeClick(KeyMapping mapping) {
		return consumeClick(mapping, actionFor(mapping));
	}

	private static Action actionFor(KeyMapping mapping) {
		return mapping != null && mapping == freshPressMapping ? Action.FRESH_PRESS : Action.STANDARD;
	}

	static boolean consumeClick(KeyMapping mapping, Action action) {
		boolean freshPress = action == Action.FRESH_PRESS;
		if (mapping == null) {
			return false;
		}
		while (mapping.consumeClick()) {
			int bound = boundKeyValue(mapping);
			boolean modified = consumeRecordedPress(MODIFIED_PRESSES, bound)
				|| (consumeRecordedPress(SNEAK_PRESSES, bound) && action != Action.QUICK_CREATE);
			boolean captured = consumeRecordedPress(CAPTURED_PRESSES, bound)
				|| keyboardCaptured(bound);
			Boolean accepted = freshPress ? FRESH_PRESSES.poll() : null;
			if (captured) continue;
			if (freshPress) {
				if (accepted != null) {
					if (accepted) return true;
					continue;
				}
			}
			if (freshPress || !modified) return true;
		}
		return false;
	}

	/** Drains every queued click, reporting whether any accepted press was among them. */
	public static boolean drainClicks(KeyMapping mapping) {
		return drainClicks(mapping, actionFor(mapping));
	}

	static boolean drainClicks(KeyMapping mapping, Action action) {
		boolean clicked = false;
		while (consumeClick(mapping, action)) {
			clicked = true;
		}
		return clicked;
	}

	/** Blocks editor-owned input and modifier chords, excluding this binding's own modifier key. */
	public static boolean blockingModifierDown(KeyMapping mapping) {
		return modifierDown(boundKeyValue(mapping)) != Modifier.NONE;
	}

	static boolean blocksQuickCreate(KeyMapping mapping) {
		return modifierDown(boundKeyValue(mapping)) == Modifier.OTHER;
	}

	/** Same check for bindings stored as a raw key rather than a {@link KeyMapping}. */
	public static boolean blockingModifierDown(InputConstants.Key key) {
		return modifierDown(key != null ? key.getValue() : InputConstants.UNKNOWN.getValue()) != Modifier.NONE;
	}

	public static boolean keyboardCaptured(KeyMapping mapping) {
		return keyboardCaptured(boundKeyValue(mapping));
	}

	private static boolean keyboardCaptured(int keyValue) {
		return CAPTURED_HELD_KEYS.contains(keyValue) || FlashbackInputCompat.keyboardCaptured();
	}

	private static boolean consumeRecordedPress(Map<Integer, AtomicInteger> presses, int bound) {
		if (bound == InputConstants.UNKNOWN.getValue()) {
			return false;
		}
		AtomicInteger pending = presses.get(bound);
		if (pending == null) {
			return false;
		}
		while (true) {
			int current = pending.get();
			if (current <= 0) {
				presses.remove(bound, pending);
				return false;
			}
			if (pending.compareAndSet(current, current - 1)) {
				return true;
			}
		}
	}

	private static int boundKeyValue(KeyMapping mapping) {
		if (mapping == null) {
			return InputConstants.UNKNOWN.getValue();
		}
		try {
			InputConstants.Key key = InputConstants.getKey(mapping.saveString());
			return key != null ? key.getValue() : InputConstants.UNKNOWN.getValue();
		} catch (Throwable ignored) {
			// An unrecognized save string simply means we cannot exclude a self-bound modifier.
			return InputConstants.UNKNOWN.getValue();
		}
	}

	/**
	 * @param excludedKeyValue a key that must not block itself, so binding an action directly to a
	 *                         modifier key keeps working.
	 */
	private static Modifier modifierDown(int excludedKeyValue) {
		if (keyboardCaptured(excludedKeyValue)) return Modifier.OTHER;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.getWindow() == null) return Modifier.NONE;
		return classifyModifiers(excludedKeyValue, client.options == null ? null : client.options.keyShift,
			keyValue -> InputConstants.isKeyDown(client.getWindow(), keyValue));
	}

	static Modifier classifyModifiers(int excludedKeyValue, KeyMapping sneak, IntPredicate isDown) {
		Modifier result = Modifier.NONE;
		for (int keyValue : modifierKeyValues()) {
			if (keyValue == InputConstants.UNKNOWN.getValue() || keyValue == excludedKeyValue) {
				continue;
			}
			try {
				if (isDown.test(keyValue)) {
					if (keyValue != boundKeyValue(sneak)) return Modifier.OTHER;
					result = Modifier.SNEAK_ONLY;
				}
			} catch (Throwable ignored) {
				// Keep vanilla behavior for input backends that cannot poll this key.
			}
		}
		return result;
	}

	private static int[] modifierKeyValues() {
		int[] cached = modifierKeyValues;
		if (cached != null) {
			return cached;
		}
		int[] resolved = new int[BLOCKING_MODIFIER_NAMES.length];
		for (int index = 0; index < BLOCKING_MODIFIER_NAMES.length; index++) {
			int value = InputConstants.UNKNOWN.getValue();
			try {
				InputConstants.Key key = InputConstants.getKey(BLOCKING_MODIFIER_NAMES[index]);
				if (key != null) {
					value = key.getValue();
				}
			} catch (Throwable ignored) {
				// This target does not expose the name; the remaining modifiers still apply.
			}
			resolved[index] = value;
		}
		modifierKeyValues = resolved;
		return resolved;
	}
}
