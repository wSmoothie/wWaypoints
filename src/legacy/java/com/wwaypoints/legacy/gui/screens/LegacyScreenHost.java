package com.wwaypoints.legacy.gui.screens;

import com.wwaypoints.legacy.client.Minecraft;
import com.wwaypoints.legacy.glfw.GLFW;
import com.wwaypoints.legacy.gui.GuiGraphics;
import com.wwaypoints.legacy.input.KeyCodes;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * A real 1.8.9 screen that shows one of the shared code's {@link Screen}s: it sizes and draws it, and turns LWJGL 2
 * input into Mojang-style calls (GLFW key numbers, double coordinates, releases, drags and scrolling).
 */
public final class LegacyScreenHost extends net.minecraft.client.gui.screen.Screen {
	private final Screen screen;
	private double lastMouseX = Double.NaN;
	private double lastMouseY = Double.NaN;
	private int heldButton = -1;

	public LegacyScreenHost(Screen screen) {
		this.screen = screen;
	}

	private static java.util.List<com.wwaypoints.legacy.util.FormattedCharSequence> queuedTooltip;
	private static int queuedTooltipX;
	private static int queuedTooltipY;

	/** A tooltip the shared code asks for outside a draw call; drawn at the end of this frame. */
	public static void queueTooltip(java.util.List<com.wwaypoints.legacy.util.FormattedCharSequence> lines, int x, int y) {
		queuedTooltip = lines;
		queuedTooltipX = x;
		queuedTooltipY = y;
	}

	public Screen screen() {
		return screen;
	}

	@Override
	public void init() {
		Keyboard.enableRepeatEvents(true);
		Minecraft shared = Minecraft.getInstance();
		shared.sync();
		screen.init(shared, width, height);
		screen.added();
	}

	/** Lets a popup resize the menu behind it too; opening again would only lay out the popup. */
	@Override
	public void resize(net.minecraft.client.Minecraft minecraft, int width, int height) {
		resize(width, height);
		Minecraft shared = Minecraft.getInstance();
		shared.sync();
		screen.resize(shared, width, height);
	}

	@Override
	public void removed() {
		Keyboard.enableRepeatEvents(false);
		screen.removed();
	}

	@Override
	public void tick() {
		screen.tick();
	}

	@Override
	public boolean shouldPauseGame() {
		return screen.isPauseScreen();
	}

	@Override
	public void render(int mouseX, int mouseY, float partialTick) {
		Minecraft shared = Minecraft.getInstance();
		GuiGraphics graphics = new GuiGraphics(minecraft);
		try {
			// Newer versions draw the backdrop before the window; windows that dim the world themselves override it
			screen.renderBackground(graphics, mouseX, mouseY, partialTick);
			screen.render(graphics, mouseX, mouseY, partialTick);
			if (queuedTooltip != null) {
				graphics.setTooltipForNextFrame(queuedTooltip, queuedTooltipX, queuedTooltipY);
				queuedTooltip = null;
			}
			graphics.renderDeferredTooltip(shared.font);
		} finally {
			graphics.finish();
			GuiGraphics.trace = false;
		}
	}

	/**
	 * Reads waiting mouse and keyboard events. 1.8.9 does this once a tick, so drags, scrolling and typing moved in 20 steps
	 * a second at any frame rate; newer versions do it every frame.
	 */
	public static void handleFrameInputs() {
		net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
		if (minecraft.screen instanceof LegacyScreenHost host) host.handleInputs();
	}

	// ---- mouse ----

	@Override
	public void handleMouse() {
		double x = Mouse.getEventX() * (double) width / minecraft.width;
		double y = fromTop(Mouse.getEventY(), minecraft.height, height);
		int button = Mouse.getEventButton();
		if (button >= 0) {
			if (Mouse.getEventButtonState()) {
				heldButton = button;
				screen.mouseClicked(x, y, button);
			} else {
				if (heldButton == button) heldButton = -1;
				screen.mouseReleased(x, y, button);
			}
		}
		int wheel = Mouse.getEventDWheel();
		if (wheel != 0) screen.mouseScrolled(x, y, notches(wheel));
		if (!Double.isNaN(lastMouseX) && (x != lastMouseX || y != lastMouseY)) {
			screen.mouseMoved(x, y);
			if (heldButton >= 0) screen.mouseDragged(x, y, heldButton, x - lastMouseX, y - lastMouseY);
		}
		lastMouseX = x;
		lastMouseY = y;
	}

	/** LWJGL counts rows from the bottom one, 0. Pixels map to the same GUI row the hover highlight uses. */
	static double fromTop(int eventY, int windowHeight, int guiHeight) {
		return (windowHeight - 1 - eventY) * (double) guiHeight / windowHeight;
	}

	/** LWJGL counts 120 per wheel notch, and touchpads send a few at a time; some replacements count whole notches. */
	private static double notches(int wheel) {
		return net.minecraft.client.Minecraft.IS_MAC || Math.abs(wheel) == 1 ? Math.signum(wheel) : wheel / 120.0;
	}

	// ---- keyboard ----

	@Override
	public void handleKeyboard() {
		int lwjglKey = Keyboard.getEventKey();
		char character = Keyboard.getEventCharacter();
		int glfwKey = KeyCodes.toGlfw(lwjglKey);
		int modifiers = modifiers();
		if (Keyboard.getEventKeyState()) {
			boolean handled = lwjglKey != 0 && screen.keyPressed(glfwKey, lwjglKey, modifiers);
			if (!handled && character >= ' ' && character != 127) screen.charTyped(character, modifiers);
		} else if (lwjglKey == 0) {
			// Alt codes, the emoji panel and input methods send characters without a key press
			if (character >= ' ' && character != 127) screen.charTyped(character, 0);
		} else {
			screen.keyReleased(glfwKey, lwjglKey, modifiers);
		}
		minecraft.handleGuiKeyBindings();
	}

	private static int modifiers() {
		int modifiers = 0;
		if (shiftDown()) modifiers |= GLFW.GLFW_MOD_SHIFT;
		if (controlDown()) modifiers |= GLFW.GLFW_MOD_CONTROL;
		if (altDown()) modifiers |= GLFW.GLFW_MOD_ALT;
		return modifiers;
	}

	static boolean shiftDown() {
		return down(Keyboard.KEY_LSHIFT, Keyboard.KEY_RSHIFT);
	}

	/** Control, or Command on macOS, like Mojang's {@code hasControlDown}. */
	static boolean controlDown() {
		if (net.minecraft.client.Minecraft.IS_MAC) return down(Keyboard.KEY_LMETA, Keyboard.KEY_RMETA);
		return down(Keyboard.KEY_LCONTROL, Keyboard.KEY_RCONTROL);
	}

	static boolean altDown() {
		return down(Keyboard.KEY_LMENU, Keyboard.KEY_RMENU);
	}

	// LWJGL 2 throws before the display creates the keyboard, as in unit tests
	private static boolean down(int left, int right) {
		return Keyboard.isCreated() && (Keyboard.isKeyDown(left) || Keyboard.isKeyDown(right));
	}

	/** 1.8.9's options-background dirt. */
	static void renderDirtBackground(int width, int height) {
		net.minecraft.client.gui.screen.Screen current = net.minecraft.client.Minecraft.getInstance().screen;
		if (current != null) current.drawBackgroundTexture(0);
	}
}
