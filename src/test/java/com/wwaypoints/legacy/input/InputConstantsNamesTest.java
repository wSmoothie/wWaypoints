package com.wwaypoints.legacy.input;

//? if ornithe {
/*import com.wwaypoints.legacy.glfw.GLFW;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// 1.8.9 key names must match Mojang's spelling, so key bindings saved here read the same on newer versions.
class InputConstantsNamesTest {
	@Test
	void keypadAndWindowsKeysUseMojangSpelling() {
		assertEquals("key.keyboard.keypad.1", InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_KP_1).getName());
		assertEquals("key.keyboard.keypad.enter", InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_KP_ENTER).getName());
		assertEquals("key.keyboard.left.win", InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_LEFT_SUPER).getName());
		assertEquals("key.keyboard.right.win", InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_RIGHT_SUPER).getName());
	}

	@Test
	void otherKeysKeepTheirNames() {
		assertEquals("key.keyboard.left.shift", InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_LEFT_SHIFT).getName());
		assertEquals("key.keyboard.page.up", InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_PAGE_UP).getName());
		assertEquals("key.keyboard.m", InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_M).getName());
	}

	@Test
	void labelsReadLikeNewerVersions() {
		assertEquals("-", label(GLFW.GLFW_KEY_MINUS));
		assertEquals("[", label(GLFW.GLFW_KEY_LEFT_BRACKET));
		assertEquals("M", label(GLFW.GLFW_KEY_M));
		assertEquals("7", label(GLFW.GLFW_KEY_KP_7));
		assertEquals("+", label(GLFW.GLFW_KEY_KP_ADD));
		assertEquals("Up Arrow", label(GLFW.GLFW_KEY_UP));
		assertEquals("Space", label(GLFW.GLFW_KEY_SPACE));
		assertEquals("Left Shift", label(GLFW.GLFW_KEY_LEFT_SHIFT));
		assertEquals("Not Bound", InputConstants.UNKNOWN.getDisplayName().getString());
	}

	@Test
	void keysWithoutAGlfwNumberStayBound() {
		// 86 is the extra key left of Z on European keyboards, 100 is F13
		for (int code : new int[] {86, 100}) {
			InputConstants.Key key = KeyMapping.fromBindingCode(code);
			assertEquals(code, KeyMapping.toBindingCode(key));
			assertEquals(key, InputConstants.getKey(key.getName()));
		}
		assertEquals("F13", KeyMapping.fromBindingCode(100).getDisplayName().getString());
		assertEquals("\u00C9", KeyMapping.fromBindingCode(256 + '\u00E9').getDisplayName().getString());
	}

	private static String label(int key) {
		return InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
	}

	@Test
	void bothSpellingsReadBack() {
		assertEquals(GLFW.GLFW_KEY_KP_1, InputConstants.getKey("key.keyboard.keypad.1").getValue());
		assertEquals(GLFW.GLFW_KEY_KP_1, InputConstants.getKey("key.keyboard.kp.1").getValue());
		assertEquals(GLFW.GLFW_KEY_LEFT_SUPER, InputConstants.getKey("key.keyboard.left.win").getValue());
		assertEquals(GLFW.GLFW_KEY_LEFT_SUPER, InputConstants.getKey("key.keyboard.left.super").getValue());
	}
}
*///?}
