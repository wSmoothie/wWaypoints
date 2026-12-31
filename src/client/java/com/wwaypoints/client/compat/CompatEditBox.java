package com.wwaypoints.client.compat;

import net.minecraft.client.gui.Font;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?}
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Edit-box counterpart of {@link CompatAbstractWidget}. */
public class CompatEditBox extends EditBox {
	public CompatEditBox(Font font, int x, int y, int width, int height, Component message) {
		super(font, x, y, width, height, message);
	}

	//? if >=26.4 {
	/*// Click routing needs a geometric hit test even after keyboard input.
	@Override
	public boolean isMouseOver(double x, double y) {
		return isActive() && areCoordinatesInRectangle(x, y);
	}

	@Override
	public final void extractWidgetRenderState(GuiGraphicsExtractor extractor) {
		renderWidget(new GuiGraphics(extractor), extractor.mouseX(), extractor.mouseY(), extractor.partialTicks());
	}

	public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.extractWidgetRenderState(graphics.extractor());
	}
	*///?} else if >=26.1 {
	/*@Override
	public final void extractWidgetRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
		renderWidget(new GuiGraphics(extractor), mouseX, mouseY, partialTick);
	}

	public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.extractWidgetRenderState(graphics.extractor(), mouseX, mouseY, partialTick);
	}
	*///?}

	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event == null) return false;
		//? if >=1.21.9 {
		return super.mouseClicked(event, doubleClick);
		//?} else
		//return super.mouseClicked(event.x(), event.y(), event.button());
	}

	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (event == null) return false;
		//? if >=1.21.9 {
		return super.mouseDragged(event, dragX, dragY);
		//?} else
		//return super.mouseDragged(event.x(), event.y(), event.button(), dragX, dragY);
	}

	//? if <1.21.9 {
	/*@Override public boolean mouseDragged(double x, double y, int button, double dragX, double dragY) {
		return mouseDragged(new MouseButtonEvent(x, y, com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(button)), dragX, dragY);
	}

	@Override public boolean mouseClicked(double x, double y, int button) {
		return mouseClicked(new MouseButtonEvent(x, y, com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(button)),
			Boolean.TRUE.equals(InputCompat.legacyDoubleClick()));
	}
	*///?}
}
