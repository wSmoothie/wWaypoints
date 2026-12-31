package com.wwaypoints.client.screen;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointSharingCodec;
import com.wwaypoints.client.sharing.SharingAuthService;
import com.wwaypoints.client.sharing.SharedFolderDraftService;
import com.wwaypoints.client.sharing.PartySyncService;
import com.wwaypoints.client.sharing.WaypointSharingService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class WaypointShareScreen extends ScaledModalScreen {
	private static final Identifier SHARE_ICON = SharingInvitationButton.OUTGOING_ICON;
	private static final Identifier CONVERT_ICON = icon("link.png");
	private static final Identifier CLOSE_ICON = icon("close.png");
	private final Waypoint waypoint;
	private final List<Waypoint> selection;
	private final WaypointSharingService sharing = WaypointSharingService.get();
	private final SharingAuthService auth = SharingAuthService.get();
	private final ShareRecipientPicker recipients = new ShareRecipientPicker();
	private final AvailablePlayerInviteList availableInvites = new AvailablePlayerInviteList();
	private List<String> discoveredPlayers = List.of();
	private List<String> members = List.of();
	private WaypointSharingService.SharedFolderInfo sharedFolder;
	private Mode mode = Mode.ONE_TIME;
	private String owner = "";
	private String notice = "";
	private boolean loading;
	private boolean discovering;
	private boolean peopleLoaded;
	private boolean playersLoaded;
	private final ShareRecipientRefresh recipientRefresh = new ShareRecipientRefresh();
	private boolean playerLoadFailed;
	private boolean availablePlayersExpanded;
	private int page;
	private PartyPeopleLayout peopleLayout;
	private SharingRosterLayout manageLayout;
	private Map<String, Boolean> memberPermissions = Map.of();
	private final Map<String, Boolean> pendingPermissionChanges = new HashMap<>();
	private final Set<String> permissionRequestsInFlight = new HashSet<>();
	private List<SharedFolderPeopleRoster.Person> people = List.of();
	private boolean draggingPeople;
	private double peopleGrab;
	private OffsetEditBox inviteUsername;
	private UiButton inlineInviteButton;
	private String inviteUsernameValue = "";
	private boolean restoreInviteFocus;
	private Boolean focusedFolderChoice;

	WaypointShareScreen(Screen parent, Waypoint waypoint) {
		this(parent, waypoint != null ? List.of(waypoint) : List.of());
	}

	WaypointShareScreen(Screen parent, List<Waypoint> selection) {
		super(parent, Component.literal(screenTitle(selection)), 500, 440, 320);
		this.selection = selection != null ? List.copyOf(selection) : List.of();
		this.waypoint = this.selection.size() == 1 ? this.selection.get(0) : null;
		this.sharedFolder = sharing.sharedFolderFor(waypoint);
		if (waypoint != null && waypoint.getType() == Waypoint.Type.FOLDER && sharedFolder != null) {
			mode = Mode.MANAGE;
		} else if (SharedFolderDraftService.isDraft(waypoint)) {
			mode = Mode.CREATE_FOLDER;
		}
	}

	@Override protected int minimumLayoutWidth() {
		return managingFolder() && !com.wwaypoints.client.sharing.SharingAvailability.blocked()
			? SharingRosterLayout.MINIMUM_WIDTH : 344;
	}

	@Override protected int minimumLayoutHeight() {
		int height = canChooseFolderMode() ? FolderShareModeControls.MINIMUM_HEIGHT : minimumPanelHeight + 24;
		return SharingUnavailableUi.minimumHeight(height);
	}

	private boolean managingFolder() { return mode == Mode.MANAGE && sharedFolder != null; }
	/** Read by the OneClient-native share window. */
	List<Waypoint> selection() { return selection; }

	@Override
	protected void initModal() {
        if (SharingUnavailableUi.buildIfBlocked(this, "Send", "Sending waypoints and shared-folder changes is disabled.")) return;
		if (mode == Mode.MANAGE) resizeManagePanel();
		SharingAuthService.Snapshot account = auth.snapshot();
		auth.ensureValidated(this::refresh);
		if (account.status() != SharingAuthService.Status.SIGNED_IN) {
			buildSignedOut(account);
			return;
		}
		switch (mode) {
			case HOME -> buildHome(account);
			case ONE_TIME, CREATE_FOLDER, INVITE -> {
				buildPlayerPicker(account);
				if (!playersLoaded && !discovering) loadPlayers();
			}
			case MANAGE -> {
				buildManage(account);
				if (!peopleLoaded && !loading) loadPeople();
				if (availablePlayersExpanded && !playersLoaded && !discovering && !loading) loadPlayers();
			}
		}
	}

	@Override
	public void tick() {
		super.tick();
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		com.wwaypoints.client.sharing.SharingOfferService.get().refresh();
		if (!com.wwaypoints.client.sharing.SharingCreditPolicy.enabled() && notice.toLowerCase(java.util.Locale.ROOT).contains("credit")) {
			notice = "";
			refresh();
		}
		recipientRefresh.tick(this, auth.snapshot().status() == SharingAuthService.Status.SIGNED_IN
			&& (isPlayerPicker() || mode == Mode.MANAGE && availablePlayersExpanded && sharedFolder != null
				&& sharedFolder.owned()), loading || discovering, () -> {
				discovering = true;
				ShareRecipientDiscovery.load(sharing, ShareRecipientDiscovery.Scope.WORLD, false, this::finishPlayerLoad);
			});
		if (mode != Mode.MANAGE || loading || sharedFolder == null) return;
		WaypointSharingService.FolderPeople latest = sharing.folderPeopleSnapshot(sharedFolder);
		if (latest != null && (!owner.equals(latest.owner()) || !members.equals(latest.members())
			|| SharedFolderPeopleRoster.rolesChanged(members, memberPermissions, latest.memberPermissions()))) {
			owner = latest.owner();
			members = latest.members();
			memberPermissions = latest.memberPermissions();
			peopleLoaded = true;
			refresh();
			return;
		}
		var current = SharedFolderPeopleRoster.people(sharedFolder, owner, members, sharing.invitations(), System.currentTimeMillis());
		if (!current.equals(people)) {
			refresh();
		}
	}

	@Override
	protected boolean renderPanelShadow() {
		return false;
	}

	private void buildSignedOut(SharingAuthService.Snapshot account) {
		int y = panelY + 112;
		String label = switch (account.status()) {
			case CHECKING, STARTING -> "Verifying…";
			case WAITING -> "Restart connection";
			case ERROR -> "Try again";
			default -> "Verify Minecraft";
		};
		UiButton signIn = new UiButton(panelX + padding, y, panelWidth - padding * 2, buttonHeight, Component.literal(label),
			account.status() == SharingAuthService.Status.WAITING ? () -> auth.restartBrowserConnection(this::refresh) : this::verifyMinecraft,
			true, UiButton.Style.DEFAULT);
		signIn.active = account.status() == SharingAuthService.Status.SIGNED_OUT || account.status() == SharingAuthService.Status.ERROR
			|| account.status() == SharingAuthService.Status.WAITING;
		addModalWidget(signIn);
		addCloseButton("Close");
		if (mode == Mode.ONE_TIME) addHeaderCloseButton();
	}

	private void buildHome(SharingAuthService.Snapshot account) {
		int x = panelX + padding;
		int width = panelWidth - padding * 2;
		int y = panelY + 74;
		addModalWidget(new UiButton(x, y, width, 28, Component.literal("One-time Send"), () -> openPlayers(Mode.ONE_TIME),
			true, UiButton.Style.DEFAULT));
		y += 38;
		String folderLabel = sharedFolder == null ? "Create Shared Folder" : "Manage Shared Folder";
		UiButton folder = new UiButton(x, y, width, 28, Component.literal(folderLabel), () -> {
			if (sharedFolder != null) {
				mode = Mode.MANAGE;
				refresh();
			} else {
				openPlayers(Mode.CREATE_FOLDER);
			}
		}, true, UiButton.Style.DEFAULT);
		addModalWidget(folder);
		y += 38;
		PartySyncService.Info party = PartySyncService.get().snapshot();
		if (party.present() && PartySyncService.get().onCurrentNetwork()) {
			addModalWidget(new UiButton(x, y, width, 28, Component.literal("Manage Party Folder"),
				() -> ScreenPopupHost.open(this, new PartySyncScreen(this, waypoint)), true,
				UiButton.Style.DEFAULT));
		}
		addCloseButton("Done");
	}

	private void buildPlayerPicker(SharingAuthService.Snapshot account) {
		int x = panelX + padding;
		int width = panelWidth - padding * 2;
		int footerY = panelY + panelHeight - padding - 24;
		int pickerY = panelY + 86;
		if (canChooseFolderMode()) {
			var layout = FolderShareModeControls.layout(panelHeight);
			FolderShareModeControls.build(this, x, panelY + layout.cardsTop(), width, layout.cardsHeight(), SHARE_ICON, CONVERT_ICON,
				mode == Mode.CREATE_FOLDER, !loading, focusedFolderChoice, share -> selectFolderMode(
					share ? Mode.CREATE_FOLDER : Mode.ONE_TIME));
			pickerY = panelY + layout.pickerTop();
		}
		pickerY += Math.max(0, font.split(Component.literal(recipientPolicyNote(account)), width).size() - 1)
			* (font.lineHeight + 2);
		recipients.showAccountStatus(mode == Mode.ONE_TIME);
		recipients.build(this, font, x, pickerY, width, footerY - 32,
			mode != Mode.INVITE, loading, discovering && !recipientRefresh.background(), playerLoadFailed, this::refresh, this::retryLoadPlayers);
		addModalWidget(new UiButton(x, footerY, 84, 24,
			Component.literal(mode == Mode.INVITE ? "Back" : singleFolder() ? "Cancel" : "Close"), () -> {
				if (mode == Mode.INVITE) {
					mode = Mode.MANAGE;
					refresh();
				} else closeToParent();
			}));
		String label = switch (mode) {
			case CREATE_FOLDER -> loading ? "Sharing…" : "Share";
			case INVITE -> loading ? "Inviting…" : "Send Invite";
			default -> sendButtonLabel();
		};
		UiButton send = new UiButton(panelX + panelWidth - padding - 150, footerY, 150, 24,
			Component.literal(label), this::sendRecipients);
		send.active = !loading && (mode == Mode.CREATE_FOLDER || !recipients.selected().isEmpty());
		if (mode == Mode.ONE_TIME) send.withLeadingIcon(SHARE_ICON);
		else if (mode == Mode.CREATE_FOLDER) send.withLeadingIcon(SHARE_ICON);
		addModalWidget(send);
		addHeaderCloseButton();
	}
	private void selectFolderMode(Mode selectedMode) {
		if (loading || mode == selectedMode) return;
		mode = selectedMode;
		notice = "";
		refresh();
	}

	private void sendRecipients() {
		if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		switch (mode) {
			case CREATE_FOLDER -> createFolder();
			case INVITE -> inviteSelected();
			case ONE_TIME -> sendSelectedPlayers();
			default -> { }
		}
	}

	private void buildManage(SharingAuthService.Snapshot account) {
		int x = panelX + 14;
		int width = panelWidth - 28;
		boolean owned = sharedFolder != null && sharedFolder.owned();
		people = SharedFolderPeopleRoster.people(sharedFolder, owner, members, sharing.invitations(), System.currentTimeMillis());
		boolean stacked = width < 450;
		manageLayout = SharingRosterLayout.create(panelHeight < 430, stacked, owned, 72);
		int inviteHeight = manageLayout.inviteHeight();
		int availableHeight = showingInviteSuggestions() && !manageLayout.compact() ? availableInvites.preferredHeight() + 4 : 0;
		peopleLayout = manageLayout.roster(panelHeight, 0, availableHeight, people.size(), page);
		page = peopleLayout.from();
		if (owned) {
			int fieldY = panelY + (manageLayout.compact() ? 65 : 74) + (stacked ? 30 : 0);
			int buttonWidth = 70;
			int disclosureWidth = 26;
			int fieldWidth = stacked ? width - buttonWidth - disclosureWidth - 24 : Math.min(190, Math.max(120, width / 3));
			int fieldX = stacked ? x : x + width - fieldWidth - buttonWidth - disclosureWidth - 24;
			inviteUsername = new OffsetEditBox(font, fieldX, fieldY, fieldWidth, 26,
				Component.literal("Minecraft username"), 0).withUiChrome().withCompactChrome();
			inviteUsername.setBordered(false);
			inviteUsername.setMaxLength(16);
			inviteUsername.setHint(CompatEditBox.hint("Enter Minecraft username…"));
			inviteUsername.setValue(inviteUsernameValue);
			inviteUsername.setResponder(value -> {
				inviteUsernameValue = value;
				if (inlineInviteButton != null) inlineInviteButton.active = canSubmitInlineInvite();
			});
			addModalWidget(inviteUsername);
			inlineInviteButton = new UiButton(fieldX + fieldWidth + 8, fieldY, buttonWidth, 26,
				Component.literal(loading ? "Inviting…" : "Invite"), this::inviteUsername, true, UiButton.Style.PRIMARY)
				.withLeadingIcon(SHARE_ICON);
			inlineInviteButton.active = canSubmitInlineInvite();
			addModalWidget(inlineInviteButton);
			UiButton disclosure = new UiButton(fieldX + fieldWidth + buttonWidth + 16, fieldY, disclosureWidth, 26,
				Component.literal(availablePlayersExpanded ? "v" : ">"), this::toggleAvailablePlayers);
			disclosure.active = !loading;
			addModalWidget(disclosure);
			if (restoreInviteFocus) {
				inviteUsername.setFocused(true);
				setFocused(inviteUsername);
			}
			if (availablePlayersExpanded) {
				int suggestionsY = panelY + 66 + inviteHeight;
				availableInvites.build(this, x, suggestionsY, width - 8, loading, this::inviteUsername);
				if (manageLayout.compact()) addModalWidget(new UiButton(x + width - 120, suggestionsY - 4, 112, 20,
					Component.literal("Back to roster"), this::toggleAvailablePlayers));
			}
		}
		for (int index = peopleLayout.from(); rosterVisible() && index < peopleLayout.to(); index++) {
			var person = people.get(index);
			String username = person.username();
			if (!owned) continue;
			int rowY = panelY + peopleLayout.memberY(index);
			int actionWidth = person.pending() ? 110 : 84;
			int actionX = x + width - 20 - actionWidth;
			int controlsX = person.pending() ? actionX : actionX - 8 - 98;
			int controlsY = rowY + (stacked ? 34 : (peopleLayout.rowHeight() - 24) / 2);
			if (!person.pending()) {
				boolean canEdit = memberCanEdit(username);
				UiDropdown<String> permission = new UiDropdown<>(controlsX, controlsY, 98, 24,
					List.of("Viewer", "Editor"), canEdit ? "Editor" : "Viewer", value -> value,
					value -> setFolderPermission(username, "Editor".equals(value)));
				permission.withTextureIcons(SharingPeopleRow::permissionIcon, SharingPeopleRow::permissionIconSize);
				permission.showHeaderIcon(true);
				permission.active = !loading;
				addModalWidget(permission);
			}
			UiButton action = new UiButton(actionX, controlsY, actionWidth, 24,
				Component.literal(person.pending() ? "Cancel Invite" : "Remove"),
				() -> { if (person.pending()) cancelInvite(person); else confirmRemoveMember(username); },
				false, UiButton.Style.DANGER).withLeadingIcon(icon("trash16.png"));
			action.active = !loading;
			addModalWidget(action);
		}
		int footerY = panelY + panelHeight - (manageLayout.compact() ? 34 : 40);
		addModalWidget(new UiButton(x, footerY, 96, 26, Component.literal("Done"), this::closeToParent));
		if (sharedFolder != null && sharedFolder.owned()) {
			UiButton stop = new UiButton(x + width - 146, footerY, 146, 26,
				Component.literal("Stop Sharing"), this::confirmStopSharing, true, UiButton.Style.DANGER)
				.withLeadingIcon(WaypointPartyFolderActions.DISBAND_ICON);
			stop.active = !loading;
			addModalWidget(stop);
		}
		addHeaderCloseButton();
	}

	private void resizeManagePanel() {
		panelWidth = Math.min(620, Math.max(220, width - 24));
		int rosterRows = Math.min(3, SharedFolderPeopleRoster.people(
			sharedFolder, owner, members, sharing.invitations(), System.currentTimeMillis()).size());
		int desiredHeight = 360 + rosterRows * 54;
		panelHeight = Math.min(500, Math.max(SharingRosterLayout.MINIMUM_HEIGHT - 24, Math.min(height - 24, desiredHeight)));
		panelX = (width - panelWidth) / 2;
		panelY = (height - panelHeight) / 2;
	}

	private boolean canSubmitInlineInvite() {
		return !loading && sharedFolder != null && sharedFolder.owned()
			&& inviteUsernameValue.trim().matches("[A-Za-z0-9_]{3,16}");
	}

	private void inviteUsername() {
		inviteUsername(inviteUsernameValue.trim());
	}

	private void inviteUsername(String username) {
		if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		if (loading || sharedFolder == null || !sharedFolder.owned() || username == null
			|| !username.trim().matches("[A-Za-z0-9_]{3,16}")) return;
		String target = username.trim();
		loading = true;
		notice = "Inviting " + target + "…";
		refresh();
		sharing.invite(sharedFolder, target, result -> {
			loading = false;
			notice = result.successful() ? result.value() : result.error();
			if (result.successful()) {
				availableInvites.remove(target);
				if (inviteUsernameValue.trim().equalsIgnoreCase(target)) {
					inviteUsernameValue = "";
					restoreInviteFocus = false;
					inviteUsername = null; // Otherwise refresh() copies the sent name back.
				}
				peopleLoaded = false;
				page = 0;
			} else {
				restoreInviteFocus = true;
			}
			refresh();
		});
	}

	private void toggleAvailablePlayers() {
		if (loading) return;
		availablePlayersExpanded = !availablePlayersExpanded;
		refresh();
	}

	private void inviteSelected() {
		if (loading || recipients.selected().size() != 1) return;
		String username = recipients.selected().get(0);
		loading = true;
		notice = "Inviting " + username + "…";
		refresh();
		sharing.invite(sharedFolder, username, result -> {
			loading = false;
			notice = result.successful() ? result.value() : result.error();
			if (result.successful()) {
				recipients.clear();
				mode = Mode.MANAGE;
				peopleLoaded = false;
				page = 0;
			}
			refresh();
		});
	}

	private void sendSelectedPlayers() {
		if (loading || recipients.selected().isEmpty()) return;
		loading = true;
		var paidRecipients = recipients.selectedPatreonRecipients();
		notice = auth.snapshot().paid() || paidRecipients.size() == recipients.selected().size() ? "Sending…" : "Checking send availability…";
		refresh();
		com.wwaypoints.client.sharing.SharingCreditService.get().prepare(selection, recipients.selected(), paidRecipients, result -> {
			loading = false;
			if (!result.successful()) {
				if (WaypointSendBatch.needsMembership(result)) openSendMembershipOffer();
				else { notice = result.error(); refresh(); }
				return;
			}
			notice = "";
			refresh();
			if (!ScreenPopupHost.isActive(this)) return;
			var plan = result.value();
			if (plan.needsMembership()) { openSendMembershipOffer(); return; }
			if (!plan.blockedReason().isEmpty()) { notice = plan.blockedReason(); refresh(); return; }
			if (!plan.requiresConfirmation()) sendQuoted(plan);
			else ScreenPopupHost.open(this, new CreditSendConfirmScreen(this, plan, () -> sendQuoted(plan)));
		});
	}

	private void openSendMembershipOffer() {
		notice = "";
		refresh();
		if (ScreenPopupHost.isActive(this)) {
			MembershipOfferScreen.open(this, MembershipOffer.ONE_TIME, selectionSummary(), "");
		}
	}

	private void sendQuoted(com.wwaypoints.client.sharing.SharingCreditService.Plan plan) {
		loading = true;
		notice = "Sending…";
		refresh();
		WaypointSendBatch.send(plan, batch -> {
			loading = false;
			if (batch.allSent()) {
				if (ScreenPopupHost.isActive(this)) closeToParent();
				return;
			}
			this.recipients.retainSelected(batch.pending());
			notice = batch.notice(singleFolder());
			refresh();
			if (batch.needsMembership() && ScreenPopupHost.isActive(this)) {
				MembershipOfferScreen.open(this, MembershipOffer.ONE_TIME, selectionSummary(), batch.progress());
			}
		});
	}

	private String selectionSummary() {
		return singleFolder() ? "Your folder is ready" : selection.size() == 1 ? "Your waypoint is ready" : selection.size() + " waypoints ready";
	}

	private String sendButtonLabel() {
		return WaypointSharePresentation.sendButtonLabel(loading, recipients.selected().size());
	}

	private void createFolder() {
		if (loading) return;

		loading = true;
		notice = "Creating Shared Folder…";
		refresh();
		sharing.createSharedFolder(waypoint, recipients.selected(), WaypointSharingCodec.AppearancePolicy.SHARE_APPEARANCE, result -> {
			sharedFolder = sharing.sharedFolderFor(waypoint);
			if (result.successful()) {
				recipients.clear();
				peopleLoaded = false;
				if (parent instanceof WaypointListScreen list) list.requestRefresh();
			}
			finishAction(result, Mode.MANAGE);
		});
	}

	private void confirmStopSharing() {
		ScreenPopupHost.open(this, new StyledConfirmPopupScreen(
			this,
			Component.literal("Stop Sharing"),
			Component.literal("Everyone keeps a local copy, but this folder will stop syncing and will be removed from the backend."),
			confirmed -> {
				if (!confirmed || com.wwaypoints.client.sharing.SharingAvailability.blocked()) return;
				loading = true;
				sharing.stopSharing(sharedFolder, result -> {
					finishAction(result, Mode.HOME);
					if (result.successful()) {
						sharedFolder = null;
						if (parent instanceof WaypointListScreen list) list.requestRefresh();
						if (ScreenPopupHost.isShowing(this)) closeToParent();
					}
				});
			},
			Component.literal("Stop Sharing"),
			Component.literal("Keep Sharing")
		));
	}

	private void openPlayers(Mode nextMode) {
		mode = nextMode;
		page = 0;
		recipients.clear();
		recipients.setAvailable(List.of());
		playersLoaded = false;
		notice = "";
		refresh();
	}

	private void loadPlayers() {
		recipientRefresh.started();
		discovering = true;
		playerLoadFailed = false;
		var recent = sharing.recentPlayers(false);
		if (!recent.isEmpty()) {
			discoveredPlayers = recent.stream().map(WaypointSharingService.Player::username).toList();
			recipients.setPlayerEntitlements(recent);
			recipients.setAvailable(mode == Mode.INVITE ? availableInvitees() : discoveredPlayers);
			refreshAvailableInvites();
		}
		refresh();
		ShareRecipientDiscovery.load(sharing, ShareRecipientDiscovery.Scope.WORLD, false, this::finishPlayerLoad);
	}

	private void retryLoadPlayers() {
		if (loading || discovering) return;
		recipientRefresh.started();
		discovering = true;
		playerLoadFailed = false;
		refresh();
		ShareRecipientDiscovery.load(sharing, ShareRecipientDiscovery.Scope.WORLD, true, this::finishPlayerLoad);
	}

	private void finishPlayerLoad(WaypointSharingService.Result<List<WaypointSharingService.Player>> result) {
		boolean rebuild = recipientRefresh.finished(result);
		discovering = false;
		if (ShareRecipientDiscovery.superseded(result)) return;
		playersLoaded = true;
		playerLoadFailed = !result.successful();
		recipients.setPlayerEntitlements(result.successful() ? result.value() : List.of());
		if (result.successful()) {
			discoveredPlayers = result.value().stream()
				.map(WaypointSharingService.Player::username)
				.toList();
			refreshAvailableInvites();
			recipients.setAvailable(mode == Mode.INVITE ? availableInvitees() : discoveredPlayers);
		}
		if (rebuild && ScreenPopupHost.isActive(this)) refresh();
	}

	private void loadPeople() {
		if (sharedFolder == null) return;
		loading = true;
		notice = "Loading folder people…";
		refresh();
		sharing.loadFolderPeople(sharedFolder, result -> {
			loading = false;
			peopleLoaded = true;
			if (result.successful()) {
				owner = result.value().owner();
				members = result.value().members();
				memberPermissions = result.value().memberPermissions();
				notice = "";
			} else {
				notice = result.error();
			}
			refresh();
		});
	}

	private void confirmRemoveMember(String username) {
		ScreenPopupHost.open(this, new StyledConfirmPopupScreen(
			this,
			Component.literal("Remove " + username + "?"),
			Component.literal("They will keep a local copy, but will no longer receive shared-folder updates."),
			confirmed -> {
				if (!confirmed || com.wwaypoints.client.sharing.SharingAvailability.blocked()) return;
				loading = true;
				notice = "Removing " + username + "…";
				refresh();
				FolderMemberControls.removeMember(waypoint, username, result -> {
					loading = false;
					notice = result.successful() ? result.value() : result.error();
					if (result.successful()) {
						members = members.stream().filter(member -> !member.equalsIgnoreCase(username)).toList();
						page = Math.min(page, Math.max(0, people.size() - 1));
					}
					refresh();
				});
			},
			Component.literal("Remove Player"),
			Component.literal("Keep Player")
		));
	}

	static void confirmStopSharing(Screen parent, Waypoint waypoint, Runnable onSuccess) {
		WaypointSharingService sharing = WaypointSharingService.get();
		WaypointSharingService.SharedFolderInfo folder = sharing.sharedFolderFor(waypoint);
		if (folder == null || !folder.owned()) return;
		ScreenPopupHost.open(parent, new StyledConfirmPopupScreen(
			parent,
			Component.literal("Stop Sharing"),
			Component.literal("Everyone keeps a local copy, but this folder will stop syncing and will be removed from the backend."),
			confirmed -> {
				if (!confirmed || com.wwaypoints.client.sharing.SharingAvailability.blocked()) return;
				sharing.stopSharing(folder, result -> {
					WaypointsClient.toast(result.successful() ? result.value() : result.error());
					if (result.successful() && onSuccess != null) onSuccess.run();
				});
			},
			Component.literal("Stop Sharing"),
			Component.literal("Keep Sharing")
		));
	}

	private void finishAction(WaypointSharingService.Result<String> result, Mode successMode) {
		loading = false;
		notice = result.successful() ? result.value() : result.error();
		if (result.successful()) mode = successMode;
		refresh();
	}

	private void verifyMinecraft() {
		auth.retryMinecraftAuthentication(this::refresh);
		refresh();
	}

	private void addCloseButton(String label) {
		addModalWidget(new UiButton(panelX + panelWidth - padding - 90, panelY + panelHeight - padding - buttonHeight,
			90, buttonHeight, Component.literal(label), mode == Mode.HOME ? this::closeToParent : () -> { mode = Mode.HOME; refresh(); }));
	}

	private void addHeaderCloseButton() {
		addModalWidget(new UiTextureButton(
			panelX + panelWidth - 22,
			panelY + 4,
			16,
			16,
			Component.literal("Close"),
			() -> CLOSE_ICON,
			10,
			3,
			this::closeToParent
		).withIconTint(() -> UiTheme.TEXT_MUTED));
	}

	@Override
	protected boolean submitOnEnter() {
		return !loading && (mode == Mode.MANAGE && inviteUsername != null && inviteUsername.isFocused()
			|| isPlayerPicker() && recipients.enteringUsername());
	}

	@Override
	protected void submitModal() {
		if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		if (mode == Mode.MANAGE) inviteUsername();
		else if (recipients.enteringUsername()) recipients.addUsername();
	}

	private void refresh() {
		Minecraft client = Minecraft.getInstance();
		if (client == null) return;
		client.execute(() -> {
			// Late results keep their data; returning to this screen rebuilds it.
			if (!ScreenPopupHost.isActive(this)) return;
			UiDropdown.closeAnyMenu();
			focusedFolderChoice = FolderShareModeControls.focusedChoice(this);
			recipients.rememberFocus();
			if (inviteUsername != null) {
				inviteUsernameValue = inviteUsername.getValue();
				restoreInviteFocus = inviteUsername.isFocused();
			}
			inviteUsername = null;
			inlineInviteButton = null;
			init();
		});
	}

	@Override
	public Component getTitle() {
		if (mode == Mode.CREATE_FOLDER) return Component.literal("Share Folder");
		if (mode == Mode.MANAGE) return Component.literal(WaypointSharePresentation.title(selection, false, true));
		return super.getTitle();
	}

	@Override
	protected void renderModalHeaderTitle(GuiGraphics graphics) {
		if (mode == Mode.MANAGE) {
			int iconX = panelX + 14;
			WaypointListRenderUtil.blitTintedScaledIcon(graphics, icon("folder_closed.png"),
				iconX, panelY + 4, 16, 16, 16, 0xFF78B8FF);
			graphics.drawString(font, UiRenderUtil.ellipsize(font, getTitle().getString(), panelWidth - 64),
				iconX + 22, panelY + 8, UiTheme.TEXT, false);
			return;
		}
		if (mode != Mode.ONE_TIME && !canChooseFolderMode()) {
			super.renderModalHeaderTitle(graphics);
			return;
		}
		int iconX = panelX + padding;
		int iconY = panelY + 4;
		com.wwaypoints.client.compat.GuiCompat.blit(
			graphics, SHARE_ICON, iconX, iconY, 0.0F, 0.0F, 16, 16, 16, 16, 0xFF5EA4FF
		);
		graphics.drawString(font, getTitle(), iconX + 22, panelY + 8, UiTheme.TEXT, false);
	}

	@Override
	protected void renderModalContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (SharingUnavailableUi.renderIfBlocked(this, graphics)) return;
		SharingAuthService.Snapshot account = auth.snapshot();
		int x = mode == Mode.MANAGE ? panelX + 14 : panelX + padding;
		int width = mode == Mode.MANAGE ? panelWidth - 28 : panelWidth - padding * 2;
		if (account.status() != SharingAuthService.Status.SIGNED_IN) {
			drawWrapped(graphics, account.message(), x, panelY + 48, width, UiTheme.TEXT_MUTED, 4);
			return;
		}
		String description = switch (mode) {
			case HOME -> "Send once, synchronize a durable folder, or manage your Hoplite Party Folder.";
			case ONE_TIME -> "Send " + (singleFolder() ? "this folder" : selection.size() == 1 ? "this waypoint" : selection.size() + " waypoints")
				+ " to players in this world. Enter a username or choose below.";
			case CREATE_FOLDER -> com.wwaypoints.client.sharing.SharedFolderItemLimits.SUMMARY;
			case INVITE -> "Invite someone in this world by exact username, or choose from local suggestions.";
			case MANAGE -> sharedFolder != null && sharedFolder.owned()
				? (owner.isBlank() ? "Manage access to this folder." : "Owner: " + owner + " / Manage folder access.")
				: "This folder is synchronized. Only its owner can invite players or stop sharing.";
		};
		drawWrapped(graphics, description, x, panelY + 38, width, UiTheme.TEXT_MUTED, 2);
		if (isPlayerPicker()) {
			String rule = recipientPolicyNote(account);
			if (!rule.isEmpty()) {
				int policyTop = canChooseFolderMode() ? FolderShareModeControls.layout(panelHeight).policyTop() : 68;
				drawWrapped(graphics, rule, x, panelY + policyTop, width, UiTheme.TEXT_MUTED, Integer.MAX_VALUE);
			}
			recipients.render(graphics, font);
		}
		if (mode == Mode.MANAGE && manageLayout != null) {
			if (manageLayout.inviteHeight() > 0) manageLayout.renderInviteCard(graphics, font, SHARE_ICON, x, panelY + 58, width);
			if (showingInviteSuggestions()) availableInvites.render(graphics, font, discovering && !recipientRefresh.background(), playerLoadFailed);
			if (rosterVisible()) renderPeople(graphics, x, width);
			graphics.hLine(x, x + width, panelY + panelHeight - manageLayout.footerInset(), UiTheme.PANEL_BORDER);
		}
		int noticeInset = mode == Mode.MANAGE && manageLayout != null ? manageLayout.footerInset() - 6 : 62;
		if (!notice.isBlank()) drawWrapped(graphics, notice, x, panelY + panelHeight - noticeInset, width,
			notice.startsWith("Could") || notice.contains("required") || notice.contains("maximum") ? 0xFFFF9A9A : UiTheme.TEXT_MUTED, 2);
	}

	private String recipientPolicyNote(SharingAuthService.Snapshot account) {
		if (account.paid() || mode == Mode.INVITE) return "";
		if (mode == Mode.CREATE_FOLDER) return "Free accounts own 1 shared folder; paid accounts own 10. Friends join free.";
		return com.wwaypoints.client.sharing.SharingCreditPolicy.enabled()
			? "Patreon recipients are free. Other sends show the credit cost before you confirm." : "";
	}

	private boolean memberCanEdit(String username) {
		return SharedFolderPeopleRoster.canEdit(pendingPermissionChanges, memberPermissions, username);
	}

	private void setFolderPermission(String username, boolean edit) {
		if (memberCanEdit(username) == edit) return;
		String key = permissionKey(username);
		pendingPermissionChanges.put(key, edit);
		notice = "";
		refresh();
		flushFolderPermission(username, key);
	}

	private void flushFolderPermission(String username, String key) {
		if (permissionRequestsInFlight.contains(key)) return;
		Boolean requested = pendingPermissionChanges.get(key);
		if (requested == null) return;
		permissionRequestsInFlight.add(key);
		sharing.setFolderPermission(sharedFolder, username, requested, result -> {
			permissionRequestsInFlight.remove(key);
			if (result.successful()) {
				setLocalPermission(username, requested);
				if (requested.equals(pendingPermissionChanges.get(key))) pendingPermissionChanges.remove(key);
				notice = "";
				flushFolderPermission(username, key);
			} else {
				pendingPermissionChanges.remove(key);
				peopleLoaded = false;
				notice = result.error();
			}
			refresh();
		});
	}

	private void setLocalPermission(String username, boolean edit) {
		Map<String, Boolean> updated = new HashMap<>(memberPermissions);
		updated.keySet().removeIf(name -> name.equalsIgnoreCase(username));
		updated.put(username, edit);
		memberPermissions = Map.copyOf(updated);
	}

	private static String permissionKey(String username) {
		return username == null ? "" : username.toLowerCase(Locale.ROOT);
	}

	private void cancelInvite(SharedFolderPeopleRoster.Person person) {
		if (loading) return;
		loading = true;
		refresh();
		sharing.cancelInvitation(person.invitation(), result -> {
			loading = false;
			notice = result.successful() ? result.value() : result.error();
			if (result.successful()) {
				people = people.stream().filter(value -> !value.username().equalsIgnoreCase(person.username())).toList();
				refreshAvailableInvites();
			}
			refresh();
		});
	}

	private List<String> availableInvitees() {
		return discoveredPlayers.stream()
			.filter(name -> members.stream().noneMatch(member -> member.equalsIgnoreCase(name)))
			.filter(name -> people.stream().noneMatch(person -> person.username().equalsIgnoreCase(name)))
			.toList();
	}

	private void refreshAvailableInvites() {
		availableInvites.setPlayers(availableInvitees());
	}

	private void renderPeople(GuiGraphics graphics, int x, int width) {
		boolean owned = sharedFolder != null && sharedFolder.owned();
		long pending = people.stream().filter(SharedFolderPeopleRoster.Person::pending).count();
		graphics.drawString(font, "People (" + (members.size() + 1) + ")" + (pending > 0 ? "  ·  " + pending + " pending" : ""), x,
			panelY + peopleLayout.rowTop() - 18, UiTheme.TEXT, false);
		SharingPeopleRow.render(graphics, font, x, panelY + peopleLayout.rowTop(), width - 8, peopleLayout.rowHeight(),
			owner.isBlank() ? "Loading owner..." : owner, owned ? "Owner (You)" : "Owner", false, true, false);
		for (int index = peopleLayout.from(); index < peopleLayout.to(); index++) {
			var person = people.get(index);
			SharingPeopleRow.render(graphics, font, x, panelY + peopleLayout.memberY(index), width - 8, peopleLayout.rowHeight(),
				person.username(), person.pending() ? "Invitation pending" : owned ? ""
					: memberCanEdit(person.username()) ? "Editor" : "Viewer", owned, false, false, owned ? 208 : 0);
		}
		if (people.isEmpty()) graphics.drawString(font, loading ? "Loading people..." : "No members or invitations yet",
			x + 8, panelY + peopleLayout.memberY(peopleLayout.from()) + 6, UiTheme.TEXT_MUTED, false);
		var thumb = UiListViewport.scrollbarThumb(peopleTop(), peopleHeight(), peopleLayout.capacity(), people.size(), page, 18);
		if (thumb != null) {
			int trackX = x + width - 3;
			graphics.fill(trackX, peopleTop(), trackX + 2, peopleTop() + peopleHeight(), 0x503A4658);
			graphics.fill(trackX, thumb.y(), trackX + 2, thumb.y() + thumb.height(), 0xFF718198);
		}
	}

	private boolean showingInviteSuggestions() {
		return managingFolder() && sharedFolder.owned() && availablePlayersExpanded;
	}

	private boolean rosterVisible() {
		return peopleLayout != null && manageLayout.showsRoster(showingInviteSuggestions());
	}

	private int peopleTop() { return panelY + peopleLayout.memberY(peopleLayout.from()); }
	private int peopleHeight() { return peopleLayout.capacity() * (peopleLayout.rowHeight() + 4) - 4; }
	private boolean peopleClick(double x, double y) {
		if (mode != Mode.MANAGE || !rosterVisible() || people.size() <= peopleLayout.capacity()) return false;
		if (!UiListViewport.scrollbarTrackContains(x, y, panelX + panelWidth - 17, peopleTop(), peopleHeight(), 5)) return false;
		var thumb = UiListViewport.scrollbarThumb(peopleTop(), peopleHeight(), peopleLayout.capacity(), people.size(), page, 18);
		peopleGrab = y >= thumb.y() && y <= thumb.y() + thumb.height() ? y - thumb.y() : thumb.height() / 2.0;
		draggingPeople = true;
		peopleDrag(y);
		return true;
	}
	private void peopleDrag(double y) {
		int next = UiListViewport.scrollRowForScrollbarClick(y, peopleGrab, peopleTop(), peopleHeight(), peopleLayout.capacity(), people.size(), 18);
		if (next != page) { page = next; refresh(); }
	}

	private boolean isPlayerPicker() {
		return mode == Mode.ONE_TIME || mode == Mode.CREATE_FOLDER || mode == Mode.INVITE;
	}

	private boolean canChooseFolderMode() {
		return singleFolder() && !SharedFolderDraftService.isDraft(waypoint)
			&& sharedFolder == null && (mode == Mode.ONE_TIME || mode == Mode.CREATE_FOLDER);
	}

	private boolean singleFolder() {
		return WaypointSharePresentation.singleFolder(selection);
	}

	@Override
	protected void renderModalOverlay(GuiGraphics graphics, int mouseX, int mouseY) {
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		UiDropdown.renderGlobalMenu(graphics, mouseX, mouseY);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY,
		//? if >=1.20.2
		double deltaX,
		double deltaY
	) {
		if (UiDropdown.handleGlobalScroll(mouseX / screenScale, mouseY / screenScale, deltaY)) return true;
		if (showingInviteSuggestions()
			&& availableInvites.scroll(mouseX / screenScale, mouseY / screenScale, deltaY)) {
			refresh();
			return true;
		}
		if (mode == Mode.MANAGE && rosterVisible() && UiListViewport.contains(mouseX / screenScale, mouseY / screenScale,
			panelX + 14, peopleTop(), panelWidth - 28, peopleHeight())) {
			int next = UiListViewport.scrollRowByWheel(page, deltaY, people.size(), peopleLayout.capacity());
			if (next != page) { page = next; refresh(); }
			return true;
		}
		if (isPlayerPicker() && recipients.scroll(mouseX / screenScale, mouseY / screenScale, deltaY)) return true;
		//? if >=1.20.2 {
		return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
		//?} else {
		/*return super.mouseScrolled(mouseX, mouseY, deltaY);
		*///?}
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return super.mouseClicked(event, doubleClick);
		if (event != null) {
			net.minecraft.client.input.MouseButtonEvent scaled = new net.minecraft.client.input.MouseButtonEvent(
				event.x() / screenScale, event.y() / screenScale, event.buttonInfo());
			if (UiDropdown.handleGlobalClick(scaled)) return true;
		}
		if (event != null && event.button() == 0 && showingInviteSuggestions()
			&& availableInvites.click(event.x() / screenScale, event.y() / screenScale)) { refresh(); return true; }
		if (event != null && event.button() == 0 && peopleClick(event.x() / screenScale, event.y() / screenScale)) return true;
		if (event != null && event.button() == 0 && isPlayerPicker()
			&& recipients.click(event.x() / screenScale, event.y() / screenScale)) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return super.keyPressed(event);
		if (event != null && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && UiDropdown.isAnyMenuOpen()) {
			UiDropdown.closeAnyMenu();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dragX, double dragY) {
        if (UiDropdown.handleGlobalDrag(event, event == null ? 0.0 : event.y() / screenScale)) return true;
		if (event != null && event.button() == 0 && showingInviteSuggestions()
			&& availableInvites.drag(event.y() / screenScale)) { refresh(); return true; }
		if (event != null && event.button() == 0 && draggingPeople) { peopleDrag(event.y() / screenScale); return true; }
		if (event != null && event.button() == 0 && isPlayerPicker() && recipients.drag(event.y() / screenScale)) return true;
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (UiDropdown.handleGlobalRelease(event)) { availableInvites.release(); recipients.release(); draggingPeople = false; setDragging(false); return true; }
		if (event != null && event.button() == 0 && availableInvites.release()) return true;
		if (event != null && event.button() == 0 && draggingPeople) { draggingPeople = false; return true; }
		if (event != null && event.button() == 0 && recipients.release()) return true;
		return super.mouseReleased(event);
	}

	private static Identifier icon(String fileName) {
		return com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/" + fileName);
	}

	private static String screenTitle(List<Waypoint> selection) {
		Waypoint waypoint = selection != null && selection.size() == 1 ? selection.get(0) : null;
		return WaypointSharePresentation.title(selection, SharedFolderDraftService.isDraft(waypoint),
			waypoint != null && WaypointSharingService.get().sharedFolderFor(waypoint) != null);
	}

	private void drawWrapped(GuiGraphics graphics, String value, int x, int y, int width, int color, int maxLines) {
		List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(value), width);
		for (int index = 0; index < Math.min(lines.size(), maxLines); index++) {
			graphics.drawString(font, lines.get(index), x, y + index * (font.lineHeight + 2), color, false);
		}
	}

	private enum Mode {
		HOME,
		ONE_TIME,
		CREATE_FOLDER,
		INVITE,
		MANAGE
	}
}
