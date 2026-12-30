package com.wwaypoints.legacy.gui.screens;

import com.wwaypoints.legacy.gui.GuiGraphics;
import com.wwaypoints.legacy.gui.components.Button;
import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.util.FormattedCharSequence;

import java.util.List;

/** 1.8.9 stand-in for Mojang's {@code ConfirmScreen}: a question with Yes and No. */
public class ConfirmScreen extends Screen {
	protected final BooleanConsumer callback;
	private final Component message;
	private final Component yesLabel;
	private final Component noLabel;
	private List<FormattedCharSequence> lines = List.of();

	public ConfirmScreen(BooleanConsumer callback, Component title, Component message) {
		this(callback, title, message, Component.literal("Yes"), Component.literal("No"));
	}

	public ConfirmScreen(BooleanConsumer callback, Component title, Component message, Component yes, Component no) {
		super(title);
		this.callback = callback;
		this.message = message;
		this.yesLabel = yes;
		this.noLabel = no;
	}

	@Override
	protected void init() {
		lines = font.split(message, width - 50);
		int y = Math.min(height / 6 + 96, height - 24);
		addRenderableWidget(Button.builder(yesLabel, button -> callback.accept(true)).bounds(width / 2 - 155, y, 150, 20).build());
		addRenderableWidget(Button.builder(noLabel, button -> callback.accept(false)).bounds(width / 2 + 5, y, 150, 20).build());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderBackground(graphics);
		graphics.drawCenteredString(font, title, width / 2, 70, 0xFFFFFFFF);
		int y = 90;
		for (FormattedCharSequence line : lines) {
			graphics.drawCenteredString(font, line, width / 2, y, 0xFFFFFFFF);
			y += font.lineHeight;
		}
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public boolean keyPressed(int key, int scancode, int modifiers) {
		if (key == com.wwaypoints.legacy.glfw.GLFW.GLFW_KEY_ESCAPE) {
			callback.accept(false);
			return true;
		}
		return super.keyPressed(key, scancode, modifiers);
	}

	/** fastutil's {@code BooleanConsumer}, which 1.8.9 doesn't ship. */
	@FunctionalInterface
	public interface BooleanConsumer {
		void accept(boolean value);
	}
}
