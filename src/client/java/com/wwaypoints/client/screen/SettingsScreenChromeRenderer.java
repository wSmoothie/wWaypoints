package com.wwaypoints.client.screen;

import com.wwaypoints.client.compat.WidgetVisibility;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;

final class SettingsScreenChromeRenderer {
	private SettingsScreenChromeRenderer() {
	}

    static boolean drawsSharedFocusOutline(AbstractWidget widget) {
        return widget != null && !(widget instanceof OffsetEditBox box && box.glassyChrome)
            && !(widget instanceof HideWaypointCycleEditor)
            && !(widget instanceof PresetColorPaletteWidget)
            && !(widget instanceof AbstractSliderButton)
            && !(widget instanceof UiRangeSlider)
            && !(widget instanceof SettingsRevertButton)
            && !(widget instanceof SettingsRestrictionLock);
    }

	static void renderFocusOutlines(SettingsScreen screen, GuiGraphics guiGraphics, int mouseX, int mouseY) {
		for (GuiEventListener child : screen.children()) {
			if (!(child instanceof AbstractWidget widget) || widget == screen.settingsSearchBox
				|| !drawsSharedFocusOutline(widget) || !WidgetVisibility.get(widget) || !widget.active) continue;
			WidgetClip clip = widgetClip(screen, widget);
			boolean hovered = widget.isMouseOver(mouseX, mouseY) && (clip == null || clip.contains(mouseX, mouseY));
			if (!hovered && !widget.isFocused()) continue;
			if (clip != null) {
				if (!clip.intersects(widget.getY(), widget.getHeight())) continue;
				guiGraphics.enableScissor(clip.left(), clip.top(), clip.right(), clip.bottom());
			}
			UiRenderUtil.renderCleanOutline(guiGraphics, widget.getX() - 1, widget.getY() - 1,
				widget.getWidth() + 2, widget.getHeight() + 2, -2142463233);
			if (clip != null) guiGraphics.disableScissor();
		}
	}

	static WidgetClip widgetClip(SettingsScreen screen, AbstractWidget widget) {
		if (screen.composerPropsScrollWidgets.contains(widget)) {
			return new WidgetClip(screen.composerPropsPanelX, screen.composerPropsScrollTop,
				screen.composerPropsPanelX + screen.composerPropsPanelW, screen.composerPropsScrollBottom);
		}
		if (screen.contentBaseY.containsKey(widget)) {
			return new WidgetClip(screen.panelLeft - 6, screen.contentTop, screen.panelRight + 6, screen.contentBottom);
		}
		return null;
	}

	record WidgetClip(int left, int top, int right, int bottom) {
		boolean contains(int x, int y) {
			return x >= left && x < right && y >= top && y < bottom;
		}

		boolean intersects(int y, int height) {
			return y < bottom && y + height > top;
		}
	}

	static void renderTooltips(
		SettingsScreen screen,
		GuiGraphics guiGraphics,
		Font font,
		List<Component> floatingTooltip,
		UiTooltips tooltips,
		int hoverMouseX,
		int hoverMouseY,
		int tooltipMouseX,
		int tooltipMouseY
	) {
		if (floatingTooltip != null && !floatingTooltip.isEmpty()) {
			com.wwaypoints.client.compat.GuiCompat.tooltip(guiGraphics, font, floatingTooltip, tooltipMouseX, tooltipMouseY);
		} else {
			tooltips.renderRegistered(guiGraphics, font, hoverMouseX, hoverMouseY, tooltipMouseX, tooltipMouseY, widget -> {
				WidgetClip clip = widgetClip(screen, widget);
				return clip == null || clip.contains(hoverMouseX, hoverMouseY);
			});
		}
	}

	static void renderHeaders(
		GuiGraphics guiGraphics,
		Font font,
		List<SettingsHeader> headers,
		int contentScroll,
		int contentTop,
		int contentBottom,
		int panelLeft,
		int panelRight,
		boolean pageUsesCards
	) {
		for (SettingsHeader header : headers) {
			int headerX = panelLeft + 14;
			int headerW = Math.max(1, panelRight - panelLeft - 28);
			int yy = header.y - contentScroll;
			if (yy >= contentTop && yy <= contentBottom) {
				Component text = header.targetPage() != null
					? Component.literal(header.text).withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD)
					: Component.literal(header.text).withStyle(ChatFormatting.BOLD);
				guiGraphics.drawString(font, text, headerX, yy, header.color(), false);
			}
		}
	}

	static void renderStatus(GuiGraphics guiGraphics, Font font, Component statusMessage, long statusUntilMs, int width, int height) {
		if (statusMessage != null && System.currentTimeMillis() < statusUntilMs) {
			guiGraphics.drawCenteredString(font, statusMessage, width / 2, height - 72, -1);
		}
	}

	static final int LABEL_EDITOR_HEADER_HEIGHT = 24;

	static void renderDetachedStylistShell(
		GuiGraphics guiGraphics,
		Font font,
		String title,
		List<? extends GuiEventListener> children,
		Map<AbstractWidget, Integer> contentBaseY,
		Collection<AbstractWidget> composerPropsWidgets,
		int panelX0,
		int y0,
		int panelX1,
		int y1,
		int contentTop,
		int contentBottom,
		int mouseX,
		int mouseY,
		float delta,
		Runnable applyContentScroll,
		Runnable renderPanelFrame,
		Runnable renderContentPanels,
		Runnable renderRowTexts,
		Runnable renderContextMenu
	) {
		guiGraphics.fill(panelX0 - 3, y0 - 3, panelX1 + 3, y1 + 3, UiTheme.POPUP_PANEL_SHADOW);
		guiGraphics.fill(panelX0, y0, panelX1, y1, UiTheme.POPUP_PANEL_BG);
		guiGraphics.fill(panelX0, y0, panelX1, y0 + LABEL_EDITOR_HEADER_HEIGHT, UiTheme.POPUP_HEADER_BG);
		UiRenderUtil.renderCleanOutline(guiGraphics, panelX0, y0, panelX1 - panelX0, y1 - y0, 822083583);
		int titleY = UiRenderUtil.centeredTextY(y0, LABEL_EDITOR_HEADER_HEIGHT, font.lineHeight);
		guiGraphics.drawCenteredString(font, UiRenderUtil.ellipsize(font, title, panelX1 - panelX0 - 48),
			(panelX0 + panelX1) / 2, titleY, UiTheme.TEXT);

		for (GuiEventListener child : children) {
			if (!(child instanceof AbstractWidget w && (contentBaseY.containsKey(w) || composerPropsWidgets.contains(w)))
				&& child instanceof Renderable r) {
				com.wwaypoints.client.compat.GuiCompat.render(r, guiGraphics, mouseX, mouseY, delta);
			}
		}

		applyContentScroll.run();
		// Keep the frame out of the content scissor, which can round off its last pixel row.
		renderPanelFrame.run();
		guiGraphics.enableScissor(
			SettingsContentLayout.scFloor(panelX0),
			SettingsContentLayout.scFloor(contentTop),
			SettingsContentLayout.scCeil(panelX1),
			SettingsContentLayout.scCeil(contentBottom)
		);
		renderContentPanels.run();
		renderRowTexts.run();
		for (GuiEventListener child : children) {
			if (child instanceof AbstractWidget w && contentBaseY.containsKey(w) && !composerPropsWidgets.contains(w)
				&& child instanceof Renderable r) {
				com.wwaypoints.client.compat.GuiCompat.render(r, guiGraphics, mouseX, mouseY, delta);
			}
		}
		guiGraphics.disableScissor();
		renderContextMenu.run();
	}
}







