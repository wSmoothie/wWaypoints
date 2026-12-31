package com.wwaypoints.client.screen;

import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.sharing.PartySyncService;
import com.wwaypoints.client.sharing.SharingAuthService;
import com.wwaypoints.client.sharing.WaypointSharingService;
import com.wwaypoints.client.hoplite.HoplitePartyIntegration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Party lifecycle backed by the same People presentation used for durable shared folders. */
final class PartySyncScreen extends ScaledModalScreen {
	private static final Identifier SHARE_ICON = SharingInvitationButton.OUTGOING_ICON;
	private static final Identifier CLOSE_ICON = icon("close.png");
	private static final Identifier PARTY_ICON = icon("folder_closed.png");
	private static final int EMPTY_PANEL_HEIGHT = 128;

	private final Waypoint seed;
	private final PartySyncService party = PartySyncService.get();
	private final WaypointSharingService sharing = WaypointSharingService.get();
	private final SharingAuthService auth = SharingAuthService.get();
	private final ShareRecipientPicker recipients = new ShareRecipientPicker().partyFilters(true);
	private final AvailablePlayerInviteList availableInvites = new AvailablePlayerInviteList();

	private Mode mode;
	private boolean loading;
	private boolean discovering;
	private boolean playersLoaded;
	private final ShareRecipientRefresh recipientRefresh = new ShareRecipientRefresh();
	private boolean playerLoadFailed;
	private boolean availablePlayersExpanded;
	private boolean draggingPeople;
	private boolean restoreInviteFocus;
	private String notice = "";
	private String inviteUsernameValue = "";
	private double peopleGrab;
	private int page;
	private long displayedPartyUiRevision;
	private List<String> discoveredPlayers = List.of();
	private PartySyncService.Info displayedParty;
	private PartyPeopleLayout peopleLayout;
	private SharingRosterLayout manageLayout;
	private List<PartyPeopleRoster.Person> displayedPeople = List.of();
	private OffsetEditBox inviteUsername;
	private UiButton inlineInviteButton;
	private boolean membershipVisible;
	private String membershipAction = "";
	private int membershipOffset;
	private PartyWarpAction warpAction;
	private boolean partyAvailable;

	PartySyncScreen(Screen parent, Waypoint seed) {
		super(parent, Component.literal("Manage Party Folder"), 500, 440, 320);
		this.seed = seed;
		this.mode = Mode.MANAGE;
	}

	@Override
	protected void initModal() {
        if (SharingUnavailableUi.buildIfBlocked(this, "Invite", "You cannot join or manage Party Folders while sharing is disabled.")) return;
		warpAction = null;
		UiDropdown.closeAnyMenu();
		PartySyncService.Info current = party.snapshot();
		displayedParty = current;
		partyAvailable = current.present() && party.onCurrentNetwork();
		membershipVisible = PartyMembershipPrompt.visible();
		membershipAction = PartyMembershipPrompt.actionLabel();
		if (!partyAvailable) {
			peopleLayout = null;
			resizeCreatePanel(EMPTY_PANEL_HEIGHT);
			addHeaderCloseButton();
			addCloseButton();
			return;
		}
		if (mode == Mode.MANAGE) resizeManagePanel(current);
		else resizeCreatePanel(440);
		addHeaderCloseButton();
		SharingAuthService.Snapshot account = auth.snapshot();
		if (account.status() != SharingAuthService.Status.SIGNED_IN) {
			addModalWidget(new UiButton(panelX + padding, panelY + 118, panelWidth - padding * 2, buttonHeight,
				Component.literal("Open Sharing Settings"), this::closeToParent));
			addCloseButton();
			return;
		}
		if (mode == Mode.CREATE) {
			buildPlayerPicker(account);
			if (!playersLoaded && !discovering) loadPlayers();
		} else {
			buildManage(account);
			if (availablePlayersExpanded && !playersLoaded && !discovering && !loading) loadPlayers();
		}
	}

	@Override
	protected boolean renderPanelShadow() {
		return false;
	}

	private void resizeCreatePanel(int maximumHeight) {
		panelWidth = Math.min(500, Math.max(320, width - 24));
		panelHeight = Math.min(maximumHeight, Math.max(300, height - 24));
		panelX = (width - panelWidth) / 2;
		panelY = (height - panelHeight) / 2;
	}

	private void resizeManagePanel(PartySyncService.Info current) {
		panelWidth = Math.min(620, Math.max(220, width - 24));
		membershipOffset = membershipVisible ? PartyMembershipPrompt.height(font, panelWidth - 28) + 10 : 0;
		int rosterRows = Math.min(3, people(current).size());
		int availableHeight = availablePlayersExpanded ? availableInvites.preferredHeight() + 4 : 0;
		int desiredHeight = 390 + rosterRows * 54 + membershipOffset + availableHeight;
		int regularMinimum = membershipVisible ? 514 : 390;
		boolean compact = height < regularMinimum + Math.max(94, availableHeight) + 24;
		int minimumHeight = compact ? SharingRosterLayout.MINIMUM_HEIGHT - 24 : regularMinimum + availableHeight;
		panelHeight = Math.min(620, Math.max(minimumHeight, Math.min(height - 24, desiredHeight)));
		manageLayout = SharingRosterLayout.create(compact, panelWidth - 28 < 450, canInvite(auth.snapshot()), 84);
		if (compact && membershipVisible) membershipOffset = PartyMembershipPrompt.COMPACT_OFFSET;
		panelX = (width - panelWidth) / 2;
		panelY = (height - panelHeight) / 2;
	}

	private void buildPlayerPicker(SharingAuthService.Snapshot account) {
		int x = panelX + padding;
		int width = panelWidth - padding * 2;
		int footerY = panelY + panelHeight - padding - 24;
		recipients.build(this, font, x, panelY + 72, width, footerY - 32, true, loading,
			discovering && !recipientRefresh.background(), playerLoadFailed, this::refresh, this::retryLoadPlayers);
		addModalWidget(new UiButton(x, footerY, 84, 24, Component.literal("Close"), this::closeToParent));
		UiButton start = new UiButton(panelX + panelWidth - padding - 150, footerY, 150, 24,
			Component.literal(startPartyLabel()), this::startParty, true, UiButton.Style.PRIMARY)
			.withLeadingIcon(SHARE_ICON);
		start.active = !loading;
		addModalWidget(start);
	}

	private void buildManage(SharingAuthService.Snapshot account) {
		displayedParty = party.snapshot();
		displayedPeople = people(displayedParty);
		displayedPartyUiRevision = HoplitePartyIntegration.partyUiRevision();
		int x = panelX + 14;
		int width = panelWidth - 28;
		boolean owned = displayedParty.owned();
		boolean stacked = width < 450;
		int inviteHeight = manageLayout.inviteHeight();
		int availableHeight = inviteHeight > 0 && availablePlayersExpanded && !manageLayout.compact()
			? availableInvites.preferredHeight() + 4 : 0;
		peopleLayout = manageLayout.roster(panelHeight, membershipOffset, availableHeight, displayedPeople.size(), page);
		page = peopleLayout.from();
		if (membershipVisible) {
			int buttonX = manageLayout.compact() ? x + width - 158 : x + 10;
			int buttonY = manageLayout.compact() ? panelY + 64 : PartyMembershipPrompt.buttonY(font, panelY + 58, width);
			int buttonWidth = manageLayout.compact() ? 148 : width - 20;
			addModalWidget(PartyMembershipPrompt.button(buttonX, buttonY, buttonWidth, () -> MembershipOfferScreen.openParty(this)));
		}
		if (inviteHeight > 0) buildInlineInvite(x, width, stacked, inviteHeight);
		if (rosterVisible()) buildMemberControls(x, width, stacked);
		int footerY = panelY + panelHeight - (manageLayout.compact() ? 34 : 40);
		int warpX = manageLayout.compact() ? x + (width - 80) / 2 : x + width - 80;
		int warpY = manageLayout.compact() ? footerY : footerY - 32;
		warpAction = new PartyWarpAction(warpX, warpY, 80, 26, message -> notice = message);
		addModalWidget(warpAction.button);
		addModalWidget(new UiButton(x, footerY, 96, 26, Component.literal("Done"), this::closeToParent));
		String action = owned ? "Disband Party" : "Leave Party";
		UiButton exit = new UiButton(x + width - 146, footerY, 146, 26,
			Component.literal(action), this::confirmExit, false, UiButton.Style.DANGER)
			.withLeadingIcon(WaypointPartyFolderActions.DISBAND_ICON);
		exit.active = !loading;
		addModalWidget(exit);
	}

	private void buildInlineInvite(int x, int width, boolean compact, int inviteHeight) {
		int fieldY = panelY + (manageLayout.compact() ? 65 : 74) + membershipOffset + (compact ? 30 : 0);
		int buttonWidth = 70;
		int disclosureWidth = 26;
		int fieldWidth = compact ? width - buttonWidth - disclosureWidth - 24
			: Math.min(190, Math.max(120, width / 3));
		int fieldX = compact ? x : x + width - fieldWidth - buttonWidth - disclosureWidth - 24;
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
			int suggestionsY = panelY + 66 + membershipOffset + inviteHeight;
			availableInvites.build(this, x, suggestionsY, width - 8, loading, this::inviteUsername);
			if (manageLayout.compact()) {
				addModalWidget(new UiButton(x + width - 120, suggestionsY - 4, 112, 20,
					Component.literal("Back to roster"), this::toggleAvailablePlayers));
			}
		}
	}

	private void confirmMemberAction(PartyMemberAction action, String username, Runnable run) {
		PartySyncService.Info target = displayedParty;
		ScreenPopupHost.open(this, new StyledConfirmPopupScreen(this,
			Component.literal(action.title(username)), Component.literal(action.message), confirmed -> {
				if (!confirmed || loading || com.wwaypoints.client.sharing.SharingAvailability.blocked()
					|| !PartyMemberAction.stillApplies(target, party.snapshot())) return;
				run.run();
			}, Component.literal(action.label), Component.literal("Back")));
	}

	private void buildMemberControls(int x, int width, boolean compact) {
		if (!displayedParty.owned()) return;
		for (int index = peopleLayout.from(); index < peopleLayout.to(); index++) {
			PartyPeopleRoster.Person person = displayedPeople.get(index);
			String username = person.username();
			int rowY = panelY + peopleLayout.memberY(index);
			int actionWidth = person.pending() ? 110 : 84;
			int actionX = x + width - 20 - actionWidth;
			int controlsY = rowY + (compact ? 34 : (peopleLayout.rowHeight() - 24) / 2);
			UiButton action = new UiButton(actionX, controlsY, actionWidth, 24,
				Component.literal(person.pending() ? "Cancel Invite" : "Remove"),
				() -> confirmMemberAction(person.pending() ? PartyMemberAction.CANCEL_INVITE : PartyMemberAction.REMOVE, username,
					person.pending() ? () -> cancelInvite(person) : () -> remove(username)),
				false, UiButton.Style.DANGER).withLeadingIcon(icon("trash16.png"));
			action.active = !loading;
			addModalWidget(action);
			if (FolderMemberControls.transferVisible(true, displayedParty.owned(), false, person.pending(),
				HoplitePartyIntegration.managesLinkedParty())) {
				int transferWidth = 82;
				UiButton transfer = new UiButton(actionX - transferWidth - 8, controlsY, transferWidth, 24,
					Component.literal("Transfer"), () -> confirmMemberAction(PartyMemberAction.TRANSFER, username,
						() -> transfer(username)));
				transfer.active = !loading;
				addModalWidget(transfer);
			}
		}
	}

	private List<PartyPeopleRoster.Person> people(PartySyncService.Info current) {
		return PartyPeopleRoster.people(current, HoplitePartyIntegration.partyMembers(),
			sharing.invitations(), System.currentTimeMillis()).stream()
			.filter(person -> !HoplitePartyIntegration.partyMemberDeparted(person.username())).toList();
	}

	private List<String> availableInvitees() {
		return discoveredPlayers.stream()
			.filter(name -> displayedParty == null || displayedParty.members().stream()
				.noneMatch(member -> member.equalsIgnoreCase(name)))
			.filter(name -> displayedPeople.stream().noneMatch(person -> person.username().equalsIgnoreCase(name)))
			.toList();
	}

	private void refreshAvailableInvites() {
		availableInvites.setPlayers(availableInvitees());
	}

	private boolean canSubmitInlineInvite() {
		return !loading && displayedParty != null && canInvite(auth.snapshot())
			&& inviteUsernameValue.trim().matches("[A-Za-z0-9_]{3,16}");
	}

	@Override
	protected int minimumLayoutWidth() {
		return party.onCurrentNetwork() && mode == Mode.MANAGE
			&& !com.wwaypoints.client.sharing.SharingAvailability.blocked() ? SharingRosterLayout.MINIMUM_WIDTH : 344;
	}

	@Override
	protected int minimumLayoutHeight() {
		if (!party.snapshot().present() || !party.onCurrentNetwork()) {
			return SharingUnavailableUi.minimumHeight(EMPTY_PANEL_HEIGHT + 24);
		}
		if (mode == Mode.MANAGE) return SharingUnavailableUi.minimumHeight(SharingRosterLayout.MINIMUM_HEIGHT);
		return SharingUnavailableUi.minimumHeight((PartyMembershipPrompt.visible() ? 538 : 414)
			+ (availablePlayersExpanded ? availableInvites.preferredHeight() + 4 : 0));
	}

	private boolean canInvite(SharingAuthService.Snapshot account) {
		return displayedParty != null && (HoplitePartyIntegration.managesLinkedParty()
			? HoplitePartyIntegration.canInviteLinkedParty() : displayedParty.owned());
	}

	private void inviteUsername() {
		inviteUsername(inviteUsernameValue.trim());
	}

	private void inviteUsername(String username) {
		if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		if (loading || displayedParty == null || !canInvite(auth.snapshot())
			|| username == null || !username.trim().matches("[A-Za-z0-9_]{3,16}")) return;
		String target = username.trim();
		loading = true;
		notice = "Inviting " + target + "…";
		refresh();
		party.invite(target, result -> {
			loading = false;
			notice = result.successful() ? result.value() : result.error();
			if (result.successful()) {
				availableInvites.remove(target);
				if (inviteUsernameValue.trim().equalsIgnoreCase(target)) {
					inviteUsernameValue = "";
					restoreInviteFocus = false;
					inviteUsername = null; // Otherwise refresh() copies the sent name back.
				}
				page = 0;
				sharing.requestSync();
			} else {
				restoreInviteFocus = true;
			}
			refresh();
		});
	}

	private void cancelInvite(PartyPeopleRoster.Person person) {
		if (loading || person.invitation() == null) return;
		loading = true;
		refresh();
		sharing.cancelInvitation(person.invitation(), result -> {
			loading = false;
			notice = result.successful() ? result.value() : result.error();
			if (result.successful()) {
				displayedPeople = displayedPeople.stream()
					.filter(value -> !value.username().equalsIgnoreCase(person.username())).toList();
				refreshAvailableInvites();
				sharing.requestSync();
			}
			refresh();
		});
	}

	private void toggleAvailablePlayers() {
		if (loading) return;
		availablePlayersExpanded = !availablePlayersExpanded;
		refresh();
	}

	private String startPartyLabel() {
		if (loading) return "Starting…";
		return recipients.selected().isEmpty() ? "Start Party" : "Start Party (" + recipients.selected().size() + ")";
	}

	private void startParty() {
		if (loading) return;
		PartySyncService.Info current = party.snapshot();
		if (current.present() && !party.onCurrentNetwork()) {
			confirmReplaceParty(current);
			return;
		}
		beginStartParty();
	}

	private void confirmReplaceParty(PartySyncService.Info current) {
		boolean disband = current.owned();
		ScreenPopupHost.open(this, new StyledConfirmPopupScreen(
			this, Component.literal("Active Party Folder"),
			Component.literal("You already have an active Party Folder on another server. "
				+ (disband ? "Disband it" : "Leave it") + " and create a new one here?"),
			confirmed -> {
				if (!confirmed) return;
				loading = true;
				notice = disband ? "Disbanding the other Party Folder…" : "Leaving the other Party Folder…";
				refresh();
				ConsumerResult replaced = result -> {
					if (!result.successful()) {
						loading = false;
						notice = result.error();
						refresh();
						return;
					}
					beginStartParty();
				};
				if (disband) party.disband(replaced::accept);
				else party.leave(replaced::accept);
			}, Component.literal(disband ? "Disband & Create" : "Leave & Create"), Component.literal("Cancel")
		));
	}

	private void beginStartParty() {
		loading = true;
		notice = "Starting Party Folder…";
		refresh();
		party.create(seed, recipients.selected(), result -> {
			loading = false;
			notice = result.successful() ? result.value() : result.error();
			if (result.successful()) {
				mode = Mode.MANAGE;
				sharing.requestSync();
			}
			if (parent instanceof WaypointListScreen list) list.requestRefresh();
			refresh();
		});
	}

	private void loadPlayers() {
		recipientRefresh.started();
		discovering = true;
		playerLoadFailed = false;
		refresh();
		ShareRecipientDiscovery.load(sharing, ShareRecipientDiscovery.Scope.PARTY, false, this::finishPlayerLoad);
	}

	private void finishPlayerLoad(WaypointSharingService.Result<List<WaypointSharingService.Player>> result) {
		boolean rebuild = recipientRefresh.finished(result);
		discovering = false;
		if (ShareRecipientDiscovery.superseded(result)) return;
		playersLoaded = true;
		playerLoadFailed = !result.successful();
		if (result.successful()) {
			discoveredPlayers = result.value().stream().map(WaypointSharingService.Player::username).toList();
			refreshAvailableInvites();
			if (mode == Mode.CREATE) recipients.setAvailable(discoveredPlayers);
		}
		if (rebuild && ScreenPopupHost.isActive(this)) refresh();
	}

	private void retryLoadPlayers() {
		if (discovering || loading) return;
		recipientRefresh.started();
		discovering = true;
		playerLoadFailed = false;
		refresh();
		ShareRecipientDiscovery.load(sharing, ShareRecipientDiscovery.Scope.PARTY, true, this::finishPlayerLoad);
	}

	private void remove(String username) {
		if (loading) return;
		loading = true;
		refresh();
		party.removeMember(username, result -> {
			loading = false;
			notice = result.successful() ? result.value() : result.error();
			refresh();
		});
	}

	private void confirmExit() {
		PartySyncService.Info current = party.snapshot();
		boolean disband = current.owned();
		boolean managed = com.wwaypoints.client.hoplite.HoplitePartyIntegration.managesLinkedParty();
		ScreenPopupHost.open(this, new StyledConfirmPopupScreen(
			this, Component.literal(disband ? "Disband Party?" : "Leave Party?"),
			Component.literal(disband
				? managed
					? "The Hoplite party and Party Folder will both be disbanded."
					: "The party roster and all transient party waypoints will be deleted. Members will be notified."
				: "You will lose the transient party folder immediately."),
			confirmed -> {
				if (!confirmed) return;
				loading = true;
				refresh();
				ConsumerResult action = result -> {
					loading = false;
					notice = result.successful() ? result.value() : result.error();
					if (!result.successful()) refresh();
					else if (ScreenPopupHost.isShowing(this)) closeToParent();
				};
				if (disband) party.disband(action::accept);
				else party.leave(action::accept);
			}, Component.literal(disband ? "Disband Party" : "Leave Party"), Component.literal("Cancel")
		));
	}

	@Override
	public void tick() {
		super.tick();
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		recipientRefresh.tick(this, auth.snapshot().status() == SharingAuthService.Status.SIGNED_IN
			&& (mode == Mode.CREATE || availablePlayersExpanded && canInvite(auth.snapshot())), loading || discovering, () -> {
				discovering = true;
				ShareRecipientDiscovery.load(sharing, ShareRecipientDiscovery.Scope.PARTY, false, this::finishPlayerLoad);
			});
		if (warpAction != null) warpAction.update();
		if (!loading && (!party.snapshot().equals(displayedParty)
			|| partyAvailable != (party.snapshot().present() && party.onCurrentNetwork())
			|| membershipVisible != PartyMembershipPrompt.visible()
			|| membershipVisible && !membershipAction.equals(PartyMembershipPrompt.actionLabel())
			|| mode == Mode.MANAGE && (!people(party.snapshot()).equals(displayedPeople)
				|| displayedPartyUiRevision != HoplitePartyIntegration.partyUiRevision()))) refresh();
	}

	private void transfer(String username) {
		if (loading) return;
		loading = true;
		refresh();
		party.transferOwnership(username, result -> {
			loading = false;
			notice = result.successful() ? result.value() : result.error();
			refresh();
		});
	}

	@Override
	protected void renderModalHeaderTitle(GuiGraphics graphics) {
		int x = mode == Mode.MANAGE ? panelX + 14 : panelX + padding;
		WaypointListRenderUtil.blitTintedScaledIcon(graphics, PARTY_ICON, x, panelY + 4, 16, 16, 16, 0xFFBD91EC);
		graphics.drawString(font, mode == Mode.MANAGE ? "Manage Party Folder" : "Party Folder", x + 22, panelY + 8, UiTheme.TEXT, false);
	}

	@Override
	protected void renderModalContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (SharingUnavailableUi.renderIfBlocked(this, graphics)) return;
		int x = mode == Mode.MANAGE ? panelX + 14 : panelX + padding;
		int width = mode == Mode.MANAGE ? panelWidth - 28 : panelWidth - padding * 2;
		if (!partyAvailable) {
			drawWrapped(graphics, "Party Folders are generated automatically by Hoplite Party Management.",
				x, panelY + 49, width, UiTheme.TEXT_MUTED, 2);
			return;
		}
		SharingAuthService.Snapshot account = auth.snapshot();
		if (account.status() != SharingAuthService.Status.SIGNED_IN) {
			drawWrapped(graphics, account.message(), x, panelY + 42, width, UiTheme.TEXT_MUTED, 4);
			return;
		}
		if (mode == Mode.CREATE) {
			drawWrapped(graphics,
				party.snapshot().present() && !party.onCurrentNetwork()
					? "You already have an active Party Folder on another server. Starting here will replace it."
					: "Share across this server network. The party ends after the host is away for five minutes.",
				x, panelY + 38, width, UiTheme.TEXT_MUTED, 3);
			recipients.render(graphics, font);
		} else if (displayedParty != null && peopleLayout != null) {
			drawWrapped(graphics, manageDescription(displayedParty), x, panelY + 38, width, UiTheme.TEXT_MUTED, 2);
			if (membershipVisible) {
				if (manageLayout.compact()) PartyMembershipPrompt.renderCompact(graphics, font, x, panelY + 58, width);
				else PartyMembershipPrompt.render(graphics, font, x, panelY + 58, width);
			}
			if (manageLayout.inviteHeight() > 0) manageLayout.renderInviteCard(graphics, font, SHARE_ICON,
				x, panelY + 58 + membershipOffset, width);
			if (availablePlayersExpanded && manageLayout.inviteHeight() > 0) {
				availableInvites.render(graphics, font, discovering && !recipientRefresh.background(), playerLoadFailed);
			}
			if (rosterVisible()) renderPeople(graphics, x, width);
			graphics.hLine(x, x + width, panelY + panelHeight - manageLayout.footerInset(), UiTheme.PANEL_BORDER);
		}
		boolean compact = mode == Mode.MANAGE && manageLayout.compact();
		if (!notice.isBlank()) drawWrapped(graphics, notice, x,
			panelY + panelHeight - (compact ? 54 : mode == Mode.MANAGE ? 72 : 62),
			mode == Mode.MANAGE && !compact ? width - 90 : width,
			notice.startsWith("Could") || notice.contains("required") ? 0xFFFF9A9A : UiTheme.TEXT_MUTED, 2);
	}

	private boolean rosterVisible() {
		return peopleLayout != null && manageLayout.showsRoster(availablePlayersExpanded);
	}

	private void renderPeople(GuiGraphics graphics, int x, int width) {
		boolean owned = displayedParty.owned();
		long pending = displayedPeople.stream().filter(PartyPeopleRoster.Person::pending).count();
		long memberCount = displayedPeople.stream().filter(person -> !person.pending()).count() + 1;
		graphics.drawString(font, "Members (" + memberCount + ")"
			+ (pending > 0 ? "  ·  " + pending + " pending" : ""), x,
			panelY + peopleLayout.rowTop() - 18, UiTheme.TEXT, false);
		String localUsername = auth.snapshot().minecraftUsername();
		String ownerRole = localUsername != null && localUsername.equalsIgnoreCase(displayedParty.owner())
			? "Leader (You)" : "Leader";
		SharingPeopleRow.render(graphics, font, x, panelY + peopleLayout.rowTop(), width - 8, peopleLayout.rowHeight(),
			PartyPeopleRoster.displayName(displayedParty.owner(), HoplitePartyIntegration.partyMembers()),
			ownerRole, false, true, false, 0, displayedParty.ownerConnected(),
			displayedParty.ownerPaid(), PartyMemberPresence.offlineLabel(
				PartyMemberPresence.visibleOfflineUntil(displayedParty.owner(), displayedParty.ownerConnected()),
				System.currentTimeMillis()), true);
		for (int index = peopleLayout.from(); index < peopleLayout.to(); index++) {
			PartyPeopleRoster.Person person = displayedPeople.get(index);
			SharingPeopleRow.render(graphics, font, x, panelY + peopleLayout.memberY(index), width - 8, peopleLayout.rowHeight(),
				PartyPeopleRoster.displayName(person.username(), HoplitePartyIntegration.partyMembers()), person.pending() ? "Invited" : "Member",
				owned, false, false, owned ? 184 : 0, person.connected(), person.paid(),
				PartyMemberPresence.offlineLabel(PartyMemberPresence.visibleOfflineUntil(
					person.username(), person.connected()),
					System.currentTimeMillis()), true);
		}
		if (displayedPeople.isEmpty()) graphics.drawString(font, "No members or invitations yet",
			x + 8, panelY + peopleLayout.memberY(peopleLayout.from()) + 6, UiTheme.TEXT_MUTED, false);
		UiListViewport.ScrollbarThumb thumb = UiListViewport.scrollbarThumb(
			peopleTop(), peopleHeight(), peopleLayout.capacity(), displayedPeople.size(), page, 18);
		if (thumb != null) {
			int trackX = x + width - 3;
			graphics.fill(trackX, peopleTop(), trackX + 2, peopleTop() + peopleHeight(), 0x503A4658);
			graphics.fill(trackX, thumb.y(), trackX + 2, thumb.y() + thumb.height(), 0xFF718198);
		}
	}

	private int peopleTop() { return panelY + peopleLayout.memberY(peopleLayout.from()); }
	private int peopleHeight() { return peopleLayout.capacity() * (peopleLayout.rowHeight() + 4) - 4; }

	private boolean peopleClick(double x, double y) {
		if (mode != Mode.MANAGE || !rosterVisible() || displayedPeople.size() <= peopleLayout.capacity()) return false;
		if (!UiListViewport.scrollbarTrackContains(x, y, panelX + panelWidth - 17, peopleTop(), peopleHeight(), 5)) return false;
		UiListViewport.ScrollbarThumb thumb = UiListViewport.scrollbarThumb(
			peopleTop(), peopleHeight(), peopleLayout.capacity(), displayedPeople.size(), page, 18);
		peopleGrab = y >= thumb.y() && y <= thumb.y() + thumb.height() ? y - thumb.y() : thumb.height() / 2.0;
		draggingPeople = true;
		peopleDrag(y);
		return true;
	}

	private void peopleDrag(double y) {
		int next = UiListViewport.scrollRowForScrollbarClick(y, peopleGrab, peopleTop(), peopleHeight(),
			peopleLayout.capacity(), displayedPeople.size(), 18);
		if (next != page) { page = next; refresh(); }
	}

	@Override
	protected boolean submitOnEnter() {
		return mode == Mode.MANAGE && inviteUsername != null && inviteUsername.isFocused()
			|| mode == Mode.CREATE && !loading && recipients.enteringUsername();
	}

	@Override
	protected void submitModal() {
		if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		if (mode == Mode.MANAGE) inviteUsername();
		else recipients.addUsername();
	}

	@Override
	protected void renderModalOverlay(GuiGraphics graphics, int mouseX, int mouseY) {
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated()) return;
		UiDropdown.renderGlobalMenu(graphics, mouseX, mouseY);
        if (UiDropdown.capturesPointer()) return;
		if (warpAction != null && warpAction.renderTooltip(graphics, mouseX, mouseY, mouseX, mouseY)) return;
		renderProfileTooltip(graphics, mouseX, mouseY);
	}

	private void renderProfileTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
		if (mode != Mode.MANAGE || displayedParty == null || !rosterVisible()) return;
		int faceX = panelX + 22;
		int ownerFaceY = panelY + peopleLayout.rowTop() + (peopleLayout.rowHeight() - 24) / 2;
		if (insideFace(mouseX, mouseY, faceX, ownerFaceY)) {
			com.wwaypoints.client.compat.GuiCompat.tooltip(graphics, font,
				PartyMemberPresence.tooltip(displayedParty.ownerWwaypointsUser(), displayedParty.ownerConnected(), displayedParty.ownerPaid()),
				mouseX, mouseY);
			return;
		}
		for (int index = peopleLayout.from(); index < peopleLayout.to(); index++) {
			PartyPeopleRoster.Person person = displayedPeople.get(index);
			int faceY = panelY + peopleLayout.memberY(index) + (peopleLayout.rowHeight() - 24) / 2;
			if (!insideFace(mouseX, mouseY, faceX, faceY)) continue;
			com.wwaypoints.client.compat.GuiCompat.tooltip(graphics, font,
				PartyMemberPresence.tooltip(person.wwaypointsUser(), person.connected(), person.paid()),
				mouseX, mouseY);
			return;
		}
	}

	private static boolean insideFace(int mouseX, int mouseY, int x, int y) {
		return mouseX >= x && mouseX < x + 24 && mouseY >= y && mouseY < y + 24;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY,
		//? if >=1.20.2
		double deltaX,
		double deltaY
	) {
		if (UiDropdown.handleGlobalScroll(mouseX / screenScale, mouseY / screenScale, deltaY)) return true;
		if (mode == Mode.MANAGE && availablePlayersExpanded
			&& availableInvites.scroll(mouseX / screenScale, mouseY / screenScale, deltaY)) { refresh(); return true; }
		if (mode == Mode.MANAGE && rosterVisible() && UiListViewport.contains(
			mouseX / screenScale, mouseY / screenScale, panelX + 14, peopleTop(), panelWidth - 28, peopleHeight())) {
			int next = UiListViewport.scrollRowByWheel(page, deltaY, displayedPeople.size(), peopleLayout.capacity());
			if (next != page) { page = next; refresh(); }
			return true;
		}
		if (mode == Mode.CREATE && recipients.scroll(mouseX / screenScale, mouseY / screenScale, deltaY)) return true;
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
			if (UiDropdown.handleGlobalClick(scaled, doubleClick)) return true;
		}
		if (event != null && event.button() == 0 && availablePlayersExpanded
			&& availableInvites.click(event.x() / screenScale, event.y() / screenScale)) { refresh(); return true; }
		if (event != null && event.button() == 0 && peopleClick(event.x() / screenScale, event.y() / screenScale)) return true;
		if (event != null && event.button() == 0 && mode == Mode.CREATE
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
		if (event != null && event.button() == 0 && availablePlayersExpanded
			&& availableInvites.drag(event.y() / screenScale)) { refresh(); return true; }
		if (event != null && event.button() == 0 && draggingPeople) { peopleDrag(event.y() / screenScale); return true; }
		if (event != null && event.button() == 0 && mode == Mode.CREATE && recipients.drag(event.y() / screenScale)) return true;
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

	private void addHeaderCloseButton() {
		addModalWidget(new UiTextureButton(panelX + panelWidth - 22, panelY + 4, 16, 16,
			Component.literal("Close"), () -> CLOSE_ICON, 10, 3, this::closeToParent)
			.withIconTint(() -> UiTheme.TEXT_MUTED));
	}

	private void addCloseButton() {
		addModalWidget(new UiButton(panelX + panelWidth - padding - 90,
			panelY + panelHeight - padding - buttonHeight, 90, buttonHeight,
			Component.literal("Close"), this::closeToParent));
	}

	private void refresh() {
		Minecraft client = Minecraft.getInstance();
		if (client == null) return;
		client.execute(() -> {
			// Late results keep their data; returning to this screen rebuilds it.
			if (!ScreenPopupHost.isActive(this)) return;
			UiDropdown.closeAnyMenu();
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

	private static String manageDescription(PartySyncService.Info current) {
		if (!current.present()) return "This party is no longer available.";
		if (!current.active()) return statusDescription(current);
		return current.owned()
			? "Leader: " + PartyPeopleRoster.displayName(current.owner(), HoplitePartyIntegration.partyMembers()) + " / Manage party access."
			: "Leader: " + PartyPeopleRoster.displayName(current.owner(), HoplitePartyIntegration.partyMembers()) + " / Party waypoints sync across this server network.";
	}

	private static String statusDescription(PartySyncService.Info current) {
		return switch (current.status()) {
			case "host_offline" -> "Host offline. The party expires in "
				+ Math.max(0L, (current.graceSeconds() + 59L) / 60L) + " minutes.";
			case "access_paused" -> "Hoplite roster ready. Live sync is optional.";
			default -> "The party is active, but its waypoints stay hidden until you join its network.";
		};
	}

	private void drawWrapped(GuiGraphics graphics, String value, int x, int y, int width, int color, int maxLines) {
		List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(value), width);
		for (int index = 0; index < Math.min(lines.size(), maxLines); index++) {
			graphics.drawString(font, lines.get(index), x, y + index * (font.lineHeight + 2), color, false);
		}
	}

	private static Identifier icon(String name) {
		return com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/" + name);
	}

	private enum Mode { CREATE, MANAGE }

	@FunctionalInterface
	private interface ConsumerResult {
		void accept(WaypointSharingService.Result<String> result);
	}
}
