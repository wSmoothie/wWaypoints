package com.wwaypoints.legacy.gui.screens;

//? if ornithe {
/*import com.wwaypoints.legacy.gui.GuiGraphics;
import com.wwaypoints.legacy.gui.components.AbstractSliderButton;
import com.wwaypoints.legacy.gui.components.EditBox;
import com.wwaypoints.legacy.network.chat.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Clicks in 1.8.9's menus land where the highlight is and behave like newer versions'.
class ScreenInputTest {
	@Test
	void aClickIsOnTheSameRowAsTheHighlight() {
		int window = 720, scale = 3, gui = window / scale;
		for (int pixel = 0; pixel < window; pixel++) {
			int eventY = window - 1 - pixel;
			int highlighted = gui - eventY * gui / window - 1;
			assertEquals(highlighted, (int) Math.floor(LegacyScreenHost.fromTop(eventY, window, gui)), "pixel " + pixel);
		}
	}

	@Test
	void slidersAreSilentUntilLetGo() {
		// Playing a sound needs a running game, so this would fail if grabbing the slider clicked
		assertTrue(new Slider().mouseClicked(50, 5, 0));
	}

	@Test
	void clickingEmptySpaceKeepsTheFocusAndIsNotUsed() {
		Window window = new Window();
		window.addWidget(window.name);
		window.name.setFocused(true);
		assertFalse(window.mouseClicked(300, 300, 0));
		assertTrue(window.name.isFocused());
	}

	private static final class Window extends Screen {
		private final EditBox name = new EditBox(null, 0, 0, 100, 20, Component.literal("Name"));

		private Window() {
			super(Component.literal("Test"));
		}
	}

	private static final class Slider extends AbstractSliderButton {
		private Slider() {
			super(0, 0, 100, 10, Component.literal("Slider"), 0.0);
		}

		@Override
		protected void updateMessage() {
		}

		@Override
		protected void applyValue() {
		}

		@Override
		protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		}
	}
}
*///?}
