package com.wwaypoints.client.screen;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SettingsNavigationModelTest {
    @Test void extensionsShareTheirNamedHeadingInRegistrationOrder() {
        SettingsExtensions.PageBuilder builder = context -> {};
        var worldMap = new SettingsExtensions.Entry(null, "wWorld Map", "World Map", null, builder);
        var other = new SettingsExtensions.Entry(null, "Other", null, builder);
        var minimap = new SettingsExtensions.Entry(null, " wWorld Map ", "Minimap", null, builder);
        var entries = SettingsNavigationModel.extensionEntries(List.of(worldMap, other, minimap));
        assertEquals(List.of(worldMap, minimap, other), entries.stream().map(entry -> entry.extension).toList());
        assertEquals(List.of("wWorld Map", "wWorld Map", "Integrations"),
            entries.stream().map(entry -> entry.group).toList());
    }

    @Test void everyOrdinaryDestinationIsDirectAndGrouped() {
        var entries = SettingsNavigationModel.sidebarEntries();
        for (var page : List.of(SettingsScreen.Page.GENERAL,
            SettingsScreen.Page.NOTIFICATIONS,
            SettingsScreen.Page.SHARING,
            //? if !ornithe
            SettingsScreen.Page.HOPLITE, SettingsScreen.Page.HOPLITE_EXTRAS,
            SettingsScreen.Page.TEMPLATES)) {
            assertTrue(entries.stream().anyMatch(e -> e.page == page && !e.group.isBlank()), page.name());
            assertTrue(SettingsSearchCoordinator.searchablePages().contains(page), page.name());
        }
        assertEquals(List.of(0), entries.stream().filter(e -> e.page == SettingsScreen.Page.IMPORT).map(e -> e.subTab).toList());
    }

    @Test void preferencesFollowTheSidebarOrderAndShareTheirSearchScope() {
        var preferences = SettingsNavigationModel.sidebarEntries().stream()
            .filter(e -> "Preferences".equals(e.group)).map(e -> e.page).toList();
        assertEquals(List.of(SettingsScreen.Page.GENERAL, SettingsScreen.Page.KEYBINDS,
            SettingsScreen.Page.NOTIFICATIONS, SettingsScreen.Page.SHARING
            //? if !ornithe
            , SettingsScreen.Page.HOPLITE, SettingsScreen.Page.HOPLITE_EXTRAS
            ), preferences);
        for (var page : preferences) {
            assertTrue(SettingsSearchScope.GENERAL.includes(new SettingsSearchEntry(page, "", "", "", 0)), page.name());
        }
        assertTrue(SettingsNavigationModel.sidebarEntries().stream()
            .filter(e -> "Integrations".equals(e.group)).allMatch(e -> e.extension != null));
    }

    @Test void extensionsUseTheirOwnGroupAndFallBackToIntegrations() {
        SettingsExtensions.PageBuilder builder = context -> {};
        var map = new SettingsExtensions.Entry(null, "wWorld Map", "World Map", null, builder);
        var legacy = new SettingsExtensions.Entry(null, "Other", null, builder);
        var blank = new SettingsExtensions.Entry(null, "  ", "Blank", null, builder);
        var minimap = new SettingsExtensions.Entry(null, " wWorld Map ", "Minimap", null, builder);
        assertEquals("wWorld Map", map.group());
        assertEquals(SettingsExtensions.DEFAULT_GROUP, legacy.group());
        assertEquals("Integrations", blank.group());

        var entries = SettingsNavigationModel.extensionEntries(List.of(map, legacy, blank, minimap));
        assertEquals(List.of("wWorld Map", "wWorld Map", "Integrations", "Integrations"),
            entries.stream().map(e -> e.group).toList());
        assertEquals(List.of("World Map", "Minimap", "Other", "Blank"),
            entries.stream().map(e -> e.extension.label()).toList());
    }

    @Test void builtInDestinationsUseNativeSizeIcons() throws Exception {
        for (var entry : SettingsNavigationModel.sidebarEntries()) {
            if (entry.extension != null) continue;
            var icon = SettingsNavigationModel.sidebarIconFor(entry.page, entry.subTab);
            String fileName = icon.toString().substring("wwaypoints:".length());
            var image = javax.imageio.ImageIO.read(java.nio.file.Path.of("src/client/resources/assets/wwaypoints", fileName).toFile());
            assertEquals(16, image.getWidth());
            assertEquals(16, image.getHeight());
            assertTrue(image.getColorModel().hasAlpha());
        }
    }

    @Test void navigationRetiresLegacyEditorCustomizationAndUsesSharedIcons() {
        var entries = SettingsNavigationModel.sidebarEntries();
        assertFalse(entries.stream().anyMatch(e -> "Waypoint editor".equals(e.title)));
        assertFalse(entries.stream().anyMatch(e -> "Interface".equals(e.title)));
        assertEquals("wwaypoints:textures/gui/icons/settings_presets.png",
            SettingsNavigationModel.sidebarIconFor(SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST).toString());
        assertEquals("wwaypoints:textures/gui/icons/nav_controls.png",
            SettingsNavigationModel.sidebarIconFor(SettingsScreen.Page.KEYBINDS).toString());
        assertEquals("wwaypoints:textures/gui/icons/sharing_sent.png",
            SettingsNavigationModel.sidebarIconFor(SettingsScreen.Page.SHARING).toString());
    }

    @Test void dataSearchChoosesTheOwningDestination() {
        assertEquals(0, SettingsSearchCoordinator.importSubTabForSection("Waypoints"));
        assertEquals(0, SettingsSearchCoordinator.importSubTabForSection("Settings"));
        assertEquals(0, SettingsSearchCoordinator.importSubTabForSection("Reset"));

    }

    @Test void notificationsBelongToPreferencesAndItsSearchScope() {
        var entry = SettingsNavigationModel.sidebarEntries().stream()
            .filter(e -> e.page == SettingsScreen.Page.NOTIFICATIONS).findFirst().orElseThrow();
        assertEquals("Preferences", entry.group);
        assertEquals("Notifications", SettingsNavigationModel.sidebarLabelFor(entry.page));
        assertEquals("wwaypoints:textures/gui/icons/settings_notifications.png",
            SettingsNavigationModel.sidebarIconFor(entry.page).toString());
        assertTrue(SettingsSearchScope.GENERAL.includes(new SettingsSearchEntry(entry.page,
            "Show notifications", "wBackend", "Connection notifications", 0)));
    }

    @Test void settingsStayCenteredAndInsetAtSupportedMenuSizes() {
        for (int[] size : new int[][]{{640, 360}, {800, 450}, {1280, 720}}) {
            var frame = SettingsFrameLayout.frame(size[0], size[1], 8);
            assertTrue(frame.frameLeft() > 0);
            assertTrue(frame.frameTop() > 0);
            assertTrue(Math.abs(frame.frameLeft() - (size[0] - frame.frameRight())) <= 1);
            assertTrue(Math.abs(frame.frameTop() - (size[1] - frame.frameBottom())) <= 1);
            assertTrue(frame.sidebarRight() < frame.panelLeft());
        }
    }

    @Test void settingsAndWaypointMenuShareBoundsAcrossSizesAndScaleLayouts() {
        for (int[] size : new int[][]{{426, 240}, {640, 360}, {760, 420}, {853, 480}, {980, 620}, {1280, 720}}) {
            for (boolean large : new boolean[]{false, true}) {
                var settings = SettingsFrameLayout.frame(size[0], size[1], 8, large);
                var waypoints = WaypointListInitLayout.frame(size[0], size[1], 1.0F, large);
                assertEquals(waypoints.windowLeft(), settings.frameLeft());
                assertEquals(waypoints.windowTop(), settings.frameTop());
                assertEquals(waypoints.windowWidth(), settings.frameRight() - settings.frameLeft());
                assertEquals(waypoints.windowHeight(), settings.frameBottom() - settings.frameTop());
            }
        }
    }

    @Test void popupLabelEditorsUseACompactFrameAndFillItWithoutASidebar() {
        for (int[] size : new int[][]{{640, 360}, {800, 450}, {1280, 720}}) {
            var popup = SettingsFrameLayout.labelEditorFrame(size[0], size[1], 8);
            var settings = SettingsFrameLayout.frame(size[0], size[1], 8);
            assertTrue(popup.frameRight() - popup.frameLeft() < settings.frameRight() - settings.frameLeft());
            assertTrue(popup.frameBottom() - popup.frameTop() < settings.frameBottom() - settings.frameTop());
            assertEquals(0, popup.sidebarWidth());
            assertEquals(popup.frameLeft() + 8, popup.panelLeft());
            assertEquals(popup.frameRight() - 8, popup.panelRight());
            assertTrue(Math.abs(popup.frameLeft() - (size[0] - popup.frameRight())) <= 1);
            assertTrue(Math.abs(popup.frameTop() - (size[1] - popup.frameBottom())) <= 1);
            var panels = SettingsComposerPanelGeometry.composerPanels(popup.panelLeft() + 10,
                popup.panelWidth() - 20, popup.panelTop() + 40, 160, 12);
            assertTrue(panels.propsX() + panels.propsW() <= popup.panelRight() - 10);
        }
    }

    @Test void largeComposerFitsAllThreeColumnsAndItsFooterInsideSettings() {
        for (int[] size : new int[][]{{640, 360}, {760, 420}, {960, 540}, {1280, 720}}) {
            float scale = SettingsFrameLayout.composerFitScale(1.0F, size[0], size[1]);
            int width = Math.round(size[0] / scale);
            int height = Math.round(size[1] / scale);
            var frame = SettingsFrameLayout.frame(width, height, 8, true);
            var panels = SettingsComposerPanelGeometry.composerPanels(frame.panelLeft() + 10,
                frame.panelWidth() - 20, frame.panelTop() + 40, 240, 12);
            assertTrue(panels.propsX() + panels.propsW() <= frame.panelRight() - 10);
            assertTrue(panels.canvasW() >= 160);
            assertTrue(height >= 420);
        }
        assertEquals(0.5F, SettingsFrameLayout.composerFitScale(0.5F, 640, 360));
    }

    @Test void onePhysicalPixelScaleKeepsTheComposerInsideTheSmallestFrame() {
        var frame = SettingsFrameLayout.frame(640, 360, 8, true);
        var panels = SettingsComposerPanelGeometry.composerPanels(frame.panelLeft() + 10,
            frame.panelWidth() - 20, frame.panelTop() + 40, 220, 12);
        assertEquals(frame.panelRight() - 10, panels.propsX() + panels.propsW());
        assertTrue(panels.canvasW() >= 90);
        assertTrue(panels.propsW() >= 150);
    }

    @Test void layerPickingFollowsPaintedRowsButDragSlotsIncludeTheGaps() {
        int panelY = 70;
        int rowHeight = 20;
        assertEquals(-1, SettingsComposerPanelGeometry.layerRowAt(panelY, rowHeight, 97.9));
        assertEquals(0, SettingsComposerPanelGeometry.layerRowAt(panelY, rowHeight, 98));
        assertEquals(0, SettingsComposerPanelGeometry.layerRowAt(panelY, rowHeight, 127.9));
        assertEquals(-1, SettingsComposerPanelGeometry.layerRowAt(panelY, rowHeight, 128));
        assertEquals(0, SettingsComposerPanelGeometry.layerSlotAt(panelY, rowHeight, 130));
        assertEquals(1, SettingsComposerPanelGeometry.layerRowAt(panelY, rowHeight, 132));
    }

    @Test void composerMenuMovesInsideTheWindowWhenOpenedNearTheEdges() {
        assertEquals(200, SettingsComposerContextMenu.fitToScreen(200, 140, 640));
        assertEquals(496, SettingsComposerContextMenu.fitToScreen(620, 140, 640));
        assertEquals(204, SettingsComposerContextMenu.fitToScreen(330, 152, 360));
        assertEquals(4, SettingsComposerContextMenu.fitToScreen(0, 140, 640));
    }

    @Test void rowColumnsDoNotOverlapAtSmallAndLargePanelWidths() {
        for (int width : new int[]{360, 480, 680}) {
            int controls = SettingsContentLayout.controlWidthForRows(width);
            var row = SettingsContentLayout.rowLayout(0, width, width, controls, true);
            assertTrue(row.controlX() + row.controlW() <= width - row.pad());
            if (!row.stackControl()) assertTrue(row.innerX() + row.labelW() + row.gap() <= row.controlX());
        }
    }

    @Test void pairedSwitchesShareTheFarRightEdgeWithStandaloneSwitches() {
        for (int controlW : new int[]{160, 192, 224}) {
            var row = SettingsContentLayout.toggleActions(340, controlW, 42);
            assertEquals(340 + controlW, row.toggleX() + 42);
            assertEquals(row.toggleX() - 8, row.buttonX() + row.buttonW());
            assertTrue(row.buttonX() >= 340);
        }
    }

    @Test void categoryGapsAreNotClickable() {
        var rows = new ArrayList<SettingsSidebarRow>();
        SettingsNavigationModel.buildSidebarRows(rows, 0, 0, 180, 28, 4, 1, false);
        for (int i = 1; i < rows.size(); i++) {
            var row = rows.get(i);
            var previous = rows.get(i - 1);
            if (!row.group.equals(previous.group)) {
                assertEquals(-1, SettingsNavigationModel.sidebarIndexAt(rows, 20, row.y - 10));
            }
        }
    }
}
