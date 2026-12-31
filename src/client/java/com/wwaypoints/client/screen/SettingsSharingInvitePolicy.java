package com.wwaypoints.client.screen;

import com.wwaypoints.client.LiveBackupRestore;
import com.wwaypoints.client.compat.ClientScreenCompat;
import com.wwaypoints.client.dev.DeveloperPreviewState;
import com.wwaypoints.client.sharing.SharingAuthService;
import com.wwaypoints.client.sharing.SharingReceivePolicy;
import com.wwaypoints.client.sharing.SharingReceivePolicyService;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.util.FormattedCharSequence;
import com.wwaypoints.client.compat.CompatAbstractWidget;
import net.minecraft.network.chat.Component;

/** Account-owned invitation controls embedded in the ordinary settings content viewport. */
final class SettingsSharingInvitePolicy {
    private static final int PAGE_SIZE = 4;
    private final AccountScope scope = new AccountScope();
    private SharingReceivePolicyService service;
    private SharingReceivePolicy policy;
    private com.wwaypoints.client.sharing.SharingReceivePolicyEditor editor;
    private long editorVersion = -1;
    private boolean busy;
    private boolean dirty;
    private boolean started;
    private boolean preview;
    private boolean refreshPending;
    private String query = "";
    private String status = "";
    private int page;
    private UiButton addButton;
    private EditBox usernameField;

    int build(SettingsScreen screen, int y, int buttonH, int gap) {
        usernameField = null;
        addButton = null;
        y = SettingsContentRows.addSectionSpacer(screen, y, 6);
        y = SettingsContentRows.addHeader(screen, y, "Who can invite me");
        if (com.wwaypoints.client.sharing.SharingAvailability.outdated() && !screen.searchIndexingMode) {
            UiButton unavailable = new UiButton(0, 0, 10, buttonH, Component.literal("Unavailable"), () -> {}).withSharingGate();
            unavailable.active = false;
            screen.putTip(unavailable, com.wwaypoints.client.sharing.SharingAvailability.hint());
            return SettingsContentRows.addSettingRow(screen, y, buttonH, gap, "Invitation settings",
                com.wwaypoints.client.sharing.SharingAvailability.hint(), unavailable);
        }
        if (screen.searchIndexingMode) {
            return SettingsContentRows.addToggleRow(screen, y, buttonH, gap, "Allow sharing from everyone",
                "Turn off to choose a whitelist or block list as your prevention method.", () -> true, value -> {}, false);
        }
        syncAccount();
        syncEditor();
        if (!started && !scope.token.isBlank()) load(screen);
        String accessDescription = policy == null ? scope.token.isBlank() ? "Verify your Minecraft account to manage sharing." : "Loading your sharing preferences."
            : editor.allowsEveryone() ? "Anyone can send you waypoints, presets and folder invitations."
            : "Choose who can share with you below.";
        y = SettingsContentRows.addToggleRow(screen, y, buttonH, gap, "Allow sharing from everyone", accessDescription,
            () -> editor == null || editor.allowsEveryone(), value -> {
                editor.allowEveryone(value); syncEditor(); refresh(screen);
            }, policy != null && !preview);
        int x = screen.panelLeft + 24, width = screen.panelWidth - 48;
        if (policy != null && editor.allowsEveryone()) return addStatus(screen, x, y, width);
        UiDropdown<Boolean> mode = dropdown(buttonH, policy != null && policy.whitelist(),
            whitelist -> { if (policy != null && policy.whitelist() != whitelist) persist(screen, policy.withMode(whitelist)); });
        mode.active = policy != null && !preview;
        String description = policy == null ? scope.token.isBlank() ? "Verify your Minecraft account to manage invitations." : "Loading your invitation settings."
            : policy.whitelist() ? "Only listed players can send you waypoints, presets or folder invitations."
            : "Everyone can send invitations except players on your block list.";
        if (policy != null) y = SettingsContentRows.addSettingRow(screen, y, buttonH, gap, "Prevention method", description, mode);
        if (policy == null) {
            if (started && !editor.loading()) {
                UiButton retry = new UiButton(0, 0, 80, buttonH, Component.literal("Retry load"), () -> { load(screen); refresh(screen); });
                y = SettingsContentRows.addSettingRow(screen, y, buttonH, gap, "Invite settings unavailable", status, retry);
            }
            return y;
        }
        String listLabel = (policy.whitelist() ? "Allowed players" : "Blocked players") + " (" + policy.players().size() + ")";
        y = notice(screen, x, y, width, listLabel, UiTheme.TEXT);
        EditBox username = SearchEditBoxFactory.create(screen.screenFont(), x, y, width - 72, 24,
            Component.literal("Minecraft username"));
        usernameField = username;
        username.setHint(CompatEditBox.hint(policy.whitelist() ? "Username to allow" : "Username to block"));
        username.setMaxLength(16);
        username.setValue(query);
        username.setResponder(value -> {
            query = value;
            if (addButton != null) addButton.active = canAdd();
        });
        username.active = !busy && !preview;
        screen.addSettingsWidget(username);
        addButton = new UiButton(x + width - 64, y, 64, 24, Component.literal(policy.whitelist() ? "Allow" : "Block"), () -> lookupAndAdd(screen), true, UiButton.Style.PRIMARY);
        addButton.active = canAdd();
        screen.addSettingsWidget(addButton);
        y += 30;
        page = Math.max(0, Math.min(page, Math.max(0, (policy.players().size() - 1) / PAGE_SIZE)));
        int end = Math.min(policy.players().size(), (page + 1) * PAGE_SIZE);
        for (int index = page * PAGE_SIZE; index < end; index++) {
            SharingReceivePolicy.Player player = policy.players().get(index);
            int rowY = y;
            screen.addSettingsWidget(new PlayerRow(screen.screenFont(), player, x, rowY, width));
            UiButton remove = new UiButton(x + width - 70, rowY + 3, 66, 22, Component.literal("Remove"), () -> persist(screen, policy.remove(player)));
            remove.active = !preview;
            screen.addSettingsWidget(remove);
            y += 32;
        }
        if (policy.players().isEmpty()) y = notice(screen, x, y, width,
            policy.whitelist() ? "Nobody is allowed yet. Add a player above." : "No blocked players.", UiTheme.TEXT_MUTED);
        if (policy.players().size() > PAGE_SIZE) {
            UiButton previous = new UiButton(x, y, 58, 22, Component.literal("Previous"), () -> { page--; refresh(screen); });
            previous.active = page > 0;
            screen.addSettingsWidget(previous);
            UiButton next = new UiButton(x + 64, y, 58, 22, Component.literal("Next"), () -> { page++; refresh(screen); });
            next.active = end < policy.players().size();
            screen.addSettingsWidget(next);
            y += 28;
        }
        return addStatus(screen, x, y, width);
    }

    private int addStatus(SettingsScreen screen, int x, int y, int width) {
        if (!preview && !"Changes save automatically.".equals(status)) {
            y = notice(screen, x, y, width, status,
                dirty && !editor.saving() ? 0xFFFF9292 : UiTheme.TEXT_MUTED);
        }
        if (dirty && !editor.saving() && !preview) {
            UiButton retry = new UiButton(x, y, 90, 22, Component.literal("Retry save"), () -> { editor.retry(); syncEditor(); refresh(screen); }, true, UiButton.Style.PRIMARY);
            screen.addSettingsWidget(retry);
            y += 28;
        }
        return y;
    }

    void tick(SettingsScreen screen) {
        if (screen.page != SettingsScreen.Page.SHARING || screen.isSearchActive()) return;
        boolean accountChanged = syncAccount();
        boolean editorChanged = syncEditor();
        if (accountChanged || editorChanged || refreshPending) {
            refreshPending = false;
            screen.refreshPage();
        }
    }

    boolean handleEnter(SettingsScreen screen, net.minecraft.client.input.KeyEvent event) {
        if (screen.page != SettingsScreen.Page.SHARING || screen.isSearchActive() || event == null || usernameField == null
            || screen.getFocused() != usernameField || !usernameField.active) return false;
        if (event.key() != org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER && event.key() != org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) return false;
        if (canAdd()) lookupAndAdd(screen);
        return true;
    }

    private static UiDropdown<Boolean> dropdown(int height, boolean whitelist, java.util.function.Consumer<Boolean> changed) {
        return new UiDropdown<>(0, 0, 160, height, List.of(false, true), whitelist,
            value -> value ? "Whitelist" : "Block list", changed);
    }

    private boolean syncAccount() {
        boolean nextPreview = DeveloperPreviewState.membershipPreviewActive();
        if (!scope.update(SharingAuthService.get().verifiedSessionToken(), LiveBackupRestore.generation()) && preview == nextPreview) return false;
        scope.invalidate();
        service = new SharingReceivePolicyService();
        editor = SharingReceivePolicyService.editor();
        editorVersion = -1;
        policy = null;
        busy = dirty = started = false;
        query = status = "";
        usernameField = null;
        addButton = null;
        page = 0;
        preview = nextPreview;
        return true;
    }

    private boolean syncEditor() {
        if (editor == null || editorVersion == editor.version()) return false;
        editorVersion = editor.version();
        policy = editor.policy();
        dirty = editor.dirty();
        if (!busy) status = editor.status();
        return true;
    }

    private void load(SettingsScreen screen) {
        started = true;
        editor.load();
        syncEditor();
        refresh(screen);
    }

    private void lookupAndAdd(SettingsScreen screen) {
        if (!canAdd()) return;
        String requestedName = query.trim();
        busy = true;
        status = "Finding " + requestedName + "...";
        long operation = scope.epoch;
        long preventionGeneration = editor.preventionGeneration();
        refresh(screen);
        service.lookup(requestedName).whenComplete((player, error) -> Minecraft.getInstance().execute(() -> {
            if (!current(operation)) return;
            busy = false;
            if (error != null) { status = SharingReceivePolicyService.errorMessage(error); refresh(screen); return; }
            // A lookup started before collapsing must not re-enable prevention afterward.
            if (editor.allowsEveryone() || preventionGeneration != editor.preventionGeneration()) { status = editor.status(); refresh(screen); return; }
            SharingReceivePolicy updated = editor.policy().add(player);
            if (updated == policy) { status = player.username() + " is already listed."; refresh(screen); return; }
            query = "";
            persist(screen, updated);
        }));
    }

    private void persist(SettingsScreen screen, SharingReceivePolicy updated) {
        if (preview) return;
        editor.edit(updated);
        syncEditor();
        refresh(screen);
    }

    private boolean canAdd() {
        return policy != null && !busy && !preview && query.trim().matches("[A-Za-z0-9_]{3,16}")
            && policy.players().size() < SharingReceivePolicy.MAX_PLAYERS;
    }

    private boolean current(long operation) {
        return scope.current(operation, SharingAuthService.get().verifiedSessionToken(), LiveBackupRestore.generation())
            && preview == DeveloperPreviewState.membershipPreviewActive();
    }

    private static int notice(SettingsScreen screen, int x, int y, int width, String message, int color) {
        if (message == null || message.isBlank()) return y;
        var lines = screen.screenFont().split(Component.literal(message), width);
        int height = lines.size() * (screen.screenFont().lineHeight + 3);
        screen.addSettingsWidget(new TextRow(screen.screenFont(), lines, x, y, width, height, color));
        return y + height + 6;
    }

    private void refresh(SettingsScreen screen) {
        // Transport admission failures can complete inside build(); rebuild on the next tick.
        if (ClientScreenCompat.screen(Minecraft.getInstance()) == screen && screen.page == SettingsScreen.Page.SHARING && !screen.isSearchActive()) refreshPending = true;
    }

    private abstract static class PassiveRow extends CompatAbstractWidget {
        PassiveRow(int x, int y, int width, int height) { super(x, y, width, height, Component.empty()); active = false; }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { }
    }

    private static final class PlayerRow extends PassiveRow {
        private final Font font;
        private final SharingReceivePolicy.Player player;
        PlayerRow(Font font, SharingReceivePolicy.Player player, int x, int y, int width) {
            super(x, y, width, 28); this.font = font; this.player = player;
        }
        @Override public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0x401A2026);
            SharePlayerFace.render(graphics, player.username(), player.uuid(), getX() + 6, getY() + 6, 16);
            graphics.drawString(font, player.username(), getX() + 30, getY() + 10, UiTheme.TEXT, false);
        }
    }

    private static final class TextRow extends PassiveRow {
        private final Font font;
        private final List<FormattedCharSequence> lines;
        private final int color;
        TextRow(Font font, List<FormattedCharSequence> lines, int x, int y, int width, int height, int color) {
            super(x, y, width, height); this.font = font; this.lines = lines; this.color = color;
        }
        @Override public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int y = getY();
            for (var line : lines) { graphics.drawString(font, line, getX(), y, color, false); y += font.lineHeight + 3; }
        }
    }

    /** Separates a current UI operation from callbacks belonging to another account or restored data. */
    static final class AccountScope {
        private String token = "";
        private long restore = -1;
        private long epoch;
        boolean update(String nextToken, long nextRestore) {
            if (token.equals(nextToken) && restore == nextRestore) return false;
            token = nextToken;
            restore = nextRestore;
            epoch++;
            return true;
        }
        void invalidate() { epoch++; }
        boolean current(long operation, String nextToken, long nextRestore) {
            return epoch == operation && !token.isBlank() && token.equals(nextToken) && restore == nextRestore;
        }
        long epoch() { return epoch; }
    }
}
