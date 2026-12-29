package com.wwaypoints.client.screen;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ModConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;

final class SettingsScreenRenderCoordinator {
	private SettingsScreenRenderCoordinator() {
	}

	static void render(SettingsScreen screen, GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
		screen.floatingTooltip = null;
		float renderScale = screen.screenScale;
		boolean scaleTransitionActive = SettingsScaleAnimation.active(screen);
		int mx = scaleTransitionActive ? -99999 : Math.round(mouseX / renderScale);
		int my = scaleTransitionActive ? -99999 : Math.round(mouseY / renderScale);
        // The import dialog owns the pointer, so nothing behind it may hover or show a tooltip.
        var pointer = UiDropdownPointer.capture(mx, my, SettingsTemplatesPage.importModalOpen(screen));
        mx = pointer.backgroundX(); my = pointer.backgroundY();
		boolean detachedStylistOverlay = screen.popupLabelEditor
			&& SettingsAnimationRenderer.active(screen.stylistOpenAnimStartMs, SettingsScreen.STYLIST_OPEN_ANIM_DURATION_MS)
			&& screen.parent != null
			&& !ScreenPopupHost.isRenderingHostedPopup();
		if (detachedStylistOverlay) {
			com.wwaypoints.client.compat.GuiCompat.renderScreen(screen.parent, guiGraphics, mouseX, mouseY, delta);
		}
		if (screen.updateComposerDisclosureAnimations()) {
			screen.init();
		}
		ModConfig cfg = WaypointsClient.getConfig();
		int darkness = UiConfigValues.menuBackgroundDarknessPercent(cfg, 55);
		int alpha = (int)Math.round(darkness / 100.0 * 255.0);
		if (!detachedStylistOverlay && !ScreenPopupHost.isRenderingHostedPopup()) {
			guiGraphics.fill(0, 0, SettingsScaleAnimation.actualGuiWidth(screen), SettingsScaleAnimation.actualGuiHeight(screen), alpha << 24);
		}
		com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).pushMatrix();
		com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).scale(renderScale, renderScale);
		UiSurfaceScaleTransition.Transform surfaceTransform = SettingsScaleAnimation.renderTransform(screen);
		if (!surfaceTransform.identityLike()) {
			com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).translate(surfaceTransform.logicalTranslateX(renderScale), surfaceTransform.logicalTranslateY(renderScale));
			com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).scale(surfaceTransform.scaleX(), surfaceTransform.scaleY());
		}
		boolean animPosePushed = false;
		boolean screenOpenPosePushed = false;
		if (!scaleTransitionActive) {
			screenOpenPosePushed = SettingsAnimationRenderer.pushScreenOpenPose(
				guiGraphics,
				screen.popupLabelEditor,
				screen.screenOpenAnimStartMs,
				screen.frameLeft,
				screen.frameTop,
				screen.frameRight,
				screen.frameBottom
			);
		}
		renderWindowFrame(screen, guiGraphics);

		if (screen.popupLabelEditor) {
			renderDetachedStylist(screen, guiGraphics, pointer.x(), pointer.y(), mouseX, mouseY, delta, animPosePushed, screenOpenPosePushed);
			return;
		}

		int sidebarX0 = screen.sidebarLeft - 6;
		int sidebarX1 = screen.sidebarRight + 6;
		int panelX0 = screen.panelLeft - 6;
		int panelX1 = screen.panelRight + 6;
		renderSettingsShell(screen, guiGraphics, sidebarX0, sidebarX1, panelX0, panelX1);
		SettingsNavigationRenderCoordinator.renderSettingsNavigation(screen, guiGraphics, mx, my);
		SettingsContentRows.updateDynamicContentActive(screen);

		for (GuiEventListener child : screen.children()) {
			if (!(child instanceof AbstractWidget w && (screen.contentBaseY.containsKey(w) || screen.composerPropsScrollWidgets.contains(w))) && child instanceof Renderable r) {
				com.wwaypoints.client.compat.GuiCompat.render(r, guiGraphics, mx, my, delta);
			}
		}

		if (SettingsPageRouter.showingEmbeddedPresetLibrary(screen)) {
			if (screen.embeddedPresetLibrary != null) {
				screen.embeddedPresetLibrary.render(guiGraphics, pointer.x(), pointer.y(), delta);
			}
		} else if (!screen.isSearchActive() && screen.page == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST) {
			renderWaypointLabelStylistContent(screen, guiGraphics, mx, my, delta);
		} else {
			guiGraphics.enableScissor(
				screen.scFloor(panelX0),
				screen.scFloor(screen.contentTop),
				screen.scCeil(panelX1),
				screen.scCeil(screen.contentBottom)
			);
			SettingsShellRenderer.renderCards(
				guiGraphics, screen.contentCards, screen.rowTexts, screen.panelLeft, screen.panelRight, screen.contentTop, screen.contentBottom, screen.contentScroll
			);
			SettingsSearchResultsPage.renderHoveredRow(screen, guiGraphics, mx, my);
			if (SettingsTemplatesPage.visiblePage(screen)) {
				SettingsTemplatesPage.renderList(screen, guiGraphics, mx, my);
			}

			{
				SettingsContentRows.renderRowTextsWrapped(screen, guiGraphics);
				for (GuiEventListener childxx : screen.children()) {
					if (childxx instanceof AbstractWidget w && screen.contentBaseY.containsKey(w) && childxx instanceof Renderable r) {
						com.wwaypoints.client.compat.GuiCompat.render(r, guiGraphics, mx, my, delta);
					}
				}
			}

			screen.renderJumpHighlight(guiGraphics);
			guiGraphics.disableScissor();
			if (!SettingsTemplatesPage.visiblePage(screen)) {
				SettingsScrollbarInput.contentTrack(screen).render(guiGraphics, screen.contentScroll, 0x30303030, 0xAA7A8490);
			}
		}

		SettingsScreenChromeRenderer.renderHeaders(
			guiGraphics,
			screen.screenFont(),
			screen.headers,
			screen.contentScroll,
			screen.contentTop,
			screen.contentBottom,
			screen.panelLeft,
			screen.panelRight,
			SettingsShellRenderer.pageUsesCards(screen.page, screen.isSearchActive())
		);
		if (SettingsTemplatesPage.visiblePage(screen)) {
			SettingsTemplatesPage.renderImportModal(screen, guiGraphics, pointer.x(), pointer.y());
		} else {
			SettingsScreenChromeRenderer.renderStatus(guiGraphics, screen.screenFont(), screen.statusMessage, screen.statusMessageUntilMs, screen.width, screen.height);
		}

		if (!scaleTransitionActive) {
			SettingsScreenChromeRenderer.renderFocusOutlines(screen, guiGraphics, mx, my);
			if (!screen.factoryResetPopup.isOpen()) {
				screen.updatePointerCursor(mx, my);
				UiDropdown.renderGlobalMenu(guiGraphics, pointer.x(), pointer.y());
			}
		}
		screen.factoryResetPopup.render(screen, guiGraphics, mx, my);
		popRenderAnimationPoses(guiGraphics, animPosePushed, screenOpenPosePushed);

		com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).popMatrix();
		if (!scaleTransitionActive && !screen.factoryResetPopup.isOpen()) {
			if (SettingsPageRouter.showingEmbeddedPresetLibrary(screen) && screen.embeddedPresetLibrary != null) {
				screen.embeddedPresetLibrary.renderMyPresetTooltips(guiGraphics, mx, my, mouseX, mouseY);
			} else {
				SettingsScreenChromeRenderer.renderTooltips(
					screen, guiGraphics, screen.screenFont(), screen.floatingTooltip, screen.tooltips, mx, my, mouseX, mouseY
				);
			}
		}
	}

	private static void renderDetachedStylist(
		SettingsScreen screen,
		GuiGraphics guiGraphics,
		int mx,
		int my,
		int rawMouseX,
		int rawMouseY,
		float delta,
		boolean animPosePushed,
		boolean screenOpenPosePushed
	) {
		var pointer = UiDropdownPointer.capture(mx, my);
        mx = pointer.backgroundX(); my = pointer.backgroundY();
        boolean stylistAnim = SettingsAnimationRenderer.active(screen.stylistOpenAnimStartMs, SettingsScreen.STYLIST_OPEN_ANIM_DURATION_MS);
		if (stylistAnim) {
			float t = SettingsAnimationRenderer.progress(screen.stylistOpenAnimStartMs, SettingsScreen.STYLIST_OPEN_ANIM_DURATION_MS);
			SettingsAnimationRenderer.renderStylistOpenBackdrop(guiGraphics, t, screen.panelLeft, screen.panelRight, screen.contentTop, screen.contentBottom);
			SettingsAnimationRenderer.pushStylistOpenPose(guiGraphics, t, screen.panelLeft, screen.panelWidth, screen.contentTop, screen.contentBottom);
		}
		renderDetachedStylistShell(screen, guiGraphics, mx, my, delta);
		if (stylistAnim) {
			com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).popMatrix();
			SettingsAnimationRenderer.renderStylistOpenForeground(
				guiGraphics,
				SettingsAnimationRenderer.progress(screen.stylistOpenAnimStartMs, SettingsScreen.STYLIST_OPEN_ANIM_DURATION_MS),
				screen.panelLeft,
				screen.panelRight,
				screen.contentTop,
				screen.contentBottom
			);
		}
		SettingsScreenChromeRenderer.renderFocusOutlines(screen, guiGraphics, mx, my);
		screen.updatePointerCursor(mx, my);
		UiDropdown.renderGlobalMenu(guiGraphics, pointer.x(), pointer.y());
		popRenderAnimationPoses(guiGraphics, animPosePushed, screenOpenPosePushed);
		com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).popMatrix();
		SettingsScreenChromeRenderer.renderTooltips(
			screen, guiGraphics, screen.screenFont(), screen.floatingTooltip, screen.tooltips, mx, my, rawMouseX, rawMouseY
		);
	}

	private static void renderWindowFrame(SettingsScreen screen, GuiGraphics guiGraphics) {
		guiGraphics.fill(screen.frameLeft - 4, screen.frameTop - 4, screen.frameRight + 4, screen.frameBottom + 4, 1426063360);
		guiGraphics.fill(screen.frameLeft, screen.frameTop, screen.frameRight, screen.frameBottom,
			ScreenPopupHost.isRenderingHostedPopup() ? UiTheme.POPUP_PANEL_BG | 0xFF000000 : UiTheme.PANEL_BG);
	}

	static void renderWaypointLabelStylistContent(SettingsScreen screen, GuiGraphics guiGraphics, int mx, int my, float delta) {
		boolean stylistAnim = SettingsAnimationRenderer.active(screen.stylistOpenAnimStartMs, SettingsScreen.STYLIST_OPEN_ANIM_DURATION_MS);
		if (stylistAnim) {
			float t = SettingsAnimationRenderer.progress(screen.stylistOpenAnimStartMs, SettingsScreen.STYLIST_OPEN_ANIM_DURATION_MS);
			SettingsAnimationRenderer.renderStylistOpenBackdrop(guiGraphics, t, screen.panelLeft, screen.panelRight, screen.contentTop, screen.contentBottom);
			SettingsAnimationRenderer.pushStylistOpenPose(guiGraphics, t, screen.panelLeft, screen.panelWidth, screen.contentTop, screen.contentBottom);
		}
		SettingsComposerPropertiesRenderer.renderPanelFrame(screen, guiGraphics);
		guiGraphics.enableScissor(screen.scFloor(screen.panelLeft - 6), screen.scFloor(screen.contentTop),
			screen.scCeil(screen.panelRight + 6), screen.scCeil(screen.contentBottom));
		screen.renderWaypointLabelStylistPanels(guiGraphics, mx, my);
		SettingsContentRows.renderRowTextsWrapped(screen, guiGraphics);
		screen.renderComposerPropsWidgets(guiGraphics, mx, my, delta);

		for (GuiEventListener child : screen.children()) {
			if (child instanceof AbstractWidget w && screen.contentBaseY.containsKey(w) && child instanceof Renderable r) {
				com.wwaypoints.client.compat.GuiCompat.render(r, guiGraphics, mx, my, delta);
			}
		}

		guiGraphics.disableScissor();
		SettingsComposerContextMenu.render(screen, guiGraphics, mx, my);
		if (stylistAnim) {
			com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).popMatrix();
			SettingsAnimationRenderer.renderStylistOpenForeground(
				guiGraphics,
				SettingsAnimationRenderer.progress(screen.stylistOpenAnimStartMs, SettingsScreen.STYLIST_OPEN_ANIM_DURATION_MS),
				screen.panelLeft,
				screen.panelRight,
				screen.contentTop,
				screen.contentBottom
			);
		}
	}

	static void renderSettingsShell(SettingsScreen screen, GuiGraphics guiGraphics, int sidebarX0, int sidebarX1, int panelX0, int panelX1) {
		SettingsShellRenderer.renderSettingsShell(
			guiGraphics,
			screen.screenFont(),
			sidebarX0,
			sidebarX1,
			panelX0,
			panelX1,
			screen.panelTop,
			screen.panelBottom,
			screen.sidebarLeft,
			screen.sidebarWidth,
			screen.settingsSearchBox,
			screen.isSearchActive()
		);
	}

	static void renderDetachedStylistShell(SettingsScreen screen, GuiGraphics guiGraphics, int mx, int my, float delta) {
		SettingsScreenChromeRenderer.renderDetachedStylistShell(
			guiGraphics,
			screen.screenFont(),
			detachedStylistTitle(screen),
			screen.children(),
			screen.contentBaseY,
			screen.composerPropsScrollWidgets,
			screen.frameLeft,
			screen.frameTop,
			screen.frameRight,
			screen.frameBottom,
			screen.contentTop,
			screen.contentBottom,
			mx,
			my,
			delta,
			() -> SettingsContentRows.applyContentScroll(screen),
			() -> SettingsComposerPropertiesRenderer.renderPanelFrame(screen, guiGraphics),
			() -> {
				screen.renderWaypointLabelStylistPanels(guiGraphics, mx, my);
				screen.renderComposerPropsWidgets(guiGraphics, mx, my, delta);
			},
			() -> SettingsContentRows.renderRowTextsWrapped(screen, guiGraphics),
			() -> SettingsComposerContextMenu.render(screen, guiGraphics, mx, my)
		);
	}

	private static String detachedStylistTitle(SettingsScreen screen) {
		if (!screen.specialStylistActive()) return "Label Editor";
		return switch (screen.specialStylistKind) {
			case DEATH -> "Death Waypoint Label";
			case SUPPLY_DROP -> "Supply Drop Label";
			case AUTO_PICK -> "Auto Pick Label";
		};
	}

	static void popRenderAnimationPoses(GuiGraphics guiGraphics, boolean animPosePushed, boolean screenOpenPosePushed) {
		if (animPosePushed) {
			com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).popMatrix();
		}
		if (screenOpenPosePushed) {
			com.wwaypoints.client.compat.GuiCompat.pose(guiGraphics).popMatrix();
		}
	}
}







