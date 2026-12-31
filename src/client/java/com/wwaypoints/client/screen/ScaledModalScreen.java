package com.wwaypoints.client.screen;

import com.wwaypoints.client.UiScale;
import com.wwaypoints.WaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Shared foundation for centered modal screens that use the configured menu scale.
 */
abstract class ScaledModalScreen extends com.wwaypoints.client.compat.CompatScreen {
	protected static final int DEFAULT_PADDING = 10;
	protected static final int PANEL_HEADER_HEIGHT = 24;
	protected static final int DEFAULT_BUTTON_HEIGHT = 20;

	protected final Screen parent;
	protected final int preferredPanelWidth;
	protected final int preferredPanelHeight;
	protected final int minimumPanelHeight;

	protected int panelX;
	protected int panelY;
	protected int panelWidth;
	protected int panelHeight;
	protected int padding = DEFAULT_PADDING;
	protected int buttonHeight = DEFAULT_BUTTON_HEIGHT;
	protected float screenScale = 1.0f;
	private final UiTooltips resetTooltips = new UiTooltips();
	private boolean sharingBlockedAtInit;
	private boolean sharingUpdateAtInit;
	boolean sharingUnavailable;
	String sharingUnavailableContext;
	boolean watchSharingAvailability;

	protected ScaledModalScreen(
		Screen parent,
		Component title,
		int preferredPanelWidth,
		int preferredPanelHeight,
		int minimumPanelHeight
	) {
		super(title);
		this.parent = parent;
		this.preferredPanelWidth = preferredPanelWidth;
		this.preferredPanelHeight = preferredPanelHeight;
		this.minimumPanelHeight = minimumPanelHeight;
	}

	@Override
	protected final void init() {
		sharingBlockedAtInit = com.wwaypoints.client.sharing.SharingAvailability.outdated();
		sharingUpdateAtInit = com.wwaypoints.client.sharing.SharingAvailability.updateAvailable();
		sharingUnavailable = false;
		clearWidgets();
		resetTooltips.clear();
		Minecraft minecraft = Minecraft.getInstance();
		screenScale = parent instanceof ImportUiChrome.ScaleOwner owner ? owner.importUiScale()
			: UiScale.menuScaleFactor(minecraft, WaypointsClient.getConfig());
		int actualWidth = minecraft.getWindow().getGuiScaledWidth();
		int actualHeight = minecraft.getWindow().getGuiScaledHeight();
		screenScale = ModalScaleFit.fit(screenScale, minecraft.getWindow().getGuiScale(),
			actualWidth, actualHeight, minimumLayoutWidth(), minimumLayoutHeight());
		width = Math.max(1, Math.round(actualWidth / screenScale));
		height = Math.max(1, Math.round(actualHeight / screenScale));
		panelWidth = Math.min(preferredPanelWidth, Math.max(220, width - 24));
		panelHeight = Math.min(preferredPanelHeight, Math.max(minimumPanelHeight, height - 24));
		panelX = (width - panelWidth) / 2;
		panelY = (height - panelHeight) / 2;
		initModal();
	}

	protected abstract void initModal();

	/** Opt-in minimum logical canvas, including the modal's outer margins. */
	protected int minimumLayoutWidth() { return 0; }
	protected int minimumLayoutHeight() { return 0; }

	final <T extends net.minecraft.client.gui.components.events.GuiEventListener & net.minecraft.client.gui.components.Renderable & net.minecraft.client.gui.narration.NarratableEntry> T addModalWidget(T widget) {
		if (widget instanceof SettingsRevertButton reset) resetTooltips.put(reset, "Reset to default");
		return addRenderableWidget(widget);
	}

	protected void renderModalContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
	}

	/** Foreground content that shares the modal's scale, rendered after its controls. */
	protected void renderModalOverlay(GuiGraphics graphics, int mouseX, int mouseY) {
	}

	/** Foreground content in the unscaled Minecraft screen coordinate space. */
	protected void renderScreenOverlay(GuiGraphics graphics, int mouseX, int mouseY) {
	}

	protected int modalPanelBackground() {
		return ScreenPopupHost.isRenderingHostedPopup() ? UiTheme.POPUP_PANEL_BG : UiTheme.PANEL_BG;
	}

	protected int modalHeaderBackground() {
		return ScreenPopupHost.isRenderingHostedPopup() ? UiTheme.POPUP_HEADER_BG : UiTheme.PANEL_HEADER_BG;
	}

	protected boolean renderPanelShadow() {
		return true;
	}

	protected void renderModalHeaderTitle(GuiGraphics graphics) {
		graphics.drawCenteredString(font, title, panelX + panelWidth / 2, UiRenderUtil.centeredTextY(panelY, PANEL_HEADER_HEIGHT, font.lineHeight), UiTheme.TEXT);
	}

	protected boolean submitOnEnter() {
		return false;
	}

	protected void submitModal() {
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (UiInlineNumberInput.handleFocusedKey(this, event)) return true;
		if (event != null && !sharingUnavailable && submitOnEnter()
			&& (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
			submitModal();
			return true;
		}
		if (event != null && event.key() == GLFW.GLFW_KEY_ESCAPE) {
			closeToParent();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public final void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
		if (watchSharingAvailability && (sharingBlockedAtInit != com.wwaypoints.client.sharing.SharingAvailability.outdated()
			|| sharingUpdateAtInit != com.wwaypoints.client.sharing.SharingAvailability.updateAvailable())) init();
		int scaledMouseX = (int)Math.round(mouseX / screenScale);
		int scaledMouseY = (int)Math.round(mouseY / screenScale);
        var pointer = UiDropdownPointer.capture(scaledMouseX, scaledMouseY);
        scaledMouseX = pointer.backgroundX(); scaledMouseY = pointer.backgroundY();
		com.wwaypoints.client.compat.GuiCompat.pose(graphics).pushMatrix();
		com.wwaypoints.client.compat.GuiCompat.pose(graphics).scale(screenScale, screenScale);
		if (!ScreenPopupHost.isRenderingHostedPopup()) {
			graphics.fill(0, 0, width, height, UiTheme.OVERLAY_DIM);
		}
		if (renderPanelShadow()) {
			graphics.fill(panelX - 6, panelY - 6, panelX + panelWidth + 6, panelY + panelHeight + 6,
				ScreenPopupHost.isRenderingHostedPopup() ? UiTheme.POPUP_PANEL_SHADOW : 0x30000000);
		}
		graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, modalPanelBackground());
		graphics.fill(panelX, panelY, panelX + panelWidth, panelY + PANEL_HEADER_HEIGHT, modalHeaderBackground());
		com.wwaypoints.client.compat.GuiCompat.renderOutline(graphics, panelX, panelY, panelWidth, panelHeight, UiTheme.PANEL_BORDER);
		renderModalHeaderTitle(graphics);
		renderModalContent(graphics, scaledMouseX, scaledMouseY, delta);
		super.render(graphics, scaledMouseX, scaledMouseY, delta);
		renderModalOverlay(graphics, pointer.x(), pointer.y());
		com.wwaypoints.client.compat.GuiCompat.pose(graphics).popMatrix();
		MembershipCelebrationOverlay.render(this, graphics);
		renderScreenOverlay(graphics, mouseX, mouseY);
		if (!SharingUnavailableUi.renderButtonHint(children(), graphics, pointer.x(), pointer.y(), mouseX, mouseY))
			resetTooltips.renderRegistered(graphics, font, pointer.x(), pointer.y(), mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		return super.mouseClicked(scale(event), doubleClick);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		return super.mouseDragged(scale(event), dragX / screenScale, dragY / screenScale);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		return super.mouseReleased(scale(event));
	}

	@Override
	public boolean mouseScrolled(
		double mouseX,
		double mouseY,
		//? if >=1.20.2
		double deltaX,
		double deltaY
	) {
		//? if <1.20.2
		//double deltaX = 0.0;
		//? if >=1.20.2 {
		return super.mouseScrolled(mouseX / screenScale, mouseY / screenScale, deltaX, deltaY);
		//?} else {
		/*return super.mouseScrolled(mouseX / screenScale, mouseY / screenScale, deltaY);
		*///?}
	}

	private net.minecraft.client.input.MouseButtonEvent scale(net.minecraft.client.input.MouseButtonEvent event) {
		return event == null ? null : new net.minecraft.client.input.MouseButtonEvent(
			event.x() / screenScale,
			event.y() / screenScale,
			event.buttonInfo()
		);
	}

	@Override
	public final void onClose() {
		closeToParent();
	}

	protected final void closeToParent() {
		ScreenPopupHost.closeTo(parent);
	}
}
