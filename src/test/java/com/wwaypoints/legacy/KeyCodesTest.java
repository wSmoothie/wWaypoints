package com.wwaypoints.legacy;

//? if ornithe {
/*import com.wwaypoints.legacy.glfw.GLFW;
import com.wwaypoints.legacy.input.KeyCodes;
import org.junit.jupiter.api.Test;
import org.lwjgl.input.Keyboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 1.8.9 input: LWJGL 2 keyboard codes and GLFW key numbers map onto each other.
class KeyCodesTest {
	@Test
	void lettersAndDigitsMatchLwjgl() {
		for (char c = 'A'; c <= 'Z'; c++) {
			int lwjgl = Keyboard.getKeyIndex(String.valueOf(c));
			assertEquals(c, KeyCodes.toGlfw(lwjgl), "letter " + c);
			assertEquals(lwjgl, KeyCodes.toLwjgl(c), "letter " + c);
		}
		for (int d = 0; d <= 9; d++) {
			int lwjgl = Keyboard.getKeyIndex(String.valueOf(d));
			assertEquals(GLFW.GLFW_KEY_0 + d, KeyCodes.toGlfw(lwjgl), "digit " + d);
		}
	}

	@Test
	void controlKeysMatchLwjgl() {
		int[][] pairs = {
			{Keyboard.KEY_ESCAPE, GLFW.GLFW_KEY_ESCAPE}, {Keyboard.KEY_RETURN, GLFW.GLFW_KEY_ENTER},
			{Keyboard.KEY_BACK, GLFW.GLFW_KEY_BACKSPACE}, {Keyboard.KEY_TAB, GLFW.GLFW_KEY_TAB},
			{Keyboard.KEY_SPACE, GLFW.GLFW_KEY_SPACE}, {Keyboard.KEY_LSHIFT, GLFW.GLFW_KEY_LEFT_SHIFT},
			{Keyboard.KEY_RSHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT}, {Keyboard.KEY_LCONTROL, GLFW.GLFW_KEY_LEFT_CONTROL},
			{Keyboard.KEY_LMENU, GLFW.GLFW_KEY_LEFT_ALT}, {Keyboard.KEY_UP, GLFW.GLFW_KEY_UP},
			{Keyboard.KEY_DOWN, GLFW.GLFW_KEY_DOWN}, {Keyboard.KEY_LEFT, GLFW.GLFW_KEY_LEFT},
			{Keyboard.KEY_RIGHT, GLFW.GLFW_KEY_RIGHT}, {Keyboard.KEY_DELETE, GLFW.GLFW_KEY_DELETE},
			{Keyboard.KEY_HOME, GLFW.GLFW_KEY_HOME}, {Keyboard.KEY_END, GLFW.GLFW_KEY_END},
			{Keyboard.KEY_F1, GLFW.GLFW_KEY_F1}, {Keyboard.KEY_F12, GLFW.GLFW_KEY_F12},
			{Keyboard.KEY_MINUS, GLFW.GLFW_KEY_MINUS}, {Keyboard.KEY_NUMPAD0, GLFW.GLFW_KEY_KP_0},
		};
		for (int[] pair : pairs) {
			assertEquals(pair[1], KeyCodes.toGlfw(pair[0]), Keyboard.getKeyName(pair[0]));
			assertEquals(pair[0], KeyCodes.toLwjgl(pair[1]), Keyboard.getKeyName(pair[0]));
		}
	}

	@Test
	void everyMappedKeyRoundTrips() {
		for (int lwjgl = 1; lwjgl < 256; lwjgl++) {
			int glfw = KeyCodes.toGlfw(lwjgl);
			if (glfw != GLFW.GLFW_KEY_UNKNOWN) assertEquals(lwjgl, KeyCodes.toLwjgl(glfw), Keyboard.getKeyName(lwjgl));
		}
	}

	@Test
	void unknownKeysAndMouseBindings() {
		assertEquals(0, KeyCodes.toLwjgl(GLFW.GLFW_KEY_UNKNOWN));
		assertEquals(0, KeyCodes.toLwjgl(100_000));
		assertEquals(GLFW.GLFW_KEY_UNKNOWN, KeyCodes.toGlfw(0));
		assertEquals(GLFW.GLFW_KEY_UNKNOWN, KeyCodes.toGlfw(999));
		for (int button = 0; button < 5; button++) {
			int binding = KeyCodes.mouseToBinding(button);
			assertTrue(KeyCodes.isMouseBinding(binding));
			assertEquals(button, KeyCodes.bindingToMouse(binding));
		}
		assertFalse(KeyCodes.isMouseBinding(Keyboard.KEY_A));
	}
}
*///?}
