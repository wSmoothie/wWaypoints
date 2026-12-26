package com.wwaypoints.client.screen;

import com.google.gson.Gson;
import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointTemplates;
import com.wwaypoints.client.ModConfig;
import com.wwaypoints.client.UiScale;
import com.wwaypoints.client.label.compose.LabelComposition;
import com.wwaypoints.client.label.preset.LabelGlobals;
import com.wwaypoints.client.label.preset.LabelPreset;
import com.wwaypoints.client.label.preset.LabelPresetStore;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.input.KeyEvent;
// MouseButtonEvent - used fully qualified
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.util.Mth;
import net.minecraft.client.gui.components.events.GuiEventListener;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.Screen;
// InputConstants.Key (InputConstants.Key is nested)
// InputConstants.Type (InputConstants.Type is nested)
import org.lwjgl.glfw.GLFW;
// InputConstants.Key (InputConstants.Key is nested)
// InputConstants.Type (InputConstants.Type is nested)

@Environment(EnvType.CLIENT)
public class SettingsScreen extends SettingsScreenComposerFacade implements PresetLibraryScreen.PresetLibraryParent {
   static final Gson COMPOSER_UNDO_GSON = new Gson();
   private static final int COMPOSER_UNDO_LIMIT = 80;
   static final float COMPOSER_ELEMENT_SCALE_MAX = 2.0F;
   static final float COMPOSER_ELEMENT_SCALE_MIN = 0.25F;
   static final float COMPOSER_LABEL_HEIGHT_MIN_BLOCKS = 1.0F;
   static final float COMPOSER_LABEL_HEIGHT_MAX_BLOCKS = 3.0F;
   static final float COMPOSER_DEFAULT_LABEL_HEIGHT_BLOCKS = 2.5F;
   static final float COMPOSER_LABEL_HEIGHT_PIXELS_PER_BLOCK = 32.0F;
   final Screen parent;
   SettingsScreen.Page page = SettingsScreen.Page.GENERAL;
   SettingsDevPage developerPage;
   int presetInvitationCount;
   final SettingsSharingPage.SnapshotObserver sharingAccount = new SettingsSharingPage.SnapshotObserver();
   Component statusMessage;
   long statusMessageUntilMs;
   final SettingsFactoryResetPopup factoryResetPopup = new SettingsFactoryResetPopup();
   final UiTooltips tooltips = new UiTooltips();
   final List<SettingsHeader> headers = new ArrayList<>();
   final List<RowText> rowTexts = new ArrayList<>();
   final List<AbstractWidget> fixedWidgets = new ArrayList<>();
   final SettingsSidebarViewport sidebarViewport = new SettingsSidebarViewport();
   final SettingsScrollbarInput scrollbarInput = new SettingsScrollbarInput();
   final List<SettingsSidebarRow> sidebarRows = new ArrayList<>();
   final PillIndicator sidebarIndicator = new PillIndicator();
   SettingsPillGroup pillPressGroup = SettingsPillGroup.NONE;
   int pillPressHoverIdx = -1;
   long pillLastTickMs = 0L;
   final List<ContentCard> contentCards = new ArrayList<>();
   final List<DynamicActiveBinding> dynamicActiveBindings = new ArrayList<>();
   int importSubTab = 0;
   final Map<KeyMapping, UiButton> keybindButtons = new IdentityHashMap<>();
   final SettingsSearchState searchState = new SettingsSearchState();
   final List<RowActionTarget> rowActionTargets = new ArrayList<>();
   List<Component> floatingTooltip;
   int panelLeft;
   int panelTop;
   int panelWidth;
   int panelBottom;
   int panelRight;
   int sidebarLeft;
   int sidebarRight;
   int sidebarWidth;
   int contentTop;
   int contentBottom;
   float screenScale = 1.0F;
   static final Identifier LAYER_TEXT_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/layer_text.png");
   static final Identifier LAYER_DISTANCE_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/layer_distance.png");
   static final Identifier LAYER_PINPOINT_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/layer_icon.png");
   static final Identifier LAYER_SHAPE_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/layer_shape.png");
   static final Identifier LAYER_BLOCK_RENDER_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/block_render.png");
   static final Identifier APPLY_TO_ALL_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/apply_to_all.png");
   static final Identifier ROTATE_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/rotate.png");
   static final Identifier NAV_GLOBAL_ICON = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/nav_global.png");
   static final long SCALE_ANIM_DURATION_MS = 240L;
   static final long STYLIST_OPEN_ANIM_DURATION_MS = 235L;
   final UiSurfaceScaleTransition scaleSurfaceTransition = new UiSurfaceScaleTransition();
   int frameLeft;
   int frameTop;
   int frameRight;
   int frameBottom;
   int prevScreenW = -1;
   int prevScreenH = -1;
   int lastActualGuiWidth = -1;
   int lastActualGuiHeight = -1;
   long screenOpenAnimStartMs;
   int contentScroll;
   int contentMaxScroll;
   final Map<AbstractWidget, Integer> contentBaseY = new IdentityHashMap<>();
   final Map<AbstractWidget, Boolean> contentBaseActive = new IdentityHashMap<>();
   SettingsScreen.Page lastPage = SettingsScreen.Page.GENERAL;
   long deferredRefreshAtMs;
   KeyMapping editingKeyMapping;
   EditBox settingsSearchBox;
   boolean searchIndexingMode;
   SettingsScreen.Page searchIndexPage;
   String searchIndexSection;
   String currentSectionHeader;
   SettingsScreen.Page jumpHighlightPage;
   String jumpHighlightSection;
   String jumpHighlightLabel;
   long jumpHighlightUntilMs;
   int jumpHighlightBaseX = -1;
   int jumpHighlightBaseY = -1;
   int jumpHighlightW;
   int jumpHighlightH;
   static long handCursorHandle;
   static long arrowCursorHandle;
   List<WaypointTemplates.Template> templates = List.of();
   int templatesScrollRow;
   int templatesSelectedIdx = -1;
   int templatesListX;
   int templatesListY;
   int templatesListW;
   int templatesListH;
   int templatesVisibleRows;
   int templatesRowH;
   final Map<String, List<AbstractWidget>> templatesRowWidgets = new HashMap<>();
   final Map<String, Double> templatesAnimatedRows = new HashMap<>();
   boolean templatesDragActive, templatesDragMoved;
   int templatesDragStartIdx;
   int templatesDragTargetIdx = -1;
   double templatesDragStartY, templatesDragCurrentY;
   String templatesDraggingName;
   EditBox templatesRenameBox;
   String templatesEditingName, templatesLastNameClick;
   long templatesLastNameClickMs, templatesImportModalOpenedAtMs;
   boolean templatesImportModalOpen;
   Component templatesImportFeedback;
   static final int[] STYLIST_PREVIEW_DISTANCES = new int[]{10, 50, 200, 1000, 10000, 100000};
   final Waypoint stylistPreviewWaypoint = new Waypoint(
      "stylist_preview", BlockPos.ZERO, "wWaypoint", 16777215, "minecraft:grass_block", false, Waypoint.Type.NORMAL
   );
   float stylistPreviewHueDeg = 209.0F;
   float stylistPreviewS = 0.70F;
   float stylistPreviewV = 1.0F;
   boolean stylistPreviewColorDirty;
   long stylistLastPreviewColorChangeAtMs;
   String composerSelectedKind = "";
   String composerDefaultTextDraft = "";
   final LinkedHashSet<String> composerSelection = new LinkedHashSet<>();
   boolean composerDragActive;
   final SettingsComposerUndoModel composerUndoModel = new SettingsComposerUndoModel(COMPOSER_UNDO_LIMIT);
   boolean composerSelectionNeedsInitOnRelease;
   double composerDragStartMx;
   double composerDragStartMy;
   final float[] composerDragStartOffX = new float[4];
   final float[] composerDragStartOffY = new float[4];
   boolean composerResizeActive;
   int composerResizeHandleIdx = -1;
   float composerResizeStartScale;
   float composerResizeStartScaleY;
   float composerResizeStartHalfW;
   float composerResizeStartHalfH;
   final float[] composerResizeStartScaleMulti = new float[4];
   final float[] composerResizeStartScaleMultiY = new float[4];
   final float[] composerResizeStartOffX = new float[4];
   final float[] composerResizeStartOffY = new float[4];
   final float[] composerResizeStartWorldX = new float[4];
   final float[] composerResizeStartWorldY = new float[4];
   float composerResizeStartGroupOffX;
   float composerResizeStartGroupOffY;
   double composerResizeGroupCenterX;
   double composerResizeGroupCenterY;
   double composerResizeCenterX;
   double composerResizeCenterY;
   double composerResizeOutX;
   double composerResizeOutY;
   double composerResizeStartProj;
   double composerResizeStartCenterWorldX;
   double composerResizeStartCenterWorldY;
   boolean composerMarqueeActive;
   boolean composerMarqueeAdditive;
   double composerMarqueeStartX;
   double composerMarqueeStartY;
   double composerMarqueeCurX;
   double composerMarqueeCurY;
   final LinkedHashSet<String> composerMarqueeBaseline = new LinkedHashSet<>();
   boolean composerLayerDragActive;
   String composerLayerDragKind = "";
   double composerLayerDragStartY;
   double composerLayerDragCurY;
   double composerLayerDragAnchorOffY;
   boolean composerLayerDragMoved;
   boolean composerContextMenuOpen;
   int composerContextMenuX;
   int composerContextMenuY;
   final List<ComposerContextAction> composerContextMenuActions = new ArrayList<>();
   int composerPreviewDistIdx = 0;
   float composerCanvasScale = 2.0F;
   /** Canvas-only multiplier so the stylist preview is editable-sized. Applied post-clamp via
    *  fovScaleMul so the bbox matches the rendered visual.
    *  Set to 1.4 so the canvas at 100% zoom shows what 35% of the prior 4.0Ã— boost did. */
   static final float STYLIST_CANVAS_BOOST = 1.4F;
   /** Rename mode for the preset selector header. When ON, the dropdown is replaced by an EditBox. */
   boolean composerPresetRenameActive = false;
   EditBox composerPresetRenameBox = null;
   final InlineRenameDraft composerPresetRenameDraft = new InlineRenameDraft();
   float composerCanvasZoom = 1.0F;
   float composerCanvasPanX = 0.0F;
   float composerCanvasPanY = 0.0F;
   boolean composerPanActive;
   double composerPanStartMx;
   double composerPanStartMy;
   float composerPanStartX;
   float composerPanStartY;
   boolean composerLabelHeightDragActive;
   double composerLabelHeightDragStartY;
   float composerLabelHeightDragStartValue;
   boolean composerCheckerboard = true;
   boolean composerCenterGuides = true;
   long composerColorPreviewAnimMs = 0L;
   boolean composerColorPreviewAnimExpanding = false;
   boolean composerPreviewColorPickerOpen = false;
   final int[] composerPreviewColorSwatchRect = new int[4];
   final int[] composerPreviewColorHexRect = new int[4];
   final int[] composerPreviewColorOverlayRect = new int[4];
   final int[] composerZoomBadgeRect = new int[4];
   long composerContextMenuOpenedAtMs = 0L;
   boolean composerContextMenuClosing;
   long composerContextMenuClosingAtMs = 0L;
   float composerContextMenuClosingFromEased = 1.0F;
   LabelPreset activeLabelPreset;
   boolean popupLabelEditor;
   Waypoint detachedStylistWaypoint;
   Runnable detachedStylistOnSave;
   HopliteAppearanceScreen.Kind specialStylistKind;
   boolean detachedStylistConfigPrepared;
   LabelComposition detachedOriginalDefaultComposition;
   LabelGlobals detachedOriginalGlobals;
   static final long COMPOSER_CTX_MENU_ANIM_MS = 150L;
   int composerRowH = 20;
   int composerLayersPanelX;
   int composerLayersPanelY;
   int composerLayersPanelW;
   int composerLayersPanelH;
   int composerCanvasX;
   int composerCanvasY;
   int composerCanvasW;
   int composerCanvasH;
   int composerPropsPanelX;
   int composerPropsPanelY;
   int composerPropsPanelW;
   int composerPropsPanelH;
   String composerPropsTitle = "";
   Identifier composerPropsTitleIcon;
   int composerPropsTitleY;
   double composerPropsScroll;
   int composerPropsScrollTop;
   int composerPropsScrollBottom;
   int composerPropsScrollContentBottom;
   final List<AbstractWidget> composerPropsScrollWidgets = new ArrayList<>();
   final Map<AbstractWidget, Integer> composerPropsScrollBaseYByWidget = new IdentityHashMap<>();
   final Map<AbstractWidget, Boolean> composerPropsScrollDesiredVisible = new IdentityHashMap<>();
   final Map<AbstractWidget, Boolean> composerPropsScrollDesiredActive = new IdentityHashMap<>();
   final List<RowText> composerPropRowTexts = new ArrayList<>();
   final Map<String, ComposerDisclosureState> composerDisclosureStates = new LinkedHashMap<>();
   final Map<String, ComposerDisclosureClip> composerDisclosureClips = new LinkedHashMap<>();
   final Map<AbstractWidget, String> composerPropsDisclosureKeyByWidget = new IdentityHashMap<>();
   final Map<RowText, String> composerPropsDisclosureKeyByRow = new IdentityHashMap<>();
   AbstractWidget composerPresetResetButton;
   AbstractWidget composerApplyPresetButton;
   PresetLibraryScreen embeddedPresetLibrary;
   boolean embeddedPresetMouseActive;
   boolean forceComposerStylist;
   long stylistOpenAnimStartMs;
   String composerPropsActiveDisclosureKey;
   final Map<String, Boolean> composerShapeUniformScaleByKind = new HashMap<>();
   final int[] composerElScreenX = new int[4];
   final int[] composerElScreenY = new int[4];
   final int[] composerElScreenW = new int[4];
   final int[] composerElScreenH = new int[4];
   final float[] composerElScreenXF = new float[4];
   final float[] composerElScreenYF = new float[4];
   final float[] composerElScreenWF = new float[4];
   final float[] composerElScreenHF = new float[4];
   float composerSnapGX = Float.NaN;
   float composerSnapGY = Float.NaN;
   int composerSnapLockAnchorX = 0;
   int composerSnapLockAnchorY = 0;
   int composerSnapLockTierX = 1;
   int composerSnapLockTierY = 1;
   float composerSnapLockTargetX = Float.NaN;
   float composerSnapLockTargetY = Float.NaN;
   float composerSnapStartL;
   float composerSnapStartCX;
   float composerSnapStartR;
   float composerSnapStartT;
   float composerSnapStartCY;
   float composerSnapStartB;

   public SettingsScreen(Screen parent) {
      this(parent, true);
   }

   public SettingsScreen(Screen parent, boolean animateOpen) {
      super(Component.literal("wWaypoints Settings"));
      this.parent = parent;
      this.screenOpenAnimStartMs = animateOpen ? System.currentTimeMillis() : 0L;
   }

   public static SettingsScreen labelPresetStylist(Screen parent, String presetId) {
      return SettingsScreenLifecycle.labelPresetStylist(parent, presetId);
   }

   public static SettingsScreen waypointLabelStylist(Screen parent, Waypoint waypoint, Runnable onSave) {
      return SettingsScreenLifecycle.waypointLabelStylist(parent, waypoint, onSave);
   }

   public static SettingsScreen specialLabelStylist(Screen parent, HopliteAppearanceScreen.Kind kind) {
      return SettingsScreenLifecycle.specialLabelStylist(parent, kind);
   }

   boolean detachedStylistActive() {
      return this.detachedStylistWaypoint != null;
   }

   boolean specialStylistActive() {
      return this.specialStylistKind != null;
   }

   HopliteAppearanceScreen.Kind detachedSpecialWaypointKind() {
      if (this.specialStylistActive()) {
         return this.specialStylistKind;
      }
      return SettingsSpecialAppearanceModel.kindForWaypoint(this.detachedStylistWaypoint);
   }

   LabelComposition specialPresetComposition(HopliteAppearanceScreen.Kind kind) {
      return SettingsSpecialAppearanceModel.presetComposition(
         kind,
         this.specialStylistActive(),
         SettingsSpecialAppearanceModel.appearance(kind, WaypointsClient.getConfig()),
         WaypointsClient.getConfig()
      );
   }

   LabelGlobals specialPresetGlobals(HopliteAppearanceScreen.Kind kind) {
      return SettingsSpecialAppearanceModel.presetGlobals(
         kind,
         this.specialStylistActive(),
         SettingsSpecialAppearanceModel.appearance(kind, WaypointsClient.getConfig()),
         WaypointsClient.getConfig()
      );
   }

   private void persistSpecialStylistWaypoint() {
      SettingsDetachedStylistState.persistSpecialStylistWaypoint(this);
   }

   void persistSpecialStylistWaypointFromLifecycle() {
      persistSpecialStylistWaypoint();
   }

   boolean detachedWaypointSupportsDeleteOnArrival() {
      return SettingsDetachedStylistState.supportsDeleteOnArrival(this);
   }

   boolean detachedWaypointDeleteOnArrival() {
      return SettingsDetachedStylistState.deleteOnArrival(this);
   }

   void setDetachedWaypointDeleteOnArrival(boolean enabled) {
      SettingsDetachedStylistState.setDeleteOnArrival(this, enabled);
   }

   protected void init() {
      scrollbarInput.clear();
      SettingsInitCoordinator.init(this);
   }

   @Override
   public void tick() {
      super.tick();
      SettingsSharingPage.tick(this);
      SettingsPresetInvitation.tick(this);
      if (SettingsPageRouter.showingEmbeddedPresetLibrary(this) && embeddedPresetLibrary != null) embeddedPresetLibrary.tick();
   }

   public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
      SettingsScreenRenderCoordinator.render(this, guiGraphics, mouseX, mouseY, delta);
	  MembershipCelebrationOverlay.render(this, guiGraphics);
   }

   int scFloor(int value) {
      return SettingsContentLayout.scFloor(value);
   }

   int scCeil(int value) {
      return SettingsContentLayout.scCeil(value);
   }

   public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
      if (this.factoryResetPopup.isOpen()) return this.factoryResetPopup.mouseClicked(this, event);
      if (SettingsScaleAnimation.inputBlocked(this)) return true;
      return SettingsComposerMouseController.mouseClicked(this, event, doubleClick, super::mouseClicked);
   }
   public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
      if (this.factoryResetPopup.isOpen()) return this.factoryResetPopup.mouseReleased(this, event);
      if (SettingsScaleAnimation.inputBlocked(this)) return true;
      return SettingsComposerMouseController.mouseReleased(this, event, super::mouseReleased);
   }

   public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
      if (this.factoryResetPopup.isOpen()) return true;
      if (SettingsScaleAnimation.inputBlocked(this)) return true;
      return SettingsComposerMouseController.mouseDragged(this, event, dragX, dragY, super::mouseDragged);
   }

   public boolean mouseScrolled(
      double mouseX,
      double mouseY,
      //? if >=1.20.2
      double deltaX,
      double deltaY
   ) {
      //? if <1.20.2
      //double deltaX = 0.0;
      if (this.factoryResetPopup.mouseScrolled()) return true;
      //? if >=1.20.2 {
      return SettingsScrollHandler.mouseScrolled(this, mouseX, mouseY, deltaX, deltaY, super::mouseScrolled);
      //?} else {
      /*return SettingsScrollHandler.mouseScrolled(this, mouseX, mouseY, deltaX, deltaY,
         (x, y, dx, dy) -> super.mouseScrolled(x, y, dy));
      *///?}
   }

   public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
      if (this.factoryResetPopup.keyPressed(event)) return true;
      return SettingsKeyboardHandler.keyPressed(this, event, super::keyPressed);
   }

   boolean moveSelectedComposerElements(ModConfig cfg, LabelComposition comp, float dx, float dy) {
      return SettingsKeyboardHandler.moveSelectedComposerElements(this, cfg, comp, dx, dy);
   }

   @Override
   public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
      if (SettingsPageRouter.showingEmbeddedPresetLibrary(this) && this.embeddedPresetLibrary != null && this.embeddedPresetLibrary.charTyped(event)) {
         return true;
      }
      return super.charTyped(event);
   }

   public boolean keyReleased(net.minecraft.client.input.KeyEvent event) {
      if (this.factoryResetPopup.keyReleased(event)) return true;
      if (SettingsPageRouter.showingEmbeddedPresetLibrary(this) && this.embeddedPresetLibrary != null
         && this.embeddedPresetLibrary.keyReleased(event)) return true;
      if (SettingsKeybindCaptureController.active(this)) {
         return SettingsKeybindCaptureController.handleKeyReleased(this, event);
      } else {
         return super.keyReleased(event);
      }
   }

   public void removed() {
      super.removed();
      if (this.deferredRefreshAtMs > 0L && System.currentTimeMillis() >= this.deferredRefreshAtMs) {
         this.deferredRefreshAtMs = 0L;
         this.init();
      } else {
         if (!this.isSearchActive() && this.page == SettingsScreen.Page.WAYPOINTS_LABEL_STYLIST && !SettingsPageRouter.showingEmbeddedPresetLibrary(this)) {
            SettingsStylistPreviewColorController.maybeSavePreviewColor(this, false);
         }
      }
   }

   @Override
   public void onFilesDrop(List<Path> paths) {
      if (SettingsPageRouter.showingEmbeddedPresetLibrary(this) && this.embeddedPresetLibrary != null) {
         this.embeddedPresetLibrary.onFilesDrop(paths);
      } else if (this.page == Page.TEMPLATES) {
         SettingsTemplatesPage.onFilesDrop(this, paths);
      }
   }

   public void onClose() {
      this.closeScreen();
   }

   void closeScreen() {
      SettingsScreenLifecycle.close(this);
   }


   public static void openDeveloperSettings() {
      SettingsDevPage.open();
   }

   public boolean isDeveloperPageActive() {
      return this.page == Page.DEV && SettingsDevPage.visible(this);
   }

   boolean isSearchActive() {
      return this.searchState.isActive();
   }

   boolean matchesJumpHighlight(String label) {
      return SettingsSearchCoordinator.matchesJumpHighlight(this, label);
   }

   void onSearchQueryChanged(String query) {
      SettingsSearchCoordinator.onQueryChanged(this, query);
   }

   void recordSearchEntry(String label, String description) {
      SettingsSearchInteractionCoordinator.recordSearchEntry(this, label, description);
   }

   void refreshPage() {
      this.init();
   }

   void clearSearchIndexBuildArtifacts() {
      this.clearWidgets();
      this.tooltips.clear();
      this.floatingTooltip = null;
      this.headers.clear();
      this.rowTexts.clear();
      this.fixedWidgets.clear();
      this.keybindButtons.clear();
      this.contentBaseY.clear();
      this.contentBaseActive.clear();
      this.dynamicActiveBindings.clear();
      this.sidebarRows.clear();
      this.contentCards.clear();
      this.rowActionTargets.clear();
   }

   List<SettingsSearchResult> currentSearchResults() {
      return this.searchState.currentResults();
   }

   void renderJumpHighlight(GuiGraphics guiGraphics) {
      SettingsSearchInteractionCoordinator.renderJumpHighlight(this, guiGraphics);
   }

   void resetNavigationIndicators() {
      this.sidebarIndicator.reset();
   }

   void openSpecialLabelStylist(HopliteAppearanceScreen.Kind kind) {
      if (this.minecraft != null) {
         ScreenPopupHost.open(this, SettingsScreen.specialLabelStylist(this, kind));
      }
   }

   int panelLeft() {
      return this.panelLeft;
   }

   int panelRight() {
      return this.panelRight;
   }

   int panelWidth() {
      return this.panelWidth;
   }

   int contentBottom() {
      return this.contentBottom;
   }

   Font screenFont() {
      return this.font;
   }

   Minecraft minecraftClient() {
      return this.minecraft;
   }

   void addSettingsWidget(AbstractWidget widget) {
      this.addRenderableWidget(widget);
   }

   void clearSettingsWidgets() {
      this.clearWidgets();
   }

   void addRowActionTarget(RowActionTarget target) {
      this.rowActionTargets.add(target);
   }

   void setJumpHighlightBounds(int x, int y, int w, int h) {
      this.jumpHighlightBaseX = x;
      this.jumpHighlightBaseY = y;
      this.jumpHighlightW = w;
      this.jumpHighlightH = h;
   }

   void confirmResetAllSettings() {
      this.factoryResetPopup.openSettings();
   }

   void updatePointerCursor(int mouseX, int mouseY) {
      SettingsSearchInteractionCoordinator.updatePointerCursor(this, mouseX, mouseY);
   }

   boolean embeddedPresetLibraryHit(double x, double y) {
      return SettingsPageRouter.embeddedPresetLibraryHit(this, x, y);
   }

   void buildWaypointLabelStylistPage(int startY, int rowH, int rowGap) {
      this.buildLabelComposerPage(startY, rowH, rowGap);
   }

   void syncActiveLabelPresetIntoConfig() {
      SettingsActiveLabelPresetState.syncIntoConfig(this);
   }

   boolean resetActiveLabelPreset(ModConfig cfg) {
      return SettingsActiveLabelPresetState.resetActiveLabelPreset(this, cfg);
   }

   @Override
   public void onPresetLibraryClosed() {
      SettingsActiveLabelPresetState.onPresetLibraryClosed(this);
   }

   @Override
   public void openPresetForEditing(String presetId) {
      SettingsActiveLabelPresetState.openPresetForEditing(this, presetId);
   }

   void switchActivePresetForEditing(String presetId) {
      SettingsActiveLabelPresetState.switchActivePresetForEditing(this, presetId);
   }

   void prepareDetachedStylistConfig() {
      SettingsDetachedStylistState.prepareConfig(this);
   }

   /** Refreshes the in-screen composer state from the current waypoint without re-snapshotting originals. */
   void loadDetachedComposerStateFromWaypoint(ModConfig cfg) {
      SettingsDetachedStylistState.loadComposerStateFromWaypoint(this, cfg);
   }

   /**
    * True if the waypoint's stored composition + globals exactly match its source preset (including
    * icon source). Used to decide whether the standalone-Stylist "Restore Preset" button is
    * actionable.
    */
   boolean detachedWaypointMatchesPreset() {
      Waypoint waypoint = this.detachedStylistWaypoint;
      HopliteAppearanceScreen.Kind specialKind = this.detachedSpecialWaypointKind();
      return SettingsComposerPresetActions.detachedWaypointMatchesPreset(
         waypoint,
         specialKind,
         specialKind != null ? this.specialPresetComposition(specialKind) : null,
         specialKind != null ? this.specialPresetGlobals(specialKind) : null
      );
   }

   boolean detachedWaypointMatchesPresetIgnoringSourcedFields() {
      Waypoint waypoint = this.detachedStylistWaypoint;
      HopliteAppearanceScreen.Kind specialKind = this.detachedSpecialWaypointKind();
      return SettingsComposerPresetActions.detachedWaypointMatchesPresetIgnoringSourcedFields(
         waypoint,
         specialKind,
         specialKind != null ? this.specialPresetComposition(specialKind) : null,
         specialKind != null ? this.specialPresetGlobals(specialKind) : null
      );
   }

   boolean primaryComposerSelectionMatchesPresetOrigin(LabelComposition comp) {
      return SettingsComposerPresetActions.primarySelectionMatchesPresetOrigin(
         this.activeLabelPreset,
         comp,
         this.composerSelection,
         COMPOSER_UNDO_GSON
      );
   }

   boolean primaryComposerPresetMatchesResetSource(ModConfig cfg, LabelComposition comp) {
      return SettingsComposerPresetActions.primaryPresetMatchesResetSource(this.activeLabelPreset, cfg, comp);
   }

   String detachedWaypointName() {
      return SettingsDetachedStylistState.waypointName(this);
   }

   void setDetachedWaypointName(String raw) {
      SettingsDetachedStylistState.setWaypointName(this, raw);
   }

   void applyDetachedWaypointPreset(LabelPreset preset) {
      SettingsComposerPresetActions.applyDetachedWaypointPreset(this, preset);
   }

   boolean applyDetachedWaypointChangesToPreset(ModConfig cfg, LabelComposition comp) {
      return SettingsDetachedStylistState.applyChangesToPreset(this, cfg, comp);
   }

   boolean restoreDetachedWaypointElementFromPreset(ModConfig cfg, LabelComposition comp, String kind) {
      return SettingsDetachedStylistState.restoreElementFromPreset(this, cfg, comp, kind);
   }

   void persistDetachedWaypointStyle(ModConfig cfg, LabelComposition comp) {
      SettingsDetachedStylistState.persistWaypointStyle(this, cfg, comp);
   }

   void restoreDetachedStylistConfig() {
      SettingsDetachedStylistState.restoreConfig(this);
   }

   void persistActiveLabelPreset(ModConfig cfg, LabelComposition comp) {
      SettingsActiveLabelPresetState.persistActiveLabelPreset(this, cfg, comp);
   }

   /**
    * After a preset is saved, any waypoint that points to this preset and whose stored composition
    * still exactly matches the OLD preset is by definition uncustomized â€” clear its baked copy so
    * lazy resolution picks up the new preset on next render.
    */
   void composerExitPresetRename(boolean commit) {
      SettingsComposerPresetActions.exitPresetRename(this, commit);
   }


   void showStatus(Component message, ChatFormatting color) {
      this.statusMessage = message.copy().withStyle(color);
      this.statusMessageUntilMs = System.currentTimeMillis() + 4000L;
   }

   void confirmFactoryResetAllData() { this.factoryResetPopup.open(); }

   void putTip(AbstractWidget widget, String... lines) {
      this.tooltips.put(widget, lines);
   }

   @Environment(EnvType.CLIENT)
   static enum Page {
      GENERAL("General"),
      NOTIFICATIONS("Notifications"),
      KEYBINDS("Keybinds"),
      SHARING("Sharing"),
      WAYPOINTS_LABEL_STYLIST("Waypoint Presets"),
      TEMPLATES("Templates"),
      HOPLITE("Hoplite"),
      IMPORT("Import / Export"),
      DEV("Dev");

      final String label;

      private Page(String label) {
         this.label = label;
      }
   }
}
