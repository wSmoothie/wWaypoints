package com.wwaypoints.client.screen;

import net.minecraft.client.gui.components.EditBox;

final class SettingsInitCoordinator {
	private SettingsInitCoordinator() {
	}

	static void init(SettingsScreen screen) {
		UiDropdown.closeAnyMenu();
		EditBox previousSearch = screen.settingsSearchBox;
		resetInitState(screen);
		computeScaledLayout(screen);
		float ui = SettingsContentLayout.uiScale(screen.width);
		int margin = 8;
		computeFrameLayout(screen, margin);
		int headerHeight = SettingsTopControlsFactory.HEADER_HEIGHT - 6;
		int headerGap = Math.max(4, Math.round(6.0F * ui));
		int btnH = Math.max(14, Math.round(20.0F * ui));
		int rowGap = Math.max(3, Math.round((screen.page == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST ? 6.0F : 8.0F) * ui));
		screen.contentBottom = screen.panelBottom - 6;
		screen.contentTop = screen.panelTop + 2 + headerHeight + headerGap;
		if (screen.popupLabelEditor) {
			buildPopupLabelEditorInit(screen, margin, btnH, rowGap);
			return;
		}
		buildSettingsInitContent(screen, previousSearch, headerHeight, headerGap, btnH, rowGap);
		finalizeInitScroll(screen);
	}

	static void resetInitState(SettingsScreen screen) {
		if (screen.page == SettingsScreen.Page.DEV && !SettingsDevPage.visible(screen)) {
			screen.page = SettingsScreen.Page.GENERAL;
		}
		if (screen.lastPage == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST && screen.lastPage != screen.page && screen.forceComposerStylist) {
			SettingsStylistPreviewColorController.maybeSavePreviewColor(screen, true);
		}
		if (screen.lastPage != screen.page) {
			screen.contentScroll = 0;
			screen.lastPage = screen.page;
			if (!SettingsTemplatesPage.visiblePage(screen)) {
				SettingsTemplatesPage.closeImportModal(screen);
			}
		}
		screen.clearSettingsWidgets();
		screen.tooltips.clear();
		screen.headers.clear();
		screen.rowTexts.clear();
		screen.composerPropRowTexts.clear();
		screen.fixedWidgets.clear();
		screen.keybindButtons.clear();
		screen.contentBaseY.clear();
		screen.contentBaseActive.clear();
		screen.dynamicActiveBindings.clear();
		screen.sidebarRows.clear();
		screen.contentCards.clear();
		screen.searchState.resetForInit();
		screen.rowActionTargets.clear();
		screen.composerPropsScrollWidgets.clear();
		screen.composerPropsScrollBaseYByWidget.clear();
		screen.composerPropsScrollDesiredVisible.clear();
		screen.composerPropsScrollDesiredActive.clear();
		screen.composerDisclosureClips.clear();
		screen.composerPropsDisclosureKeyByWidget.clear();
		screen.composerPropsDisclosureKeyByRow.clear();
		screen.composerPropsActiveDisclosureKey = null;
		screen.embeddedPresetLibrary = null;
		screen.embeddedPresetMouseActive = false;
		screen.settingsSearchBox = null;
		screen.jumpHighlightBaseX = -1;
		screen.jumpHighlightBaseY = -1;
	}

	static void computeScaledLayout(SettingsScreen screen) {
		int actualW = SettingsScaleAnimation.actualGuiWidth(screen);
		int actualH = SettingsScaleAnimation.actualGuiHeight(screen);
		boolean actualSizeChanged = screen.lastActualGuiWidth > 0
			&& screen.lastActualGuiHeight > 0
			&& (screen.lastActualGuiWidth != actualW || screen.lastActualGuiHeight != actualH);
		if (actualSizeChanged) {
			SettingsScaleAnimation.reset(screen);
		}
		screen.lastActualGuiWidth = actualW;
		screen.lastActualGuiHeight = actualH;
		boolean composerPage = screen.page == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST
			&& !screen.isSearchActive() && !SettingsPageRouter.showingEmbeddedPresetLibrary(screen);
		SettingsFrameLayout.Scale layout = SettingsFrameLayout.scale(screen.minecraftClient(), screen.popupLabelEditor, composerPage);
		screen.screenScale = layout.screenScale();
		screen.width = layout.width();
		screen.height = layout.height();
		if (screen.prevScreenW != screen.width || screen.prevScreenH != screen.height) {
			screen.sidebarIndicator.reset();
		}
		screen.prevScreenW = screen.width;
		screen.prevScreenH = screen.height;
	}

	static void computeFrameLayout(SettingsScreen screen, int margin) {
		SettingsFrameLayout.Frame layout = screen.popupLabelEditor
			? SettingsFrameLayout.labelEditorFrame(screen.width, screen.height, margin)
			: SettingsFrameLayout.frame(screen.width, screen.height, margin,
				com.wwaypoints.client.UiScale.usesLargeMenuLayout(screen.minecraftClient(), com.wwaypoints.WaypointsClient.getConfig()));
		screen.frameLeft = layout.frameLeft();
		screen.frameTop = layout.frameTop();
		screen.frameRight = layout.frameRight();
		screen.frameBottom = layout.frameBottom();
		screen.panelTop = layout.panelTop();
		screen.panelBottom = layout.panelBottom();
		screen.sidebarLeft = layout.sidebarLeft();
		screen.sidebarRight = layout.sidebarRight();
		screen.sidebarWidth = layout.sidebarWidth();
		screen.panelLeft = layout.panelLeft();
		screen.panelRight = layout.panelRight();
		screen.panelWidth = layout.panelWidth();
	}

	static void buildPopupLabelEditorInit(SettingsScreen screen, int margin, int btnH, int rowGap) {
		screen.panelLeft = screen.frameLeft + margin;
		screen.panelRight = Math.max(screen.panelLeft + 1, screen.frameRight - margin);
		screen.panelWidth = Math.max(1, screen.panelRight - screen.panelLeft);
		screen.sidebarLeft = screen.frameLeft + margin;
		screen.sidebarRight = screen.sidebarLeft;
		screen.sidebarWidth = 0;
		screen.contentBottom = screen.frameBottom - SettingsComposerPanelGeometry.FRAME_INSET;
		screen.contentTop = screen.frameTop + SettingsScreenChromeRenderer.LABEL_EDITOR_HEADER_HEIGHT
			+ SettingsComposerPanelGeometry.FRAME_INSET;
		if (screen.detachedStylistActive()) screen.prepareDetachedStylistConfig();
		else screen.syncActiveLabelPresetIntoConfig();
		screen.buildLabelComposerPage(screen.contentTop, btnH, rowGap);
		addPopupLabelEditorCloseButton(screen);
		SettingsContentRows.captureContentBaseY(screen);
		screen.contentScroll = 0;
		screen.contentMaxScroll = 0;
		SettingsContentRows.applyContentScroll(screen);
	}

	static void addPopupLabelEditorCloseButton(SettingsScreen screen) {
		UiTextureButton closeBtn = SettingsTopControlsFactory.detachedCloseButton(screen.frameRight, screen.frameTop,
			SettingsTopControlsFactory::closeIcon, screen::closeScreen);
		screen.addSettingsWidget(closeBtn);
		screen.putTip(closeBtn, "Close label editor");
		screen.fixedWidgets.add(closeBtn);
	}

	static void buildSettingsInitContent(SettingsScreen screen, EditBox previousSearch, int headerHeight, int headerGap, int btnH, int rowGap) {
		screen.searchState.entries().addAll(SettingsSearchCoordinator.buildIndexSnapshot(screen, screen.contentTop, btnH, rowGap));
		if (!screen.isSearchActive() && screen.page == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST && !SettingsPageRouter.showingEmbeddedPresetLibrary(screen)) {
			screen.syncActiveLabelPresetIntoConfig();
		}
		addSettingsSearchBox(screen, previousSearch);
		buildSidebarRows(screen, headerHeight, headerGap);
		SettingsPresetInvitation.add(screen);
		SettingsPageRouter.buildContent(screen, screen.contentTop, btnH, rowGap);
		addTopButtons(screen);
		if (screen.isSearchActive() && screen.settingsSearchBox != null) {
			screen.settingsSearchBox.setFocused(true);
		}
	}

	static void addSettingsSearchBox(SettingsScreen screen, EditBox previousSearch) {
		screen.settingsSearchBox = SettingsSearchBoxFactory.create(
			screen.screenFont(),
			screen.sidebarLeft,
			screen.panelTop,
			screen.sidebarWidth,
			screen.searchState.query(),
			screen::onSearchQueryChanged
		);
		SettingsSearchBoxFactory.carryOver(screen, screen.settingsSearchBox, previousSearch);
		screen.addSettingsWidget(screen.settingsSearchBox);
		screen.fixedWidgets.add(screen.settingsSearchBox);
	}

	static void buildSidebarRows(SettingsScreen screen, int headerHeight, int headerGap) {
		SettingsNavigationModel.buildSidebarRows(
			screen.sidebarRows,
			screen.panelTop,
			screen.sidebarLeft,
			screen.sidebarWidth,
			headerHeight,
			headerGap,
			SettingsContentLayout.uiScale(screen.width),
			SettingsDevPage.visible(screen)
		);
		screen.sidebarViewport.layout(screen);
	}

    static void addTopButtons(SettingsScreen screen) {
        UiTextureButton close = SettingsTopControlsFactory.closeButton(screen.frameRight, screen.frameTop,
            () -> SettingsScreenLifecycle.closeFromHeader(screen));
        screen.addSettingsWidget(close);
        screen.putTip(close, "Close settings");
        screen.fixedWidgets.add(close);
        if (screen.parent instanceof WaypointListScreen) {
            UiButton back = SettingsTopControlsFactory.backButton(screen.frameRight, screen.frameTop, screen::closeScreen);
            screen.addSettingsWidget(back);
            screen.putTip(back, "Back to wWaypoints");
            screen.fixedWidgets.add(back);
        }
    }

	static void finalizeInitScroll(SettingsScreen screen) {
		SettingsContentRows.captureContentBaseY(screen);
		// Cards must include current widget bounds, including editors below their row text.
		SettingsShellRenderer.buildCards(
			screen.contentCards,
			SettingsShellRenderer.pageUsesCards(screen.page, screen.isSearchActive()),
			screen.headers,
			screen.contentBaseY,
			screen.rowTexts,
			screen.contentTop
		);
		SettingsContentRows.recomputeContentScrollBounds(screen);
		if (!screen.isSearchActive() && screen.jumpHighlightUntilMs > System.currentTimeMillis() && screen.jumpHighlightBaseY >= 0) {
			screen.contentScroll = UiListViewport.clampPixelScroll(screen.jumpHighlightBaseY - screen.contentTop - 12, screen.contentMaxScroll);
		}

		if (!screen.isSearchActive() && (screen.page == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST || screen.page == SettingsScreen.Page.TEMPLATES)) {
			screen.contentScroll = 0;
			screen.contentMaxScroll = 0;
		}

		SettingsContentRows.applyContentScroll(screen);
	}
}







