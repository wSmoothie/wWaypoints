package com.wwaypoints.client.compat;

import com.mojang.blaze3d.platform.InputConstants;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
*///?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Normalizes Minecraft's scalar and event-object screen input generations. */
public abstract class CompatScreen extends Screen {
	//? if <1.21.9
	//private static final LegacyDoubleClickTracker LEGACY_DOUBLE_CLICKS = new LegacyDoubleClickTracker();

	protected CompatScreen(Component title) {
		super(title);
	}

	//? if (>=1.20.2 && <26) || ornithe {
	/**
	 * Skips the vanilla backdrop for a popup inside ScreenPopupHost, which has already drawn and dimmed the screen behind it.
	 *
	 * Before 1.21.6 Screen.render draws the backdrop, and our windows call it after painting their panel. From 1.20.5
	 * that blurred the panel itself, so its text could not be read; a client's stronger menu blur made it worse.
	 */
	@Override
	public void renderBackground(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		if (com.wwaypoints.client.screen.ScreenPopupHost.isRenderingHostedPopup()) return;
		super.renderBackground(graphics, mouseX, mouseY, delta);
	}
	//?}

	//? if >=26.4 {
	/*@Override
	public final void extractRenderState(GuiGraphicsExtractor extractor) {
		render(new GuiGraphics(extractor), extractor.mouseX(), extractor.mouseY(), extractor.partialTicks());
	}

	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		for (var child : children()) {
			if (child instanceof Renderable renderable) {
				GuiCompat.render(renderable, graphics, mouseX, mouseY, partialTick);
			}
		}
	}
	*///?} else if >=26.1 {
	/*@Override
	public final void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
		render(new GuiGraphics(extractor), mouseX, mouseY, partialTick);
	}

	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		for (var child : children()) {
			if (child instanceof Renderable renderable) {
				renderable.extractRenderState(graphics.extractor(), mouseX, mouseY, partialTick);
			}
		}
	}
	*///?}

	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event == null) return false;
		if (com.wwaypoints.client.screen.UiDropdown.handleGlobalClick(event, doubleClick)) return true;
		if (event.button() == 0) com.wwaypoints.client.screen.UiTextInputFocus.blurOutside(this, event.x(), event.y());
		//? if >=1.21.9 {
		return super.mouseClicked(event, doubleClick);
		//?} else {
		/*return InputCompat.withLegacyDoubleClick(doubleClick,
			() -> super.mouseClicked(event.x(), event.y(), event.button()));
		*///?}
	}

	public boolean mouseReleased(MouseButtonEvent event) {
        if (com.wwaypoints.client.screen.UiDropdown.handleGlobalRelease(event)) { setDragging(false); return true; }
		if (event == null) return false;
		//? if >=1.21.9 {
		return super.mouseReleased(event);
		//?} else
		//return super.mouseReleased(event.x(), event.y(), event.button());
	}

	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (com.wwaypoints.client.screen.UiDropdown.handleGlobalDrag(event)) return true;
		if (event == null) return false;
		//? if >=1.21.9 {
		return super.mouseDragged(event, dragX, dragY);
		//?} else
		//return super.mouseDragged(event.x(), event.y(), event.button(), dragX, dragY);
	}

	public boolean mouseScrolled(double mouseX, double mouseY,
        //? if >=1.20.2
        double deltaX,
        double deltaY) {
        if (com.wwaypoints.client.screen.UiDropdown.handleGlobalScroll(mouseX, mouseY, deltaY)) return true;
        //? if >=1.20.2 {
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
        //?} else {
        /*return super.mouseScrolled(mouseX, mouseY, deltaY);
        *///?}
    }

    public boolean keyPressed(KeyEvent event) {
		if (event == null) return false;
		//? if >=1.21.9 {
		return super.keyPressed(event);
		//?} else
		//return super.keyPressed(event.key(), event.scancode(), event.modifiers());
	}

	public boolean keyReleased(KeyEvent event) {
		if (event == null) return false;
		//? if >=1.21.9 {
		return super.keyReleased(event);
		//?} else
		//return super.keyReleased(event.key(), event.scancode(), event.modifiers());
	}

	public boolean charTyped(CharacterEvent event) {
		if (event == null) return false;
		//? if >=1.21.9 {
		return super.charTyped(event);
		//?} else
		//return super.charTyped(event.codepoint(), event.modifiers());
	}

	//? if <1.21.9 {
	/*@Override
	public boolean mouseClicked(double x, double y, int button) {
		Boolean forwardedDoubleClick = InputCompat.legacyDoubleClick();
		long nowMs = net.minecraft.Util.getMillis();
		boolean doubleClick = forwardedDoubleClick != null
			? forwardedDoubleClick
			: LEGACY_DOUBLE_CLICKS.isDoubleClick(nowMs, button, this);
		boolean handled = mouseClicked(mouseEvent(x, y, button), doubleClick);
		if (forwardedDoubleClick == null && handled) {
			LEGACY_DOUBLE_CLICKS.recordHandledClick(nowMs, button, this);
		}
		return handled;
	}

	@Override
	public boolean mouseReleased(double x, double y, int button) {
		return mouseReleased(mouseEvent(x, y, button));
	}

	@Override
	public boolean mouseDragged(double x, double y, int button, double dragX, double dragY) {
		return mouseDragged(mouseEvent(x, y, button), dragX, dragY);
	}

	@Override
	public boolean keyPressed(int key, int scancode, int modifiers) {
		return keyPressed(new KeyEvent(key, scancode, modifiers));
	}

	@Override
	public boolean keyReleased(int key, int scancode, int modifiers) {
		return keyReleased(new KeyEvent(key, scancode, modifiers));
	}

	@Override
	public boolean charTyped(char codepoint, int modifiers) {
		return charTyped(new CharacterEvent(codepoint, modifiers));
	}

	private static MouseButtonEvent mouseEvent(double x, double y, int button) {
		return new MouseButtonEvent(x, y, InputConstants.Type.MOUSE.getOrCreate(button));
	}
	*///?}
}
