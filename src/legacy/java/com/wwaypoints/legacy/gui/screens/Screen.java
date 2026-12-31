package com.wwaypoints.legacy.gui.screens;

import com.wwaypoints.legacy.client.Minecraft;
import com.wwaypoints.legacy.glfw.GLFW;
import com.wwaypoints.legacy.gui.Font;
import com.wwaypoints.legacy.gui.GuiGraphics;
import com.wwaypoints.legacy.gui.components.Renderable;
import com.wwaypoints.legacy.gui.components.events.GuiEventListener;
import com.wwaypoints.legacy.gui.narration.NarratableEntry;
import com.wwaypoints.legacy.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 1.8.9 stand-in for Mojang's 1.20.1 {@code Screen}: widgets, focus, dragging and Esc-to-close behave as in Mojang's.
 * {@link LegacyScreenHost} puts it on screen as a real 1.8.9 screen and feeds it input.
 */
public abstract class Screen implements com.wwaypoints.legacy.gui.components.events.ContainerEventHandler, Renderable {
	protected final Component title;
	private final List<GuiEventListener> children = new ArrayList<>();
	private final List<NarratableEntry> narratables = new ArrayList<>();
	public final List<Renderable> renderables = new ArrayList<>();
	protected Minecraft minecraft;
	protected Font font;
	public int width;
	public int height;
	private GuiEventListener focused;
	private boolean dragging;

	protected Screen(Component title) {
		this.title = title;
	}

	public Component getTitle() {
		return title;
	}

	public Component getNarrationMessage() {
		return title;
	}

	public final void init(Minecraft minecraft, int width, int height) {
		this.minecraft = minecraft;
		this.font = minecraft.font;
		this.width = width;
		this.height = height;
		clearWidgets();
		setFocused(null);
		init();
	}

	protected void init() {
	}

	public void resize(Minecraft minecraft, int width, int height) {
		init(minecraft, width, height);
	}

	protected void rebuildWidgets() {
		clearWidgets();
		setFocused(null);
		init();
	}

	public void tick() {
	}

	public void removed() {
	}

	public void added() {
	}

	public boolean isPauseScreen() {
		return true;
	}

	public boolean shouldCloseOnEsc() {
		return true;
	}

	public void onClose() {
		minecraft.setScreen(null);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		for (Renderable renderable : new ArrayList<>(renderables)) renderable.render(graphics, mouseX, mouseY, partialTick);
	}

	/** Newer versions' shade over the world behind an in-game screen, or the dirt background in menus. */
	public void renderBackground(GuiGraphics graphics) {
		if (minecraft.level != null) {
			graphics.fill(0, 0, width, height, 0x40000000);
		} else {
			LegacyScreenHost.renderDirtBackground(width, height);
		}
	}

	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderBackground(graphics);
	}

	// ---- widgets ----

	protected <T extends GuiEventListener & Renderable & NarratableEntry> T addRenderableWidget(T widget) {
		renderables.add(widget);
		return addWidget(widget);
	}

	protected <T extends Renderable> T addRenderableOnly(T renderable) {
		renderables.add(renderable);
		return renderable;
	}

	protected <T extends GuiEventListener & NarratableEntry> T addWidget(T widget) {
		children.add(widget);
		narratables.add(widget);
		return widget;
	}

	protected void removeWidget(GuiEventListener widget) {
		if (widget instanceof Renderable renderable) renderables.remove(renderable);
		if (widget instanceof NarratableEntry narratable) narratables.remove(narratable);
		children.remove(widget);
		if (focused == widget) setFocused(null);
	}

	protected void clearWidgets() {
		renderables.clear();
		children.clear();
		narratables.clear();
	}

	@Override
	public List<? extends GuiEventListener> children() {
		return children;
	}

	// ---- focus and dragging (Mojang's ContainerEventHandler) ----

	@Override
	public GuiEventListener getFocused() {
		return focused;
	}

	@Override
	public void setFocused(GuiEventListener listener) {
		if (focused == listener) return;
		if (focused != null) focused.setFocused(false);
		if (listener != null) listener.setFocused(true);
		focused = listener;
	}

	@Override
	public void setFocused(boolean focused) {
	}

	@Override
	public boolean isFocused() {
		return true;
	}

	public boolean isDragging() {
		return dragging;
	}

	public void setDragging(boolean dragging) {
		this.dragging = dragging;
	}

	public Optional<GuiEventListener> getChildAt(double mouseX, double mouseY) {
		for (GuiEventListener child : children) {
			if (child.isMouseOver(mouseX, mouseY)) return Optional.of(child);
		}
		return Optional.empty();
	}

	@Override
	public void mouseMoved(double mouseX, double mouseY) {
		for (GuiEventListener child : new ArrayList<>(children)) child.mouseMoved(mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		// Only the widget under the mouse is asked, and the click counts as used either way, like Mojang's
		GuiEventListener child = getChildAt(mouseX, mouseY).orElse(null);
		if (child == null) return false;
		if (child.mouseClicked(mouseX, mouseY, button)) {
			setFocused(child);
			if (button == 0) setDragging(true);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		// The widget being dragged gets the release wherever the mouse is, like Mojang's
		if (button != 0 || !dragging) return false;
		setDragging(false);
		return focused != null && focused.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		return focused != null && dragging && button == 0 && focused.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
		return getChildAt(mouseX, mouseY).filter(child -> child.mouseScrolled(mouseX, mouseY, delta)).isPresent();
	}

	@Override
	public boolean keyPressed(int key, int scancode, int modifiers) {
		if (key == GLFW.GLFW_KEY_ESCAPE && shouldCloseOnEsc()) {
			onClose();
			return true;
		}
		if (focused != null && focused.keyPressed(key, scancode, modifiers)) return true;
		if (key == GLFW.GLFW_KEY_TAB) {
			moveFocus((modifiers & GLFW.GLFW_MOD_SHIFT) != 0);
			return true;
		}
		return false;
	}

	@Override
	public boolean keyReleased(int key, int scancode, int modifiers) {
		return focused != null && focused.keyReleased(key, scancode, modifiers);
	}

	@Override
	public boolean charTyped(char codepoint, int modifiers) {
		return focused != null && focused.charTyped(codepoint, modifiers);
	}

	/** The widget Tab would focus next without wrapping, or null at the end; focus is unchanged. */
	public GuiEventListener nextFocusPath(com.wwaypoints.legacy.gui.navigation.FocusNavigationEvent.TabNavigation event) {
		List<GuiEventListener> candidates = focusCandidates();
		int index = candidates.indexOf(focused);
		int next = index < 0 ? (event.forward() ? 0 : candidates.size() - 1) : index + (event.forward() ? 1 : -1);
		return next >= 0 && next < candidates.size() ? candidates.get(next) : null;
	}

	private List<GuiEventListener> focusCandidates() {
		List<GuiEventListener> candidates = new ArrayList<>();
		for (GuiEventListener child : children) {
			if (!(child instanceof NarratableEntry entry) || entry.isActive()) candidates.add(child);
		}
		return candidates;
	}

	/** Tab and Shift+Tab move focus between the widgets that accept it. */
	private void moveFocus(boolean backwards) {
		List<GuiEventListener> candidates = focusCandidates();
		if (candidates.isEmpty()) return;
		int index = candidates.indexOf(focused);
		int next = index < 0 ? (backwards ? candidates.size() - 1 : 0)
			: Math.floorMod(index + (backwards ? -1 : 1), candidates.size());
		setFocused(candidates.get(next));
	}

	/** Files dropped on the window; 1.8.9 has no drag and drop. */
	public void onFilesDrop(java.util.List<java.nio.file.Path> paths) {
	}

	protected void setInitialFocus(GuiEventListener listener) {
		setFocused(listener);
	}

	public static boolean hasControlDown() {
		return LegacyScreenHost.controlDown();
	}

	public static boolean hasShiftDown() {
		return LegacyScreenHost.shiftDown();
	}

	public static boolean hasAltDown() {
		return LegacyScreenHost.altDown();
	}
}
