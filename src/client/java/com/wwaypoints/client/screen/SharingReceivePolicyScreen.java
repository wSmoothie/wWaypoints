package com.wwaypoints.client.screen;

import com.wwaypoints.client.compat.WidgetVisibility;

import com.wwaypoints.client.sharing.SharingReceivePolicy;
import com.wwaypoints.client.sharing.SharingReceivePolicyService;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Account-wide receive-policy editor with optimistic, automatic backend saves. */
final class SharingReceivePolicyScreen extends ScaledModalScreen {
	private static final Identifier CLOSE_ICON = icon("close.png");
	private static final Identifier GROUP_ICON = icon("invite_group.png");
	private static final Identifier BLACKLIST_ICON = icon("invite_blacklist.png");
	private static final Identifier CHECK_ICON = icon("invite_check.png");
	private static final Identifier PLUS_ICON = icon("invite_plus.png");
	private static final Identifier INFO_ICON = icon("invite_info.png");
	private static final Identifier TRASH_ICON = icon("trash16.png");
	private static final Layout STANDARD = new Layout(70, 112, 48, 168, 66, 242, 32, 36);
	private static final Layout COMPACT = new Layout(48, 87, 36, 129, 54, 186, 26, 30);
	private static final int ROW_GAP = 4;

	private SharingReceivePolicy policy;
	private com.wwaypoints.client.sharing.SharingReceivePolicyEditor editor;
	private long editorVersion = -1;
	private boolean started;
	private boolean busy;
	private boolean dirty;
	private String status = "Loading invite settings…";
	private String query = "";
	private int scrollRow;
	private int visibleRows;
	private int listPanelY;
	private int listPanelHeight;
	private int listY;
	private int listHeight;
	private int listX;
	private int listWidth;
	private boolean draggingScrollbar;
	private double scrollbarGrabOffset;
	private final List<UiTextureIconButton> removeButtons = new ArrayList<>();
	private EditBox search;
	private UiButton add;
	private Layout layout;

	private record Layout(int toggleTop, int modeTop, int modeHeight,
		int infoTop, int infoHeight, int listTop, int inputHeight, int rowHeight) {
		int rowStride() { return rowHeight + ROW_GAP; }
	}

	SharingReceivePolicyScreen(SettingsScreen parent) {
		super(parent, Component.literal("Invite Settings"), 640, 500, 320);
		padding = 14;
	}

	@Override protected int minimumLayoutWidth() { return 500; }
	@Override protected int minimumLayoutHeight() { return SharingUnavailableUi.minimumHeight(minimumPanelHeight + 24); }
	@Override protected int modalHeaderBackground() { return modalPanelBackground(); }

	@Override
	protected void initModal() {
        if (SharingUnavailableUi.buildIfBlocked(this, null, "Invitation preferences cannot be changed while sharing is disabled.")) return;
		syncEditor();
		layout = panelHeight < 390 ? COMPACT : STANDARD;
		boolean restoreSearchFocus = search != null && search.isFocused();
		search = null;
		add = null;
		draggingScrollbar = false;
		removeButtons.clear();
		addModalWidget(new UiTextureButton(panelX + panelWidth - 22, panelY + 8, 16, 16,
			Component.literal("Close"), () -> CLOSE_ICON, 10, 3, this::closeToParent)
			.withIconTint(() -> UiTheme.TEXT_MUTED));
		int x = panelX + padding;
		int width = panelWidth - padding * 2;
		int statusY = panelY + panelHeight - 27;
		listPanelY = panelY + layout.listTop();
		listPanelHeight = Math.max(92, statusY - 9 - listPanelY);

		if (policy != null) {
			UiToggle everyone = new UiToggle(x + width - 44, panelY + layout.toggleTop(), 44, 20, editor::allowsEveryone,
				value -> { editor.allowEveryone(value); syncEditor(); refreshIfOpen(); });
			everyone.setMessage(Component.literal("Allow sharing from everyone"));
			addModalWidget(everyone);
			if (dirty && !editor.saving()) {
				addModalWidget(new UiButton(panelX + panelWidth - padding - 88, panelY + panelHeight - 31,
					88, 20, Component.literal("Retry save"), this::retrySave, true, UiButton.Style.PRIMARY));
			}
			if (editor.allowsEveryone()) return;
			int gap = 7;
			int modeWidth = (width - gap) / 2;
			addMode(x, panelY + layout.modeTop(), modeWidth, false);
			addMode(x + modeWidth + gap, panelY + layout.modeTop(), width - modeWidth - gap, true);

			listX = x + 8;
			listWidth = width - 16;
			int inputY = listPanelY + 8;
			int addWidth = 92;
			int inputGap = 8;
			search = addModalWidget(SearchEditBoxFactory.create(font, listX, inputY,
				listWidth - addWidth - inputGap, layout.inputHeight(), Component.literal("Enter Minecraft username…")));
			search.setHint(CompatEditBox.hint("Enter Minecraft username…"));
			search.setMaxLength(16);
			search.setValue(query);
			search.setResponder(value -> {
				query = value;
				if (add != null) add.active = canAdd();
			});
			search.active = !busy;
			if (restoreSearchFocus && !busy) setFocused(search);
			add = addModalWidget(new UiButton(listX + listWidth - addWidth, inputY, addWidth, layout.inputHeight(),
				Component.literal(busy ? "Working…" : "Add"), this::lookupAndAdd, true, UiButton.Style.PRIMARY)
				.withLeadingIcon(PLUS_ICON));
			add.active = canAdd();

			listY = inputY + layout.inputHeight() + 8;
			listHeight = Math.max(layout.rowHeight(), listPanelY + listPanelHeight - 8 - listY);
			visibleRows = Math.max(1, (listHeight + ROW_GAP) / layout.rowStride());
			int maxScroll = Math.max(0, policy.players().size() - visibleRows);
			scrollRow = Math.max(0, Math.min(scrollRow, maxScroll));
			int end = Math.min(policy.players().size(), scrollRow + visibleRows);
			for (int index = scrollRow; index < end; index++) {
				SharingReceivePolicy.Player player = policy.players().get(index);
				int rowY = listY + (index - scrollRow) * layout.rowStride();
				UiTextureIconButton remove = new UiTextureIconButton(listX + listWidth - 36, rowY + 4,
					30, layout.rowHeight() - 8, Component.literal("Remove " + player.username()), () -> remove(player),
					TRASH_ICON, 0xFFFF5964, UiButton.Style.DANGER);
				addModalWidget(remove);
				removeButtons.add(remove);
			}
		} else if (!editor.loading() && started) {
			addModalWidget(new UiButton(panelX + panelWidth / 2 - 42, panelY + panelHeight / 2,
				84, 22, Component.literal("Retry load"), this::load, true, UiButton.Style.PRIMARY));
		}

		if (!started) {
			started = true;
			load();
		}
	}

	private void addMode(int x, int y, int width, boolean whitelist) {
		boolean selected = policy.whitelist() == whitelist;
		SharingPolicyModeButton button = new SharingPolicyModeButton(x, y, width, layout.modeHeight(),
			Component.literal(whitelist ? "Whitelist" : "Block list"),
			Component.literal(whitelist ? "Only allow specific players" : "Block specific players"),
			whitelist ? CHECK_ICON : BLACKLIST_ICON, selected,
			() -> {
				if (!selected) persist(policy.withMode(whitelist));
			});
		addModalWidget(button);
	}

	@Override public void tick() {
		super.tick();
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		if (syncEditor()) refreshIfOpen();
	}

	private boolean syncEditor() {
		var next = SharingReceivePolicyService.editor();
		if (editor == next && editorVersion == next.version()) return false;
		editor = next;
		editorVersion = editor.version();
		policy = editor.policy();
		dirty = editor.dirty();
		if (!busy) status = editor.status();
		return true;
	}

	private void load() {
		editor.load();
		syncEditor();
		refreshIfOpen();
	}

	private void lookupAndAdd() {
		if (!canAdd()) return;
		String requestedName = query.trim();
		busy = true;
		status = "Finding " + requestedName + "…";
		init();
		var lookupEditor = editor;
		long preventionGeneration = editor.preventionGeneration();
		new SharingReceivePolicyService().lookup(requestedName).whenComplete((player, error) -> Minecraft.getInstance().execute(() -> {
			if (lookupEditor != SharingReceivePolicyService.editor()) { busy = false; syncEditor(); refreshIfOpen(); return; }
			if (preventionGeneration != editor.preventionGeneration()) { busy = false; status = editor.status(); refreshIfOpen(); return; }
			if (error != null) {
				busy = false;
				status = SharingReceivePolicyService.errorMessage(error);
				refreshIfOpen();
				return;
			}
			SharingReceivePolicy updated = editor.policy().add(player);
			if (updated == policy) {
				busy = false;
				status = player.username() + " is already on the list.";
				refreshIfOpen();
				return;
			}
			query = "";
			busy = false;
			if (editor.allowsEveryone()) { status = editor.status(); refreshIfOpen(); return; }
			persist(updated);
		}));
	}

	private void remove(SharingReceivePolicy.Player player) {
		persist(policy.remove(player));
	}

	private void retrySave() {
		editor.retry();
		syncEditor();
		refreshIfOpen();
	}

	private void persist(SharingReceivePolicy updated) {
		editor.edit(updated);
		syncEditor();
		refreshIfOpen();
	}

	private boolean canAdd() {
		return policy != null && !editor.allowsEveryone() && !busy && !query.trim().isEmpty()
			&& policy.players().size() < SharingReceivePolicy.MAX_PLAYERS;
	}

	private void refreshIfOpen() {
		if (ScreenPopupHost.isActive(this)) init();
	}

	@Override protected boolean submitOnEnter() { return search != null && search.isFocused(); }
	@Override protected void submitModal() { lookupAndAdd(); }

	@Override
	protected void renderModalHeaderTitle(GuiGraphics graphics) {
		int iconX = panelX + padding;
		int iconY = panelY + 17;
		com.wwaypoints.client.compat.GuiCompat.blit(graphics, GROUP_ICON, iconX, iconY,
			0.0F, 0.0F, 16, 16, 16, 16, 0xFFF2F5FA);
		graphics.drawString(font, title, iconX + 27, panelY + 12, UiTheme.TEXT, false);
		graphics.drawString(font, Component.literal("Control who can share waypoints, presets and folders with you."),
			iconX + 27, panelY + 29, UiTheme.TEXT_MUTED, false);
	}

	@Override
	protected void renderModalContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (SharingUnavailableUi.renderIfBlocked(this, graphics)) return;
		if (policy == null) {
			graphics.drawCenteredString(font, Component.literal(status), panelX + panelWidth / 2,
				panelY + panelHeight / 2 - 18, UiTheme.TEXT_MUTED);
			return;
		}

		int x = panelX + padding;
		int width = panelWidth - padding * 2;
		graphics.drawString(font, Component.literal("Allow sharing from everyone"), x, panelY + layout.toggleTop(), UiTheme.TEXT, false);
		graphics.drawString(font, Component.literal("Turn off to choose a whitelist or block list."),
			x, panelY + layout.toggleTop() + 18, UiTheme.TEXT_MUTED, false);
		if (editor.allowsEveryone()) {
			graphics.drawString(font, Component.literal("Anyone can send you waypoints, presets and folder invitations."),
				x, panelY + 125, UiTheme.TEXT_MUTED, false);
			graphics.drawString(font, Component.literal("Your prevention list is kept on this device for when you turn this off."),
				x, panelY + 143, UiTheme.TEXT_MUTED, false);
			renderStatus(graphics);
			return;
		}
		int infoY = panelY + layout.infoTop();
		drawCard(graphics, x, infoY, width, layout.infoHeight(), 0x401A2026, 0x40586673);
		com.wwaypoints.client.compat.GuiCompat.blit(graphics, INFO_ICON, x + 13, infoY + 9,
			0.0F, 0.0F, 16, 16, 16, 16, 0xFF69B0FF);
		String heading = policy.whitelist()
			? "Only allowed players can send you invites."
			: "Blocked players cannot send you invites.";
		int lineStep = font.lineHeight + (layout == COMPACT ? 3 : 6);
		graphics.drawString(font, Component.literal(heading), x + 40, infoY + 6, UiTheme.TEXT, false);
		graphics.drawString(font, Component.literal("Applies to one-time sends and folder invitations."),
			x + 40, infoY + 6 + lineStep, UiTheme.TEXT_MUTED, false);
		graphics.drawString(font, Component.literal("Disallowed senders cannot find you in sharing search."),
			x + 40, infoY + 6 + lineStep * 2, UiTheme.TEXT_MUTED, false);
		graphics.drawString(font, Component.literal("Hoplite parties: use the Party management setting."),
			x + 40, infoY + 6 + lineStep * 3, UiTheme.TEXT_MUTED, false);

		drawCard(graphics, x, listPanelY, width, listPanelHeight, 0x30151A1F, 0x40515D69);
		int end = Math.min(policy.players().size(), scrollRow + visibleRows);
		for (int index = scrollRow; index < end; index++) {
			SharingReceivePolicy.Player player = policy.players().get(index);
			int rowY = listY + (index - scrollRow) * layout.rowStride();
			drawCard(graphics, listX, rowY, listWidth, layout.rowHeight(), 0x45171C21, 0x304C5864);
			SharePlayerFace.render(graphics, player.username(), player.uuid(), listX + 7,
				rowY + (layout.rowHeight() - 24) / 2, 24);
			graphics.drawString(font, Component.literal(player.username()), listX + 39,
				UiRenderUtil.centeredTextY(rowY, layout.rowHeight(), font.lineHeight), UiTheme.TEXT, false);
		}
		if (policy.players().isEmpty()) {
			String empty = policy.whitelist()
				? "Nobody is allowed yet. Add a Minecraft username above."
				: "No blocked players. Anyone can send you an invite.";
			graphics.drawCenteredString(font, Component.literal(empty), panelX + panelWidth / 2,
				listY + Math.max(12, listHeight / 2 - 5), UiTheme.TEXT_MUTED);
		}
		renderScrollbar(graphics);
		renderStatus(graphics);
	}

	private void renderStatus(GuiGraphics graphics) {
		int y = panelY + panelHeight - 27;
		int color = busy ? 0xFFFFD479 : dirty ? 0xFFFF8B8B : 0xFF69DB93;
		Identifier icon = busy || dirty ? INFO_ICON : CHECK_ICON;
		com.wwaypoints.client.compat.GuiCompat.blit(graphics, icon, panelX + padding, y,
			0.0F, 0.0F, 16, 16, 16, 16, color);
		int maxWidth = panelWidth - padding * 2 - (dirty && !editor.saving() ? 112 : 24);
		graphics.drawString(font, Component.literal(fit(status, maxWidth)), panelX + padding + 23, y + 4, color, false);
	}

	@Override
	protected void renderScreenOverlay(GuiGraphics graphics, int mouseX, int mouseY) {
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		for (UiTextureIconButton remove : removeButtons) {
			if (WidgetVisibility.get(remove) && remove.isHovered()) {
				com.wwaypoints.client.compat.GuiCompat.tooltip(graphics, remove.getMessage(), mouseX, mouseY);
				return;
			}
		}
	}

	private void renderScrollbar(GuiGraphics graphics) {
		UiListViewport.ScrollbarThumb thumb = UiListViewport.scrollbarThumb(
			listY, listHeight, visibleRows, policy.players().size(), scrollRow, 18);
		if (thumb == null) return;
		int x = listX + listWidth - 3;
		graphics.fill(x, listY, x + 2, listY + listHeight, 0x503A4658);
		graphics.fill(x, thumb.y(), x + 2, thumb.y() + thumb.height(), 0xFF718198);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY,
		//? if >=1.20.2
		double deltaX,
		double deltaY) {
		//? if <1.20.2
		//double deltaX = 0.0;
		double x = mouseX / screenScale;
		double y = mouseY / screenScale;
		if (policy != null && !editor.allowsEveryone() && UiListViewport.contains(x, y, listX, listY, listWidth, listHeight)) {
			int next = UiListViewport.scrollRowByWheel(scrollRow, deltaY, policy.players().size(), visibleRows);
			if (next != scrollRow) {
				scrollRow = next;
				init();
			}
			return true;
		}
		//? if >=1.20.2 {
		return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
		//?} else {
		/*return super.mouseScrolled(mouseX, mouseY, deltaY);
		*///?}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return super.mouseClicked(event, doubleClick);
		if (event != null && event.button() == 0
			&& handleScrollbarClick(event.x() / screenScale, event.y() / screenScale)) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
		if (event != null && event.button() == 0 && draggingScrollbar) {
			scrollbarDragTo(event.y() / screenScale);
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
		if (event != null && event.button() == 0 && draggingScrollbar) {
			draggingScrollbar = false;
			return true;
		}
		return super.mouseReleased(event);
	}

	private boolean handleScrollbarClick(double mouseX, double mouseY) {
		if (policy == null || editor.allowsEveryone() || policy.players().size() <= visibleRows) return false;
		int trackX = listX + listWidth - 3;
		if (!UiListViewport.scrollbarTrackContains(mouseX, mouseY, trackX, listY, listHeight, 5)) return false;
		UiListViewport.ScrollbarThumb thumb = UiListViewport.scrollbarThumb(
			listY, listHeight, visibleRows, policy.players().size(), scrollRow, 18);
		if (thumb == null) return false;
		if (mouseY >= thumb.y() && mouseY <= thumb.y() + thumb.height()) {
			scrollbarGrabOffset = mouseY - thumb.y();
		} else {
			scrollbarGrabOffset = thumb.height() / 2.0;
			scrollbarDragTo(mouseY);
		}
		draggingScrollbar = true;
		return true;
	}

	private void scrollbarDragTo(double mouseY) {
		int next = UiListViewport.scrollRowForScrollbarClick(
			mouseY, scrollbarGrabOffset, listY, listHeight, visibleRows, policy.players().size(), 18);
		if (next != scrollRow) {
			scrollRow = next;
			boolean held = draggingScrollbar;
			init();
			draggingScrollbar = held;
		}
	}

	private static void drawCard(GuiGraphics graphics, int x, int y, int width, int height, int background, int border) {
		graphics.fill(x, y, x + width, y + height, background);
		com.wwaypoints.client.compat.GuiCompat.renderOutline(graphics, x, y, width, height, border);
	}

	private String fit(String value, int maxWidth) {
		if (value == null || font.width(value) <= maxWidth) return value == null ? "" : value;
		String suffix = "…";
		return font.plainSubstrByWidth(value, Math.max(0, maxWidth - font.width(suffix))) + suffix;
	}

	private static Identifier icon(String name) {
		return com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/" + name);
	}
}
