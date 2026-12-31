package com.wwaypoints.client.screen;

import com.wwaypoints.client.compat.WidgetVisibility;

import com.wwaypoints.client.hoplite.HoplitePartyIntegration;
import com.wwaypoints.client.sharing.WaypointSharingService;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/** Shared username entry and local suggestions for normal and party sharing. */
final class ShareRecipientPicker {
	private static final int ROW_HEIGHT = 34;
	private static final int ROW_GAP = 3;
	private static final int ROW_STRIDE = ROW_HEIGHT + ROW_GAP;
	private final ShareRecipientSelection selection = new ShareRecipientSelection();
	private final List<SharePlayerRowButton> rows = new ArrayList<>();
	private ScaledModalScreen host;
	private EditBox search;
	private UiButton add;
	private String query = "";
	private Runnable refresh;
	private Consumer<String> directUsernameSubmit;
	private boolean multiple;
	private boolean busy;
	private boolean discovering;
	private boolean failed;
	private boolean focusInput;
	private String focusedRecipient;
	private boolean hoplite;
	private boolean partyFilters;
	private boolean showAccountStatus;
	private final Map<String, Boolean> playerEntitlements = new HashMap<>();
	private boolean loadingFriends;
	private boolean requestedFriends;
	private ShareRecipientFilter filter = ShareRecipientFilter.ALL;
	private final PillIndicator filterIndicator = new PillIndicator();
	private int x;
	private int y;
	private int width;
	private int listY;
	private int listHeight;
	private int visibleRows;
	private int scrollRow;
	private boolean dragging;
	private double grabOffset;

	ShareRecipientPicker partyFilters(boolean enabled) {
		partyFilters = enabled;
		return this;
	}

	void setAvailable(List<String> usernames) {
		selection.setAvailable(usernames);
		SharePlayerFace.preload(selection.candidates(""));
	}

	void showAccountStatus(boolean enabled) {
		showAccountStatus = enabled;
	}

	void setPlayerEntitlements(List<WaypointSharingService.Player> players) {
		playerEntitlements.clear();
		for (var player : players) {
			playerEntitlements.put(player.username().toLowerCase(Locale.ROOT), player.paid());
		}
	}

	private String accountStatus(String username) {
		if (!showAccountStatus) return "";
		Boolean paid = playerEntitlements.get(username.toLowerCase(Locale.ROOT));
		return paid == null ? "Status unknown" : paid ? "Patreon" : "Free user";
	}

	List<String> selected() {
		return selection.selected();
	}

	java.util.Set<String> selectedPatreonRecipients() {
		return selected().stream().filter(name -> Boolean.TRUE.equals(playerEntitlements.get(name.toLowerCase(Locale.ROOT))))
			.collect(java.util.stream.Collectors.toUnmodifiableSet());
	}

	void retainSelected(List<String> usernames) { selection.retain(usernames); }

	void clear() {
		selection.clear();
		focusedRecipient = null;
		query = "";
		scrollRow = 0;
	}

	ShareRecipientPicker directUsernameSubmit(Consumer<String> submit) {
		directUsernameSubmit = submit;
		return this;
	}

	void build(ScaledModalScreen host, Font font, int x, int y, int width, int bottom,
		boolean multiple, boolean busy, boolean discovering, boolean failed, Runnable refresh, Runnable retry) {
		this.x = x;
		this.host = host;
		this.y = y;
		this.width = width;
		this.multiple = multiple;
		this.busy = busy;
		this.discovering = discovering;
		this.failed = failed;
		this.refresh = refresh;
		hoplite = partyFilters && HoplitePartyIntegration.active();
		if (!hoplite) filter = ShareRecipientFilter.ALL;
		boolean focus = focusInput || search != null && search.isFocused();
		focusInput = false;
		int addWidth = directUsernameSubmit != null ? 124 : 103;
		search = SearchEditBoxFactory.create(font, x, y + 15, width - addWidth - 6, 24, Component.literal("Player username"));
		search.setHint(CompatEditBox.hint("Username or search…"));
		search.setValue(query);
		search.setEditable(!busy);
		search.setResponder(value -> {
			query = value != null ? value : "";
			scrollRow = 0;
			updateRows();
			add.active = !busy && ShareRecipientSelection.validUsername(query);
		});
		host.addModalWidget(search);
		if (focus) host.setFocused(search);
		add = new UiButton(x + width - addWidth, y + 15, addWidth, 24,
			Component.literal(directUsernameSubmit != null ? "Send Invite" : "Add username"), this::addUsername);
		if (directUsernameSubmit != null) add.withLeadingIcon(SharingInvitationButton.OUTGOING_ICON);
		add.active = !busy && ShareRecipientSelection.validUsername(query);
		host.addModalWidget(add);
		UiButton reload = new UiButton(x + width - 66, y + 46, 66, 18,
			Component.literal(discovering || loadingFriends ? "Loading…" : "Refresh"), () -> {
				if (hoplite && filter == ShareRecipientFilter.FRIENDS) refreshFriends();
				retry.run();
			});
		reload.active = !busy && !discovering && !loadingFriends;
		host.addModalWidget(reload);
		if (hoplite) buildFilters(host, font);
		listY = y + (hoplite ? 100 : 70);
		visibleRows = Math.max(1, (bottom - listY + ROW_GAP) / ROW_STRIDE);
		listHeight = visibleRows * ROW_STRIDE - ROW_GAP;
		rows.clear();
		for (String username : selection.candidates("")) {
			SharePlayerRowButton row = new SharePlayerRowButton(x, listY, width - 8, ROW_HEIGHT, username,
				() -> selection.contains(username), () -> {
					selection.toggle(username, multiple);
					refresh.run();
				}).withAccountStatus(accountStatus(username));
			row.active = !busy;
			rows.add(row);
			host.addModalWidget(row);
		}
		updateRows();
		if (focusedRecipient != null) {
			for (SharePlayerRowButton row : rows) {
				if (WidgetVisibility.get(row) && row.active && focusedRecipient.equals(row.getMessage().getString())) {
					host.setFocused(row);
					break;
				}
			}
			focusedRecipient = null;
		}
	}

	boolean enteringUsername() {
		return search != null && search.isFocused() && !query.isBlank();
	}

	void rememberFocus() {
		focusInput |= search != null && search.isFocused();
		focusedRecipient = null;
		for (SharePlayerRowButton row : rows) {
			if (row.isFocused()) {
				focusedRecipient = row.getMessage().getString();
				break;
			}
		}
	}

	void addUsername() {
		String username = query != null ? query.strip() : "";
		if (busy || !ShareRecipientSelection.validUsername(username)) return;
		if (directUsernameSubmit != null) {
			query = "";
			scrollRow = 0;
			focusInput = true;
			directUsernameSubmit.accept(username);
			return;
		}
		if (!selection.add(username, multiple)) return;
		query = "";
		scrollRow = 0;
		focusInput = true;
		refresh.run();
	}

	void render(GuiGraphics graphics, Font font) {
		graphics.drawString(font, "Add recipients by username", x, y, UiTheme.TEXT, false);
		String label = loadingFriends ? "Scanning friends list…"
			: selected().isEmpty() || directUsernameSubmit != null ? "Available wWaypoints users"
			: "Selected & wWaypoints users · " + selected().size() + " selected";
		graphics.drawString(font, font.plainSubstrByWidth(label, width - 72), x, y + 51, UiTheme.TEXT_MUTED, false);
		List<String> names = candidates();
		if (names.isEmpty()) {
			String message = !query.isBlank() ? "Add an exact username above."
				: loadingFriends ? "Scanning friends list…"
				: discovering ? "Loading wWaypoints users…"
				: failed ? "Suggestions unavailable. You can still enter a username."
				: filter.emptyMessage();
			var lines = font.split(Component.literal(message), width - 16);
			for (int index = 0; index < Math.min(lines.size(), 2); index++) {
				graphics.drawString(font, lines.get(index), x + 8, listY + 12 + index * (font.lineHeight + 2), UiTheme.TEXT_MUTED, false);
			}
		}
		UiListViewport.ScrollbarThumb thumb = UiListViewport.scrollbarThumb(listY, listHeight, visibleRows, names.size(), scrollRow, 18);
		if (thumb != null) {
			graphics.fill(x + width - 3, listY, x + width - 1, listY + listHeight, 0x503A4658);
			graphics.fill(x + width - 3, thumb.y(), x + width - 1, thumb.y() + thumb.height(), 0xFF718198);
		}
	}

	private void updateRows() {
		List<String> names = candidates();
		scrollRow = UiListViewport.clampScrollRow(scrollRow, names.size(), visibleRows);
		int end = Math.min(names.size(), scrollRow + visibleRows);
		List<String> shown = names.subList(scrollRow, end);
		for (SharePlayerRowButton row : rows) {
			int index = shown.indexOf(row.getMessage().getString());
			WidgetVisibility.set(row, index >= 0);
			if (WidgetVisibility.get(row)) row.setY(listY + index * ROW_STRIDE);
		}
	}

	boolean scroll(double mouseX, double mouseY, double deltaY) {
		if (!UiListViewport.contains(mouseX, mouseY, x, listY, width, listHeight)) return false;
		scrollRow = UiListViewport.scrollRowByWheel(scrollRow, deltaY, candidates().size(), visibleRows);
		updateRows();
		return true;
	}

	boolean click(double mouseX, double mouseY) {
		UiTextInputFocus.blurOutside(host, mouseX, mouseY);
		int count = candidates().size();
		if (count <= visibleRows || !UiListViewport.scrollbarTrackContains(mouseX, mouseY, x + width - 3, listY, listHeight, 5)) return false;
		UiListViewport.ScrollbarThumb thumb = UiListViewport.scrollbarThumb(listY, listHeight, visibleRows, count, scrollRow, 18);
		if (thumb == null) return false;
		grabOffset = mouseY >= thumb.y() && mouseY <= thumb.y() + thumb.height() ? mouseY - thumb.y() : thumb.height() / 2.0;
		dragging = true;
		drag(mouseY);
		return true;
	}

	boolean drag(double mouseY) {
		if (!dragging) return false;
		scrollRow = UiListViewport.scrollRowForScrollbarClick(mouseY, grabOffset, listY, listHeight,
			visibleRows, candidates().size(), 18);
		updateRows();
		return true;
	}

	boolean release() {
		boolean consumed = dragging;
		dragging = false;
		return consumed;
	}

	private List<String> candidates() {
		return filter.apply(selection.candidates(query), selection.selected(),
			HoplitePartyIntegration.friends(), HoplitePartyIntegration.lobbyPlayers());
	}

	private void buildFilters(ScaledModalScreen host, Font font) {
		ShareRecipientTabs tabs = new ShareRecipientTabs(x, y + 70, Math.min(width - 8, 240), 24,
			() -> filter, filterIndicator, next -> {
				if (filter == next) return;
				filter = next;
				scrollRow = 0;
				if (next == ShareRecipientFilter.FRIENDS && !requestedFriends) refreshFriends();
				refresh.run();
			});
		tabs.active = !busy;
		host.addModalWidget(tabs);
	}
	private void refreshFriends() {
		if (loadingFriends) return;
		requestedFriends = true;
		loadingFriends = true;
		HoplitePartyIntegration.refreshFriends(() -> {
			loadingFriends = false;
			refresh.run();
		});
	}
}
