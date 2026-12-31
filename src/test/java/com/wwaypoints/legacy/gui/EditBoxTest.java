package com.wwaypoints.legacy.gui;

//? if ornithe {
/*import com.wwaypoints.legacy.glfw.GLFW;
import com.wwaypoints.legacy.gui.components.EditBox;
import com.wwaypoints.legacy.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.input.Keyboard;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The 1.8.9 text box with keys held down, which LWJGL 2 keeps as shared keyboard state.
class EditBoxTest {
	private final EditBox box = new EditBox(null, 0, 0, 100, 20, Component.literal("Name"));

	@BeforeEach
	void open() throws Exception {
		created(true);
		box.setFocused(true);
		box.setValue("Home");
	}

	@AfterEach
	void releaseKeys() throws Exception {
		for (int key : new int[] {Keyboard.KEY_LSHIFT, Keyboard.KEY_LCONTROL, Keyboard.KEY_RMENU}) hold(key, false);
		created(false);
	}

	@Test
	void deletingWithShiftHeldSelectsNothing() throws Exception {
		hold(Keyboard.KEY_LSHIFT, true);
		box.keyPressed(GLFW.GLFW_KEY_BACKSPACE, 0, 0);
		assertEquals("Hom", box.getValue());
		assertEquals("", box.getHighlighted());
		box.keyPressed(GLFW.GLFW_KEY_BACKSPACE, 0, 0);
		assertEquals("Ho", box.getValue());
	}

	@Test
	void altGrLettersAreNotShortcuts() throws Exception {
		hold(Keyboard.KEY_LCONTROL, true);
		assertTrue(box.keyPressed(GLFW.GLFW_KEY_A, 0, 0));
		assertEquals("Home", box.getHighlighted());
		box.setValue("Home");
		hold(Keyboard.KEY_RMENU, true);
		assertFalse(box.keyPressed(GLFW.GLFW_KEY_A, 0, 0));
		assertEquals("", box.getHighlighted());
	}

	@Test
	void shorteningTheLimitMovesTheCursorBack() {
		box.setMaxLength(2);
		assertEquals("Ho", box.getValue());
		assertEquals("", box.getHighlighted());
		box.insertText("");
		assertEquals("Ho", box.getValue());
	}

	private static void hold(int key, boolean down) throws Exception {
		Field field = Keyboard.class.getDeclaredField("keyDownBuffer");
		field.setAccessible(true);
		((ByteBuffer) field.get(null)).put(key, (byte) (down ? 1 : 0));
	}

	private static void created(boolean value) throws Exception {
		Field field = Keyboard.class.getDeclaredField("created");
		field.setAccessible(true);
		field.setBoolean(null, value);
	}
}
*///?}
