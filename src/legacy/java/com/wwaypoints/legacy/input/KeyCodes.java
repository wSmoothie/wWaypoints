package com.wwaypoints.legacy.input;

import com.wwaypoints.legacy.glfw.GLFW;

import java.util.Arrays;

/**
 * Translates between GLFW key numbers (what the shared code uses) and LWJGL 2's keyboard codes (what 1.8.9 uses). 1.8.9
 * stores mouse buttons in key bindings as {@code button - 100}.
 */
public final class KeyCodes {
	private static final int[] GLFW_TO_LWJGL = new int[400];
	private static final int[] LWJGL_TO_GLFW = new int[256];

	static {
		Arrays.fill(GLFW_TO_LWJGL, 0);
		Arrays.fill(LWJGL_TO_GLFW, GLFW.GLFW_KEY_UNKNOWN);
		map(GLFW.GLFW_KEY_ESCAPE, 1);
		for (int i = 1; i <= 9; i++) map(GLFW.GLFW_KEY_0 + i, 1 + i);
		map(GLFW.GLFW_KEY_0, 11);
		map(GLFW.GLFW_KEY_MINUS, 12);
		map(GLFW.GLFW_KEY_EQUAL, 13);
		map(GLFW.GLFW_KEY_BACKSPACE, 14);
		map(GLFW.GLFW_KEY_TAB, 15);
		String row1 = "QWERTYUIOP";
		for (int i = 0; i < row1.length(); i++) map(row1.charAt(i), 16 + i);
		map(GLFW.GLFW_KEY_LEFT_BRACKET, 26);
		map(GLFW.GLFW_KEY_RIGHT_BRACKET, 27);
		map(GLFW.GLFW_KEY_ENTER, 28);
		map(GLFW.GLFW_KEY_LEFT_CONTROL, 29);
		String row2 = "ASDFGHJKL";
		for (int i = 0; i < row2.length(); i++) map(row2.charAt(i), 30 + i);
		map(GLFW.GLFW_KEY_SEMICOLON, 39);
		map(GLFW.GLFW_KEY_APOSTROPHE, 40);
		map(GLFW.GLFW_KEY_GRAVE_ACCENT, 41);
		map(GLFW.GLFW_KEY_LEFT_SHIFT, 42);
		map(GLFW.GLFW_KEY_BACKSLASH, 43);
		String row3 = "ZXCVBNM";
		for (int i = 0; i < row3.length(); i++) map(row3.charAt(i), 44 + i);
		map(GLFW.GLFW_KEY_COMMA, 51);
		map(GLFW.GLFW_KEY_PERIOD, 52);
		map(GLFW.GLFW_KEY_SLASH, 53);
		map(GLFW.GLFW_KEY_RIGHT_SHIFT, 54);
		map(GLFW.GLFW_KEY_KP_MULTIPLY, 55);
		map(GLFW.GLFW_KEY_LEFT_ALT, 56);
		map(GLFW.GLFW_KEY_SPACE, 57);
		map(GLFW.GLFW_KEY_CAPS_LOCK, 58);
		for (int i = 0; i < 10; i++) map(GLFW.GLFW_KEY_F1 + i, 59 + i);
		map(GLFW.GLFW_KEY_NUM_LOCK, 69);
		map(GLFW.GLFW_KEY_SCROLL_LOCK, 70);
		map(GLFW.GLFW_KEY_KP_7, 71);
		map(GLFW.GLFW_KEY_KP_8, 72);
		map(GLFW.GLFW_KEY_KP_9, 73);
		map(GLFW.GLFW_KEY_KP_SUBTRACT, 74);
		map(GLFW.GLFW_KEY_KP_4, 75);
		map(GLFW.GLFW_KEY_KP_5, 76);
		map(GLFW.GLFW_KEY_KP_6, 77);
		map(GLFW.GLFW_KEY_KP_ADD, 78);
		map(GLFW.GLFW_KEY_KP_1, 79);
		map(GLFW.GLFW_KEY_KP_2, 80);
		map(GLFW.GLFW_KEY_KP_3, 81);
		map(GLFW.GLFW_KEY_KP_0, 82);
		map(GLFW.GLFW_KEY_KP_DECIMAL, 83);
		map(GLFW.GLFW_KEY_F11, 87);
		map(GLFW.GLFW_KEY_F12, 88);
		map(GLFW.GLFW_KEY_KP_EQUAL, 141);
		map(GLFW.GLFW_KEY_KP_ENTER, 156);
		map(GLFW.GLFW_KEY_RIGHT_CONTROL, 157);
		map(GLFW.GLFW_KEY_KP_DIVIDE, 181);
		map(GLFW.GLFW_KEY_PRINT_SCREEN, 183);
		map(GLFW.GLFW_KEY_RIGHT_ALT, 184);
		map(GLFW.GLFW_KEY_PAUSE, 197);
		map(GLFW.GLFW_KEY_HOME, 199);
		map(GLFW.GLFW_KEY_UP, 200);
		map(GLFW.GLFW_KEY_PAGE_UP, 201);
		map(GLFW.GLFW_KEY_LEFT, 203);
		map(GLFW.GLFW_KEY_RIGHT, 205);
		map(GLFW.GLFW_KEY_END, 207);
		map(GLFW.GLFW_KEY_DOWN, 208);
		map(GLFW.GLFW_KEY_PAGE_DOWN, 209);
		map(GLFW.GLFW_KEY_INSERT, 210);
		map(GLFW.GLFW_KEY_DELETE, 211);
		map(GLFW.GLFW_KEY_LEFT_SUPER, 219);
		map(GLFW.GLFW_KEY_RIGHT_SUPER, 220);
		map(GLFW.GLFW_KEY_MENU, 221);
	}

	private KeyCodes() {
	}

	private static void map(int glfw, int lwjgl) {
		GLFW_TO_LWJGL[glfw] = lwjgl;
		LWJGL_TO_GLFW[lwjgl] = glfw;
	}

	/** LWJGL 2 code for a GLFW key, or 0 ("none") if there is no match. */
	public static int toLwjgl(int glfwKey) {
		return glfwKey >= 0 && glfwKey < GLFW_TO_LWJGL.length ? GLFW_TO_LWJGL[glfwKey] : 0;
	}

	/** GLFW key for an LWJGL 2 code, or {@link GLFW#GLFW_KEY_UNKNOWN}. */
	public static int toGlfw(int lwjglKey) {
		return lwjglKey > 0 && lwjglKey < LWJGL_TO_GLFW.length ? LWJGL_TO_GLFW[lwjglKey] : GLFW.GLFW_KEY_UNKNOWN;
	}

	/** 1.8.9 key-binding code for a mouse button. */
	public static int mouseToBinding(int button) {
		return button - 100;
	}

	public static boolean isMouseBinding(int bindingCode) {
		return bindingCode < 0;
	}

	public static int bindingToMouse(int bindingCode) {
		return bindingCode + 100;
	}
}
