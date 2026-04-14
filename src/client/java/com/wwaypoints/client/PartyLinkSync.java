package com.wwaypoints.client;

import com.wwaypoints.wWaypointsClient;
import com.wwaypoints.client.screen.PartyLinkEnableConfirmScreen;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Hoplite Party Link v1 chat transport over /pc payloads.
 * Uses compact delimited payloads (not JSON) with chunking + debounce to limit spam.
 */
public final class PartyLinkSync {
	public static final String PARTY_FOLDER_NAME = "Party Link";
	public static final String PARTY_FOLDER_ICON_ID = "wwaypoints:party_link";
	public static final String PARTY_FOLDER_ICON_ID_LEGACY = "minecraft:player_head";
	private static final String PROTOCOL_PREFIX = "WWPL5";
	private static final String MANAGED_ID_PREFIX = "wwpl:";
	private static final String TYPE_PING = "PING";
	private static final String TYPE_SYNC = "SYNC";
	private static final String TYPE_SYNC_DELTA = "SYNCD";
	private static final String TYPE_SYNC_REQ = "SYNC_REQ";
	private static final String TYPE_CLR_REQ = "CLR_REQ";
	private static final String TYPE_CLR_ACK = "CLR_ACK";
	private static final String TYPE_CLR_COMMIT = "CLR_COMMIT";
	private static final String TYPE_SESS = "SESS";
	private static final String TYPE_JOIN = "JOIN";
	private static final String TYPE_STOP = "STOP";
	private static final String TYPE_CREATE_DIRECT = "CREATE";
	private static final String TYPE_DELETE_DIRECT = "DELETE";
	private static final String TYPE_ITEM_PATCH_DIRECT = "PATCH";
	private static final String TYPE_CLUMP_PATCH_DIRECT = "CPATCH";
	private static final String TYPE_MOVE_DIRECT = "MOVE";
	private static final String TYPE_OPS = "OPS";
	private static final String TYPE_HELLO = "HELLO";
	private static final String TYPE_PROFILE = "PROFILE";
	private static final long COMPAT_LOG_THROTTLE_MS = 10_000L;
	private static final String GLOBAL_SESSION_ID = "1";
	private static final String MODE_AUTO = "A";
	private static final String MODE_MANUAL = "M";
	private static final long PEER_ACTIVE_MS = 120_000L;
	private static final long PEER_MEMBER_RETENTION_MS = 30L * 60L * 1000L;
	private static final long PEER_ACK_PROBLEM_MS = 3L * 60L * 1000L;
	private static final long INCOMING_SYNC_EXPIRE_MS = 90_000L;
	private static final long INCOMING_PROFILE_EXPIRE_MS = 30_000L;
	private static final long PING_INTERVAL_MS = 30_000L;
	private static final long PROFILE_REFRESH_INTERVAL_MS = 120_000L;
	private static final long SYNC_DEBOUNCE_MS = 850L;
	private static final long SYNC_MIN_INTERVAL_MS = 1_300L;
	// Full snapshot sync is now explicit/manual only; avoid periodic full replay spam.
	private static final long FULL_SYNC_INTERVAL_MS = Long.MAX_VALUE;
	private static final long FULL_SYNC_IDLE_REQUIRED_MS = 10_000L;
	private static final long CHUNK_INTERVAL_MS = 220L;
	private static final long CHUNK_INTERVAL_VIP_FAST_SHORT_MS = 0L;
	private static final long CHAT_COOLDOWN_NON_MS = 3_250L;
	private static final long CHAT_COOLDOWN_NON_JITTER_MIN_MS = 50L;
	private static final long CHAT_COOLDOWN_NON_JITTER_MAX_MS = 150L;
	private static final long CHAT_COOLDOWN_VIP_MS = 1_100L;
	private static final long CHAT_COOLDOWN_VIP_FAST_SHORT_MS = 0L;
	private static final long CHAT_COOLDOWN_VIP_FAST_MEDIUM_MS = 550L;
	private static final long CHAT_COOLDOWN_VIP_FAST_PENALTY_MS = 1_800L;
	private static final int VIP_FAST_WINDOW_MAX_MSGS = 6;
	private static final int VIP_FAST_WINDOW_MAX_CHARS = 1_000;
	private static final int VIP_FAST_INSTANT_BURST_CAP = 6;
	private static final int VIP_FAST_BURST_ELIGIBLE_MAX_PENDING = 4;
	private static final int VIP_FAST_LARGE_QUEUE_MIN_CHUNKS = 10;
	// Large queues in VIP_FAST should be at least VIP-normal speed, not NON speed.
	private static final long CHAT_COOLDOWN_VIP_FAST_LARGE_QUEUE_MS = CHAT_COOLDOWN_VIP_MS;
	private static final long VIP_FAST_BURST_WINDOW_MS = 1_800L;
	private static final long VIP_FAST_BURST_GUARD_MS = 4_500L;
	private static final long VIP_FAST_RECONNECT_GUARD_MS = 12_000L;
	private static final long VIP_FAST_DISCONNECT_BURST_BLOCK_MS = 6_000L;
	private static final long VIP_FAST_SAFETY_PENALTY_MS = 120_000L;
	private static final long CHAT_COOLDOWN_RECENT_USER_CHAT_MS = 3_050L;
	private static final long CHAT_COOLDOWN_BURST_SAFETY_MS = 850L;
	private static final long ACK_ONLY_FAST_GAP_NON_MS = 900L;
	private static final long ACK_ONLY_FAST_GAP_VIP_MS = 225L;
	private static final long ACK_ONLY_FAST_GAP_VIP_FAST_MS = 140L;
	private static final long PENDING_PARENT_MOVE_TTL_MS = 60_000L;
	private static final int CHAT_COOLDOWN_CUSTOM_MIN_MS = 0;
	private static final int CHAT_COOLDOWN_CUSTOM_MAX_MS = 5_000;
	private static final int CHUNK_MAX_CHARS = 220;
	private static final int MIN_SYNC_CHUNK_CHARS = 48;
	private static final int MAX_PC_COMMAND_CHARS = 240;
	private static final int WIRE_NONCE_OVERHEAD_CHARS = 10;
	private static final int WIRE_SAFE_HEX_GROUP_BYTES = 16;
	private static final long MOJANG_SKIN_FETCH_COOLDOWN_MS = 180_000L;
	private static final int MOJANG_SKIN_FETCH_TIMEOUT_MS = 8_000;
	private static final int CLUMP_PATCH_LIGHTWEIGHT_MAX_CHANGES = 8;
	private static final long STRICT_WIRE_MODE_MS = 1_800_000L;
	private static final long CLEAR_TIMEOUT_MS = 45_000L;
	private static final long CLEAR_GUARD_MS = 6_000L;
	private static final long CLEAR_BROADCAST_WINDOW_MS = 20_000L;
	private static final int CLEAR_BROADCAST_ATTEMPTS = 1;
	private static final long SYNC_REQUEST_RESPONSE_WINDOW_MS = 8_000L;
	private static final long START_PROMPT_COOLDOWN_MS = 600_000L;
	private static final long JOIN_SUMMARY_COLLECT_MS = 4_000L;
	private static final long JOIN_SUMMARY_RETRY_MS = 1_500L;
	private static final long PARTY_INVITE_BUTTON_COOLDOWN_MS = 30_000L;
	private static final long LOCAL_MUTATION_GUARD_MS = 15_000L;
	private static final long SYNC_LANE_MIN_GAP_MS = 900L;
	private static final long SYNC_LANE_REJECT_GAP_MS = 1_650L;
	private static final int ACTOR_RESEND_MAX_ATTEMPTS = 10;
	private static final int RESEND_MAX_ATTEMPTS_NON = 8;
	private static final int RESEND_MAX_ATTEMPTS_DEFAULT = 16;
	private static final int RESEND_MAX_ATTEMPTS_UNSTABLE = 6;
	private static final long RESEND_SUSPEND_ON_REJECT_MS = 18_000L;
	private static final long RESEND_EXHAUSTED_NOTICE_COOLDOWN_MS = 12_000L;
	private static final int SYNC_CHUNK_REJECT_MAX_STREAK = 3;
	private static final long SYNC_CHUNK_REJECT_RESET_MS = 120_000L;
	private static final long PROGRESS_REFRESH_MS = 200L;
	private static final long SESSION_LOG_SNAPSHOT_INTERVAL_MS = 30_000L;
	private static final int PARTY_LINK_CHAT_COLOR = 0x4C9AFF;
	private static final String PARTY_INVITE_SIGNAL = "!wpartyinvite";
	private static final String PARTY_LEAVE_SIGNAL = "!wpartyleft";
	private static final String SNAPSHOT_SEP = "~";
	private static final String TOKEN_ITEM = "I";
	private static final String TOKEN_CLUMP_MEMBERS = "CM";
	private static final String TOKEN_CLUMP_PATCH = "CP";
	private static final String TOKEN_ITEM_PATCH = "UP";
	private static final String TOKEN_HEADER_S2 = "S2";
	private static final String TOKEN_HEADER_D2 = "D2";
	private static final String TOKEN_HEADER_S1 = "S1";
	private static final String TOKEN_REMOVE = "R";
	private static final String TOKEN_PARENT = "P";
	private static final String SAFE_EMPTY = "0";
	private static final int PATCH_NAME = 1 << 0;
	private static final int PATCH_COLOR = 1 << 1;
	private static final int PATCH_ICON = 1 << 2;
	private static final int PATCH_HIDDEN = 1 << 3;
	private static final int PATCH_DISPLAY = 1 << 4;
	private static final int PATCH_LABEL = 1 << 5;
	private static final int PATCH_ICON_MODE = 1 << 6;
	private static final int PATCH_GROUP_COLLAPSE = 1 << 7;
	private static final int PATCH_RENDER_THROUGH = 1 << 8;
	private static final int PATCH_PARENT_GROUP = 1 << 9;
	private static final int CREATE_NAME = 1 << 0;
	private static final int CREATE_ICON = 1 << 1;
	private static final int CREATE_HIDDEN = 1 << 2;
	private static final int CREATE_DISPLAY = 1 << 3;
	private static final int CREATE_LABEL = 1 << 4;
	private static final int CREATE_ICON_MODE = 1 << 5;
	private static final int CREATE_PARENT_GROUP = 1 << 6;
	private static final int CREATE_GROUP_COLLAPSE = 1 << 7;
	private static final int CREATE_RENDER_THROUGH = 1 << 8;
	private static final int CREATE_CLUMP_OFFSETS = 1 << 9;
	private static final int CLUMP_PATCH_ADD = 1 << 0;
	private static final int CLUMP_PATCH_REMOVE = 1 << 1;
	private static final int CLUMP_PATCH_BEFORE = 1 << 2;
	private static final int CLUMP_PATCH_AFTER = 1 << 3;
	private static final char[] BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
	private static final int[] BASE32_LOOKUP = buildBase32Lookup();
	private static final long WELCOME_SYNC_DEDUPE_MS = 15_000L;
	private static final String WIRE_CHUNK_PREFIX_PLAIN = "N";
	private static final String WIRE_CHUNK_PREFIX_SHIELDED = "H";
	private static final String WIRE_CHUNK_PREFIX_HEX = "X";
	private static final String WIRE_CHUNK_PREFIX_DECIMAL = "D";
	private static final String WIRE_CHUNK_PREFIX_SAFE = "U";
	private static final int WIRE_UNICODE_BASE = 0x4E00;
	private static final int WIRE_UNICODE_SIZE = 64;
	private static final char WIRE_CHUNK_SHIELD_SEPARATOR = '_';
	private static final char WIRE_CHUNK_SAFE_SEPARATOR = '_';
	private static final char WIRE_CHUNK_DECIMAL_SEPARATOR = '-';
	private static final char[] HEX_ALPHABET = "0123456789ABCDEF".toCharArray();
	private static final String PROFILE_CACHE_FILE = "peer-profiles-latest.json";
	private static final String CATCHUP_CACHE_FILE = "late-join-catchup-latest.json";
	private static final long CATCHUP_CACHE_WRITE_INTERVAL_MS = 1_500L;
	private static final long CATCHUP_CACHE_MAX_AGE_MS = 12L * 60L * 60L * 1000L;
	private static final long AUTO_LATE_JOIN_CATCHUP_DELAY_MS = 1_500L;
	private static final long AUTO_LATE_JOIN_CATCHUP_RETRY_MS = 12_000L;
	private static final char COMPACT_PREFIX = 'W';
	private static final char COMPACT_TYPE_ACTOR = 'A';
	private static final char COMPACT_TYPE_ACTOR_REQ = 'J';
	private static final char COMPACT_TYPE_ACK = 'Y';
	private static final char COMPACT_TYPE_NON_WRAPPED = 'N';
	private static final char COMPACT_TYPE_CREATE = 'C';
	private static final char COMPACT_TYPE_DELETE = 'D';
	private static final char COMPACT_TYPE_PATCH = 'P';
	private static final char COMPACT_TYPE_CLUMP_PATCH = 'K';
	private static final char COMPACT_TYPE_MOVE = 'M';
	private static final char COMPACT_TYPE_CLEAR = 'Q';
	private static final char COMPACT_TYPE_SYNC = 'F';
	private static final int COMPACT_LANE_FOREGROUND = 0;
	private static final int COMPACT_LANE_REPAIR = 1;
	private static final int COMPACT_LANE_BACKGROUND = 2;
	private static final int COMPACT_ACK_BITS = 32;
	private static final long COMPACT_RESEND_MIN_MS = 2_200L;
	private static final long COMPACT_RESEND_MAX_MS = 4_500L;
	private static final char[] CHARVAR_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz_-".toCharArray();
	private static final char COMPACT_REPEAT_SUFFIX_PREFIX = '~';
	private static final int[] CHARVAR_LOOKUP = buildCharVarLookup();
	private static final int[] WIRE_UNICODE_LOOKUP = buildWireUnicodeLookup();
	private static final int NON_WIRE_SALT_MIN_LEN = 3;
	private static final int NON_WIRE_SALT_MAX_LEN = 5;
	private static final int COMPACT_SYNC_SUB_REQ = 0;
	private static final int COMPACT_SYNC_SUB_CHUNK = 1;
	private static final int COMPACT_SYNC_SUB_RECENT_CHUNK = 2;
	private static final int COMPACT_SYNC_RECENT_MAX_ITEMS = 72;
	private static final long COMPACT_SYNC_RECENT_FALLBACK_WINDOW_MS = 15L * 60L * 1000L;
	private static final long COMPACT_SYNC_REQUEST_TIMEOUT_MS = 45_000L;
	private static final long COMPACT_SYNC_RETRY_STALL_MS = 9_000L;
	private static final int COMPACT_SYNC_MAX_RETRIES = 2;
	private static final long COMPACT_SYNC_COMPLETED_SUPPRESS_MS = 120_000L;
	// Keep manual sync open long enough for NON responders to deliver chunked snapshots under 3.25s pacing.
	private static final long COMPACT_SYNC_COLLECT_WINDOW_MS = 14_000L;
	private static final long MISSING_ACTOR_SCAN_INTERVAL_MS = 2_500L;
	private static final long DELETE_TOMBSTONE_TTL_MS = 7L * 24L * 60L * 60L * 1000L;
	private static final int DELETE_TOMBSTONE_MAX = 10_000;
	private static final long RX_FAST_FORWARD_AFTER_RECONNECT_MS = 120_000L;
	private static final long RX_GAP_FAST_FORWARD_MS = 5_000L;
	private static final long RX_GAP_FAST_FORWARD_RECONNECT_MS = 900L;

	private static final class IncomingSyncAssembly {
		private final String nodeId;
		private final long seq;
		private final int total;
		private final String[] chunks;
		private long firstSeenMs;
		private int received;

		private IncomingSyncAssembly(String nodeId, long seq, int total, long now) {
			this.nodeId = nodeId;
			this.seq = seq;
			this.total = total;
			this.chunks = new String[Math.max(1, total)];
			this.firstSeenMs = now;
		}
	}

	private static final class IncomingProfileAssembly {
		private final String nodeId;
		private final long seq;
		private final int total;
		private final String[] chunks;
		private long firstSeenMs;
		private int received;

		private IncomingProfileAssembly(String nodeId, long seq, int total, long now) {
			this.nodeId = nodeId;
			this.seq = seq;
			this.total = total;
			this.chunks = new String[Math.max(1, total)];
			this.firstSeenMs = now;
		}
	}

	private static final class PendingCompactSyncResponse {
		private final int requesterActorCode;
		private final long requestId;
		private final long dueAtMs;
		private final long firstSeenMs;
		private final long requesterKnownSinceMs;

		private PendingCompactSyncResponse(int requesterActorCode, long requestId, long dueAtMs, long firstSeenMs, long requesterKnownSinceMs) {
			this.requesterActorCode = requesterActorCode;
			this.requestId = requestId;
			this.dueAtMs = dueAtMs;
			this.firstSeenMs = firstSeenMs;
			this.requesterKnownSinceMs = Math.max(0L, requesterKnownSinceMs);
		}
	}

	private static final class SenderIdentity {
		private final String nodeId;
		private final String uuid;
		private final String name;
		private final long profileRev;

		private SenderIdentity(String nodeId, String uuid, String name, long profileRev) {
			this.nodeId = nodeId != null ? nodeId : "";
			this.uuid = uuid != null ? uuid : "";
			this.name = name != null ? name : "";
			this.profileRev = profileRev;
		}
	}

	private static final class EditorIdentity {
		private final String nodeId;
		private final String uuid;
		private final String name;
		private final String canonicalKey;
		private final boolean concreteNode;

		private EditorIdentity(String nodeId, String uuid, String name, String canonicalKey, boolean concreteNode) {
			this.nodeId = nodeId != null ? nodeId : "";
			this.uuid = uuid != null ? uuid : "";
			this.name = name != null ? name : "";
			this.canonicalKey = canonicalKey != null ? canonicalKey : "";
			this.concreteNode = concreteNode;
		}

		private boolean hasCanonicalIdentity() {
			return canonicalKey != null && !canonicalKey.isBlank();
		}
	}

	private static final class ParsedSenderEnvelope {
		private final SenderIdentity sender;
		private final int bodyStart;

		private ParsedSenderEnvelope(SenderIdentity sender, int bodyStart) {
			this.sender = sender;
			this.bodyStart = bodyStart;
		}
	}

	private record SessionStatus(String label, int color, String detail) {}

	public enum SessionMemberState {
		JOINED_ACTIVE,
		AWAITING_ACK,
		PROBE_PENDING,
		OFFLINE_CONFIRMED,
		LEFT_SESSION
	}

	public record SessionMemberBadge(String nodeId, String uuid, String name, boolean local, SessionMemberState state, long lastSeenAtMs) {}

	private static final class PeerProfile {
		private final String nodeId;
		private final String uuid;
		private final String name;
		private final String texturesValue;
		private final String texturesSignature;
		private final long profileRev;
		private final long updatedAtMs;

		private PeerProfile(
			String nodeId,
			String uuid,
			String name,
			String texturesValue,
			String texturesSignature,
			long profileRev,
			long updatedAtMs
		) {
			this.nodeId = nodeId != null ? nodeId : "";
			this.uuid = uuid != null ? uuid : "";
			this.name = name != null ? name : "";
			this.texturesValue = texturesValue != null ? texturesValue : "";
			this.texturesSignature = texturesSignature != null ? texturesSignature : "";
			this.profileRev = profileRev;
			this.updatedAtMs = updatedAtMs;
		}
	}

	private static final class IncomingClearRequest {
		private final String requestId;
		private final String requesterNode;
		private final String sessionId;
		private final long atMs;

		private IncomingClearRequest(String requestId, String requesterNode, String sessionId, long atMs) {
			this.requestId = requestId;
			this.requesterNode = requesterNode;
			this.sessionId = sessionId;
			this.atMs = atMs;
		}
	}

	private static final class PendingClearRequest {
		private final String requestId;
		private final String sessionId;
		private final long startedAtMs;
		private final Set<String> expectedPeers = new HashSet<>();
		private final Set<String> ackNodes = new HashSet<>();

		private PendingClearRequest(String requestId, String sessionId, long startedAtMs) {
			this.requestId = requestId;
			this.sessionId = sessionId;
			this.startedAtMs = startedAtMs;
		}
	}

	private static final class SyncItem {
		private final String remoteId;
		private final Waypoint.Type type;
		private final String name;
		private final int x;
		private final int y;
		private final int z;
		private final int color;
		private final String iconId;
		private final boolean hidden;
		private final Waypoint.DisplayMode displayMode;
		private final Waypoint.LabelType labelType;
		private final Waypoint.IconLabelMode iconLabelMode;
		private final String parentGroupRemoteId;
		private final int groupCollapseDistanceCm;
		private final int renderThroughWallsState;
		private final long editedAtMs;
		private final String editorNodeId;
		private final String editorUuid;
		private final String editorName;

		private SyncItem(
			String remoteId,
			Waypoint.Type type,
			String name,
			int x,
			int y,
			int z,
			int color,
			String iconId,
			boolean hidden,
			Waypoint.DisplayMode displayMode,
			Waypoint.LabelType labelType,
			Waypoint.IconLabelMode iconLabelMode,
			String parentGroupRemoteId,
			int groupCollapseDistanceCm,
			int renderThroughWallsState,
			long editedAtMs,
			String editorNodeId,
			String editorUuid,
			String editorName
		) {
			this.remoteId = remoteId;
			this.type = type;
			this.name = name;
			this.x = x;
			this.y = y;
			this.z = z;
			this.color = color;
			this.iconId = iconId;
			this.hidden = hidden;
			this.displayMode = displayMode;
			this.labelType = labelType;
			this.iconLabelMode = iconLabelMode;
			this.parentGroupRemoteId = parentGroupRemoteId;
			this.groupCollapseDistanceCm = groupCollapseDistanceCm;
			this.renderThroughWallsState = renderThroughWallsState;
			this.editedAtMs = editedAtMs;
			this.editorNodeId = editorNodeId;
			this.editorUuid = editorUuid;
			this.editorName = editorName;
		}
	}

	private void logCompatibilityPathHit(String path) {
		logCompatibilityPathHit(path, null);
	}

	private void logCompatibilityPathHit(String path, String detail) {
		long now = System.currentTimeMillis();
		String key = path + "|" + (detail != null ? detail : "");
		long lastAt = compatibilityLogAtMs.getOrDefault(key, 0L);
		if (lastAt > 0L && now - lastAt < COMPAT_LOG_THROTTLE_MS) {
			return;
		}
		compatibilityLogAtMs.put(key, now);
		String suffix = detail != null && !detail.isBlank() ? (" " + detail) : "";
		logEvent("COMPAT_RX path=" + path + suffix);
	}

	private static final class ParsedSnapshot {
		private final List<SyncItem> items;
		private final Map<String, SyncItemPatchPayload> itemPatchesByRemoteId;
		private final Map<String, List<BlockPos>> clumpOffsetsByRemoteId;
		private final Map<String, ClumpDeltaPatch> clumpDeltaByRemoteId;
		private final Map<String, String> parentGroupByRemoteId;
		private final Map<String, Long> removedRemoteIds;
		private final boolean fullSnapshot;
		private final long snapshotAtMs;

		private ParsedSnapshot(
			List<SyncItem> items,
			Map<String, SyncItemPatchPayload> itemPatchesByRemoteId,
			Map<String, List<BlockPos>> clumpOffsetsByRemoteId,
			Map<String, ClumpDeltaPatch> clumpDeltaByRemoteId,
			Map<String, String> parentGroupByRemoteId,
			Map<String, Long> removedRemoteIds,
			boolean fullSnapshot,
			long snapshotAtMs
		) {
			this.items = items;
			this.itemPatchesByRemoteId = itemPatchesByRemoteId;
			this.clumpOffsetsByRemoteId = clumpOffsetsByRemoteId;
			this.clumpDeltaByRemoteId = clumpDeltaByRemoteId;
			this.parentGroupByRemoteId = parentGroupByRemoteId;
			this.removedRemoteIds = removedRemoteIds;
			this.fullSnapshot = fullSnapshot;
			this.snapshotAtMs = snapshotAtMs;
		}
	}

	private static final class SyncItemPatchPayload {
		private int mask;
		private String name;
		private Integer color;
		private String iconId;
		private Boolean hidden;
		private Integer displayModeOrdinal;
		private Integer labelTypeOrdinal;
		private Integer iconLabelModeOrdinal;
		private Integer groupCollapseDistanceCm;
		private Integer renderThroughWallsState;
		private String parentGroupRemoteId;

		private boolean isEmpty() {
			return mask == 0;
		}
	}

	private static final class ClumpDeltaPayload {
		private final String addOffsets;
		private final String removeOffsets;
		private final String beforeSignature;
		private final String afterSignature;

		private ClumpDeltaPayload(String addOffsets, String removeOffsets) {
			this(addOffsets, removeOffsets, SAFE_EMPTY, SAFE_EMPTY);
		}

		private ClumpDeltaPayload(String addOffsets, String removeOffsets, String beforeSignature, String afterSignature) {
			this.addOffsets = (addOffsets == null || addOffsets.isBlank()) ? SAFE_EMPTY : addOffsets;
			this.removeOffsets = (removeOffsets == null || removeOffsets.isBlank()) ? SAFE_EMPTY : removeOffsets;
			this.beforeSignature = (beforeSignature == null || beforeSignature.isBlank()) ? SAFE_EMPTY : beforeSignature;
			this.afterSignature = (afterSignature == null || afterSignature.isBlank()) ? SAFE_EMPTY : afterSignature;
		}

		private boolean isEmpty() {
			return SAFE_EMPTY.equals(addOffsets) && SAFE_EMPTY.equals(removeOffsets);
		}
	}

	private static final class ClumpDeltaPatch {
		private final List<BlockPos> addOffsets;
		private final List<BlockPos> removeOffsets;
		private final String beforeSignature;
		private final String afterSignature;

		private ClumpDeltaPatch(List<BlockPos> addOffsets, List<BlockPos> removeOffsets) {
			this(addOffsets, removeOffsets, SAFE_EMPTY, SAFE_EMPTY);
		}

		private ClumpDeltaPatch(List<BlockPos> addOffsets, List<BlockPos> removeOffsets, String beforeSignature, String afterSignature) {
			this.addOffsets = addOffsets != null ? addOffsets : List.of();
			this.removeOffsets = removeOffsets != null ? removeOffsets : List.of();
			this.beforeSignature = (beforeSignature == null || beforeSignature.isBlank()) ? SAFE_EMPTY : beforeSignature;
			this.afterSignature = (afterSignature == null || afterSignature.isBlank()) ? SAFE_EMPTY : afterSignature;
		}
	}

	private static final class CompactAckEntry {
		private final int actorCode;
		private final int lane;
		private final long baseSeq;
		private final int bitmap;

		private CompactAckEntry(int actorCode, int lane, long baseSeq, int bitmap) {
			this.actorCode = Math.max(0, actorCode);
			this.lane = lane;
			this.baseSeq = Math.max(0L, baseSeq);
			this.bitmap = bitmap;
		}
	}

	private static final class CompactParsedFrame {
		private final char typeToken;
		private final long session;
		private final int lane;
		private final long seq;
		private final int actorCode;
		private final String body;
		private final List<CompactAckEntry> ackEntries;
		private final int consumedChars;

		private CompactParsedFrame(
			char typeToken,
			long session,
			int lane,
			long seq,
			int actorCode,
			String body,
			List<CompactAckEntry> ackEntries,
			int consumedChars
		) {
			this.typeToken = typeToken;
			this.session = Math.max(0L, session);
			this.lane = lane;
			this.seq = Math.max(0L, seq);
			this.actorCode = Math.max(0, actorCode);
			this.body = body != null ? body : "";
			this.ackEntries = ackEntries != null ? ackEntries : List.of();
			this.consumedChars = Math.max(0, consumedChars);
		}
	}

	private static final class CompactLaneRxState {
		private long nextSeq = 1L;
		private final Map<Long, CompactParsedFrame> buffered = new HashMap<>();
		private boolean ackDirty;
		private long gapExpectedSeq;
		private long gapSinceMs;
	}

	private static final class CompactTxFrameState {
		private final int lane;
		private final long seq;
		private final int actorCode;
		private final String payload;
		private final Set<String> expectedPeerNodes = new HashSet<>();
		private final Set<String> ackPeerNodes = new HashSet<>();
		private final Set<String> remoteIds = new HashSet<>();
		private long lastSentAtMs;
		private int sendAttempts;

		private CompactTxFrameState(int lane, long seq, int actorCode, String payload) {
			this.lane = lane;
			this.seq = seq;
			this.actorCode = actorCode;
			this.payload = payload != null ? payload : "";
			this.lastSentAtMs = -1L;
		}
	}

	private static final long WAYPOINT_SENDING_BADGE_MIN_MS = 1_500L;
	private static final long WAYPOINT_SENT_BADGE_TOTAL_MS = 1_800L;
	private static final long WAYPOINT_SENT_BADGE_FADE_MS = 900L;

	public record WaypointSendVisual(String label, int color, float alpha) {}

	private static final class WaypointSendMarker {
		private boolean sent;
		private long untilMs;

		private WaypointSendMarker(boolean sent, long untilMs) {
			this.sent = sent;
			this.untilMs = untilMs;
		}
	}

	private static final class CharVarReader {
		private final String raw;
		private int pos;

		private CharVarReader(String raw, int pos) {
			this.raw = raw != null ? raw : "";
			this.pos = Math.max(0, pos);
		}

		private boolean hasRemaining() {
			return pos < raw.length();
		}

		private int remaining() {
			return Math.max(0, raw.length() - pos);
		}

		private int position() {
			return pos;
		}

		private char readChar() {
			if (pos >= raw.length()) {
				return '\0';
			}
			return raw.charAt(pos++);
		}

		private String readFixed(int len) {
			if (len < 0 || pos + len > raw.length()) {
				return "";
			}
			String out = raw.substring(pos, pos + len);
			pos += len;
			return out;
		}
	}

	private static final class LocalSyncState {
		private final SyncItem item;
		private final String clumpOffsets;
		private final String digest;

		private LocalSyncState(SyncItem item, String clumpOffsets, String digest) {
			this.item = item;
			this.clumpOffsets = clumpOffsets;
			this.digest = digest;
		}
	}

	private final Map<String, Long> peerLastSeenMs = new HashMap<>();
	private final Map<String, Long> peerProbeSentAtMs = new HashMap<>();
	private final Map<String, Long> peerProbeReplyAtMs = new HashMap<>();
	private final Map<String, Long> peerAckProblemUntilMs = new HashMap<>();
	private final Map<String, Long> peerAckProblemSinceMs = new HashMap<>();
	private final Map<String, Long> compatibilityLogAtMs = new HashMap<>();
	private final Map<String, IncomingSyncAssembly> incomingSyncByKey = new HashMap<>();
	private final Map<String, IncomingSyncAssembly> incomingCompactSyncByKey = new HashMap<>();
	private final Map<String, IncomingProfileAssembly> incomingProfileByKey = new HashMap<>();
	private final Map<String, Long> lastAppliedSyncSeqByNode = new HashMap<>();
	private final Map<String, Long> handledClearCommitIds = new HashMap<>();
	private final Map<String, IncomingClearRequest> incomingClearById = new HashMap<>();
	private final Map<String, String> peerNamesByNode = new HashMap<>();
	private final Map<String, String> peerNamesByNodePrefix = new HashMap<>();
	private final Map<String, String> peerDisplayHintsByNode = new HashMap<>();
	private final Map<String, String> peerDisplayHintsByNodePrefix = new HashMap<>();
	private final Map<String, String> peerUuidsByNode = new HashMap<>();
	private final Map<String, String> peerUuidsByNodePrefix = new HashMap<>();
	private final Map<String, PeerProfile> peerProfileByNode = new HashMap<>();
	private final Map<String, PeerProfile> peerProfileByUuid = new HashMap<>();
	private final Map<String, String> sessionPeerNodeByCanonical = new HashMap<>();
	private final Set<String> mojangSkinFetchInFlight = new HashSet<>();
	private final Map<String, Long> mojangSkinFetchCooldownUntilMs = new HashMap<>();
	private final Map<String, Long> recentSyncRequests = new HashMap<>();
	private final Map<String, PendingCompactSyncResponse> pendingCompactSyncResponses = new HashMap<>();
	private final Map<Long, Integer> syncAuthoritativeResponderByRequest = new HashMap<>();
	private final Map<String, Long> recentWelcomeSyncByPeer = new HashMap<>();
	private final Map<String, String> pendingWelcomeSyncReasonByPeer = new HashMap<>();
	private final List<String> outgoingChunks = new ArrayList<>();
	private final ArrayDeque<String> controlPayloadQueueP0 = new ArrayDeque<>();
	private final ArrayDeque<String> controlPayloadQueueP1 = new ArrayDeque<>();
	private final ArrayDeque<String> controlPayloadQueueP2 = new ArrayDeque<>();
	private final Set<Integer> sessionJoinAnnouncedActors = new HashSet<>();
	private final Set<String> sessionJoinAnnouncedNodes = new HashSet<>();
	private final ArrayDeque<String> recentEvents = new ArrayDeque<>();
	private final ArrayDeque<String> rawInboundLines = new ArrayDeque<>();
	private final Map<String, LocalSyncState> lastSentStateByRemoteId = new HashMap<>();
	private final Map<String, LocalSyncState> pendingSentStateByRemoteId = new HashMap<>();
	private final Set<String> pendingSentPeerNodes = new HashSet<>();
	private final Map<String, Map<String, LocalSyncState>> acknowledgedStateByPeerCanonical = new HashMap<>();
	private final Map<String, Long> remoteAckProblemUntilMs = new HashMap<>();
	private final Map<String, WaypointSendMarker> sendingRemoteIdsUntilMs = new HashMap<>();
	private final LinkedHashMap<String, Long> deletedRemoteTombstones = new LinkedHashMap<>();
	private final Map<Integer, SenderIdentity> compactActorByCode = new HashMap<>();
	private final Map<String, Integer> compactActorCodeByUuid = new HashMap<>();
	private final Map<Integer, Long> compactActorRequestCooldownMs = new HashMap<>();
	private final Map<Integer, Long> compactNextSeqByLane = new HashMap<>();
	private final Map<Integer, LinkedHashMap<Long, CompactTxFrameState>> compactPendingTxByLane = new HashMap<>();
	private final Map<String, Set<String>> trackedRemoteIdsByCompactKey = new HashMap<>();
	// RX ordering/ACK state is tracked per (lane, actorCode) to avoid seq collisions across peers.
	private final Map<Integer, Map<Integer, CompactLaneRxState>> compactRxByLaneByActor = new HashMap<>();
	private final ArrayDeque<CompactAckEntry> pendingCompactAcks = new ArrayDeque<>();
	private final Set<String> compactDedupeKeys = new HashSet<>();

	private PendingClearRequest pendingClear;
	private String localNodeId = "";
	private String localSessionTag = "";
	private String activeSessionId = "";
	private boolean sessionAutoMode;
	private long nextSeq = 1L;
	private long lastPingAtMs;
	private long lastProfileBroadcastAtMs;
	private long lastActorRequestResponseAtMs;
	private long lastSyncSentAtMs;
	private long lastChunkSentAtMs;
	private long localHashLast;
	private long localHashChangedAtMs;
	private long lastFullSyncAtMs;
	private int outgoingIndex;
	private boolean applyingRemote;
	private boolean fullSyncPending;
	private String lastSkipReason = "";
	private long txPingCount;
	private long txChunkCount;
	private long txSyncQueuedCount;
	private long rxPingCount;
	private long rxSyncChunkCount;
	private long rxClearReqCount;
	private long rxClearAckCount;
	private long rxClearCommitCount;
	private long lastTxAtMs;
	private long lastRxAtMs;
	private long lastAnyChatSentAtMs;
	private long lastUserChatAtMs;
	private long clearGuardUntilMs;
	private int progressTotalChunks;
	private int progressSentChunks;
	private boolean progressActive;
	private long lastProgressHudAtMs;
	private long lastAutoResyncRequestAtMs;
	private boolean disabledCleanupDone;
	private String progressContext = "Syncing";
	private long rxProgressShownUntilMs;
	private boolean rxProgressDone;
	private int rxProgressSeenChunks;
	private int rxProgressTotalChunks;
	private String rxProgressContext = "Receiving";
	private int controlProgressTotalChunks;
	private int controlProgressSentChunks;
	private boolean controlProgressActive;
	private String controlProgressContext = "Applying updates";
	private String lastTxPayloadPreview = "";
	private String lastRxPayloadPreview = "";
	private long lastStartPromptAtMs;
	private boolean startPromptHiddenForSession;
	private boolean forceNextStartPrompt;
	private long joinSummaryCollectUntilMs;
	private boolean joinSummaryActive;
	private long lastManualInviteAtMs;
	private boolean pendingStopRequested;
	private String pendingStopPayload = "";
	private boolean pendingStopLeaveSignal;
	private int pendingStopAttempts;
	private long pendingStopStartedAtMs;
	private final LinkedHashSet<String> joinSummaryNames = new LinkedHashSet<>();
	private boolean pendingSessionStartValidation;
	private long pendingSessionStartAtMs;
	private long pendingSessionStartUntilMs;
	private String pendingClearCommitPayload = "";
	private long pendingClearCommitUntilMs;
	private int pendingClearCommitAttempts;
	private boolean deferredFullSyncAfterSend;
	private String deferredFullSyncContext = "Syncing";
	private long vipFastBurstWindowStartMs;
	private int vipFastBurstSentCount;
	private long vipFastBurstGuardUntilMs;
	private long vipFastReconnectGuardUntilMs;
	private long vipFastSafetyPenaltyUntilMs;
	private long lastDisconnectAtMs;
	private boolean launchResetDone;
	private boolean pendingAutoResyncFromStaleChunks;
	private boolean loadingPeerProfilesFromDisk;
	private String outgoingFrameType = "";
	private long outgoingQueueStartedAtMs;
	private long strictWireModeUntilMs;
	private long localMutationGuardUntilMs;
	private long expectResyncRepliesUntilMs;
	private long lastDeferredFullSnapshotAtMs;
	private long activeCompactSyncRequestId;
	private long activeCompactSyncRequestStartedAtMs;
	private long activeCompactSyncLastProgressAtMs;
	private int activeCompactSyncRetryCount;
	private long nextSyntheticCompactSyncRequestId = 1L;
	private int activeSyncRechunkAttempts;
	private boolean activeCompactSyncHasFullResponse;
	private long lastManualSyncRequestId;
	private long lastManualSyncRequestStartedAtMs;
	private int activeCompactSyncResponderActorCode;
	private long activeCompactSyncFirstFullAtMs;
	private int activeCompactSyncExpectedPeerCount;
	private String activeCompactSyncExpectedPeerSummary = "";
	private final LinkedHashSet<Integer> activeCompactSyncResponderActorCodes = new LinkedHashSet<>();
	private long lastMissingActorScanAtMs;
	private long lastCompletedCompactSyncRequestId;
	private long lastCompletedCompactSyncAtMs;
	private long reconnectRxFastForwardUntilMs;
	private String lastPayloadBase = "";
	private long lastPayloadBaseAtMs;
	private int duplicatePayloadNonce;
	private int localActorCode = 1;
	private long nonCooldownJitterMs = CHAT_COOLDOWN_NON_JITTER_MIN_MS;
	private long nonWireSaltCounter;
	private int nonConsecutiveRejects;
	private long nonRetryBackoffUntilMs;
	private int lastSentCompactLane = -1;
	private long lastSentCompactSeq = -1L;
	private long nonSimilarityWarningUntilMs;
	private long nonSimilarityWarnings;
	private long nextSendAtMs;
	private final long[] laneNextSendAtMs = new long[] { 0L, 0L, 0L };
	private long lastSendAttemptAtMs;
	private long lastAcceptedSendAtMs;
	private long lastCompactAckOnlySentAtMs;
	private boolean pendingAcceptance;
	private long pendingAcceptanceUntilMs;
	private int pendingAcceptanceLane = -1;
	private long pendingAcceptanceSeq = -1L;
	private String lastSendFailureReason = "";
	private String lastRejectReason = "";
	private long lastRejectAtMs;
	private long resendSuspendUntilMs;
	private String activeSessionServerKey = "";
	private String activeSessionServerLabel = "";
	private long lastResendExhaustedNoticeAtMs;
	private boolean vipFastDisabledForSession;
	private long vipFastDisabledAtMs;
	private boolean forceSnapshotFallbackOnce;
	private final ArrayDeque<Long> vipFastWindowSendAtMs = new ArrayDeque<>();
	private final ArrayDeque<Integer> vipFastWindowChars = new ArrayDeque<>();
	private int lastSentSyncChunkIndex = -1;
	private int syncChunkRejectStreak;
	private long lastSyncChunkRejectAtMs;
	private long strictWireRebuildNonce;

	private record PendingParentMove(SenderIdentity sender, String desiredParentRemoteId, long receivedAtMs) {}
	private final Map<String, PendingParentMove> pendingParentMovesByRemoteId = new HashMap<>();
	private final ArrayDeque<String> doctorEvents = new ArrayDeque<>();
	private DurableCatchupCache durableCatchupCache;
	private boolean durableCatchupCacheDirty;
	private long lastDurableCatchupCacheHash;
	private long lastDurableCatchupCacheSaveAtMs;
	private long autoLateJoinCatchupRequestedAtMs;
	private long autoLateJoinCatchupSatisfiedAtMs;
	private Path activeSessionLogFile;
	private long lastSessionLogSnapshotAtMs;
	private final long[] laneSentCount = new long[] { 0L, 0L, 0L };
	private final long[] laneAppliedCount = new long[] { 0L, 0L, 0L };
	private final long[] laneResendCount = new long[] { 0L, 0L, 0L };
	private final long[] laneLastSentSeq = new long[] { 0L, 0L, 0L };
	private final long[] laneLastAppliedSeq = new long[] { 0L, 0L, 0L };

	public void onWorldJoin(Minecraft mc) {
		// Client-session scoped: keep Party Link state/data across world reconnects.
		// IMPORTANT: do not reset lane sequencing / in-flight resend buffers here. Prism/Hoplite lobby
		// switches and kick/rejoin cycles trigger world reconnects, and resetting transport state
		// would permanently stall (receiver waits on missing seq 1..N, sender reuses old seqs).
		if (localNodeId == null || localNodeId.isBlank()) {
			localSessionTag = Long.toString(System.currentTimeMillis() % 1_000_000L);
			if (localSessionTag.length() > 6) {
				localSessionTag = localSessionTag.substring(localSessionTag.length() - 6);
			}
			localNodeId = resolveLocalNodeId(mc) + localSessionTag;
		}
		if (hasActiveSession() && shouldStopSessionForNewContext(mc)) {
			String reason = isSingleplayerContext(mc)
				? "Party Link stopped. Singleplayer is not supported."
				: "Party Link stopped after joining a different server.";
			String from = activeSessionServerLabel != null && !activeSessionServerLabel.isBlank() ? activeSessionServerLabel : activeSessionServerKey;
			String to = resolveSessionServerLabel(mc);
			logEvent("Session stopped on context change from=" + from + " to=" + to);
			resetSessionState(false, false);
			detachPartyLinkLocalDataNow();
			forceNextStartPrompt = true;
			lastStartPromptAtMs = 0L;
			notifyClientAlways(reason);
		}
		if (hasActiveSession()) {
			String currentServerKey = resolveSessionServerKey(mc);
			if (currentServerKey != null && !currentServerKey.isBlank()) {
				activeSessionServerKey = currentServerKey;
			}
			String currentServerLabel = resolveSessionServerLabel(mc);
			if (currentServerLabel != null && !currentServerLabel.isBlank()) {
				activeSessionServerLabel = currentServerLabel;
			}
		}
		sessionAutoMode = configuredAutoMode();
		// Clear only connection-scoped partial assemblies; keep transport sequencing and resend buffers.
		incomingSyncByKey.clear();
		incomingCompactSyncByKey.clear();
		syncAuthoritativeResponderByRequest.clear();
		pendingCompactSyncResponses.clear();
		activeCompactSyncRequestId = 0L;
		activeCompactSyncRequestStartedAtMs = 0L;
		activeCompactSyncLastProgressAtMs = 0L;
		activeCompactSyncRetryCount = 0;
		activeCompactSyncHasFullResponse = false;
		lastManualSyncRequestId = 0L;
		lastManualSyncRequestStartedAtMs = 0L;
		activeCompactSyncResponderActorCode = 0;
		activeCompactSyncFirstFullAtMs = 0L;
		activeCompactSyncExpectedPeerCount = 0;
		activeCompactSyncExpectedPeerSummary = "";
		activeCompactSyncResponderActorCodes.clear();
		lastMissingActorScanAtMs = 0L;
		lastCompletedCompactSyncRequestId = 0L;
		lastCompletedCompactSyncAtMs = 0L;
		incomingProfileByKey.clear();
		sessionJoinAnnouncedActors.clear();
		sessionJoinAnnouncedNodes.clear();
		clearRxLaneBuffersForReconnect();
		outgoingChunks.clear();
		outgoingIndex = 0;
		outgoingFrameType = "";
		outgoingQueueStartedAtMs = 0L;
		lastSentSyncChunkIndex = -1;
		syncChunkRejectStreak = 0;
		lastSyncChunkRejectAtMs = 0L;
		strictWireRebuildNonce = 0L;
		progressTotalChunks = 0;
		progressSentChunks = 0;
		progressActive = false;
		clearControlProgress();
		rxProgressShownUntilMs = 0L;
		rxProgressDone = false;
		rxProgressSeenChunks = 0;
		rxProgressTotalChunks = 0;
		rxProgressContext = "Receiving";
		pendingClearCommitPayload = "";
		pendingClearCommitUntilMs = 0L;
		pendingClearCommitAttempts = 0;
		// Reset any pending "acceptance" heuristic across reconnect; treat the last attempt as unknown.
		pendingAcceptance = false;
		pendingAcceptanceUntilMs = 0L;
		pendingAcceptanceLane = -1;
		pendingAcceptanceSeq = -1L;
		long now = System.currentTimeMillis();
		nextSendAtMs = Math.max(nextSendAtMs, now + requiredChatCooldownMs());
		lastCompactAckOnlySentAtMs = 0L;
		reconnectRxFastForwardUntilMs = Math.max(reconnectRxFastForwardUntilMs, now + RX_FAST_FORWARD_AFTER_RECONNECT_MS);
		localActorCode = resolveLocalActorCode(mc);
		loadPeerProfilesFromDisk(mc);
		loadDurableCatchupCacheFromDisk(mc);
		rememberCompactActor(localActorCode, resolveLocalUuid(mc), resolveLocalName(mc), localNodeId);
		if (hasActiveSession()
			&& mc != null
			&& mc.player != null
			&& mc.level != null
			&& !isSingleplayerContext(mc)
			&& isPartyLinkSendEnabled()
			&& isPartyLinkDimensionAllowed(mc)) {
			for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
				if (laneMap == null || laneMap.isEmpty()) {
					continue;
				}
				for (CompactTxFrameState state : laneMap.values()) {
					if (state != null) {
						state.lastSentAtMs = 0L;
					}
				}
			}
			queueProfileBroadcast(mc, "rejoin", true);
			sendOrQueueControlPayload(mc, buildPayload(
				TYPE_SESS,
				localNodeId,
				activeSessionId,
				encodeModeToken(sessionAutoMode),
				encodeSafeString(resolveLocalName(mc))
			), true);
			sendOrQueueControlPayload(mc, buildPayload(
				TYPE_PING,
				localNodeId,
				activeSessionId,
				Long.toString(now),
				encodeModeToken(sessionAutoMode),
				encodeSafeString(resolveLocalUuid(mc)),
				encodeSafeString(resolveLocalName(mc)),
				"1"
			), true);
		}
		// Keep fast-send safety across reconnects to avoid kick loops after rapid rejoin.
		if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.VIP_FAST) {
			vipFastReconnectGuardUntilMs = Math.max(vipFastReconnectGuardUntilMs, now + VIP_FAST_RECONNECT_GUARD_MS);
		}
		if (!isPartyLinkEnabled()) {
			detachPartyLinkLocalDataNow();
			disabledCleanupDone = true;
		} else {
			disabledCleanupDone = false;
		}
		lastSessionLogSnapshotAtMs = now;
		logEvent("Join: node=" + localNodeId + " session=" + (hasActiveSession() ? activeSessionId : "none"));
	}

	public void onWaypointsLoadedAfterJoin(Minecraft mc) {
		if (launchResetDone) {
			return;
		}
		launchResetDone = true;
		boolean navReset = resetNavigationIfPartyLinkFocused();
		resetSessionState(false, false);
		detachPartyLinkLocalDataNow();
		disabledCleanupDone = !isPartyLinkEnabled();
		localHashLast = computeLocalSyncHash();
		localHashChangedAtMs = 0L;
		logEvent("Launch reset: stopped session and detached Party Link data/folder" + (navReset ? " (nav->root)" : ""));
	}

	private static final class WaypointEditorState {
		private final String node;
		private final String uuid;
		private final String name;
		private final long editedAtMs;
		private final String changeSummary;

		private WaypointEditorState(String node, String uuid, String name, long editedAtMs, String changeSummary) {
			this.node = node;
			this.uuid = uuid;
			this.name = name;
			this.editedAtMs = editedAtMs;
			this.changeSummary = changeSummary;
		}

		private boolean hasEditorIdentity() {
			return (node != null && !node.isBlank()) || (uuid != null && !uuid.isBlank()) || (name != null && !name.isBlank()) || editedAtMs > 0L;
		}
	}

	private static final class PeerCatchupPayload {
		private final String snapshot;
		private final boolean fullSnapshot;
		private final int itemCount;
		private final int removedCount;

		private PeerCatchupPayload(String snapshot, boolean fullSnapshot, int itemCount, int removedCount) {
			this.snapshot = snapshot != null ? snapshot : "";
			this.fullSnapshot = fullSnapshot;
			this.itemCount = Math.max(0, itemCount);
			this.removedCount = Math.max(0, removedCount);
		}
	}

	private static final class DurableCatchupCache {
		private final String sessionId;
		private final String serverKey;
		private final String worldId;
		private final String snapshot;
		private final long updatedAtMs;
		private final int itemCount;
		private final int removedCount;
		private final long localHash;

		private DurableCatchupCache(
			String sessionId,
			String serverKey,
			String worldId,
			String snapshot,
			long updatedAtMs,
			int itemCount,
			int removedCount,
			long localHash
		) {
			this.sessionId = sessionId != null ? sessionId : "";
			this.serverKey = serverKey != null ? serverKey : "";
			this.worldId = worldId != null ? worldId : "";
			this.snapshot = snapshot != null ? snapshot : "";
			this.updatedAtMs = Math.max(0L, updatedAtMs);
			this.itemCount = Math.max(0, itemCount);
			this.removedCount = Math.max(0, removedCount);
			this.localHash = localHash;
		}
	}

	public void onWorldDisconnect() {
		// Transport is client-session scoped. World disconnects happen on Hoplite lobby switches and kick/rejoin.
		// Do NOT clear lane sequencing, resend buffers, actor registry, or peer maps here, otherwise the session
		// will permanently stall (receiver waits on missing seq 1..N).
		// Only clear partial/chunk assemblies that cannot survive a disconnect cleanly.
		incomingSyncByKey.clear();
		incomingCompactSyncByKey.clear();
		syncAuthoritativeResponderByRequest.clear();
		pendingCompactSyncResponses.clear();
		activeCompactSyncRequestId = 0L;
		activeCompactSyncRequestStartedAtMs = 0L;
		activeCompactSyncLastProgressAtMs = 0L;
		activeCompactSyncRetryCount = 0;
		activeCompactSyncHasFullResponse = false;
		lastManualSyncRequestId = 0L;
		lastManualSyncRequestStartedAtMs = 0L;
		activeCompactSyncResponderActorCode = 0;
		activeCompactSyncFirstFullAtMs = 0L;
		activeCompactSyncExpectedPeerCount = 0;
		activeCompactSyncExpectedPeerSummary = "";
		activeCompactSyncResponderActorCodes.clear();
		lastMissingActorScanAtMs = 0L;
		lastCompletedCompactSyncRequestId = 0L;
		lastCompletedCompactSyncAtMs = 0L;
		incomingProfileByKey.clear();
		sessionJoinAnnouncedActors.clear();
		sessionJoinAnnouncedNodes.clear();
		clearRxLaneBuffersForReconnect();
		recentSyncRequests.clear();
		outgoingChunks.clear();
		outgoingIndex = 0;
		outgoingFrameType = "";
		outgoingQueueStartedAtMs = 0L;
		lastSentSyncChunkIndex = -1;
		syncChunkRejectStreak = 0;
		lastSyncChunkRejectAtMs = 0L;
		strictWireRebuildNonce = 0L;
		progressTotalChunks = 0;
		progressSentChunks = 0;
		progressActive = false;
		clearControlProgress();
		rxProgressShownUntilMs = 0L;
		rxProgressDone = false;
		rxProgressSeenChunks = 0;
		rxProgressTotalChunks = 0;
		rxProgressContext = "Receiving";
		pendingClearCommitPayload = "";
		pendingClearCommitUntilMs = 0L;
		pendingClearCommitAttempts = 0;
		pendingAcceptance = false;
		pendingAcceptanceUntilMs = 0L;
		pendingAcceptanceLane = -1;
		pendingAcceptanceSeq = -1L;
		logEvent("Disconnect: transport offline");
		outgoingIndex = 0;
		outgoingFrameType = "";
		outgoingQueueStartedAtMs = 0L;
		expectResyncRepliesUntilMs = 0L;
		lastProgressHudAtMs = 0L;
		pendingClear = null;
		lastFullSyncAtMs = 0L;
		fullSyncPending = false;
		pendingAutoResyncFromStaleChunks = false;
		deferredFullSyncAfterSend = false;
		deferredFullSyncContext = "Syncing";
		nonSimilarityWarningUntilMs = 0L;
		nonSimilarityWarnings = 0L;
		nonConsecutiveRejects = 0;
		lastRejectReason = "";
		lastRejectAtMs = 0L;
		long now = System.currentTimeMillis();
		resendSuspendUntilMs = Math.max(resendSuspendUntilMs, now + CHAT_COOLDOWN_NON_MS);
		nextSendAtMs = Math.max(nextSendAtMs, now + requiredChatCooldownMs());
		reconnectRxFastForwardUntilMs = Math.max(reconnectRxFastForwardUntilMs, now + RX_FAST_FORWARD_AFTER_RECONNECT_MS);
		lastDisconnectAtMs = now;
		localMutationGuardUntilMs = Math.max(localMutationGuardUntilMs, now + LOCAL_MUTATION_GUARD_MS);
		// Preserve/extend burst guard across disconnect so reconnect does not instantly burst again.
		if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.VIP_FAST) {
			vipFastBurstGuardUntilMs = Math.max(vipFastBurstGuardUntilMs, now + VIP_FAST_DISCONNECT_BURST_BLOCK_MS);
			vipFastReconnectGuardUntilMs = Math.max(vipFastReconnectGuardUntilMs, now + VIP_FAST_RECONNECT_GUARD_MS);
			if (lastTxAtMs > 0L && now - lastTxAtMs < 15_000L) {
				vipFastSafetyPenaltyUntilMs = Math.max(vipFastSafetyPenaltyUntilMs, now + VIP_FAST_SAFETY_PENALTY_MS);
				logEvent("VIP_FAST safety penalty armed for " + VIP_FAST_SAFETY_PENALTY_MS + "ms after disconnect.");
			}
		}
		disabledCleanupDone = false;
	}

	public boolean isPartyLinkFolder(Waypoint waypoint) {
		if (waypoint == null || waypoint.getType() != Waypoint.Type.FOLDER) {
			return false;
		}
		String iconId = waypoint.getIconId();
		return PARTY_FOLDER_ICON_ID.equals(iconId) || PARTY_FOLDER_ICON_ID_LEGACY.equals(iconId);
	}

	public boolean isPartyLinkManaged(Waypoint waypoint) {
		return waypoint != null && waypoint.getId() != null && waypoint.getId().startsWith(MANAGED_ID_PREFIX);
	}

	public boolean isPartyLinkManagedId(String waypointId) {
		return waypointId != null && waypointId.startsWith(MANAGED_ID_PREFIX);
	}

	public boolean isPartyLinkEnabled() {
		WwConfig cfg = wWaypointsClient.getConfig();
		return cfg != null && cfg.hopliteEnabled && cfg.partyLinkEnabled;
	}

	public boolean isPartyLinkSendEnabled() {
		WwConfig cfg = wWaypointsClient.getConfig();
		return cfg != null && cfg.partyLinkSendEnabled;
	}

	public boolean isPartyLinkReceiveEnabled() {
		return isPartyLinkEnabled();
	}

	public boolean isPartyLinkRankVip() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return false;
		}
		WwConfig.PartyLinkCooldownMode mode = cfg.partyLinkCooldownMode != null
			? cfg.partyLinkCooldownMode
			: (cfg.partyLinkRankVip ? WwConfig.PartyLinkCooldownMode.VIP : WwConfig.PartyLinkCooldownMode.NON);
		if (mode == WwConfig.PartyLinkCooldownMode.VIP_FAST && vipFastDisabledForSession) {
			mode = WwConfig.PartyLinkCooldownMode.VIP;
		}
		return mode == WwConfig.PartyLinkCooldownMode.VIP || mode == WwConfig.PartyLinkCooldownMode.VIP_FAST;
	}

	/**
	 * Party Link state must survive Hoplite lobby/dimension swaps (Waypoints are stored per-dimension, but Party Link
	 * scope is conceptually global for the session). We preserve/overlay the Party Link folder + its members across
	 * {@link com.wwaypoints.wWaypointsClient}'s dimension manager swaps so switching to Nether/End can't "look like"
	 * a delete-all and wipe peers.
	 */
	public static final class PartyLinkDimensionOverlay {
		public final String partyFolderId;
		public final List<Waypoint> waypoints;
		public final Map<String, TrapData> trapsById;
		public final Map<String, ClumpData> clumpsById;
		public final Map<String, GroupData> groupsById;
		public final Map<String, FolderData> foldersById;

		private PartyLinkDimensionOverlay(
			String partyFolderId,
			List<Waypoint> waypoints,
			Map<String, TrapData> trapsById,
			Map<String, ClumpData> clumpsById,
			Map<String, GroupData> groupsById,
			Map<String, FolderData> foldersById
		) {
			this.partyFolderId = partyFolderId != null ? partyFolderId : "";
			this.waypoints = waypoints != null ? waypoints : List.of();
			this.trapsById = trapsById != null ? trapsById : Map.of();
			this.clumpsById = clumpsById != null ? clumpsById : Map.of();
			this.groupsById = groupsById != null ? groupsById : Map.of();
			this.foldersById = foldersById != null ? foldersById : Map.of();
		}

		public boolean isEmpty() {
			return waypoints.isEmpty() && trapsById.isEmpty() && clumpsById.isEmpty() && groupsById.isEmpty() && foldersById.isEmpty();
		}
	}

	public PartyLinkDimensionOverlay captureOverlayForDimensionSwap(WaypointManager mgr) {
		if (mgr == null) {
			return null;
		}
		Waypoint partyFolder = findPartyFolder(mgr);
		String folderId = partyFolder != null ? partyFolder.getId() : null;

		Set<String> ids = new HashSet<>();
		if (folderId != null && !folderId.isBlank()) {
			ids.add(folderId);
			FolderData folderData = mgr.getFolderData(folderId);
			if (folderData != null) {
				for (String memberId : folderData.getMemberIds()) {
					if (memberId == null || memberId.isBlank()) {
						continue;
					}
					ids.add(memberId);
					Waypoint member = mgr.getById(memberId);
					if (member != null && member.getType() == Waypoint.Type.GROUP) {
						GroupData groupData = mgr.getGroupData(memberId);
						if (groupData != null) {
							for (String groupMemberId : groupData.getMemberIds()) {
								if (groupMemberId != null && !groupMemberId.isBlank()) {
									ids.add(groupMemberId);
								}
							}
						}
					}
				}
			}
		}
		for (Waypoint wp : mgr.getWaypoints()) {
			if (wp != null && wp.getId() != null && isPartyLinkManaged(wp)) {
				ids.add(wp.getId());
			}
		}
		if (ids.isEmpty()) {
			return null;
		}

		// One more pass: if any groups are in scope, include their members.
		boolean grew = true;
		while (grew) {
			grew = false;
			List<String> snapshot = new ArrayList<>(ids);
			for (String id : snapshot) {
				if (id == null || id.isBlank()) {
					continue;
				}
				Waypoint wp = mgr.getById(id);
				if (wp == null || wp.getType() != Waypoint.Type.GROUP) {
					continue;
				}
				GroupData data = mgr.getGroupData(id);
				if (data == null) {
					continue;
				}
				for (String memberId : data.getMemberIds()) {
					if (memberId != null && !memberId.isBlank() && ids.add(memberId)) {
						grew = true;
					}
				}
			}
		}

		List<Waypoint> overlayWaypoints = new ArrayList<>();
		for (Waypoint wp : mgr.getInternal()) {
			if (wp != null && wp.getId() != null && ids.contains(wp.getId())) {
				overlayWaypoints.add(wp);
			}
		}

		Map<String, TrapData> traps = new HashMap<>();
		for (Map.Entry<String, TrapData> e : mgr.getTrapsByIdInternal().entrySet()) {
			if (e != null && e.getKey() != null && ids.contains(e.getKey()) && e.getValue() != null) {
				traps.put(e.getKey(), e.getValue());
			}
		}
		Map<String, ClumpData> clumps = new HashMap<>();
		for (Map.Entry<String, ClumpData> e : mgr.getClumpsByIdInternal().entrySet()) {
			if (e != null && e.getKey() != null && ids.contains(e.getKey()) && e.getValue() != null) {
				clumps.put(e.getKey(), e.getValue());
			}
		}
		Map<String, GroupData> groups = new HashMap<>();
		for (Map.Entry<String, GroupData> e : mgr.getGroupsByIdInternal().entrySet()) {
			if (e != null && e.getKey() != null && ids.contains(e.getKey()) && e.getValue() != null) {
				groups.put(e.getKey(), e.getValue());
			}
		}
		Map<String, FolderData> folders = new HashMap<>();
		for (Map.Entry<String, FolderData> e : mgr.getFoldersByIdInternal().entrySet()) {
			if (e != null && e.getKey() != null && ids.contains(e.getKey()) && e.getValue() != null) {
				folders.put(e.getKey(), e.getValue());
			}
		}

		return new PartyLinkDimensionOverlay(folderId, overlayWaypoints, traps, clumps, groups, folders);
	}

	public void mergeOverlayIntoLoadedForDimensionSwap(
		PartyLinkDimensionOverlay overlay,
		List<Waypoint> waypoints,
		Map<String, TrapData> trapsById,
		Map<String, ClumpData> clumpsById,
		Map<String, GroupData> groupsById,
		Map<String, FolderData> foldersById
	) {
		if (waypoints == null || trapsById == null || clumpsById == null || groupsById == null || foldersById == null) {
			return;
		}

		// Strip any Party Link state from the loaded dimension before overlaying (prevents duplicates/stale).
		Set<String> removeIds = new HashSet<>();
		for (Waypoint wp : waypoints) {
			if (wp != null && wp.getId() != null && isPartyLinkManaged(wp)) {
				removeIds.add(wp.getId());
			}
		}
		String loadedFolderId = null;
		for (Waypoint wp : waypoints) {
			if (wp != null && isPartyLinkFolder(wp)) {
				loadedFolderId = wp.getId();
				break;
			}
		}
		if (loadedFolderId != null && !loadedFolderId.isBlank()) {
			removeIds.add(loadedFolderId);
			FolderData loadedFolder = foldersById.get(loadedFolderId);
			if (loadedFolder != null) {
				for (String memberId : loadedFolder.getMemberIds()) {
					if (memberId == null || memberId.isBlank()) continue;
					removeIds.add(memberId);
					GroupData group = groupsById.get(memberId);
					if (group != null) {
						for (String member : group.getMemberIds()) {
							if (member != null && !member.isBlank()) {
								removeIds.add(member);
							}
						}
					}
				}
			}
		}
		if (!removeIds.isEmpty()) {
			java.util.Iterator<Waypoint> it = waypoints.iterator();
			while (it.hasNext()) {
				Waypoint wp = it.next();
				if (wp != null && wp.getId() != null && removeIds.contains(wp.getId())) {
					it.remove();
				}
			}
			trapsById.entrySet().removeIf(e -> e != null && removeIds.contains(e.getKey()));
			clumpsById.entrySet().removeIf(e -> e != null && removeIds.contains(e.getKey()));
			groupsById.entrySet().removeIf(e -> e != null && removeIds.contains(e.getKey()));
			foldersById.entrySet().removeIf(e -> e != null && removeIds.contains(e.getKey()));
		}

		if (overlay == null || overlay.isEmpty()) {
			return;
		}

		Set<String> existing = new HashSet<>();
		for (Waypoint wp : waypoints) {
			if (wp != null && wp.getId() != null) {
				existing.add(wp.getId());
			}
		}
		for (Waypoint wp : overlay.waypoints) {
			if (wp == null || wp.getId() == null) {
				continue;
			}
			if (existing.add(wp.getId())) {
				waypoints.add(wp);
			}
		}
		for (Map.Entry<String, TrapData> e : overlay.trapsById.entrySet()) {
			if (e != null && e.getKey() != null && e.getValue() != null) {
				trapsById.put(e.getKey(), e.getValue());
			}
		}
		for (Map.Entry<String, ClumpData> e : overlay.clumpsById.entrySet()) {
			if (e != null && e.getKey() != null && e.getValue() != null) {
				clumpsById.put(e.getKey(), e.getValue());
			}
		}
		for (Map.Entry<String, GroupData> e : overlay.groupsById.entrySet()) {
			if (e != null && e.getKey() != null && e.getValue() != null) {
				groupsById.put(e.getKey(), e.getValue());
			}
		}
		for (Map.Entry<String, FolderData> e : overlay.foldersById.entrySet()) {
			if (e != null && e.getKey() != null && e.getValue() != null) {
				foldersById.put(e.getKey(), e.getValue());
			}
		}
	}

	public String getActiveSessionId() {
		return activeSessionId != null ? activeSessionId : "";
	}

	public void startSession(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null) {
			notifyClient("Join a world first.");
			return;
		}
		if (isSingleplayerContext(mc)) {
			notifyClient("Party Link is multiplayer-only.");
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null || !cfg.hopliteEnabled) {
			notifyClient("Enable Hoplite settings first.");
			return;
		}
		if (!cfg.partyLinkEnabled) {
			notifyClient("Party Link is disabled. Enable it to start.");
			Screen parent = mc.screen;
			mc.setScreen(new PartyLinkEnableConfirmScreen(parent, Component.literal("Enable and start"), () -> {
				WwConfig cfgConfirm = wWaypointsClient.getConfig();
				if (cfgConfirm != null && !cfgConfirm.partyLinkEnabled) {
					cfgConfirm.partyLinkEnabled = true;
					wWaypointsClient.saveConfig();
				}
				startSession(Minecraft.getInstance());
			}, null));
			return;
		}
		if (!cfg.partyLinkSendEnabled) {
			cfg.partyLinkSendEnabled = true;
		}
		wWaypointsClient.saveConfig();
		if (hasActiveSession()) {
			if (!GLOBAL_SESSION_ID.equals(activeSessionId)) {
				activeSessionId = GLOBAL_SESSION_ID;
			}
			notifyClient("Already started.");
			return;
		}
		activeSessionId = GLOBAL_SESSION_ID;
		activeSessionServerKey = resolveSessionServerKey(mc);
		activeSessionServerLabel = resolveSessionServerLabel(mc);
		openSessionLogFile(mc, activeSessionId);
		beginJoinSummaryWindow();
		localActorCode = resolveLocalActorCode(mc);
		rememberCompactActor(localActorCode, resolveLocalUuid(mc), resolveLocalName(mc), localNodeId);
		announceSessionJoinNotice(localActorCode, resolveLocalName(mc));
		sessionAutoMode = configuredAutoMode();
		startPromptHiddenForSession = false;
		fullSyncPending = false;
		lastFullSyncAtMs = 0L;
		sessionJoinAnnouncedActors.clear();
		sessionJoinAnnouncedNodes.clear();
		sessionPeerNodeByCanonical.clear();
		recentWelcomeSyncByPeer.clear();
		pendingWelcomeSyncReasonByPeer.clear();
		peerLastSeenMs.clear();
		peerProbeSentAtMs.clear();
		peerProbeReplyAtMs.clear();
		peerAckProblemUntilMs.clear();
		peerAckProblemSinceMs.clear();
		lastSentStateByRemoteId.clear();
		stagePendingSentBaseline(Map.of());
		acknowledgedStateByPeerCanonical.clear();
		remoteAckProblemUntilMs.clear();
		clearWaypointSendingMarkers();
		deletedRemoteTombstones.clear();
		durableCatchupCacheDirty = true;
		autoLateJoinCatchupRequestedAtMs = 0L;
		autoLateJoinCatchupSatisfiedAtMs = 0L;
		incomingSyncByKey.clear();
		incomingCompactSyncByKey.clear();
		syncAuthoritativeResponderByRequest.clear();
		pendingCompactSyncResponses.clear();
		activeCompactSyncRequestId = 0L;
		activeCompactSyncRequestStartedAtMs = 0L;
		activeCompactSyncLastProgressAtMs = 0L;
		activeCompactSyncRetryCount = 0;
		activeCompactSyncHasFullResponse = false;
		lastManualSyncRequestId = 0L;
		lastManualSyncRequestStartedAtMs = 0L;
		lastCompletedCompactSyncRequestId = 0L;
		lastCompletedCompactSyncAtMs = 0L;
		incomingProfileByKey.clear();
		lastAppliedSyncSeqByNode.clear();
			incomingClearById.clear();
			compactNextSeqByLane.clear();
			compactPendingTxByLane.clear();
			compactRxByLaneByActor.clear();
			pendingCompactAcks.clear();
			compactDedupeKeys.clear();
		outgoingChunks.clear();
		clearControlQueues();
		outgoingIndex = 0;
		outgoingFrameType = "";
		outgoingQueueStartedAtMs = 0L;
		lastSentSyncChunkIndex = -1;
		syncChunkRejectStreak = 0;
		lastSyncChunkRejectAtMs = 0L;
		strictWireRebuildNonce = 0L;
		progressActive = false;
		progressTotalChunks = 0;
		progressSentChunks = 0;
		clearControlProgress();
		nextSendAtMs = 0L;
		Arrays.fill(laneNextSendAtMs, 0L);
		lastSendAttemptAtMs = 0L;
		lastCompactAckOnlySentAtMs = 0L;
		resendSuspendUntilMs = 0L;
		lastResendExhaustedNoticeAtMs = 0L;
		pendingAcceptance = false;
		pendingAcceptanceUntilMs = 0L;
		pendingAcceptanceLane = -1;
		pendingAcceptanceSeq = -1L;
		ensurePartyFolder(wWaypointsClient.waypointManager);
		// Start uses a single compact ACT frame as both invite signal and identity bootstrap.
		queueProfileBroadcast(mc, "start", true);
		long now = System.currentTimeMillis();
		// Seed an initial foreground delta from existing Party Link folder contents.
		// Without this, pre-existing shared items can appear "missing" until the user edits something.
		localHashLast = computeLocalSyncHash();
		localHashChangedAtMs = Math.max(1L, now - SYNC_DEBOUNCE_MS);
		localMutationGuardUntilMs = Math.max(localMutationGuardUntilMs, now + LOCAL_MUTATION_GUARD_MS);
		pendingSessionStartValidation = true;
		pendingSessionStartAtMs = now;
		pendingSessionStartUntilMs = now + Math.max(12_000L, requiredChatCooldownMs() * 4L);
		notifyClientAlways("wWaypoints Party Link started.");
		requestWaypointListScreenRefresh();
	}

	private void beginJoinSummaryWindow() {
		joinSummaryActive = true;
		joinSummaryCollectUntilMs = System.currentTimeMillis() + JOIN_SUMMARY_COLLECT_MS;
		joinSummaryNames.clear();
	}

	private void delayJoinSummaryWindow(long now, String reason) {
		long nextFlushAt = now + JOIN_SUMMARY_RETRY_MS;
		if (pendingSessionStartUntilMs > 0L) {
			nextFlushAt = Math.min(nextFlushAt, pendingSessionStartUntilMs);
		}
		if (nextFlushAt <= now) {
			nextFlushAt = now + JOIN_SUMMARY_RETRY_MS;
		}
		joinSummaryActive = true;
		joinSummaryCollectUntilMs = nextFlushAt;
		logEvent("JOIN_SUMMARY delayed reason=" + reason + " until=" + nextFlushAt);
	}

	public void joinSession(Minecraft mc, String sessionId) {
		startSession(mc);
	}

	public void joinSession(Minecraft mc, String sessionId, Boolean modeOverride) {
		startSession(mc);
	}

	public void startSessionFromInvite(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null) {
			notifyClient("Join a world first.");
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null || !cfg.hopliteEnabled) {
			notifyClient("Enable Hoplite settings first.");
			return;
		}
		if (cfg.partyLinkEnabled) {
			startSession(mc);
			return;
		}
		Screen parent = mc.screen;
		mc.setScreen(new PartyLinkEnableConfirmScreen(parent, Component.literal("Enable and start"), () -> {
			WwConfig cfgConfirm = wWaypointsClient.getConfig();
			if (cfgConfirm != null && !cfgConfirm.partyLinkEnabled) {
				cfgConfirm.partyLinkEnabled = true;
				wWaypointsClient.saveConfig();
			}
			startPromptHiddenForSession = false;
			startSession(Minecraft.getInstance());
		}, this::hideStartPromptForSession));
	}

	public void leaveSession(boolean clearLocal) {
		resetSessionState(clearLocal, true);
	}

	private void resetSessionState(boolean clearLocal, boolean notifyStopped) {
		activeSessionId = "";
		activeSessionServerKey = "";
		activeSessionServerLabel = "";
		activeSessionLogFile = null;
		lastSessionLogSnapshotAtMs = 0L;
		startPromptHiddenForSession = false;
		forceNextStartPrompt = false;
		joinSummaryActive = false;
		joinSummaryCollectUntilMs = 0L;
		lastManualInviteAtMs = 0L;
		pendingStopRequested = false;
		pendingStopPayload = "";
		pendingStopLeaveSignal = false;
		pendingStopAttempts = 0;
		pendingStopStartedAtMs = 0L;
		joinSummaryNames.clear();
		pendingSessionStartValidation = false;
		pendingSessionStartAtMs = 0L;
		pendingSessionStartUntilMs = 0L;
		clearControlQueues();
			outgoingChunks.clear();
			compactNextSeqByLane.clear();
			compactPendingTxByLane.clear();
			compactRxByLaneByActor.clear();
			pendingCompactAcks.clear();
			compactDedupeKeys.clear();
		outgoingIndex = 0;
		outgoingFrameType = "";
		outgoingQueueStartedAtMs = 0L;
		lastSentSyncChunkIndex = -1;
		syncChunkRejectStreak = 0;
		lastSyncChunkRejectAtMs = 0L;
		strictWireRebuildNonce = 0L;
		lastCompactAckOnlySentAtMs = 0L;
		expectResyncRepliesUntilMs = 0L;
		activeCompactSyncRequestId = 0L;
		activeCompactSyncRequestStartedAtMs = 0L;
		activeCompactSyncLastProgressAtMs = 0L;
		activeCompactSyncRetryCount = 0;
		activeCompactSyncHasFullResponse = false;
		lastManualSyncRequestId = 0L;
		lastManualSyncRequestStartedAtMs = 0L;
		activeCompactSyncResponderActorCode = 0;
		activeCompactSyncFirstFullAtMs = 0L;
		activeCompactSyncExpectedPeerCount = 0;
		activeCompactSyncExpectedPeerSummary = "";
		activeCompactSyncResponderActorCodes.clear();
		lastCompletedCompactSyncRequestId = 0L;
		lastCompletedCompactSyncAtMs = 0L;
		pendingClear = null;
		resendSuspendUntilMs = 0L;
		lastResendExhaustedNoticeAtMs = 0L;
		nextSendAtMs = 0L;
		Arrays.fill(laneNextSendAtMs, 0L);
		progressActive = false;
		progressTotalChunks = 0;
		progressSentChunks = 0;
		clearControlProgress();
		lastProgressHudAtMs = 0L;
		rxProgressShownUntilMs = 0L;
		rxProgressDone = false;
		rxProgressSeenChunks = 0;
		rxProgressTotalChunks = 0;
		rxProgressContext = "Receiving";
		fullSyncPending = false;
		lastFullSyncAtMs = 0L;
		lastSentStateByRemoteId.clear();
		pendingSentStateByRemoteId.clear();
		pendingSentPeerNodes.clear();
		acknowledgedStateByPeerCanonical.clear();
		remoteAckProblemUntilMs.clear();
		deletedRemoteTombstones.clear();
		incomingSyncByKey.clear();
		incomingCompactSyncByKey.clear();
		syncAuthoritativeResponderByRequest.clear();
		incomingProfileByKey.clear();
		incomingClearById.clear();
		pendingCompactSyncResponses.clear();
		syncAuthoritativeResponderByRequest.clear();
		recentSyncRequests.clear();
		recentWelcomeSyncByPeer.clear();
		pendingWelcomeSyncReasonByPeer.clear();
		peerLastSeenMs.clear();
		peerProbeSentAtMs.clear();
		peerProbeReplyAtMs.clear();
		peerAckProblemUntilMs.clear();
		peerAckProblemSinceMs.clear();
		sessionPeerNodeByCanonical.clear();
		peerNamesByNode.clear();
		peerNamesByNodePrefix.clear();
		peerDisplayHintsByNode.clear();
		peerDisplayHintsByNodePrefix.clear();
		peerUuidsByNode.clear();
		peerUuidsByNodePrefix.clear();
		peerProfileByNode.clear();
		peerProfileByUuid.clear();
		compactActorByCode.clear();
		compactActorCodeByUuid.clear();
		compactActorRequestCooldownMs.clear();
		sessionJoinAnnouncedActors.clear();
		sessionJoinAnnouncedNodes.clear();
		pendingClearCommitPayload = "";
		pendingClearCommitUntilMs = 0L;
		pendingClearCommitAttempts = 0;
		deferredFullSyncAfterSend = false;
		deferredFullSyncContext = "Syncing";
		lastProfileBroadcastAtMs = 0L;
		lastActorRequestResponseAtMs = 0L;
		durableCatchupCacheDirty = false;
		lastDurableCatchupCacheHash = 0L;
		lastDurableCatchupCacheSaveAtMs = 0L;
		autoLateJoinCatchupRequestedAtMs = 0L;
		autoLateJoinCatchupSatisfiedAtMs = 0L;
		if (clearLocal) {
			detachPartyLinkLocalDataNow();
		}
		if (notifyStopped) {
			notifyClient("Stopped session.");
		}
		requestWaypointListScreenRefresh();
	}

	public void stopSession(Minecraft mc) {
		if (!hasActiveSession()) {
			startPromptHiddenForSession = false;
			notifyClient("Already stopped.");
			return;
		}
		if (mc == null || mc.player == null || mc.level == null) {
			resetSessionState(true, true);
			return;
		}
		pendingStopRequested = true;
		pendingStopPayload = buildPayload(TYPE_STOP, localNodeId, activeSessionId, Long.toString(System.currentTimeMillis()));
		pendingStopLeaveSignal = true;
		pendingStopAttempts = 0;
		pendingStopStartedAtMs = System.currentTimeMillis();
		notifyClient("Stopping Party Link...");
	}

	public void inviteParty(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null) {
			notifyClient("Join a world first.");
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null || !cfg.hopliteEnabled) {
			notifyClient("Enable Hoplite settings first.");
			return;
		}
		if (!cfg.partyLinkEnabled) {
			notifyClient("Party Link is disabled. Turn on Enable Party Link first.");
			Screen parent = mc.screen;
			mc.setScreen(new PartyLinkEnableConfirmScreen(parent, Component.literal("Enable"), () -> {
				WwConfig cfgConfirm = wWaypointsClient.getConfig();
				if (cfgConfirm != null && !cfgConfirm.partyLinkEnabled) {
					cfgConfirm.partyLinkEnabled = true;
					wWaypointsClient.saveConfig();
				}
				notifyClient("Party Link enabled. Run /wparty start, then /wparty invite.");
			}, null));
			return;
		}
		if (!hasActiveSession()) {
			notifyClient("Start Party Link first (/wparty start).");
			return;
		}
		if (!isPartyLinkSendEnabled()) {
			notifyClient("Send is OFF.");
			return;
		}
		long now = System.currentTimeMillis();
		long inviteCooldownRemainingMs = Math.max(0L, PARTY_INVITE_BUTTON_COOLDOWN_MS - (now - lastManualInviteAtMs));
		if (inviteCooldownRemainingMs > 0L) {
			int remainingSec = (int) Math.ceil(inviteCooldownRemainingMs / 1000.0);
			notifyClient("Invite cooldown active (" + remainingSec + "s).");
			return;
		}
		boolean sentPlainInvite = sendPartySignalLiteral(mc, PARTY_INVITE_SIGNAL);
		queueProfileBroadcast(mc, "manual_invite", true);
		String invitePayload = buildPayload(
			TYPE_JOIN,
			localNodeId,
			activeSessionId,
			sessionAutoMode ? MODE_AUTO : MODE_MANUAL,
			encodeSafeString(resolveLocalName(mc))
		);
		sendOrQueueControlPayload(mc, invitePayload, true);
		lastManualInviteAtMs = now;
		notifyClient(sentPlainInvite ? "Invite sent." : "Invite queued.");
		logEvent("Manual invite broadcast queued. plainSignal=" + sentPlainInvite);
	}

	public void setAutoMode(boolean autoMode) {
		notifyClient("Mode is MANUAL only.");
	}

	public void hideStartPromptForSession() {
		startPromptHiddenForSession = true;
		notifyClient("Join prompts hidden for this session.");
	}

	public void onExternalPartyCommandSent() {
		long now = System.currentTimeMillis();
		lastAnyChatSentAtMs = now;
		lastUserChatAtMs = now;
		nextSendAtMs = Math.max(nextSendAtMs, now + requiredChatCooldownMs());
	}

	public void onOutgoingUserChatMessage(String message) {
		if (message == null || message.isBlank()) {
			return;
		}
		String raw = message.trim();
		if (raw.isEmpty()) {
			return;
		}
		String lower = raw.toLowerCase(Locale.ROOT);
		// Do not treat Party Link transport commands as user chat; they should not force NON pacing.
		if (lower.startsWith("pc ") || lower.startsWith("/pc ") || lower.contains((PROTOCOL_PREFIX + "|").toLowerCase(Locale.ROOT))) {
			return;
		}
		// Internal Party Link control commands should not consume NON cooldown budget.
		if (lower.equals("wparty start")
			|| lower.equals("/wparty start")
			|| lower.equals("wparty stop")
			|| lower.equals("/wparty stop")
			|| lower.equals("wparty invite")
			|| lower.equals("/wparty invite")
			|| lower.equals("partylink start")
			|| lower.equals("/partylink start")
			|| lower.equals("partylink stop")
			|| lower.equals("/partylink stop")
			|| lower.equals("partylink invite")
			|| lower.equals("/partylink invite")) {
			return;
		}
		long now = System.currentTimeMillis();
		lastAnyChatSentAtMs = now;
		lastUserChatAtMs = now;
		nextSendAtMs = Math.max(nextSendAtMs, now + requiredChatCooldownMs());
		if (hasActiveSession()
			&& (lower.startsWith("nick")
			|| lower.startsWith("/nick")
			|| lower.startsWith("renick")
			|| lower.startsWith("/renick")
			|| lower.startsWith("unnick")
			|| lower.startsWith("/unnick"))) {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.player != null && mc.level != null && isPartyLinkSendEnabled() && isPartyLinkDimensionAllowed(mc)) {
				queueProfileBroadcast(mc, "nick_change", true);
				logEvent("Queued ACT after nick command.");
			}
		}
	}

	public void tick(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null) {
			recordSkip("no_world");
			return;
		}
		if (!isPartyLinkEnabled()) {
			if (!disabledCleanupDone) {
				leaveSession(true);
				disabledCleanupDone = true;
			}
			outgoingChunks.clear();
			clearControlQueues();
			outgoingIndex = 0;
			outgoingFrameType = "";
			outgoingQueueStartedAtMs = 0L;
			deferredFullSyncAfterSend = false;
			deferredFullSyncContext = "Syncing";
			pendingClear = null;
			recordSkip("disabled");
			return;
		}
		disabledCleanupDone = false;
		boolean dimensionAllowed = isPartyLinkDimensionAllowed(mc);
		long now = System.currentTimeMillis();
		expireOldState(now);
		refreshWaypointSendingMarkers(now);
		tickPendingCompactSyncResponses(mc, now);
		maybeExpireActiveCompactSyncRequest(mc, now);
		requestMissingActorDependencies(mc, now);
		maybeAcceptPendingSend(now);
		maybeFinalizePendingSessionStart(now);
		maybeFlushJoinSummary(now);
		pruneStaleInflightWithoutPeers(now);
		maybeCommitPendingSentBaseline(now);
		if (progressActive && outgoingIndex >= outgoingChunks.size()) {
			// Avoid stale send-progress frames fighting control-progress updates.
			progressActive = false;
			progressTotalChunks = 0;
			progressSentChunks = 0;
			progressContext = "Syncing";
		}
		if (hasActiveSession() && now - lastSessionLogSnapshotAtMs >= SESSION_LOG_SNAPSHOT_INTERVAL_MS) {
			writePeriodicSessionSnapshot(now);
			lastSessionLogSnapshotAtMs = now;
		}
		if (hasActiveSession()) {
			maybePersistDurableCatchupCache(mc, now);
		}
		// Keep payload progress persistent while send/receive jobs are active.
		if (payloadProgressEnabled() && now - lastProgressHudAtMs >= PROGRESS_REFRESH_MS) {
			if (controlProgressActive && hasVisibleControlQueueWork()) {
				showControlProgress(mc, false);
				lastProgressHudAtMs = now;
			} else if (progressActive) {
				showProgress(mc, false);
				lastProgressHudAtMs = now;
			} else if (totalVisibleInflightCount() > 0) {
				showInflightProgress(mc);
				lastProgressHudAtMs = now;
			} else if (showManualSyncProgress(mc, now)) {
				lastProgressHudAtMs = now;
			} else if (rxProgressShownUntilMs > now) {
				renderReceiveProgressHud(mc);
				lastProgressHudAtMs = now;
			}
		}
		if (!isPartyLinkSendEnabled()) {
			outgoingChunks.clear();
			clearControlQueues();
			clearWaypointSendingMarkers();
			outgoingIndex = 0;
			outgoingFrameType = "";
			outgoingQueueStartedAtMs = 0L;
			deferredFullSyncAfterSend = false;
			deferredFullSyncContext = "Syncing";
			progressActive = false;
			progressTotalChunks = 0;
			progressSentChunks = 0;
			clearControlProgress();
			rxProgressShownUntilMs = 0L;
			rxProgressDone = false;
			rxProgressSeenChunks = 0;
			rxProgressTotalChunks = 0;
			rxProgressContext = "Receiving";
			recordSkip("send_disabled");
			return;
		}
		maybeRequestAutomaticLateJoinCatchup(mc, now);
		long guardedUntil = Math.max(nonRetryBackoffUntilMs, resendSuspendUntilMs);
		long effectiveSendGateMs = nextSendGateMs(now);
		if (totalPendingOutboundCount() > 0
			&& now - lastSendAttemptAtMs > Math.max(500L, 2L * requiredChatCooldownMs())
			&& totalInflightCount() <= 0
			&& outgoingIndex >= outgoingChunks.size()
			&& now >= effectiveSendGateMs
			&& now >= guardedUntil) {
			logEvent("scheduler_stuck pending=" + totalPendingOutboundCount()
				+ " nextSendAtMs=" + nextSendAtMs
				+ " gateMs=" + effectiveSendGateMs);
			addDoctorEvent("SCHEDULER_STALL", -1, -1L, localActorCode, "", "", "watchdog");
			pendingAcceptance = false;
			pendingAcceptanceUntilMs = 0L;
			pendingAcceptanceLane = -1;
			pendingAcceptanceSeq = -1L;
			if (lastSendAttemptAtMs > 0L) {
				lastSendAttemptAtMs = Math.min(lastSendAttemptAtMs, now - Math.max(50L, requiredChatCooldownMs()));
			}
			nextSendAtMs = Math.min(nextSendAtMs, now);
			logEvent("scheduler_stuck_recover forced_gate_reset");
		}
		if (totalInflightCount() > 0
			&& now - Math.max(lastAcceptedSendAtMs, lastSendAttemptAtMs) > Math.max(8_000L, 3L * requiredChatCooldownMs())
			&& now >= resendSuspendUntilMs) {
			boolean forced = false;
			for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
				if (laneMap == null || laneMap.isEmpty()) {
					continue;
				}
				for (CompactTxFrameState state : laneMap.values()) {
					if (state == null) {
						continue;
					}
					state.lastSentAtMs = 0L;
					forced = true;
					break;
				}
				if (forced) {
					break;
				}
			}
			if (forced) {
				logEvent("scheduler_stuck_recover inflight_forced_retry");
				addDoctorEvent("SCHEDULER_STALL", -1, -1L, localActorCode, "", "", "inflight_retry");
			}
		}
		if (!hasActiveSession()) {
			recordSkip("no_session");
			return;
		}
		if (pendingStopRequested) {
			long stopAgeMs = pendingStopStartedAtMs > 0L ? now - pendingStopStartedAtMs : 0L;
			boolean sentStop = false;
			if (mc != null
				&& mc.player != null
				&& mc.level != null
				&& pendingStopPayload != null
				&& !pendingStopPayload.isBlank()
				&& canSendNow(now)) {
				if (sendPartyCommand(mc, pendingStopPayload)) {
					sentStop = true;
					pendingStopAttempts++;
					if (pendingStopLeaveSignal && !sendPartySignalLiteral(mc, PARTY_LEAVE_SIGNAL)) {
						pendingStopLeaveSignal = true;
					} else {
						pendingStopLeaveSignal = false;
					}
				}
			}
			if (sentStop || stopAgeMs >= Math.max(6_000L, requiredChatCooldownMs() * 2L)) {
				resetSessionState(true, true);
			} else {
				recordSkip("chat_cooldown");
			}
			return;
		}
		if (trySendCompactResend(mc, now)) {
			return;
		}

		if (pendingClearCommitPayload != null && !pendingClearCommitPayload.isBlank()) {
			if (now > pendingClearCommitUntilMs || pendingClearCommitAttempts >= CLEAR_BROADCAST_ATTEMPTS) {
				logEvent("clear commit broadcast done attempts=" + pendingClearCommitAttempts);
				pendingClearCommitPayload = "";
				pendingClearCommitUntilMs = 0L;
				pendingClearCommitAttempts = 0;
			} else if (canSendNow(now)) {
				if (sendPartyCommand(mc, pendingClearCommitPayload)) {
					pendingClearCommitAttempts++;
					logEvent("TX CLR_COMMIT retry " + pendingClearCommitAttempts + "/" + CLEAR_BROADCAST_ATTEMPTS);
					if (pendingClearCommitAttempts >= CLEAR_BROADCAST_ATTEMPTS) {
						pendingClearCommitPayload = "";
						pendingClearCommitUntilMs = 0L;
						pendingClearCommitAttempts = 0;
					}
				}
				return;
			} else {
				recordSkip("chat_cooldown");
				return;
			}
		}

		if (pendingClear != null && now - pendingClear.startedAtMs > CLEAR_TIMEOUT_MS) {
			notifyClient("Clear request timed out (no quorum).");
			logEvent("Clear request timed out id=" + pendingClear.requestId);
			pendingClear = null;
		}
		if (dimensionAllowed && !applyingRemote) {
			long hash = computeLocalSyncHash();
			if (hash != localHashLast) {
				localHashLast = hash;
				localHashChangedAtMs = now;
				markQueuedLocalChanges(now);
				localMutationGuardUntilMs = Math.max(localMutationGuardUntilMs, now + LOCAL_MUTATION_GUARD_MS);
				if (outgoingIndex < outgoingChunks.size()) {
					if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.NON) {
						// NON is throughput-limited; repeatedly preempting active chunk queues causes
						// churn and payload inflation. Let the current queue finish, then send latest delta.
						recordSkip("awaiting_acknowledgement");
					} else {
						preemptActiveSyncQueue(now);
					}
				}
			}
		}

		if (hasControlQueueWork()) {
			String nextControlPayload = peekNextControlPayload();
			if (!controlProgressActive && isUserVisibleControlPayload(nextControlPayload)) {
				controlProgressActive = true;
				controlProgressSentChunks = 0;
				controlProgressTotalChunks = Math.max(1, totalVisibleControlQueueSize());
				controlProgressContext = resolveControlProgressContext(nextControlPayload);
				lastProgressHudAtMs = 0L;
			}
			if (controlProgressActive) {
				controlProgressTotalChunks = Math.max(controlProgressTotalChunks, controlProgressSentChunks + totalVisibleControlQueueSize());
			}
			if (canSendNow(now)) {
				int burstCap = isVipFastShortBurstActive() ? VIP_FAST_INSTANT_BURST_CAP : 1;
				int sent = 0;
				while (hasControlQueueWork() && sent < burstCap) {
					long loopNow = System.currentTimeMillis();
					if (!canSendNow(loopNow)) {
						break;
					}
					String payload = pollNextControlPayload();
					if (payload == null) {
						continue;
					}
					boolean visiblePayload = isUserVisibleControlPayload(payload);
					if (!payloadFitsChatBudget(payload)) {
						logEvent("Drop queued CTRL oversize type=" + payloadType(payload) + " len=" + payload.length());
						if (visiblePayload && controlProgressActive) {
							controlProgressSentChunks++;
							controlProgressTotalChunks = Math.max(controlProgressTotalChunks, controlProgressSentChunks + totalVisibleControlQueueSize());
						}
						continue;
					}
					if (!sendPartyCommand(mc, payload)) {
						if ("payload_too_long".equals(lastSendFailureReason)) {
							// Do not head-of-line block NON queues forever on wrapper growth.
							logEvent("Drop queued CTRL payload_too_long type=" + payloadType(payload) + " len=" + payload.length() + " -> force compact catchup fallback");
							forceSnapshotFallbackOnce = true;
							localHashChangedAtMs = Math.max(localHashChangedAtMs, loopNow - SYNC_DEBOUNCE_MS);
							lastSyncSentAtMs = Math.min(lastSyncSentAtMs, loopNow - SYNC_MIN_INTERVAL_MS);
							if (visiblePayload && controlProgressActive) {
								controlProgressSentChunks++;
								controlProgressTotalChunks = Math.max(controlProgressTotalChunks, controlProgressSentChunks + totalVisibleControlQueueSize());
							}
							continue;
						}
						pushControlPayloadFront(payload, laneForPayload(payload, false));
						break;
					}
					sent++;
					if (visiblePayload && controlProgressActive) {
						controlProgressSentChunks++;
						controlProgressTotalChunks = Math.max(controlProgressTotalChunks, controlProgressSentChunks + totalVisibleControlQueueSize());
					}
					int lane = laneForPayload(payload, false);
					if (isKnownLane(lane)) {
						laneSentCount[lane]++;
					}
					logEvent("TX CTRL " + payloadType(payload));
					if (visiblePayload && controlProgressActive) {
						showControlProgress(mc, false);
					}
				}
				if (controlProgressActive && !hasVisibleControlQueueWork()) {
					if (totalVisibleInflightCount() <= 0) {
						showControlProgress(mc, true);
					}
					clearControlProgress();
				}
			} else {
				recordSkip("chat_cooldown");
			}
			return;
		}
		if (controlProgressActive) {
			clearControlProgress();
		}

		if (outgoingIndex < outgoingChunks.size()) {
			int burstCap = isVipFastShortBurstActive() ? VIP_FAST_INSTANT_BURST_CAP : 1;
			int sentThisTick = 0;
			while (outgoingIndex < outgoingChunks.size() && sentThisTick < burstCap) {
				long loopNow = System.currentTimeMillis();
				boolean suppressBackgroundFeedback = shouldSuppressBackgroundFeedback(progressContext, loopNow);
				if (loopNow - lastChunkSentAtMs < requiredChunkIntervalMs() || !canSendNow(loopNow)) {
					break;
				}
				String payload = outgoingChunks.get(outgoingIndex);
				lastSentSyncChunkIndex = outgoingIndex;
				boolean sentNow = sendPartyCommand(mc, payload);
				if (!sentNow) {
					if ("payload_too_long".equals(lastSendFailureReason)) {
						if (retryActiveSyncQueueWithSmallerChunks(loopNow)) {
							showProgress(mc, false);
							continue;
						}
						logEvent("Abort active sync queue reason=payload_too_long at chunk=" + (outgoingIndex + 1) + "/" + outgoingChunks.size());
						outgoingChunks.clear();
						outgoingIndex = 0;
						outgoingFrameType = "";
						outgoingQueueStartedAtMs = 0L;
						lastSentSyncChunkIndex = -1;
						syncChunkRejectStreak = 0;
						activeSyncRechunkAttempts = 0;
						lastSyncChunkRejectAtMs = 0L;
						strictWireRebuildNonce = 0L;
						pendingSentStateByRemoteId.clear();
						pendingSentPeerNodes.clear();
						progressActive = false;
						progressTotalChunks = 0;
						progressSentChunks = 0;
						notifyClient("Sync paused: payload exceeded chat budget. Press Sync again.");
						return;
					}
					recordSkip("chat_cooldown");
					return;
				}
				if (syncChunkRejectStreak > 0) {
					syncChunkRejectStreak = Math.max(0, syncChunkRejectStreak - 1);
				}
				outgoingIndex++;
				sentThisTick++;
				progressSentChunks = Math.min(progressTotalChunks, outgoingIndex);
				lastChunkSentAtMs = loopNow;
				if (!suppressBackgroundFeedback && shouldPlayReceiveSounds()) {
					playNotifyTick();
				}
				showProgress(mc, false);
				if (progressActive && outgoingIndex >= outgoingChunks.size()) {
					showProgress(mc, true);
					progressActive = false;
					clearControlProgress();
					outgoingFrameType = "";
					outgoingQueueStartedAtMs = 0L;
					lastSentSyncChunkIndex = -1;
					syncChunkRejectStreak = 0;
					activeSyncRechunkAttempts = 0;
					lastSyncChunkRejectAtMs = 0L;
					strictWireRebuildNonce = 0L;
					if (!suppressBackgroundFeedback && shouldPlayReceiveSounds()) {
						playNotifyComplete();
					}
					deferredFullSyncAfterSend = false;
					maybeCommitPendingSentBaseline(loopNow);
				}
				logEvent("TX CHUNK " + outgoingIndex + "/" + outgoingChunks.size());
			}
			if (sentThisTick == 0 && !canSendNow(now)) {
				recordSkip("chat_cooldown");
			}
			return;
		}

		if (now < clearGuardUntilMs) {
			recordSkip("clear_guard");
			return;
		}

		if (applyingRemote) {
			recordSkip("applying_remote");
			return;
		}
		if (!dimensionAllowed) {
			// Party Link scope is Overworld-only, but transport reliability must keep running.
			// In other dimensions: allow ACK/resend/control, but do not generate snapshot/delta traffic.
			if (trySendCompactAckOnly(mc, now)) {
				return;
			}
			recordSkip("wrong_dimension");
			return;
		}
		if (activeCompactSyncRequestId > 0L && activeCompactSyncRequestId == lastManualSyncRequestId) {
			// During an explicit catch-up request, avoid pushing local state until peer snapshots finish.
			// This prevents stale requester state from being broadcast back onto up-to-date peers.
			// But do NOT block new foreground edits while waiting for sync replies.
			if (localHashChangedAtMs > 0L) {
				logEvent("manual_sync_wait bypassed for local foreground changes");
			} else {
			if (trySendCompactAckOnly(mc, now)) {
				return;
			}
			recordSkip("manual_sync_wait");
			return;
			}
		}
		// NON transport is the most restrictive. Avoid sequence churn while we still have unacknowledged
		// foreground frames in-flight; coalesce local changes and transmit once acknowledged.
		if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.NON
			&& localHashChangedAtMs > 0L
			&& totalVisibleInflightCount() > 0) {
			long ackAgeMs = now - Math.max(lastAcceptedSendAtMs, lastSendAttemptAtMs);
			if (ackAgeMs < Math.max(7_000L, 2L * requiredChatCooldownMs())) {
				if (trySendCompactAckOnly(mc, now)) {
					return;
				}
				recordSkip("awaiting_acknowledgement");
				return;
			}
			logEvent("awaiting_acknowledgement timeout forcing_foreground_send ageMs=" + ackAgeMs);
		}
		if (now - lastSyncSentAtMs < SYNC_MIN_INTERVAL_MS) {
			recordSkip("sync_min_interval");
			return;
		}
		// No passive background full-sync traffic; Sync button drives explicit catch-up.
		boolean periodicFull = false;
		if (!periodicFull && !fullSyncPending && localHashChangedAtMs <= 0L) {
			if (trySendCompactAckOnly(mc, now)) {
				return;
			}
			if (canSendNow(now) && maybeProbeStalePeers(mc, now)) {
				return;
			}
			recordSkip("debounce");
			return;
		}
		if (!periodicFull && !fullSyncPending && now - localHashChangedAtMs < SYNC_DEBOUNCE_MS) {
			if (trySendCompactAckOnly(mc, now)) {
				return;
			}
			if (canSendNow(now) && maybeProbeStalePeers(mc, now)) {
				return;
			}
			recordSkip("debounce");
			return;
		}

		Map<String, LocalSyncState> currentStates = collectLocalSyncStates();
		boolean sendFull = fullSyncPending || periodicFull;
		String snapshot;
		Set<String> includeClumpOffsetsByRemoteId = new HashSet<>();
		Map<String, ClumpDeltaPayload> clumpDeltaByRemoteId = new HashMap<>();
		Map<String, SyncItemPatchPayload> itemPatchByRemoteId = new HashMap<>();
		Map<String, List<String>> parentMovesByParentRemoteId = new HashMap<>();
		Set<String> outboundRemoteIds = new HashSet<>();
		Set<String> locallyChangedRemoteIds = new HashSet<>();
		Map<Waypoint.Type, Integer> sendCreatedByType = new HashMap<>();
		Map<Waypoint.Type, Integer> sendUpdatedByType = new HashMap<>();
		Map<Waypoint.Type, Integer> sendRemovedByType = new HashMap<>();
		Map<Waypoint.Type, String> sendCreatedSampleByType = new HashMap<>();
		Map<Waypoint.Type, String> sendUpdatedSampleByType = new HashMap<>();
		if (sendFull) {
			clearDeletedRemoteIds(currentStates.keySet());
			Map<String, Long> tombstones = collectDeletedRemoteIdsForSync(currentStates, 0L, 0, now);
			snapshot = buildSnapshotPayload(currentStates, true, tombstones, Map.of(), Map.of(), null, Map.of(), Set.of());
		} else {
			Map<String, LocalSyncState> createdStates = new HashMap<>();
			Map<String, LocalSyncState> deltaStates = new HashMap<>();
			Map<String, LocalSyncState> baselineStates = effectiveSentStateByRemoteId();
			Set<String> removedRemoteIds = new HashSet<>(baselineStates.keySet());
			removedRemoteIds.removeAll(currentStates.keySet());
			if (!removedRemoteIds.isEmpty()) {
				rememberDeletedRemoteIds(removedRemoteIds, now);
			}
			clearDeletedRemoteIds(currentStates.keySet());
			Set<String> clumpPatchOnlyRemoteIds = new HashSet<>();
			for (Map.Entry<String, LocalSyncState> e : currentStates.entrySet()) {
				LocalSyncState previous = baselineStates.get(e.getKey());
				if (previous == null || !java.util.Objects.equals(previous.digest, e.getValue().digest)) {
					locallyChangedRemoteIds.add(e.getKey());
					if (previous == null) {
						createdStates.put(e.getKey(), e.getValue());
						Waypoint.Type t = e.getValue().item != null ? e.getValue().item.type : Waypoint.Type.NORMAL;
						String sample = e.getValue().item != null
							? displayName(e.getValue().item.type, e.getValue().item.name, e.getValue().item.x, e.getValue().item.y, e.getValue().item.z)
							: "item";
						sendCreatedByType.merge(t, 1, Integer::sum);
						sendCreatedSampleByType.putIfAbsent(t, sample);
						continue;
					}
					boolean includeItemToken = true;
					boolean itemSame = previous != null && areSyncItemsEquivalent(previous.item, e.getValue().item);
					if (e.getValue().item != null && e.getValue().item.type == Waypoint.Type.CLUMP) {
						if (!java.util.Objects.equals(previous.clumpOffsets, e.getValue().clumpOffsets)) {
							ClumpDeltaPayload patch = buildClumpDeltaPayload(previous.clumpOffsets, e.getValue().clumpOffsets);
							int absoluteLen = estimateClumpMembersTokenLength(e.getKey(), e.getValue().clumpOffsets);
							int patchLen = estimateClumpPatchTokenLength(e.getKey(), patch);
							boolean lightweightPatch = patch != null
								&& SAFE_EMPTY.equals(patch.beforeSignature)
								&& SAFE_EMPTY.equals(patch.afterSignature);
							boolean preferPatch = patch != null && !patch.isEmpty() && patchLen > 0
								&& (patchLen + 6 < absoluteLen || (lightweightPatch && patchLen <= absoluteLen + 24));
							if (preferPatch) {
								clumpDeltaByRemoteId.put(e.getKey(), patch);
								if (itemSame) {
									includeItemToken = false;
									clumpPatchOnlyRemoteIds.add(e.getKey());
								}
							} else {
								includeClumpOffsetsByRemoteId.add(e.getKey());
							}
						}
					}
					if (includeItemToken && previous != null && isParentOnlyChange(previous.item, e.getValue().item)) {
						String parentKey = e.getValue().item.parentGroupRemoteId;
						parentMovesByParentRemoteId
							.computeIfAbsent(parentKey, k -> new ArrayList<>())
							.add(e.getKey());
						includeItemToken = false;
					}
					if (includeItemToken
						&& previous != null
						&& canUseLightweightItemPatch(previous.item, e.getValue().item)) {
						SyncItemPatchPayload patchPayload = buildSyncItemPatchPayload(previous.item, e.getValue().item);
						if (patchPayload != null && !patchPayload.isEmpty()) {
							itemPatchByRemoteId.put(e.getKey(), patchPayload);
							includeItemToken = false;
						}
					}
					if (includeItemToken) {
						deltaStates.put(e.getKey(), e.getValue());
					}
					Waypoint.Type t = e.getValue().item != null ? e.getValue().item.type : Waypoint.Type.NORMAL;
					String sample = e.getValue().item != null
						? displayName(e.getValue().item.type, e.getValue().item.name, e.getValue().item.x, e.getValue().item.y, e.getValue().item.z)
						: "item";
					sendUpdatedByType.merge(t, 1, Integer::sum);
					sendUpdatedSampleByType.putIfAbsent(t, sample);
				}
			}
			for (String rid : removedRemoteIds) {
				LocalSyncState previous = baselineStates.get(rid);
				if (previous == null || previous.item == null) {
					continue;
				}
				sendRemovedByType.merge(previous.item.type, 1, Integer::sum);
			}
			if (createdStates.isEmpty()
				&& deltaStates.isEmpty()
				&& removedRemoteIds.isEmpty()
				&& clumpDeltaByRemoteId.isEmpty()
				&& itemPatchByRemoteId.isEmpty()
				&& parentMovesByParentRemoteId.isEmpty()) {
				localHashChangedAtMs = 0L;
				recordSkip("no_delta");
				return;
			}
			Map<String, LocalSyncState> directUpsertStates = new HashMap<>(createdStates);
			if (!deltaStates.isEmpty()) {
				directUpsertStates.putAll(deltaStates);
			}
			if (!includeClumpOffsetsByRemoteId.isEmpty()) {
				for (String rid : includeClumpOffsetsByRemoteId) {
					LocalSyncState state = currentStates.get(rid);
					if (state != null) {
						directUpsertStates.put(rid, state);
					}
				}
			}
			outboundRemoteIds = collectOutboundRemoteIds(
				directUpsertStates,
				removedRemoteIds,
				itemPatchByRemoteId,
				clumpDeltaByRemoteId,
				parentMovesByParentRemoteId
			);

			// Some direct encoders probe message size and may build throwaway frames. If we do not end up
			// sending those compact direct frames (falling back to compact catch-up), we must rewind seq
			// allocation to avoid receiver stalls waiting on missing seq numbers.
			Map<Integer, Long> compactSeqSnapshot = new HashMap<>(compactNextSeqByLane);
			List<String> directCreatePayloads = collectDirectCreatePayloads(directUpsertStates);
			List<String> directDeletePayloads = collectDirectDeletePayloads(removedRemoteIds);
			List<String> directItemPayloads = collectDirectItemPatchPayloads(itemPatchByRemoteId);
			List<String> directClumpPayloads = collectDirectClumpPatchPayloads(clumpDeltaByRemoteId);
			List<String> directMovePayloads = collectDirectMovePayloads(parentMovesByParentRemoteId);

			boolean canSendDirect = (directUpsertStates.isEmpty() || !directCreatePayloads.isEmpty())
				&& (removedRemoteIds.isEmpty() || !directDeletePayloads.isEmpty())
				&& (itemPatchByRemoteId.isEmpty() || !directItemPayloads.isEmpty())
				&& (clumpDeltaByRemoteId.isEmpty() || !directClumpPayloads.isEmpty())
				&& (parentMovesByParentRemoteId.isEmpty() || !directMovePayloads.isEmpty());
			if (forceSnapshotFallbackOnce) {
				canSendDirect = false;
				forceSnapshotFallbackOnce = false;
				logEvent("Direct send fallback -> compact catchup (previous payload_too_long)");
			}
			if (canSendDirect
				&& (!directCreatePayloads.isEmpty()
				|| !directDeletePayloads.isEmpty()
				|| !directItemPayloads.isEmpty()
				|| !directClumpPayloads.isEmpty()
				|| !directMovePayloads.isEmpty())) {
				markRemoteIdsSending(outboundRemoteIds, now);
				for (String payload : directCreatePayloads) {
					rememberTrackedRemoteIdsForPayload(payload, outboundRemoteIds);
					sendOrQueueControlPayload(mc, payload, true);
				}
				for (String payload : directItemPayloads) {
					rememberTrackedRemoteIdsForPayload(payload, outboundRemoteIds);
					sendOrQueueControlPayload(mc, payload, true);
				}
				for (String payload : directClumpPayloads) {
					rememberTrackedRemoteIdsForPayload(payload, outboundRemoteIds);
					sendOrQueueControlPayload(mc, payload, true);
				}
				for (String payload : directMovePayloads) {
					rememberTrackedRemoteIdsForPayload(payload, outboundRemoteIds);
					sendOrQueueControlPayload(mc, payload, true);
				}
				for (String payload : directDeletePayloads) {
					rememberTrackedRemoteIdsForPayload(payload, outboundRemoteIds);
					sendOrQueueControlPayload(mc, payload, true);
				}
				int queuedCreates = directCreatePayloads.size();
				int queuedDeletes = directDeletePayloads.size();
				int queuedItemPatches = directItemPayloads.size();
				int queuedClumpPatches = directClumpPayloads.size();
				int queuedMoves = directMovePayloads.size();
				logEvent("Queued direct changes create=" + queuedCreates
					+ " delete=" + queuedDeletes
					+ " item=" + queuedItemPatches
					+ " clump=" + queuedClumpPatches
					+ " moves=" + queuedMoves);
				Map<String, LocalSyncState> previousStates = copyEffectiveSentStateByRemoteId();
				stagePendingSentBaseline(currentStates, currentTrackedPeerNodes(now));
				markLocalChangedWaypoints(locallyChangedRemoteIds, previousStates, currentStates, now);
				localHashChangedAtMs = 0L;
				lastSyncSentAtMs = now;
				maybeCommitPendingSentBaseline(now);
				if (shouldNotifyReceiveChat()) {
					emitTypedNotifications("Sent", sendCreatedByType, sendCreatedSampleByType, null);
					emitTypedNotifications("Sent update for", sendUpdatedByType, sendUpdatedSampleByType, null);
					emitRemovedNotifications("Sent delete for", sendRemovedByType);
				}
				return;
			}
			compactNextSeqByLane.clear();
			compactNextSeqByLane.putAll(compactSeqSnapshot);
		}
		Map<String, LocalSyncState> previousStates = copyEffectiveSentStateByRemoteId();
		int createdCount = sendCreatedByType.values().stream().mapToInt(Integer::intValue).sum();
		int updatedCount = sendUpdatedByType.values().stream().mapToInt(Integer::intValue).sum();
		int removedCount = sendRemovedByType.values().stream().mapToInt(Integer::intValue).sum();
		Set<String> trackedRemoteIds = sendFull ? currentStates.keySet() : outboundRemoteIds;
		Set<String> targetPeers = currentTrackedPeerNodes(now);
		if (targetPeers.isEmpty()) {
			stagePendingSentBaseline(currentStates, Set.of());
			markLocalChangedWaypoints(locallyChangedRemoteIds, previousStates, currentStates, now);
			localHashChangedAtMs = 0L;
			lastSyncSentAtMs = now;
			maybeCommitPendingSentBaseline(now);
			if (sendFull) {
				lastFullSyncAtMs = now;
				fullSyncPending = false;
			}
			return;
		}
		Set<String> targetedPeers = queueCompactCatchupSnapshotsForPeers(
			mc,
			targetPeers,
			currentStates,
			trackedRemoteIds,
			COMPACT_LANE_FOREGROUND,
			sendFull ? "full_sync" : "foreground_fallback",
			now
		);
		if (targetedPeers.isEmpty()) {
			queueProfileBroadcast(mc, "catchup_actor_refresh", true);
			recordSkip("missing_actor_dependency");
			return;
		}
		logEvent("Foreground direct path unavailable; falling back to compact catchup create="
			+ createdCount
			+ " update="
			+ updatedCount
			+ " delete="
			+ removedCount
			+ " peers="
			+ targetedPeers.size());
		stagePendingSentBaseline(currentStates, targetedPeers);
		markRemoteIdsSending(trackedRemoteIds, now);
		markLocalChangedWaypoints(locallyChangedRemoteIds, previousStates, currentStates, now);
		localHashChangedAtMs = 0L;
		lastSyncSentAtMs = now;
		maybeCommitPendingSentBaseline(now);
		if (shouldNotifyReceiveChat() && !sendFull) {
			emitTypedNotifications("Sent", sendCreatedByType, sendCreatedSampleByType, null);
			emitTypedNotifications("Sent update for", sendUpdatedByType, sendUpdatedSampleByType, null);
			emitRemovedNotifications("Sent delete for", sendRemovedByType);
		}
		if (sendFull) {
			lastFullSyncAtMs = now;
			fullSyncPending = false;
		}
	}

	public void debugForceTransmit(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null) {
			logEvent("debugForceTransmit skipped: no world");
			return;
		}
		if (!isPartyLinkEnabled()) {
			logEvent("debugForceTransmit skipped: disabled");
			return;
		}
		if (!isPartyLinkSendEnabled()) {
			logEvent("debugForceTransmit skipped: send_disabled");
			return;
		}
		if (!isPartyLinkDimensionAllowed(mc)) {
			logEvent("debugForceTransmit skipped: " + (lastSkipReason == null ? "wrong_dimension" : lastSkipReason));
			return;
		}
		if (!hasActiveSession()) {
			logEvent("debugForceTransmit skipped: no_session");
			return;
		}
		long now = System.currentTimeMillis();
		sendPartyCommand(mc, buildPayload(
			TYPE_PING,
			localNodeId,
			activeSessionId,
			Long.toString(now),
			encodeModeToken(sessionAutoMode),
			encodeSafeString(resolveLocalUuid(mc)),
			encodeSafeString(resolveLocalName(mc))
		));
		lastPingAtMs = now;
		Map<String, LocalSyncState> currentStates = collectLocalSyncStates();
		clearDeletedRemoteIds(currentStates.keySet());
		Set<String> peers = currentTrackedPeerNodes(now);
		if (peers.isEmpty()) {
			logEvent("debugForceTransmit skipped: no_active_peers");
			return;
		}
		Set<String> targetedPeers = queueCompactCatchupSnapshotsForPeers(
			mc,
			peers,
			currentStates,
			currentStates.keySet(),
			COMPACT_LANE_REPAIR,
			"debug_force",
			now
		);
		if (targetedPeers.isEmpty()) {
			queueProfileBroadcast(mc, "debug_force_actor_refresh", true);
			logEvent("debugForceTransmit waiting for actor resolution");
			return;
		}
		lastFullSyncAtMs = now;
		fullSyncPending = false;
		logEvent("debugForceTransmit queued compact catchup peers=" + targetedPeers.size());
	}

	public void forceSyncNow(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null) {
			notifyClient("Join a world first.");
			return;
		}
		if (!isPartyLinkEnabled()) {
			notifyClient("Feature is OFF.");
			return;
		}
		if (!isPartyLinkSendEnabled()) {
			notifyClient("Send is OFF.");
			return;
		}
		if (!hasActiveSession()) {
			notifyClient("Start Party Link first (/wparty start).");
			return;
		}
		if (!isPartyLinkDimensionAllowed(mc)) {
			notifyClient("Works in Overworld only.");
			return;
		}
		if (isManualSyncActive()) {
			notifyClient("Sync already running.");
			return;
		}
		long now = System.currentTimeMillis();
		long requestId = now;
		long knownSinceMs = computeKnownPartyEditWatermarkMs();
		if (knownSinceMs <= 0L) {
			knownSinceMs = Math.max(0L, now - COMPACT_SYNC_RECENT_FALLBACK_WINDOW_MS);
		}
		activeCompactSyncRequestId = requestId;
		activeCompactSyncRequestStartedAtMs = now;
		activeCompactSyncLastProgressAtMs = now;
		activeCompactSyncRetryCount = 0;
		activeCompactSyncHasFullResponse = false;
		lastManualSyncRequestId = requestId;
		lastManualSyncRequestStartedAtMs = now;
		activeCompactSyncResponderActorCode = 0;
		activeCompactSyncFirstFullAtMs = 0L;
		List<String> activePeerNames = activePeerNames(now);
		activeCompactSyncExpectedPeerCount = activePeerNames.size();
		activeCompactSyncExpectedPeerSummary = summarizeNames(activePeerNames, 4);
		activeCompactSyncResponderActorCodes.clear();
		incomingCompactSyncByKey.clear();
		syncAuthoritativeResponderByRequest.remove(requestId);
		StringBuilder body = new StringBuilder(16);
		appendCvUnsigned(body, COMPACT_SYNC_SUB_REQ);
		appendCvUnsigned(body, requestId);
		appendCvUnsigned(body, knownSinceMs);
		String payload = buildCompactOpPayload(COMPACT_TYPE_SYNC, COMPACT_LANE_REPAIR, body.toString(), true);
		// Manual Sync request should preempt maintenance/control backlog so catch-up starts immediately.
		sendOrQueueControlPayload(mc, payload, true);
		showManualSyncProgress(mc, now);
		if (activeCompactSyncExpectedPeerCount > 0) {
			notifyClient("Sync requested from " + activeCompactSyncExpectedPeerCount + " linked member"
				+ (activeCompactSyncExpectedPeerCount == 1 ? "" : "s")
				+ (activeCompactSyncExpectedPeerSummary.isBlank() ? "." : (": " + activeCompactSyncExpectedPeerSummary + ".")));
		} else {
			notifyClient("Sync requested. Waiting for linked members.");
		}
		logEvent("SYNC_REQ manual requestId=" + requestId + " knownSinceMs=" + knownSinceMs);
	}

	public boolean isManualSyncActive() {
		if (!hasActiveSession()) {
			return false;
		}
		if (activeCompactSyncRequestId != 0L || !incomingCompactSyncByKey.isEmpty() || !pendingCompactSyncResponses.isEmpty()) {
			return true;
		}
		if (outgoingFrameType != null && !outgoingFrameType.isBlank()) {
			String upper = outgoingFrameType.toUpperCase(Locale.ROOT);
			if (upper.contains("SYNC")) {
				return true;
			}
		}
		if (queueHasSyncWork(controlPayloadQueueP0) || queueHasSyncWork(controlPayloadQueueP1) || queueHasSyncWork(controlPayloadQueueP2)) {
			return true;
		}
		LinkedHashMap<Long, CompactTxFrameState> lane = compactPendingTxByLane.get(COMPACT_LANE_REPAIR);
		if (lane != null && !lane.isEmpty()) {
			for (CompactTxFrameState state : lane.values()) {
				if (state == null || state.payload == null || state.payload.isBlank()) {
					continue;
				}
				if (isSyncPayloadText(state.payload)) {
					return true;
				}
			}
		}
		return false;
	}

	private boolean queueHasSyncWork(ArrayDeque<String> queue) {
		if (queue == null || queue.isEmpty()) {
			return false;
		}
		for (String payload : queue) {
			if (isSyncPayloadText(payload)) {
				return true;
			}
		}
		return false;
	}

	private boolean isSyncPayloadText(String payload) {
		if (payload == null || payload.isBlank()) {
			return false;
		}
		if (isCompactWirePayload(payload)) {
			CompactParsedFrame frame = tryParseCompactFrame(payload, 0, true);
			return frame != null && frame.typeToken == COMPACT_TYPE_SYNC;
		}
		String type = payloadType(payload);
		return TYPE_SYNC.equals(type) || TYPE_SYNC_DELTA.equals(type) || TYPE_SYNC_REQ.equals(type);
	}

	private boolean requestIdIsManual(long requestId) {
		return requestId > 0L && requestId == lastManualSyncRequestId;
	}

	private String summarizeSyncResponders() {
		if (activeCompactSyncResponderActorCodes.isEmpty()) {
			return "";
		}
		List<String> names = new ArrayList<>();
		for (int actorCode : activeCompactSyncResponderActorCodes) {
			SenderIdentity sender = compactActorByCode.get(actorCode);
			String name = sender != null ? sender.name : "";
			if (name == null || name.isBlank()) {
				name = displayNode(sender != null ? sender.nodeId : ("actor:" + actorCode));
			}
			if (name != null && !name.isBlank()) {
				names.add(name);
			}
		}
		names.sort(String.CASE_INSENSITIVE_ORDER);
		return summarizeNames(names, 4);
	}

	private void maybeExpireActiveCompactSyncRequest(Minecraft mc, long now) {
		if (activeCompactSyncRequestId <= 0L || activeCompactSyncLastProgressAtMs <= 0L) {
			return;
		}
		if (lastCompletedCompactSyncRequestId > 0L && now - lastCompletedCompactSyncAtMs > COMPACT_SYNC_COMPLETED_SUPPRESS_MS) {
			lastCompletedCompactSyncRequestId = 0L;
			lastCompletedCompactSyncAtMs = 0L;
		}
		if (activeCompactSyncFirstFullAtMs > 0L
			&& incomingCompactSyncByKey.isEmpty()
			&& now - activeCompactSyncFirstFullAtMs >= COMPACT_SYNC_COLLECT_WINDOW_MS) {
			long requestId = activeCompactSyncRequestId;
			activeCompactSyncRequestId = 0L;
			activeCompactSyncRequestStartedAtMs = 0L;
			activeCompactSyncLastProgressAtMs = 0L;
			activeCompactSyncRetryCount = 0;
			activeCompactSyncHasFullResponse = false;
			activeCompactSyncFirstFullAtMs = 0L;
			lastCompletedCompactSyncRequestId = requestId;
			lastCompletedCompactSyncAtMs = now;
			syncAuthoritativeResponderByRequest.remove(requestId);
			if (requestId == lastManualSyncRequestId) {
				long elapsedMs = lastManualSyncRequestStartedAtMs > 0L
					? Math.max(0L, now - lastManualSyncRequestStartedAtMs)
					: 0L;
				String responders = summarizeSyncResponders();
				notifyClient("Sync complete"
					+ (responders.isBlank() ? "" : (" with " + responders))
					+ " (" + Math.max(0L, elapsedMs / 1000L) + "s).");
				lastManualSyncRequestId = 0L;
				lastManualSyncRequestStartedAtMs = 0L;
			}
			activeCompactSyncExpectedPeerCount = 0;
			activeCompactSyncExpectedPeerSummary = "";
			activeCompactSyncResponderActorCodes.clear();
			return;
		}
		if (requestIdIsManual(activeCompactSyncRequestId) && !activeCompactSyncHasFullResponse) {
			// Manual catch-up must not complete without at least one full snapshot response.
			if (now - activeCompactSyncLastProgressAtMs >= COMPACT_SYNC_RETRY_STALL_MS
				&& activeCompactSyncRetryCount < COMPACT_SYNC_MAX_RETRIES
				&& hasActiveSession()
				&& isPartyLinkSendEnabled()
				&& mc != null
				&& mc.player != null
				&& mc.level != null) {
				long requestId = activeCompactSyncRequestId;
				long knownSinceMs = computeKnownPartyEditWatermarkMs();
				StringBuilder body = new StringBuilder(16);
				appendCvUnsigned(body, COMPACT_SYNC_SUB_REQ);
				appendCvUnsigned(body, requestId);
				appendCvUnsigned(body, knownSinceMs);
				String retryPayload = buildCompactOpPayload(COMPACT_TYPE_SYNC, COMPACT_LANE_REPAIR, body.toString(), true);
				sendOrQueueControlPayload(mc, retryPayload, true);
				activeCompactSyncRetryCount++;
				activeCompactSyncLastProgressAtMs = now;
				logEvent("SYNC retry(full_required) requestId=" + requestId + " attempt=" + activeCompactSyncRetryCount);
			}
			return;
		}
		if (incomingCompactSyncByKey.isEmpty() && pendingCompactSyncResponses.isEmpty() && now - activeCompactSyncRequestStartedAtMs <= COMPACT_SYNC_REQUEST_TIMEOUT_MS) {
			// Allow initial request/response startup before treating as timed out.
			return;
		}
		if (now - activeCompactSyncLastProgressAtMs >= COMPACT_SYNC_RETRY_STALL_MS
			&& activeCompactSyncRetryCount < COMPACT_SYNC_MAX_RETRIES
			&& hasActiveSession()
			&& isPartyLinkSendEnabled()
			&& mc != null
			&& mc.player != null
			&& mc.level != null) {
			long requestId = activeCompactSyncRequestId;
			long knownSinceMs = computeKnownPartyEditWatermarkMs();
			if (knownSinceMs <= 0L) {
				knownSinceMs = Math.max(0L, now - COMPACT_SYNC_RECENT_FALLBACK_WINDOW_MS);
			}
			StringBuilder body = new StringBuilder(16);
			appendCvUnsigned(body, COMPACT_SYNC_SUB_REQ);
			appendCvUnsigned(body, requestId);
			appendCvUnsigned(body, knownSinceMs);
			String retryPayload = buildCompactOpPayload(COMPACT_TYPE_SYNC, COMPACT_LANE_REPAIR, body.toString(), true);
			sendOrQueueControlPayload(mc, retryPayload, true);
			activeCompactSyncRetryCount++;
			activeCompactSyncLastProgressAtMs = now;
			logEvent("SYNC retry requestId=" + requestId + " attempt=" + activeCompactSyncRetryCount);
			return;
		}
		if (now - activeCompactSyncLastProgressAtMs < COMPACT_SYNC_REQUEST_TIMEOUT_MS) {
			return;
		}
		long requestId = activeCompactSyncRequestId;
		activeCompactSyncRequestId = 0L;
		activeCompactSyncRequestStartedAtMs = 0L;
		activeCompactSyncLastProgressAtMs = 0L;
		activeCompactSyncRetryCount = 0;
		activeCompactSyncHasFullResponse = false;
		activeCompactSyncFirstFullAtMs = 0L;
		activeCompactSyncExpectedPeerCount = 0;
		activeCompactSyncExpectedPeerSummary = "";
		activeCompactSyncResponderActorCodes.clear();
		lastCompletedCompactSyncRequestId = requestId;
		lastCompletedCompactSyncAtMs = now;
		syncAuthoritativeResponderByRequest.remove(requestId);
		if (requestId == lastManualSyncRequestId) {
			notifyClient("Sync timed out. Press Sync again if changes are still missing.");
			lastManualSyncRequestId = 0L;
			lastManualSyncRequestStartedAtMs = 0L;
		}
		logEvent("SYNC timeout requestId=" + requestId);
	}

	private void requestResyncFromPeers(Minecraft mc, boolean notify, String reason, int burstCount) {
		if (mc == null || mc.player == null || mc.level == null || !hasActiveSession() || !isPartyLinkSendEnabled()) {
			return;
		}
		long now = System.currentTimeMillis();
		boolean manual = "manual".equalsIgnoreCase(reason);
		if (!manual) {
			long minGapMs = Math.max(12_000L, 4L * requiredChatCooldownMs());
			if (now - lastAutoResyncRequestAtMs < minGapMs || isManualSyncActive()) {
				logEvent("Auto resync suppressed reason=" + (reason == null ? "" : reason));
				return;
			}
			lastAutoResyncRequestAtMs = now;
		}
		if (shouldOpenResyncRecoveryWindow(reason, notify)) {
			expectResyncRepliesUntilMs = Math.max(expectResyncRepliesUntilMs, now + 30_000L);
		}
		int count = manual ? Math.max(1, burstCount) : 1;
		for (int i = 0; i < count; i++) {
			long requestId = Math.max(1L, now + i);
			long knownSinceMs = computeKnownPartyEditWatermarkMs();
			if (knownSinceMs <= 0L) {
				knownSinceMs = Math.max(0L, now - COMPACT_SYNC_RECENT_FALLBACK_WINDOW_MS);
			}
			StringBuilder body = new StringBuilder(16);
			appendCvUnsigned(body, COMPACT_SYNC_SUB_REQ);
			appendCvUnsigned(body, requestId);
			appendCvUnsigned(body, knownSinceMs);
			String payload = buildCompactOpPayload(COMPACT_TYPE_SYNC, COMPACT_LANE_REPAIR, body.toString(), true);
			sendOrQueueControlPayload(mc, payload, false);
		}
		if (notify) {
			notifyClient("Resync requested from linked members.");
		}
		logEvent("Sync request burst=" + count + (reason == null || reason.isBlank() ? "" : (" reason=" + reason)));
	}

	public void onIncomingChat(Component message) {
		if (message == null) {
			return;
		}
		String plain = message.getString();
		if (plain == null || plain.isBlank()) {
			return;
		}
		writeSessionLogLine("RX_RAW " + plain + "\n");
		handleServerBlockWarning(plain);
		handleTransportRejectionWarning(plain);
		long now = System.currentTimeMillis();
		maybeHandlePartyLeaveSignal(plain);
		boolean inviteSignal = maybePromptStartFromInviteSignal(plain, now);
		String upper = plain.toUpperCase(Locale.ROOT);
		String wrappedPayload = extractWrappedWirePayload(plain);
		boolean hasLegacy = upper.contains(PROTOCOL_PREFIX + "|");
		String compactPayload = extractCompactPayload(plain);
		if (compactPayload == null && wrappedPayload != null && !wrappedPayload.isBlank() && isCompactWirePayload(wrappedPayload)) {
			compactPayload = normalizeIncomingCompactPayload(wrappedPayload);
		}
		if (!hasLegacy && wrappedPayload != null && !wrappedPayload.isBlank()) {
			hasLegacy = wrappedPayload.toUpperCase(Locale.ROOT).contains(PROTOCOL_PREFIX + "|");
		}
		if (hasLegacy || compactPayload != null || upper.contains("PARTY")) {
			addRawInboundLine(plain);
		}
		int at = hasLegacy ? upper.indexOf(PROTOCOL_PREFIX) : -1;
		if (at < 0 && compactPayload == null && (wrappedPayload == null || wrappedPayload.isBlank())) {
			if (!hasActiveSession()) {
				if (!inviteSignal) {
					maybePromptStartFromWireHint(plain, now);
				}
			}
			return;
		}
		String payload;
		String senderName;
		if (compactPayload != null) {
			payload = compactPayload;
			int compactAt = plain.indexOf(compactPayload);
			senderName = extractPartySenderName(plain, compactAt >= 0 ? compactAt : 0);
		} else if (wrappedPayload != null && !wrappedPayload.isBlank()) {
			payload = wrappedPayload;
			senderName = extractPartySenderName(plain, Math.max(0, plain.indexOf('W')));
		} else {
			// Chat formatting/plugins can inject whitespace/newlines; payload grammar has no whitespace.
			payload = plain.substring(at).replaceAll("\\s+", "").trim();
			senderName = extractPartySenderName(plain, at);
		}
		if (!hasActiveSession()) {
			maybePromptStartFromPayload(payload, senderName, now);
			return;
		}
		if (!isPartyLinkEnabled() || !isPartyLinkReceiveEnabled()) {
			return;
		}
		handlePayload(payload, senderName, System.currentTimeMillis());
	}

	private void maybeHandlePartyLeaveSignal(String plain) {
		if (!hasActiveSession() || plain == null || plain.isBlank()) {
			return;
		}
		PartyChatMessage partyMsg = parsePartyChatMessage(plain);
		if (partyMsg == null || !PARTY_LEAVE_SIGNAL.equalsIgnoreCase(partyMsg.body)) {
			return;
		}
		String senderName = partyMsg.senderName != null ? partyMsg.senderName.trim() : "";
		if (senderName.isBlank()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (isLocalPlayerName(mc, senderName)) {
			return;
		}
		String node = findKnownPeerNodeByName(senderName);
		if (node == null || node.isBlank()) {
			return;
		}
		removePeerState(node);
		logEvent("Peer leave signal received from " + senderName + " node=" + node);
	}
	private void handleServerBlockWarning(String plain) {
		if (plain == null || plain.isBlank()) {
			return;
		}
		String lower = plain.toLowerCase(Locale.ROOT);
		if (!(lower.contains("message was blocked") && lower.contains("discrimination or violence"))) {
			return;
		}
		long now = System.currentTimeMillis();
		lastRejectReason = "server_block";
		lastRejectAtMs = now;
		pendingAcceptance = false;
		pendingAcceptanceUntilMs = 0L;
		pendingAcceptanceLane = -1;
		pendingAcceptanceSeq = -1L;
		nonConsecutiveRejects = Math.min(12, nonConsecutiveRejects + 1);
		long backoffMs = Math.min(9_000L, 500L + (long) nonConsecutiveRejects * 550L);
		nonRetryBackoffUntilMs = Math.max(nonRetryBackoffUntilMs, now + backoffMs);
		nextSendAtMs = Math.max(nextSendAtMs, nonRetryBackoffUntilMs);
		if (isKnownLane(lastSentCompactLane)) {
			laneNextSendAtMs[lastSentCompactLane] = Math.max(laneNextSendAtMs[lastSentCompactLane], now + backoffMs);
		}
		if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.VIP_FAST) {
			disableVipFastForSession(now, lastRejectReason);
		}
		if (isKnownLane(lastSentCompactLane) && lastSentCompactSeq > 0L) {
			LinkedHashMap<Long, CompactTxFrameState> laneMap = compactPendingTxByLane.get(lastSentCompactLane);
			CompactTxFrameState state = laneMap != null ? laneMap.get(lastSentCompactSeq) : null;
			if (state != null) {
				// Force resend selection to pick this frame immediately on the next tick.
				state.lastSentAtMs = 0L;
			}
			addDoctorEvent("TX_REJECT", lastSentCompactLane, lastSentCompactSeq, localActorCode, payloadType(state != null ? state.payload : ""), "", lastRejectReason);
			logEvent("Transport reject detected reason=" + lastRejectReason + " retry lane=" + laneLabel(lastSentCompactLane) + " seq=" + lastSentCompactSeq + " backoffMs=" + backoffMs);
		} else {
			logEvent("Transport reject detected reason=" + lastRejectReason + " no reliable frame context backoffMs=" + backoffMs);
		}
		armResendSuspend(now, lastRejectReason);
		maybeHandleActiveSyncChunkReject(now, lastRejectReason);
		strictWireModeUntilMs = Math.max(strictWireModeUntilMs, now + STRICT_WIRE_MODE_MS);
		if (now - lastTxAtMs <= 2_500L) {
			rebuildPendingChunksForStrictWire(now);
		}
		logEvent("Server blocked chat payload; strict wire mode enabled for " + STRICT_WIRE_MODE_MS + "ms");
	}

	private void handleTransportRejectionWarning(String plain) {
		if (plain == null || plain.isBlank()) {
			return;
		}
		String lower = plain.toLowerCase(Locale.ROOT);
		boolean similar = lower.contains("cannot repeat similar messages");
		boolean tooFast = lower.contains("sending messages too fast");
		boolean chatUnavailable = lower.contains("chat is not available");
		boolean unknownPcCommand = (lower.contains("unknown or incomplete command") || lower.contains("unknown command"))
			&& lower.contains("pc ");
		boolean muted = lower.contains("muted");
		boolean spam = lower.contains("spam");
		boolean kickedForSpam = lower.contains("kicked") && (spam || tooFast || chatUnavailable);
		if (!(similar || tooFast || chatUnavailable || unknownPcCommand || muted || spam || kickedForSpam)) {
			return;
		}
		long now = System.currentTimeMillis();
		lastRejectReason = similar ? "similar"
			: (chatUnavailable ? "chat_unavailable"
			: (unknownPcCommand ? "command_unavailable"
			: (tooFast ? "too_fast"
			: (muted ? "muted"
			: (kickedForSpam ? "kicked_spam" : "spam")))));
		lastRejectAtMs = now;
		if ((chatUnavailable || unknownPcCommand)
			&& pendingSessionStartValidation
			&& pendingSessionStartAtMs > 0L
			&& now - pendingSessionStartAtMs <= Math.max(20_000L, requiredChatCooldownMs() * 6L)) {
			abortStartSessionDueToUnavailableChat();
			return;
		}
		pendingAcceptance = false;
		pendingAcceptanceUntilMs = 0L;
		pendingAcceptanceLane = -1;
		pendingAcceptanceSeq = -1L;
		nonSimilarityWarnings++;
		nonConsecutiveRejects = Math.min(12, nonConsecutiveRejects + 1);
		long backoffMs = Math.min(9_000L, 500L + (long) nonConsecutiveRejects * 550L);
		nonRetryBackoffUntilMs = Math.max(nonRetryBackoffUntilMs, now + backoffMs);
		nonSimilarityWarningUntilMs = now + Math.max(4_500L, requiredChatCooldownMs() + 1_400L);
		nextSendAtMs = Math.max(nextSendAtMs, nonRetryBackoffUntilMs);
		if (isKnownLane(lastSentCompactLane)) {
			laneNextSendAtMs[lastSentCompactLane] = Math.max(laneNextSendAtMs[lastSentCompactLane], now + backoffMs);
		}
		if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.VIP_FAST && (chatUnavailable || tooFast || spam || similar)) {
			disableVipFastForSession(now, lastRejectReason);
		}
		if (isKnownLane(lastSentCompactLane) && lastSentCompactSeq > 0L) {
			LinkedHashMap<Long, CompactTxFrameState> laneMap = compactPendingTxByLane.get(lastSentCompactLane);
			CompactTxFrameState state = laneMap != null ? laneMap.get(lastSentCompactSeq) : null;
			if (state != null) {
				state.lastSentAtMs = 0L;
			}
			addDoctorEvent("TX_REJECT", lastSentCompactLane, lastSentCompactSeq, localActorCode, payloadType(state != null ? state.payload : ""), "", lastRejectReason);
			logEvent("Transport reject detected reason=" + lastRejectReason + " retry lane=" + laneLabel(lastSentCompactLane) + " seq=" + lastSentCompactSeq + " backoffMs=" + backoffMs);
		} else {
			logEvent("Transport reject detected reason=" + lastRejectReason + " no reliable frame context backoffMs=" + backoffMs);
		}
		armResendSuspend(now, lastRejectReason);
		maybeHandleActiveSyncChunkReject(now, lastRejectReason);
	}

	private boolean isTransportUnstableRejectReason(String reason) {
		if (reason == null || reason.isBlank()) {
			return false;
		}
		return "server_block".equals(reason)
			|| "similar".equals(reason)
			|| "too_fast".equals(reason)
			|| "chat_unavailable".equals(reason)
			|| "command_unavailable".equals(reason)
			|| "kicked_spam".equals(reason)
			|| "spam".equals(reason);
	}

	private void armResendSuspend(long now, String reason) {
		if (!isTransportUnstableRejectReason(reason)) {
			return;
		}
		long suspendMs = RESEND_SUSPEND_ON_REJECT_MS;
		if ("kicked_spam".equals(reason) || "too_fast".equals(reason)) {
			suspendMs = Math.max(suspendMs, 30_000L);
		} else if ("chat_unavailable".equals(reason) || "command_unavailable".equals(reason)) {
			suspendMs = Math.max(suspendMs, 22_000L);
		}
		resendSuspendUntilMs = Math.max(resendSuspendUntilMs, now + suspendMs);
		nextSendAtMs = Math.max(nextSendAtMs, resendSuspendUntilMs);
	}

	private void maybeHandleActiveSyncChunkReject(long now, String reason) {
		if (outgoingIndex <= 0 || outgoingIndex > outgoingChunks.size()) {
			return;
		}
		if (!TYPE_SYNC.equals(outgoingFrameType) && !TYPE_SYNC_DELTA.equals(outgoingFrameType)) {
			return;
		}
		int retryIndex = lastSentSyncChunkIndex >= 0
			? Math.min(lastSentSyncChunkIndex, Math.max(0, outgoingChunks.size() - 1))
			: Math.max(0, outgoingIndex - 1);
		if (outgoingIndex != retryIndex) {
			outgoingIndex = retryIndex;
			progressSentChunks = Math.max(0, Math.min(progressTotalChunks, retryIndex));
		}
		lastChunkSentAtMs = now - CHUNK_INTERVAL_MS;
		if (now - lastSyncChunkRejectAtMs > SYNC_CHUNK_REJECT_RESET_MS) {
			syncChunkRejectStreak = 0;
		}
		lastSyncChunkRejectAtMs = now;
		syncChunkRejectStreak++;
		if (syncChunkRejectStreak < SYNC_CHUNK_REJECT_MAX_STREAK) {
			return;
		}
		String abortedType = outgoingFrameType;
		int remaining = Math.max(0, outgoingChunks.size() - outgoingIndex);
		outgoingChunks.clear();
		outgoingIndex = 0;
		outgoingFrameType = "";
		outgoingQueueStartedAtMs = 0L;
		lastSentSyncChunkIndex = -1;
		syncChunkRejectStreak = 0;
		activeSyncRechunkAttempts = 0;
		lastSyncChunkRejectAtMs = 0L;
		strictWireRebuildNonce = 0L;
		pendingSentStateByRemoteId.clear();
		pendingSentPeerNodes.clear();
		progressActive = false;
		progressTotalChunks = 0;
		progressSentChunks = 0;
		logEvent("Aborted active sync queue after repeated rejects reason=" + reason + " droppedRemaining=" + remaining);
		addDoctorEvent("SYNC_ABORT", COMPACT_LANE_REPAIR, -1L, localActorCode, abortedType, "", "reject_streak");
		notifyClient("Sync paused: chat blocked payloads. Wait a few seconds, then press Sync again.");
	}

	private int maxResendAttemptsForState(CompactTxFrameState state) {
		if (state == null) {
			return RESEND_MAX_ATTEMPTS_DEFAULT;
		}
		CompactParsedFrame parsed = tryParseCompactFrame(state.payload, 0, false);
		boolean actorFrame = parsed != null && (parsed.typeToken == COMPACT_TYPE_ACTOR || parsed.typeToken == COMPACT_TYPE_ACTOR_REQ);
		if (actorFrame) {
			return ACTOR_RESEND_MAX_ATTEMPTS;
		}
		int max = currentCooldownMode() == WwConfig.PartyLinkCooldownMode.NON
			? RESEND_MAX_ATTEMPTS_NON
			: RESEND_MAX_ATTEMPTS_DEFAULT;
		if (isTransportUnstableRejectReason(lastRejectReason)) {
			max = Math.min(max, RESEND_MAX_ATTEMPTS_UNSTABLE);
		}
		return Math.max(2, max);
	}

	private void dropResendFrame(int lane, CompactTxFrameState state, String reason) {
		if (state == null) {
			return;
		}
		long now = System.currentTimeMillis();
		if (!state.expectedPeerNodes.isEmpty()) {
			Set<String> missingPeers = new HashSet<>();
			for (String expectedPeer : state.expectedPeerNodes) {
				if (expectedPeer == null || expectedPeer.isBlank()) {
					continue;
				}
				boolean acked = state.ackPeerNodes.stream().anyMatch(ackedPeer -> peerIdentityMatches(ackedPeer, expectedPeer));
				if (!acked) {
					missingPeers.add(expectedPeer);
				}
			}
			markPeerAckProblem(missingPeers, now);
		}
		markRemoteIdsAckProblem(state.remoteIds, now);
		CompactParsedFrame parsed = tryParseCompactFrame(state.payload, 0, false);
		boolean actorFrame = parsed != null && (parsed.typeToken == COMPACT_TYPE_ACTOR || parsed.typeToken == COMPACT_TYPE_ACTOR_REQ);
		logEvent("Drop resend lane=" + lane + " seq=" + state.seq + " attempts=" + state.sendAttempts + " reason=" + reason);
		addDoctorEvent("RESEND_DROP", lane, state.seq, localActorCode, payloadType(state.payload), "", reason);
		if (pendingAcceptance
			&& pendingAcceptanceLane == lane
			&& pendingAcceptanceSeq > 0L
			&& pendingAcceptanceSeq == state.seq) {
			pendingAcceptance = false;
			pendingAcceptanceUntilMs = 0L;
			pendingAcceptanceLane = -1;
			pendingAcceptanceSeq = -1L;
		}
		if (now - lastResendExhaustedNoticeAtMs >= RESEND_EXHAUSTED_NOTICE_COOLDOWN_MS) {
			lastResendExhaustedNoticeAtMs = now;
			notifyClient("Update not delivered. Press Sync if waypoints are missing.");
		}
		if (actorFrame && hasActiveSession() && isPartyLinkSendEnabled()) {
			// Actor mapping drives receiver head markers; if ACT/ACT_REQ exhausts retries, allow a bounded
			// re-broadcast, but do not reopen an immediate PROFILE spam loop.
			if (now - lastActorRequestResponseAtMs >= 12_000L) {
				lastProfileBroadcastAtMs = 0L;
				lastActorRequestResponseAtMs = now;
				logEvent("ACT resend exhausted; scheduling actor re-broadcast.");
			}
		}
	}

	public String classifyPayloadChatLine(Component message) {
		if (message == null) {
			return "";
		}
		String plain = message.getString();
		if (plain == null || plain.isBlank()) {
			return "";
		}
		String upper = plain.toUpperCase(Locale.ROOT);
		// Some server moderation / anti-spam warnings are triggered by Party Link payloads.
		// Treat them as status lines so Hide payloads can suppress the noise, but do not
		// suppress unrelated warnings that happen long after our last transmit attempt.
		long now = System.currentTimeMillis();
		if (isLikelyPartyLinkPromptCommandError(plain, upper, now)) {
			return "transport";
		}
		if (now - lastTxAtMs <= 30_000L && isLikelyPartyLinkTransportWarning(upper)) {
			return "transport";
		}
		if (upper.contains(PROTOCOL_PREFIX) || upper.contains("WWPL")) {
			return "wire";
		}
		if (isPartyLinkStatusText(plain, upper)) {
			return "status";
		}
		if (now - lastTxAtMs <= 12_000L && looksLikeTransientPartyLinkStatus(upper)) {
			return "status";
		}
		boolean wireHint = hasExplicitWirePrefixHint(plain, upper);
		// Avoid false positives on normal party lines by only running expensive parser
		// when there is an explicit wire prefix hint.
		if (wireHint && extractCompactPayload(plain) != null) {
			return "wire";
		}
		if (wireHint) {
			String decoded = extractWrappedWirePayload(plain);
			if (decoded != null && !decoded.isBlank()) {
				return "wire";
			}
		}
		// Sanitized payloads ("*****") can lose wire markers; only treat them as payload noise near recent TX.
		if (now - lastTxAtMs <= 12_000L && looksLikeSanitizedPayloadLine(plain, upper)) {
			return "wire";
		}
		// Guard heuristic fallback with explicit wire hints so normal party chat lines aren't suppressed.
		if (wireHint) {
			if (looksLikeCompactPayloadFragment(plain, upper)) {
				return "wire";
			}
			if (looksLikeLongWireBlob(plain, upper)) {
				return "wire";
			}
			if (looksLikePartyCipherBlob(plain, upper)) {
				return "wire";
			}
			if (looksLikeBareWireContinuation(plain, upper)) {
				return "wire";
			}
		}
		PartyChatMessage partyMsg = parsePartyChatMessage(plain);
		if (partyMsg != null && looksLikeOpaquePartyWireBody(partyMsg.body)) {
			return "wire";
		}
		return "";
	}

	private static boolean looksLikeOpaquePartyWireBody(String body) {
		if (body == null) {
			return false;
		}
		String trimmed = body.trim();
		if (trimmed.length() < 32 || trimmed.indexOf(' ') >= 0) {
			return false;
		}
		if (!(trimmed.startsWith("WU") || trimmed.startsWith("WWPL") || trimmed.charAt(0) == 'W')) {
			return false;
		}
		int nonAscii = 0;
		int alphaNum = 0;
		for (int i = 0; i < trimmed.length(); i++) {
			char c = trimmed.charAt(i);
			if (c > 127) {
				nonAscii++;
			}
			if (Character.isLetterOrDigit(c)) {
				alphaNum++;
			}
		}
		return nonAscii >= 6 || alphaNum >= Math.max(24, trimmed.length() - 4);
	}

	private static boolean hasExplicitWirePrefixHint(String plain, String upper) {
		if (upper != null && upper.contains("WWPL")) {
			return true;
		}
		if (plain == null || plain.isBlank()) {
			return false;
		}
		String trimmed = plain.trim();
		int colon = trimmed.lastIndexOf(':');
		String tail = colon >= 0 && colon + 1 < trimmed.length() ? trimmed.substring(colon + 1).trim() : trimmed;
		if (tail.length() < 2) {
			return false;
		}
		char first = Character.toUpperCase(tail.charAt(0));
		if (first != 'W') {
			return false;
		}
		char second = Character.toUpperCase(tail.charAt(1));
		return second == COMPACT_TYPE_NON_WRAPPED
			|| isCompactTypeToken(second)
			|| isWireChunkPrefix(second);
	}

	private static boolean isLikelyPartyLinkTransportWarning(String upper) {
		if (upper == null || upper.isBlank()) {
			return false;
		}
		// Hoplite/Proxy warnings that commonly appear when Party Link payloads are blocked.
		if (upper.contains("YOU CANNOT REPEAT SIMILAR MESSAGES")) {
			return true;
		}
		if (upper.contains("SENDING MESSAGES TOO FAST")) {
			return true;
		}
		if (upper.contains("THIS CHAT IS NOT AVAILABLE")) {
			return true;
		}
		if (upper.contains("YOUR MESSAGE WAS BLOCKED") && (upper.contains("DISCRIMINATION") || upper.contains("VIOLENCE"))) {
			return true;
		}
		return false;
	}

	private static boolean looksLikeTransientPartyLinkStatus(String upper) {
		if (upper == null || upper.isBlank()) {
			return false;
		}
		return (upper.contains("APPLYING") && (upper.contains("PAYLOAD") || upper.contains("UPDATE")))
			|| (upper.contains("RETRYING") && (upper.contains("PAYLOAD") || upper.contains("UPDATE")))
			|| upper.contains("AWAITING ACKNOWLEDGEMENT");
	}

	public boolean isPayloadChatLine(Component message) {
		return !classifyPayloadChatLine(message).isBlank();
	}

	private boolean isPartyLinkStatusText(String plain, String upper) {
		if (upper == null || upper.isBlank()) {
			return false;
		}
		PartyChatMessage partyMsg = parsePartyChatMessage(plain);
		if (partyMsg != null && (PARTY_INVITE_SIGNAL.equalsIgnoreCase(partyMsg.body) || PARTY_LEAVE_SIGNAL.equalsIgnoreCase(partyMsg.body))) {
			return true;
		}
		if (upper.contains("[PARTY LINK]")) {
			if (upper.contains("[JOIN]")
				|| upper.contains("ENABLE PARTY LINK")
				|| upper.contains("NOT NOW")
				|| upper.contains("HAS JOINED WWAYPOINTS PARTY LINK")) {
				return false;
			}
			return true;
		}
		if (upper.contains("PARTY LINK")) {
			return upper.contains("PAYLOAD")
				|| upper.contains("APPLYING")
				|| upper.contains("UPDATES")
				|| upper.contains("SHARING PROFILE")
				|| upper.contains("SENDING")
				|| upper.contains("RECEIVING")
				|| upper.contains("SYNC");
		}
		return false;
	}

	public void logSuppressedChatLine(String plain, String reason) {
		// Release build: Party Link diagnostics are disabled.
	}

	public void logLeakedPartyChatLine(String plain) {
		// Release build: Party Link diagnostics are disabled.
	}

	public void requestClearFromUi(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null) {
			return;
		}
		Screen current = mc.screen;
		Component title = Component.literal("Clear Party Link for everyone?");
		Component desc = Component.literal("This clears Party Link waypoints on all linked members.");
		mc.setScreen(new ConfirmScreen(confirmed -> {
			if (confirmed) {
				performClearFromUiConfirmed(mc);
			}
			mc.setScreen(current);
		}, title, desc));
	}

	public void requestClearFromUiConfirmed(Minecraft mc) {
		performClearFromUiConfirmed(mc);
	}

	public void requestClearImmediate(Minecraft mc) {
		performClearFromUiConfirmed(mc);
	}

	private void performClearFromUiConfirmed(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null) {
			return;
		}
		if (!isPartyLinkEnabled()) {
			notifyClient("Feature is OFF.");
			return;
		}
		if (!isPartyLinkSendEnabled()) {
			notifyClient("Send is OFF.");
			return;
		}
		if (!hasActiveSession()) {
			notifyClient("Start Party Link first (/wparty start).");
			return;
		}
		if (!isPartyLinkDimensionAllowed(mc)) {
			notifyClient("Works in Overworld only.");
			return;
		}
		long now = System.currentTimeMillis();
		expireOldState(now);
		// Terminal clear: cancel stale local backlog first, then enqueue reliable Q.
		applyLocalClearCommit(now);
		String clearPayload = buildCompactOpPayload(COMPACT_TYPE_CLEAR, COMPACT_LANE_FOREGROUND, "", true);
		sendOrQueueControlPayload(mc, clearPayload, true);
		queueProfileBroadcast(mc, "post_clear_local", true);
		int peerCount = activePeerNames(now).size();
		notifyClient("Clearing Party Link for " + peerCount + " linked member" + (peerCount == 1 ? "" : "s") + ".");
		logEvent("Local clear commit (terminal Q)");
	}

	public boolean confirmMostRecentIncomingClear(Minecraft mc) {
		if (mc == null || mc.player == null || mc.level == null || !isPartyLinkEnabled()) {
			return false;
		}
		long now = System.currentTimeMillis();
		IncomingClearRequest newest = null;
		for (IncomingClearRequest req : incomingClearById.values()) {
			if (req == null || req.requestId == null || req.requestId.isBlank()) {
				continue;
			}
			if (now - req.atMs > CLEAR_TIMEOUT_MS) {
				continue;
			}
			if (!hasActiveSession()) {
				continue;
			}
			if (req.requesterNode == null || req.requesterNode.equals(localNodeId)) {
				continue;
			}
			if (newest == null || req.atMs > newest.atMs) {
				newest = req;
			}
		}
		if (newest == null) {
			return false;
		}
		sendOrQueueControlPayload(mc, buildPayload(TYPE_CLR_ACK, localNodeId, activeSessionId, newest.requesterNode, newest.requestId));
		notifyClient("Clear confirmed: " + newest.requestId);
		incomingClearById.remove(newest.requestId);
		return true;
	}

	public boolean confirmRequestFromCommand(String requestId) {
		if (requestId == null || requestId.isBlank()) {
			notifyClient("Clear confirmations are automatic.");
			return false;
		}
		long now = System.currentTimeMillis();
		IncomingClearRequest req = incomingClearById.get(requestId);
		if (req == null || now - req.atMs > CLEAR_TIMEOUT_MS) {
			notifyClient("Request not found or expired.");
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.level == null || !isPartyLinkEnabled()) {
			notifyClient("Confirmation unavailable right now.");
			return false;
		}
		if (!hasActiveSession()) {
			notifyClient("Start Party Link first (/wparty start).");
			return false;
		}
		sendOrQueueControlPayload(mc, buildPayload(TYPE_CLR_ACK, localNodeId, activeSessionId, req.requesterNode, req.requestId));
		notifyClient("Clear confirmed: " + requestId);
		incomingClearById.remove(requestId);
		return true;
	}

	public void clearPartyLinkDataNow() {
		WaypointManager mgr = wWaypointsClient.waypointManager;
		List<Waypoint> toRemove = new ArrayList<>();
		Waypoint folder = findPartyFolder(mgr);
		if (folder != null) {
			List<Waypoint> members = mgr.getFolderMembers(folder.getId());
			if (members != null) {
				for (Waypoint member : members) {
					if (member != null) {
						toRemove.add(member);
					}
				}
			}
		}
		for (Waypoint wp : mgr.getWaypoints()) {
			if (wp == null) {
				continue;
			}
			if (isPartyLinkManaged(wp)) {
				toRemove.add(wp);
			}
		}
		if (toRemove.isEmpty()) {
			return;
		}
		Set<String> removed = new HashSet<>();
		for (Waypoint wp : toRemove) {
			if (wp == null || wp.getId() == null || !removed.add(wp.getId())) {
				continue;
			}
			mgr.removeWaypoint(wp);
		}
		wWaypointsClient.saveWaypoints();
		requestWaypointListScreenRefresh();
	}

	private void detachPartyLinkLocalDataNow() {
		WaypointManager mgr = wWaypointsClient.waypointManager;
		if (mgr == null) {
			return;
		}
		Waypoint folder = findPartyFolder(mgr);
		String partyFolderId = folder != null ? folder.getId() : null;
		if ((partyFolderId == null || partyFolderId.isBlank()) && mgr.getWaypoints().stream().noneMatch(this::isPartyLinkManaged)) {
			return;
		}
		boolean changed = false;
		Set<String> removed = new HashSet<>();
		for (Waypoint wp : new ArrayList<>(mgr.getWaypoints())) {
			if (wp == null || wp.getId() == null) {
				continue;
			}
			if (isPartyLinkManaged(wp)) {
				if (removed.add(wp.getId())) {
					mgr.removeWaypoint(wp);
					changed = true;
				}
				continue;
			}
			if (partyFolderId != null && !partyFolderId.isBlank() && isInPartyFolderScope(wp, mgr, partyFolderId)) {
				if (partyFolderId.equals(mgr.getFolderIdForWaypoint(wp.getId()))) {
					mgr.removeWaypointFromFolder(wp.getId());
					changed = true;
				}
				clearPartyLinkMetadata(wp);
			}
		}
		if (folder != null) {
			mgr.removeWaypoint(folder);
			changed = true;
		}
		if (changed) {
			clearWaypointSendingMarkers();
			wWaypointsClient.saveWaypoints();
			requestWaypointListScreenRefresh();
		}
	}

	private void clearPartyLinkMetadata(Waypoint waypoint) {
		if (waypoint == null) {
			return;
		}
		waypoint.setPartyLastEditor("", "", "", 0L);
		waypoint.setPartyLastChangeSummary("");
	}

	private void requestWaypointListScreenRefresh() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return;
		}
		mc.execute(() -> {
			if (mc.screen instanceof com.wwaypoints.client.screen.WaypointListScreen screen) {
				screen.requestRefresh();
			}
		});
	}

	private static boolean isCompactWirePayload(String payload) {
		if (payload == null || payload.length() < 2) {
			return false;
		}
		if (Character.toUpperCase(payload.charAt(0)) != COMPACT_PREFIX) {
			return false;
		}
		char t = Character.toUpperCase(payload.charAt(1));
		// Compact op token, NON wrapper, or compact wire chunk wrapper.
		if (t == COMPACT_TYPE_NON_WRAPPED || isCompactTypeToken(t)) {
			return true;
		}
		// Wire-wrapped compact frames always use a chunk prefix after the leading 'W'.
		// Note: wire prefix 'N' is reserved for the NON wrapper token; we never emit "WN" as a wire chunk.
		return t == WIRE_CHUNK_PREFIX_SAFE.charAt(0)
			|| t == WIRE_CHUNK_PREFIX_SHIELDED.charAt(0)
			|| t == WIRE_CHUNK_PREFIX_HEX.charAt(0)
			|| t == WIRE_CHUNK_PREFIX_DECIMAL.charAt(0);
	}

	private void handlePayload(String payload, String senderName, long now) {
		if (payload != null && !payload.isBlank() && isCompactWirePayload(payload)) {
			handleCompactPayload(payload, senderName, now);
			return;
		}
		String[] parts = payload.split("\\|", -1);
		if (parts.length < 3 || !PROTOCOL_PREFIX.equalsIgnoreCase(parts[0])) {
			return;
		}
		String type = decodeTypeToken(parts[1]);
		String node = parts[2];
		if (node == null || node.isBlank()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (isLikelyLocalSenderEcho(mc, senderName, node)) {
			return;
		}
		if (senderName != null && !senderName.isBlank() && !isLocalPlayerName(mc, senderName)) {
			rememberPeerDisplayNameHint(node, senderName);
		}
		if (TYPE_SESS.equals(type) || TYPE_JOIN.equals(type) || TYPE_STOP.equals(type)) {
			String sessionId = parts.length >= 4 ? sanitizeSessionId(parts[3]) : GLOBAL_SESSION_ID;
			Boolean autoMode = parts.length >= 5 ? parseModeToken(parts[4]) : null;
			String inviterName = parts.length >= 6 ? decodeSafeString(parts[5]) : "";
			if (inviterName != null && !inviterName.isBlank()) {
				rememberPeerDisplayNameHint(node, inviterName);
			}
			handleSessionControl(type, node, sessionId, autoMode, inviterName);
			return;
		}
		if (TYPE_HELLO.equals(type)) {
			handleHello(parts, senderName);
			return;
		}
		if (TYPE_PROFILE.equals(type)) {
			handleProfileChunk(parts, now);
			return;
		}
		if (parts.length < 4) {
			return;
		}
		String sessionId = sanitizeSessionId(parts[3]);
		if (!hasActiveSession()) {
			return;
		}
		if (!sessionId.isBlank() && !GLOBAL_SESSION_ID.equals(sessionId) && !"GLOBAL".equals(sessionId)) {
			return;
		}
		notePeerResponsive(node, now, true);
		logEvent("RX " + type + " from " + displayNode(node));
		lastRxAtMs = now;
		lastRxPayloadPreview = previewPayload(payload);
		if (TYPE_PING.equals(type)) {
			rxPingCount++;
			peerProbeReplyAtMs.put(node, now);
		} else if (TYPE_SYNC_REQ.equals(type)) {
			rxPingCount++;
		} else if (TYPE_SYNC.equals(type)
			|| TYPE_SYNC_DELTA.equals(type)
			|| TYPE_CREATE_DIRECT.equals(type)
			|| TYPE_DELETE_DIRECT.equals(type)
			|| TYPE_ITEM_PATCH_DIRECT.equals(type)
			|| TYPE_CLUMP_PATCH_DIRECT.equals(type)
			|| TYPE_MOVE_DIRECT.equals(type)
			|| TYPE_OPS.equals(type)
			|| TYPE_PROFILE.equals(type)) {
			rxSyncChunkCount++;
		} else if (TYPE_CLR_REQ.equals(type)) {
			rxClearReqCount++;
		} else if (TYPE_CLR_ACK.equals(type)) {
			rxClearAckCount++;
		} else if (TYPE_CLR_COMMIT.equals(type)) {
			rxClearCommitCount++;
		}
		if (node.equals(localNodeId)) {
			return;
		}
		switch (type) {
			case TYPE_SYNC_DELTA -> {
				logCompatibilityPathHit("sync_delta_frame");
				handleSyncChunk(parts, type, now);
			}
			case TYPE_PING -> handlePing(parts, sessionId);
			case TYPE_SYNC_REQ -> {
				logCompatibilityPathHit("sync_req_frame");
				handleSyncRequest(parts, now);
			}
			case TYPE_SYNC -> handleSyncChunk(parts, type, now);
			case TYPE_CREATE_DIRECT -> handleDirectCreate(parts, node);
			case TYPE_DELETE_DIRECT -> handleDirectDelete(parts, node);
			case TYPE_ITEM_PATCH_DIRECT -> handleDirectItemPatch(parts, node);
			case TYPE_CLUMP_PATCH_DIRECT -> handleDirectClumpPatch(parts, node);
			case TYPE_MOVE_DIRECT -> handleDirectMove(parts, node);
			case TYPE_OPS -> {
				logCompatibilityPathHit("ops_frame");
				handleBundledOps(parts, node);
			}
			case TYPE_PROFILE -> handleProfileChunk(parts, now);
			case TYPE_CLR_REQ -> handleClearRequest(parts, sessionId, now);
			case TYPE_CLR_ACK -> handleClearAck(parts);
			case TYPE_CLR_COMMIT -> handleClearCommit(parts);
			default -> { }
		}
	}

	private void handleCompactPayload(String payload, String senderName, long now) {
		String normalizedPayload = normalizeIncomingCompactPayload(payload);
		if (normalizedPayload == null || normalizedPayload.isBlank()) {
			return;
		}
		CompactParsedFrame frame = tryParseCompactFrame(normalizedPayload, 0, true);
		if (frame == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (frame.actorCode == localActorCode) {
			LinkedHashMap<Long, CompactTxFrameState> localLane = compactPendingTxByLane.get(frame.lane);
			boolean knownLocalSeq = frame.seq > 0L && localLane != null && localLane.containsKey(frame.seq);
			if (knownLocalSeq || senderName == null || senderName.isBlank() || isLocalPlayerName(mc, senderName)) {
				return;
			}
		}
		if (senderName != null && !senderName.isBlank() && !isLocalPlayerName(mc, senderName)) {
			String actorNode = "actor:" + frame.actorCode;
			rememberPeerDisplayNameHint(actorNode, senderName);
		}
		String peerNode = "actor:" + frame.actorCode;
		SenderIdentity knownSender = compactActorByCode.get(frame.actorCode);
		if (knownSender != null && knownSender.nodeId != null && !knownSender.nodeId.isBlank()) {
			peerNode = knownSender.nodeId;
		}
		applyCompactAckEntries(frame.ackEntries, peerNode);
		if (!hasActiveSession()) {
			return;
		}
		if (frame.session != compactSessionNumeric()) {
			return;
		}
		if (frame.actorCode != localActorCode && !isLikelyLocalNode(peerNode)) {
			notePeerResponsive(peerNode, now, true);
			pendingSessionStartValidation = false;
			pendingSessionStartAtMs = 0L;
			pendingSessionStartUntilMs = 0L;
		}
		lastRxAtMs = now;
		lastRxPayloadPreview = previewPayload(payload);
		if (frame.typeToken == COMPACT_TYPE_ACK) {
			return;
		}
		if (frame.typeToken != COMPACT_TYPE_ACTOR
			&& frame.typeToken != COMPACT_TYPE_ACTOR_REQ
			&& !compactActorByCode.containsKey(frame.actorCode)) {
			maybeRequestCompactActor(mc, frame.actorCode, now);
		}
			String dedupeKey = frame.session + ":" + frame.lane + ":" + frame.seq + ":" + frame.actorCode;
			if (compactDedupeKeys.contains(dedupeKey)) {
				CompactLaneRxState lane = compactRxByLaneByActor
					.computeIfAbsent(frame.lane, k -> new HashMap<>())
					.computeIfAbsent(frame.actorCode, k -> new CompactLaneRxState());
				lane.ackDirty = true;
				return;
			}
		compactDedupeKeys.add(dedupeKey);
		while (compactDedupeKeys.size() > 16_384) {
			String first = compactDedupeKeys.iterator().next();
			compactDedupeKeys.remove(first);
		}
		CompactLaneRxState lane = compactRxByLaneByActor
			.computeIfAbsent(frame.lane, k -> new HashMap<>())
			.computeIfAbsent(frame.actorCode, k -> new CompactLaneRxState());
		if (reconnectRxFastForwardUntilMs > now
			&& lane.buffered.isEmpty()
			&& frame.seq > lane.nextSeq) {
			lane.nextSeq = frame.seq;
			lane.gapExpectedSeq = 0L;
			lane.gapSinceMs = 0L;
			logEvent("Fast-forwarded lane=" + laneLabel(frame.lane)
				+ " actor=" + frame.actorCode
				+ " to seq=" + frame.seq
				+ " after reconnect window.");
		}
		if ((frame.typeToken == COMPACT_TYPE_ACTOR || frame.typeToken == COMPACT_TYPE_ACTOR_REQ)
			&& lane.nextSeq == 1L
			&& lane.buffered.isEmpty()
				&& frame.seq > 1L) {
			lane.nextSeq = frame.seq;
			logEvent("Fast-forwarded actor lane to seq=" + frame.seq + " to resolve late-join identity mapping.");
		}
		if (frame.seq < lane.nextSeq) {
			lane.ackDirty = true;
			return;
		}
		lane.buffered.putIfAbsent(frame.seq, frame);
		lane.ackDirty = true;
		maybeFastForwardStalledCompactLane(lane, frame, now);
		drainCompactLane(lane, senderName);
		if (payloadProgressEnabled() && mc != null && mc.player != null) {
			SenderIdentity sender = resolveCompactSender(frame.actorCode, senderName);
			String from = sender != null && sender.name != null && !sender.name.isBlank()
				? sender.name
				: displayNode(sender != null ? sender.nodeId : ("actor:" + frame.actorCode));
			showReceiveProgress(mc, from, 1, 1, true, false);
		}
		rxSyncChunkCount++;
	}

	private void drainCompactLane(CompactLaneRxState lane, String senderName) {
		if (lane == null) {
			return;
		}
		while (true) {
			CompactParsedFrame frame = lane.buffered.remove(lane.nextSeq);
			if (frame == null) {
				break;
			}
			SenderIdentity sender = resolveCompactSender(frame.actorCode, senderName);
			applyCompactFrame(frame, sender);
			if (isKnownLane(frame.lane)) {
				laneAppliedCount[frame.lane]++;
				laneLastAppliedSeq[frame.lane] = Math.max(laneLastAppliedSeq[frame.lane], frame.seq);
			}
			lane.nextSeq++;
		}
		if (lane.buffered.containsKey(lane.nextSeq)) {
			lane.gapExpectedSeq = 0L;
			lane.gapSinceMs = 0L;
		}
	}

	private void maybeFastForwardStalledCompactLane(CompactLaneRxState lane, CompactParsedFrame frame, long now) {
		if (lane == null || frame == null || lane.buffered.isEmpty()) {
			return;
		}
		// Never fast-forward mutation/sync lanes. Missing frames must be healed by ACK/resend to
		// preserve deterministic apply order and avoid snapshot chunk loss during manual Sync.
		if (frame.typeToken != COMPACT_TYPE_ACTOR && frame.typeToken != COMPACT_TYPE_ACTOR_REQ) {
			return;
		}
		if (lane.buffered.containsKey(lane.nextSeq)) {
			lane.gapExpectedSeq = 0L;
			lane.gapSinceMs = 0L;
			return;
		}
		long minBufferedSeq = Long.MAX_VALUE;
		for (Long seq : lane.buffered.keySet()) {
			if (seq == null || seq <= lane.nextSeq) {
				continue;
			}
			if (seq < minBufferedSeq) {
				minBufferedSeq = seq;
			}
		}
		if (minBufferedSeq == Long.MAX_VALUE) {
			lane.gapExpectedSeq = 0L;
			lane.gapSinceMs = 0L;
			return;
		}
		if (lane.gapExpectedSeq != lane.nextSeq || lane.gapSinceMs <= 0L) {
			lane.gapExpectedSeq = lane.nextSeq;
			lane.gapSinceMs = now;
			return;
		}
		long waitMs = reconnectRxFastForwardUntilMs > now
			? RX_GAP_FAST_FORWARD_RECONNECT_MS
			: RX_GAP_FAST_FORWARD_MS;
		if (now - lane.gapSinceMs < waitMs) {
			return;
		}
		long previousExpected = lane.nextSeq;
		lane.nextSeq = minBufferedSeq;
		lane.gapExpectedSeq = 0L;
		lane.gapSinceMs = 0L;
		lane.ackDirty = true;
		String laneText = laneLabel(frame.lane);
		logEvent("RX gap recovery lane=" + laneText
			+ " actor=" + frame.actorCode
			+ " from=" + previousExpected
			+ " to=" + minBufferedSeq
			+ " buffered=" + lane.buffered.size()
			+ " waitMs=" + waitMs);
		addDoctorEvent("RX_GAP_RECOVER", frame.lane, minBufferedSeq, frame.actorCode, "", "", Long.toString(waitMs));
	}

	private void handleCompactActor(CompactParsedFrame frame, String senderName) {
		CharVarReader reader = new CharVarReader(frame.body, 0);
		int announcedActor = (int) readCvUnsigned(reader, -1L);
		String uuidToken = readCvBlob(reader);
		String nameToken = readCvBlob(reader);
		if (announcedActor <= 0 || uuidToken == null || nameToken == null) {
			return;
		}
		String uuid = normalizeUuidString(decodeRemoteIdToken(uuidToken));
		String name = decodeSafeString(nameToken);
		if ((name == null || name.isBlank()) && senderName != null && !senderName.isBlank()) {
			name = senderName;
		}
		rememberCompactActor(announcedActor, uuid, name, "actor:" + announcedActor);
		if (uuid != null && !uuid.isBlank()) {
			rememberPeerProfile("actor:" + announcedActor, uuid, name);
			maybeWarmPeerSkinFromMojang("actor:" + announcedActor, uuid, name, System.currentTimeMillis());
		}
		announceSessionJoinNotice(announcedActor, name);
		String peerNode = "actor:" + announcedActor;
		SenderIdentity sender = compactActorByCode.get(announcedActor);
		if (sender != null && sender.nodeId != null && !sender.nodeId.isBlank()) {
			peerNode = sender.nodeId;
		}
		String pendingReason = pendingWelcomeSyncReasonByPeer.remove(canonicalPeerKey(peerNode));
		if (pendingReason != null && hasActiveSession() && announcedActor != localActorCode) {
			maybeQueueWelcomeResync(Minecraft.getInstance(), peerNode, pendingReason);
		}
	}

	private void announceSessionJoinNotice(int actorCode, String preferredName) {
		if (!hasActiveSession() || actorCode <= 0) {
			return;
		}
		SenderIdentity sender = compactActorByCode.get(actorCode);
		String senderNode = sender != null ? sender.nodeId : "";
		if (senderNode != null && !senderNode.isBlank() && !sessionJoinAnnouncedNodes.add(senderNode)) {
			sessionJoinAnnouncedActors.add(actorCode);
			return;
		}
		if (!sessionJoinAnnouncedActors.add(actorCode)) {
			return;
		}
		String name = preferredName;
		if (name == null || name.isBlank()) {
			name = sender != null ? sender.name : "";
		}
		name = resolvePartyMemberName(name, senderNode, "A party member");
		long now = System.currentTimeMillis();
		// During the first few seconds after joining, collapse per-peer join spam into one summary line.
		if (joinSummaryActive && now <= joinSummaryCollectUntilMs) {
			if (actorCode != localActorCode) {
				joinSummaryNames.add(name);
			}
			logEvent("JOIN_SUMMARY collect actor=" + actorCode + " name=" + name);
			return;
		}
		notifyClientAlways(name + " has joined wWaypoints party link.");
		if (shouldPlayReceiveSounds() && actorCode != localActorCode) {
			playNotifyDing();
		}
		logEvent("JOIN_NOTICE actor=" + actorCode + " name=" + name);
	}

	private void announceSessionJoinNoticeForNode(String node, String preferredName) {
		if (!hasActiveSession() || node == null || node.isBlank() || node.equals(localNodeId)) {
			return;
		}
		if (!sessionJoinAnnouncedNodes.add(node)) {
			return;
		}
		String name = resolvePartyMemberName(preferredName, node, "A party member");
		long now = System.currentTimeMillis();
		if (joinSummaryActive && now <= joinSummaryCollectUntilMs) {
			joinSummaryNames.add(name);
			logEvent("JOIN_SUMMARY collect node=" + node + " name=" + name);
			return;
		}
		notifyClientAlways(name + " has joined wWaypoints party link.");
		if (shouldPlayReceiveSounds()) {
			playNotifyDing();
		}
		logEvent("JOIN_NOTICE node=" + node + " name=" + name);
	}

	private void maybeFlushJoinSummary(long now) {
		if (!joinSummaryActive || now < joinSummaryCollectUntilMs) {
			return;
		}
		joinSummaryActive = false;
		joinSummaryCollectUntilMs = 0L;
		if (joinSummaryNames.isEmpty()) {
			Set<String> seenNames = new HashSet<>();
			for (String node : knownSessionPeerNodes(now)) {
				if (node == null || node.isBlank() || isLikelyLocalNode(node)) {
					continue;
				}
				if (computePeerSessionState(node, now) == SessionMemberState.LEFT_SESSION) {
					continue;
				}
				String name = resolvePartyMemberName(null, node, null);
				if (name != null && !name.isBlank() && seenNames.add(name.toLowerCase(Locale.ROOT))) {
					joinSummaryNames.add(name);
				}
			}
		}
		if (joinSummaryNames.isEmpty()) {
			Set<String> seenNames = new HashSet<>();
			for (Map.Entry<Integer, SenderIdentity> entry : compactActorByCode.entrySet()) {
				if (entry == null || entry.getKey() == null) {
					continue;
				}
				int actorCode = entry.getKey();
				if (actorCode <= 0 || actorCode == localActorCode) {
					continue;
				}
				SenderIdentity sender = entry.getValue();
				String name = sender != null ? sender.name : null;
				if (name == null || name.isBlank()) {
					name = displayNode(sender != null ? sender.nodeId : ("actor:" + actorCode));
				}
				if (name != null && !name.isBlank() && seenNames.add(name.toLowerCase(Locale.ROOT))) {
					joinSummaryNames.add(name);
				}
			}
		}
		if (joinSummaryNames.isEmpty() && pendingSessionStartValidation && hasActiveSession()) {
			delayJoinSummaryWindow(now, "awaiting_peer_validation");
			return;
		}
		if (joinSummaryNames.isEmpty()) {
			joinSummaryNames.clear();
			lastManualInviteAtMs = 0L;
			notifyClientAlways("wWaypoints Party Link started alone.");
			logEvent("JOIN_SUMMARY flushed alone");
			return;
		}
		String names = String.join(", ", joinSummaryNames);
		joinSummaryNames.clear();
		lastManualInviteAtMs = 0L;
		notifyClientAlways("wWaypoints Party Link started with " + names + ".");
		logEvent("JOIN_SUMMARY flushed names=" + names);
	}

	public void maybeWarmPeerSkinFromMojang(String node, String uuid, String name) {
		maybeWarmPeerSkinFromMojang(node, uuid, name, System.currentTimeMillis());
	}

	private void maybeWarmPeerSkinFromMojang(String node, String uuid, String name, long now) {
		if (node == null || node.isBlank()) {
			return;
		}
		String normalizedUuid = normalizeUuidString(uuid);
		if (normalizedUuid == null || normalizedUuid.isBlank()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		PeerProfile existing = peerProfileByUuid.get(normalizedUuid);
		if (existing != null && existing.texturesValue != null && !existing.texturesValue.isBlank()) {
			return;
		}
		long nextAllowed = mojangSkinFetchCooldownUntilMs.getOrDefault(normalizedUuid, 0L);
		if (now < nextAllowed) {
			return;
		}
		if (!mojangSkinFetchInFlight.add(normalizedUuid)) {
			return;
		}
		mojangSkinFetchCooldownUntilMs.put(normalizedUuid, now + MOJANG_SKIN_FETCH_COOLDOWN_MS);
		CompletableFuture.runAsync(() -> {
			MojangSkinProperties props = fetchMojangSkinTextures(normalizedUuid);
			if (props == null || props.value == null || props.value.isBlank()) {
				return;
			}
			Minecraft client = Minecraft.getInstance();
			if (client != null) {
				client.execute(() -> {
					rememberPeerProfile(node, normalizedUuid, name != null ? name : "", props.value, props.signature, System.currentTimeMillis());
				});
			}
		}).whenComplete((ignored, err) -> {
			Minecraft client = Minecraft.getInstance();
			if (client != null) {
				client.execute(() -> mojangSkinFetchInFlight.remove(normalizedUuid));
			} else {
				mojangSkinFetchInFlight.remove(normalizedUuid);
			}
		});
	}

	private static final class MojangSkinProperties {
		private final String value;
		private final String signature;

		private MojangSkinProperties(String value, String signature) {
			this.value = value != null ? value : "";
			this.signature = signature != null ? signature : "";
		}
	}

	private static MojangSkinProperties fetchMojangSkinTextures(String normalizedUuid) {
		if (normalizedUuid == null || normalizedUuid.isBlank()) {
			return null;
		}
		String compactUuid = normalizedUuid.replace("-", "");
		if (compactUuid.length() != 32) {
			return null;
		}
		String url = "https://sessionserver.mojang.com/session/minecraft/profile/" + compactUuid;
		HttpURLConnection conn = null;
		try {
			conn = (HttpURLConnection) new URL(url).openConnection();
			conn.setConnectTimeout(MOJANG_SKIN_FETCH_TIMEOUT_MS);
			conn.setReadTimeout(MOJANG_SKIN_FETCH_TIMEOUT_MS);
			conn.setRequestMethod("GET");
			conn.setRequestProperty("User-Agent", "wWaypoints-PartyLink");
			int code = conn.getResponseCode();
			if (code < 200 || code >= 300) {
				return null;
			}
			try (InputStream in = conn.getInputStream()) {
				String body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
				if (body == null || body.isBlank()) {
					return null;
				}
				JsonObject json = JsonParser.parseString(body).getAsJsonObject();
				if (json == null || !json.has("properties")) {
					return null;
				}
				JsonArray props = json.getAsJsonArray("properties");
				if (props == null) {
					return null;
				}
				for (int i = 0; i < props.size(); i++) {
					if (!props.get(i).isJsonObject()) {
						continue;
					}
					JsonObject prop = props.get(i).getAsJsonObject();
					String name = prop.has("name") ? prop.get("name").getAsString() : "";
					if (!"textures".equalsIgnoreCase(name)) {
						continue;
					}
					String value = prop.has("value") ? prop.get("value").getAsString() : "";
					String sig = prop.has("signature") ? prop.get("signature").getAsString() : "";
					if (value == null || value.isBlank()) {
						return null;
					}
					return new MojangSkinProperties(value, sig);
				}
			}
		} catch (Exception ignored) {
		} finally {
			if (conn != null) {
				try {
					conn.disconnect();
				} catch (Exception ignored) {
				}
			}
		}
		return null;
	}

	private void maybeRequestCompactActor(Minecraft mc, int actorCode, long now) {
		if (mc == null || mc.player == null || mc.level == null || actorCode <= 0 || !isPartyLinkSendEnabled()) {
			return;
		}
		long nextAllowedAt = compactActorRequestCooldownMs.getOrDefault(actorCode, 0L);
		if (now < nextAllowedAt) {
			return;
		}
		StringBuilder body = new StringBuilder(12);
		appendCvUnsigned(body, actorCode);
		String payload = buildCompactOpPayload(COMPACT_TYPE_ACTOR_REQ, COMPACT_LANE_REPAIR, body.toString(), true);
		sendOrQueueControlPayload(mc, payload, false);
		compactActorRequestCooldownMs.put(actorCode, now + 4_000L);
		logEvent("Requested ACT for actorCode=" + actorCode);
	}

	public void requestActorDependencyForMarker(String nodeToken) {
		if (nodeToken == null || nodeToken.isBlank()) {
			return;
		}
		int actorCode = actorCodeFromNodeToken(nodeToken);
		if (actorCode <= 0 || compactActorByCode.containsKey(actorCode)) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		maybeRequestCompactActor(mc, actorCode, System.currentTimeMillis());
	}

	private int actorCodeFromNodeToken(String node) {
		if (node == null || node.isBlank()) {
			return -1;
		}
		String trimmed = node.trim();
		if (!trimmed.regionMatches(true, 0, "actor:", 0, 6)) {
			return -1;
		}
		try {
			int code = Integer.parseInt(trimmed.substring(6).trim());
			return code > 0 ? code : -1;
		} catch (Exception ignored) {
			return -1;
		}
	}

	private void requestMissingActorDependencies(Minecraft mc, long now) {
		if (mc == null || mc.player == null || !hasActiveSession() || !isPartyLinkSendEnabled()) {
			return;
		}
		if (now - lastMissingActorScanAtMs < MISSING_ACTOR_SCAN_INTERVAL_MS) {
			return;
		}
		lastMissingActorScanAtMs = now;
		WaypointManager mgr = wWaypointsClient.waypointManager;
		if (mgr == null) {
			return;
		}
		int requested = 0;
		for (Waypoint waypoint : mgr.getWaypoints()) {
			if (waypoint == null || !wWaypointsClient.isInPartyLinkFolder(waypoint)) {
				continue;
			}
			String uuid = waypoint.getPartyLastEditorUuid();
			if (uuid != null && !uuid.isBlank()) {
				continue;
			}
			int actorCode = actorCodeFromNodeToken(waypoint.getPartyLastEditorNode());
			if (actorCode <= 0 || compactActorByCode.containsKey(actorCode)) {
				continue;
			}
			maybeRequestCompactActor(mc, actorCode, now);
			requested++;
			if (requested >= 2) {
				break;
			}
		}
	}

	private void handleCompactActorRequest(String body) {
		CharVarReader reader = new CharVarReader(body, 0);
		int wantedActor = (int) readCvUnsigned(reader, -1L);
		if (wantedActor <= 0 || wantedActor != localActorCode || !hasActiveSession()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		long now = System.currentTimeMillis();
		if (now - lastActorRequestResponseAtMs < 8_000L) {
			return;
		}
		lastActorRequestResponseAtMs = now;
		queueProfileBroadcast(mc, "actor_req", true);
	}

	private void applyCompactFrame(CompactParsedFrame frame, SenderIdentity sender) {
		switch (frame.typeToken) {
			case COMPACT_TYPE_ACTOR -> handleCompactActor(frame, sender != null ? sender.name : "");
			case COMPACT_TYPE_ACTOR_REQ -> handleCompactActorRequest(frame.body);
			case COMPACT_TYPE_CREATE -> applyCompactCreate(frame.body, sender);
			case COMPACT_TYPE_DELETE -> applyCompactDelete(frame.body, sender);
			case COMPACT_TYPE_PATCH -> applyCompactPatch(frame.body, sender);
			case COMPACT_TYPE_CLUMP_PATCH -> applyCompactClumpPatch(frame.body, sender);
			case COMPACT_TYPE_MOVE -> applyCompactMove(frame.body, sender);
			case COMPACT_TYPE_CLEAR -> applyCompactClear(sender);
			case COMPACT_TYPE_SYNC -> handleCompactSync(frame, sender);
			default -> { }
		}
	}

	private void applyCompactCreate(String body, SenderIdentity sender) {
		CharVarReader reader = new CharVarReader(body, 0);
		String remoteToken = readCvBlob(reader);
		int typeOrdinal = (int) readCvUnsigned(reader, 0L);
		int x = (int) readCvSigned(reader, 0L);
		int y = (int) readCvSigned(reader, 64L);
		int z = (int) readCvSigned(reader, 0L);
		int color = (int) readCvUnsigned(reader, 0xFFFFFFL) & 0xFFFFFF;
		int createMask = (int) readCvUnsigned(reader, 0L);
		if (remoteToken == null || remoteToken.isBlank()) {
			return;
		}
		String remoteId = decodeRemoteIdToken(remoteToken);
		Waypoint.Type type = typeFromOrdinal(typeOrdinal);
		String iconId = "minecraft:grass_block";
		boolean hidden = false;
		int display = Waypoint.DisplayMode.BOTH.ordinal();
		int label = Waypoint.LabelType.INITIAL.ordinal();
		int iconMode = Waypoint.IconLabelMode.BLOCK.ordinal();
		String parent = null;
		int collapse = Integer.MIN_VALUE;
		int renderThrough = -1;
		String name = "";
		String clumpOffsets = SAFE_EMPTY;
		if ((createMask & CREATE_NAME) != 0) {
			String token = readCvBlob(reader);
			name = token == null ? "" : decodeSafeString(token);
		}
		if ((createMask & CREATE_ICON) != 0) {
			String token = readCvBlob(reader);
			String parsedIcon = token == null ? "" : decodeSafeString(token);
			if (parsedIcon != null && !parsedIcon.isBlank()) {
				iconId = parsedIcon;
			}
		}
		if ((createMask & CREATE_HIDDEN) != 0) {
			hidden = readCvUnsigned(reader, 0L) == 1L;
		}
		if ((createMask & CREATE_DISPLAY) != 0) {
			display = (int) readCvUnsigned(reader, Waypoint.DisplayMode.BOTH.ordinal());
		}
		if ((createMask & CREATE_LABEL) != 0) {
			label = (int) readCvUnsigned(reader, Waypoint.LabelType.INITIAL.ordinal());
		}
		if ((createMask & CREATE_ICON_MODE) != 0) {
			iconMode = (int) readCvUnsigned(reader, Waypoint.IconLabelMode.BLOCK.ordinal());
		}
		if ((createMask & CREATE_PARENT_GROUP) != 0) {
			String parentToken = readCvBlob(reader);
			parent = (parentToken == null || SAFE_EMPTY.equals(parentToken)) ? null : decodeRemoteIdToken(parentToken);
		}
		if ((createMask & CREATE_GROUP_COLLAPSE) != 0) {
			collapse = (int) readCvSigned(reader, Integer.MIN_VALUE);
		}
		if ((createMask & CREATE_RENDER_THROUGH) != 0) {
			renderThrough = (int) readCvSigned(reader, -1L);
		}
		if ((createMask & CREATE_CLUMP_OFFSETS) != 0) {
			String offsetsToken = readCvBlob(reader);
			clumpOffsets = offsetsToken == null || offsetsToken.isBlank() ? SAFE_EMPTY : offsetsToken;
		}

		StringBuilder snapshot = new StringBuilder(192);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()))
			.append(SNAPSHOT_SEP)
			.append(TOKEN_ITEM).append(',')
			.append(encodeRemoteIdToken(remoteId)).append(',')
			.append(typeCode(type)).append(',')
			.append(encodeSafeString(name)).append(',')
			.append(encodeSigned(x)).append(',')
			.append(encodeSigned(y)).append(',')
			.append(encodeSigned(z)).append(',')
			.append(toBase36(color)).append(',')
			.append(encodeSafeString(iconId)).append(',')
			.append(hidden ? '1' : '0').append(',')
			.append(toBase36(display)).append(',')
			.append(toBase36(label)).append(',')
			.append(toBase36(iconMode)).append(',')
			.append(parent == null ? SAFE_EMPTY : encodeSafeString(parent)).append(',')
			.append(collapse == Integer.MIN_VALUE ? SAFE_EMPTY : encodeSigned(collapse)).append(',')
			.append(encodeRenderThroughWallsToken(renderThrough));
		if (type == Waypoint.Type.CLUMP) {
			snapshot.append(SNAPSHOT_SEP)
				.append(TOKEN_CLUMP_MEMBERS).append(',')
				.append(encodeRemoteIdToken(remoteId)).append(',')
				.append(clumpOffsets == null || clumpOffsets.isBlank() ? SAFE_EMPTY : clumpOffsets);
		}
		applyRemoteSnapshot(sender, snapshot.toString());
	}

	private void applyCompactDelete(String body, SenderIdentity sender) {
		CharVarReader reader = new CharVarReader(body, 0);
		int count = (int) readCvUnsigned(reader, 0L);
		if (count <= 0) {
			return;
		}
		StringBuilder snapshot = new StringBuilder(128);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()));
		int applied = 0;
		for (int i = 0; i < count; i++) {
			String idToken = readCvBlob(reader);
			if (idToken == null || idToken.isBlank()) {
				continue;
			}
			String remoteId = decodeRemoteIdToken(idToken);
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			snapshot.append(SNAPSHOT_SEP).append(TOKEN_REMOVE).append(',').append(encodeRemoteIdToken(remoteId));
			applied++;
		}
		if (applied > 0) {
			applyRemoteSnapshot(sender, snapshot.toString());
		}
	}

	private void applyCompactPatch(String body, SenderIdentity sender) {
		CharVarReader reader = new CharVarReader(body, 0);
		String remoteToken = readCvBlob(reader);
		int mask = (int) readCvUnsigned(reader, 0L);
		if (remoteToken == null || remoteToken.isBlank() || mask == 0) {
			return;
		}
		String remoteId = decodeRemoteIdToken(remoteToken);
		StringBuilder snapshot = new StringBuilder(128);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()))
			.append(SNAPSHOT_SEP)
			.append(TOKEN_ITEM_PATCH).append(',')
			.append(encodeRemoteIdToken(remoteId)).append(',')
			.append(toBase36(mask));
		if ((mask & PATCH_NAME) != 0) {
			String v = readCvBlob(reader);
			snapshot.append(',').append(v == null ? SAFE_EMPTY : v);
		}
		if ((mask & PATCH_COLOR) != 0) {
			int v = (int) readCvUnsigned(reader, 0xFFFFFFL);
			snapshot.append(',').append(toBase36(v & 0xFFFFFF));
		}
		if ((mask & PATCH_ICON) != 0) {
			String v = readCvBlob(reader);
			snapshot.append(',').append(v == null ? SAFE_EMPTY : v);
		}
		if ((mask & PATCH_HIDDEN) != 0) {
			long v = readCvUnsigned(reader, 0L);
			snapshot.append(',').append(v == 1L ? '1' : '0');
		}
		if ((mask & PATCH_DISPLAY) != 0) {
			int v = (int) readCvUnsigned(reader, Waypoint.DisplayMode.BOTH.ordinal());
			snapshot.append(',').append(toBase36(v));
		}
		if ((mask & PATCH_LABEL) != 0) {
			int v = (int) readCvUnsigned(reader, Waypoint.LabelType.INITIAL.ordinal());
			snapshot.append(',').append(toBase36(v));
		}
		if ((mask & PATCH_ICON_MODE) != 0) {
			int v = (int) readCvUnsigned(reader, Waypoint.IconLabelMode.BLOCK.ordinal());
			snapshot.append(',').append(toBase36(v));
		}
		if ((mask & PATCH_GROUP_COLLAPSE) != 0) {
			int v = (int) readCvSigned(reader, Integer.MIN_VALUE);
			snapshot.append(',').append(v == Integer.MIN_VALUE ? SAFE_EMPTY : encodeSigned(v));
		}
		if ((mask & PATCH_RENDER_THROUGH) != 0) {
			int v = (int) readCvSigned(reader, -1L);
			snapshot.append(',').append(encodeRenderThroughWallsToken(v));
		}
		if ((mask & PATCH_PARENT_GROUP) != 0) {
			String v = readCvBlob(reader);
			snapshot.append(',').append((v == null || SAFE_EMPTY.equals(v)) ? SAFE_EMPTY : v);
		}
		applyRemoteSnapshot(sender, snapshot.toString());
	}

	private void applyCompactClumpPatch(String body, SenderIdentity sender) {
		CharVarReader reader = new CharVarReader(body, 0);
		String remoteToken = readCvBlob(reader);
		int mask = (int) readCvUnsigned(reader, 0L);
		if (remoteToken == null || remoteToken.isBlank()) {
			return;
		}
		String remoteId = decodeRemoteIdToken(remoteToken);
		String addRaw = SAFE_EMPTY;
		String removeRaw = SAFE_EMPTY;
		String beforeSig = SAFE_EMPTY;
		String afterSig = SAFE_EMPTY;
		if ((mask & CLUMP_PATCH_ADD) != 0) {
			String v = readCvBlob(reader);
			addRaw = (v == null || v.isBlank()) ? SAFE_EMPTY : v;
		}
		if ((mask & CLUMP_PATCH_REMOVE) != 0) {
			String v = readCvBlob(reader);
			removeRaw = (v == null || v.isBlank()) ? SAFE_EMPTY : v;
		}
		if ((mask & CLUMP_PATCH_BEFORE) != 0) {
			String v = readCvBlob(reader);
			beforeSig = (v == null || v.isBlank()) ? SAFE_EMPTY : v;
		}
		if ((mask & CLUMP_PATCH_AFTER) != 0) {
			String v = readCvBlob(reader);
			afterSig = (v == null || v.isBlank()) ? SAFE_EMPTY : v;
		}
		if (SAFE_EMPTY.equals(addRaw) && SAFE_EMPTY.equals(removeRaw)) {
			return;
		}
		StringBuilder snapshot = new StringBuilder(128);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()))
			.append(SNAPSHOT_SEP)
			.append(TOKEN_CLUMP_PATCH).append(',')
			.append(encodeRemoteIdToken(remoteId)).append(',')
			.append(addRaw).append('!')
			.append(removeRaw).append('!')
			.append(beforeSig).append('!')
			.append(afterSig);
		applyRemoteSnapshot(sender, snapshot.toString());
	}

	private void applyCompactMove(String body, SenderIdentity sender) {
		CharVarReader reader = new CharVarReader(body, 0);
		String parentToken = readCvBlob(reader);
		int count = (int) readCvUnsigned(reader, 0L);
		if (count <= 0) {
			return;
		}
		String parentRemoteId = (parentToken == null || SAFE_EMPTY.equals(parentToken)) ? null : decodeRemoteIdToken(parentToken);
		StringBuilder snapshot = new StringBuilder(128);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()));
		boolean hasAny = false;
		for (int i = 0; i < count; i++) {
			String idToken = readCvBlob(reader);
			if (idToken == null || idToken.isBlank()) {
				continue;
			}
			String remoteId = decodeRemoteIdToken(idToken);
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			snapshot.append(SNAPSHOT_SEP)
				.append(TOKEN_PARENT).append(',')
				.append(encodeRemoteIdToken(remoteId)).append(',')
				.append(parentRemoteId == null ? SAFE_EMPTY : encodeRemoteIdToken(parentRemoteId));
			hasAny = true;
		}
		if (hasAny) {
			applyRemoteSnapshot(sender, snapshot.toString());
		}
	}

	private void handleCompactSync(CompactParsedFrame frame, SenderIdentity sender) {
		if (frame == null) {
			return;
		}
		CharVarReader reader = new CharVarReader(frame.body, 0);
		int subtype = (int) readCvUnsigned(reader, -1L);
		if (subtype == COMPACT_SYNC_SUB_REQ) {
			long requestId = readCvUnsigned(reader, -1L);
			long requesterKnownSinceMs = readCvUnsigned(reader, 0L);
			if (requestId <= 0L) {
				return;
			}
			handleCompactSyncRequest(frame.actorCode, requestId, requesterKnownSinceMs);
			return;
		}
		if (subtype == COMPACT_SYNC_SUB_CHUNK) {
			int targetActor = (int) readCvUnsigned(reader, -1L);
			long requestId = readCvUnsigned(reader, -1L);
			int total = (int) readCvUnsigned(reader, 0L);
			int idx = (int) readCvUnsigned(reader, -1L);
			String chunk = readCvBlob(reader);
			handleCompactSyncChunk(frame.actorCode, sender, targetActor, requestId, total, idx, chunk, false);
			return;
		}
		if (subtype == COMPACT_SYNC_SUB_RECENT_CHUNK) {
			logCompatibilityPathHit("compact_sync_recent_chunk");
			int targetActor = (int) readCvUnsigned(reader, -1L);
			long requestId = readCvUnsigned(reader, -1L);
			int total = (int) readCvUnsigned(reader, 0L);
			int idx = (int) readCvUnsigned(reader, -1L);
			String chunk = readCvBlob(reader);
			handleCompactSyncChunk(frame.actorCode, sender, targetActor, requestId, total, idx, chunk, true);
		}
	}

	private static String compactSyncKey(int requesterActorCode, long requestId) {
		return requesterActorCode + ":" + requestId;
	}

	private long allocateSyntheticCompactSyncRequestId(int requesterActorCode) {
		long seq = Math.max(1L, nextSyntheticCompactSyncRequestId++);
		long actorPart = Math.max(1, requesterActorCode) & 0xFFFL;
		return Math.max(1L, (seq << 12) | actorPart);
	}

	private void handleCompactSyncRequest(int requesterActorCode, long requestId, long requesterKnownSinceMs) {
		if (!hasActiveSession() || requesterActorCode <= 0 || requesterActorCode == localActorCode) {
			return;
		}
		long now = System.currentTimeMillis();
		String key = compactSyncKey(requesterActorCode, requestId);
		if (pendingCompactSyncResponses.containsKey(key)) {
			return;
		}
		// Election: spread responders slightly so only one peer replies with the full snapshot.
		long delayMs = computeCompactSyncResponseDelayMs(requestId);
		long dueAtMs = now + delayMs;
		pendingCompactSyncResponses.put(key, new PendingCompactSyncResponse(requesterActorCode, requestId, dueAtMs, now, requesterKnownSinceMs));
		logEvent("RX SYNC_REQ requester=" + requesterActorCode + " requestId=" + requestId + " knownSinceMs=" + requesterKnownSinceMs + " dueInMs=" + delayMs);
	}

	private long computeCompactSyncResponseDelayMs(long requestId) {
		// Prioritize faster profiles in multi-peer parties:
		// VIP_FAST responds first, VIP next, NON last.
		long slot = Math.floorMod((long) localActorCode * 17L + requestId, 7L);
		WwConfig.PartyLinkCooldownMode mode = currentCooldownMode();
		if (mode == WwConfig.PartyLinkCooldownMode.VIP_FAST) {
			return 60L + slot * 45L;   // 60-330ms
		}
		if (mode == WwConfig.PartyLinkCooldownMode.VIP) {
			return 180L + slot * 90L;  // 180-720ms
		}
		return 950L + slot * 220L;     // NON: 950-2,270ms
	}

	private void tickPendingCompactSyncResponses(Minecraft mc, long now) {
		if (pendingCompactSyncResponses.isEmpty() || mc == null || mc.player == null || mc.level == null) {
			return;
		}
		// Respond to manual sync requests even when not in Overworld. Party Link UI/render is Overworld-only,
		// but peers may need catch-up data while someone is in Nether/End.
		if (!hasActiveSession() || !isPartyLinkSendEnabled()) {
			return;
		}
		List<String> readyKeys = new ArrayList<>();
		for (Map.Entry<String, PendingCompactSyncResponse> entry : pendingCompactSyncResponses.entrySet()) {
			PendingCompactSyncResponse pending = entry.getValue();
			if (pending == null) {
				readyKeys.add(entry.getKey());
				continue;
			}
			if (now >= pending.dueAtMs) {
				readyKeys.add(entry.getKey());
			}
		}
		for (String key : readyKeys) {
			PendingCompactSyncResponse pending = pendingCompactSyncResponses.remove(key);
			if (pending == null) {
				continue;
			}
			Map<String, LocalSyncState> currentStates = collectLocalSyncStates();
			clearDeletedRemoteIds(currentStates.keySet());
			SenderIdentity requester = compactActorByCode.get(pending.requesterActorCode);
			String requesterNodeId = requester != null && requester.nodeId != null && !requester.nodeId.isBlank()
				? requester.nodeId
				: ("actor:" + pending.requesterActorCode);
			PeerCatchupPayload catchup = buildPeerCatchupPayload(requesterNodeId, currentStates, now);
			String snapshot = catchup != null ? catchup.snapshot : "";
			if (snapshot == null) {
				logEvent("SYNC_RES skipped: null snapshot for requester=" + pending.requesterActorCode);
				continue;
			}
			queueCompactSyncSnapshot(mc, pending.requesterActorCode, pending.requestId, snapshot, false);
			logEvent("SYNC_RES requester=" + pending.requesterActorCode
				+ " requestId=" + pending.requestId
				+ " mode=" + ((catchup != null && catchup.fullSnapshot) ? "full" : "delta")
				+ " items=" + (catchup != null ? catchup.itemCount : currentStates.size())
				+ " removed=" + (catchup != null ? catchup.removedCount : 0));
		}
	}

	private boolean queueCompactSyncSnapshot(Minecraft mc, int requesterActorCode, long requestId, String snapshot, boolean recentOnly) {
		return queueCompactSyncSnapshot(mc, requesterActorCode, requestId, snapshot, recentOnly, COMPACT_LANE_REPAIR, Set.of());
	}

	private boolean queueCompactSyncSnapshot(
		Minecraft mc,
		int requesterActorCode,
		long requestId,
		String snapshot,
		boolean recentOnly,
		int lane,
		Collection<String> trackedRemoteIds
	) {
		if (snapshot == null || requesterActorCode <= 0 || requestId <= 0L) {
			return false;
		}
		int subtype = recentOnly ? COMPACT_SYNC_SUB_RECENT_CHUNK : COMPACT_SYNC_SUB_CHUNK;
		String label = recentOnly ? "SYNC_RES_RECENT" : "SYNC_RES";
		String raw = snapshot.replaceAll("\\s+", "");
		// Empty snapshots are meaningful: they represent "Party Link is empty" and should clear stale items on the requester.
		if (raw.isBlank()) {
			logEvent("TX " + label + " requester=" + requesterActorCode + " requestId=" + requestId + " chunks=1 (empty)");
			String body = buildCompactSyncChunkBody(subtype, requesterActorCode, requestId, 1, 0, "");
			String payload = buildCompactOpPayload(COMPACT_TYPE_SYNC, lane, body, true);
			rememberTrackedRemoteIdsForPayload(payload, trackedRemoteIds);
			sendOrQueueControlPayload(mc, payload, false);
			return true;
		}
		int actorCode = Math.max(1, localActorCode);
		long seqProbe = currentCompactSeq(lane);
		String ackBlob = buildCompactAckBlob(false);
		int probeTotal = 4096; // worst-ish case for varint sizing
		List<String> chunks = new ArrayList<>();
		int pos = 0;
		while (pos < raw.length()) {
			int remaining = raw.length() - pos;
			int maxPossible = remaining;
			int len = findMaxCompactSyncChunkLen(raw, pos, maxPossible, subtype, requesterActorCode, requestId, probeTotal, seqProbe, actorCode, ackBlob, lane);
			if (len <= 0) {
				logEvent(label + " chunker failed requester=" + requesterActorCode + " pos=" + pos + " len=" + raw.length());
				return false;
			}
			chunks.add(raw.substring(pos, pos + len));
			pos += len;
		}
		int total = Math.max(1, chunks.size());
		logEvent("TX " + label + " requester=" + requesterActorCode + " requestId=" + requestId + " chunks=" + total);
		for (int idx = 0; idx < chunks.size(); idx++) {
			String part = chunks.get(idx);
			String body = buildCompactSyncChunkBody(subtype, requesterActorCode, requestId, total, idx, part);
			String payload = buildCompactOpPayload(COMPACT_TYPE_SYNC, lane, body, true);
			rememberTrackedRemoteIdsForPayload(payload, trackedRemoteIds);
			sendOrQueueControlPayload(mc, payload, false);
		}
		return true;
	}

	private int findMaxCompactSyncChunkLen(
		String snapshot,
		int pos,
		int maxPossible,
		int subtype,
		int requesterActorCode,
		long requestId,
		int probeTotal,
		long seqProbe,
		int actorCode,
		String ackBlob,
		int lane
	) {
		int lo = 1;
		int hi = Math.max(1, maxPossible);
		int best = 0;
		while (lo <= hi) {
			int mid = (lo + hi) >>> 1;
			String part = snapshot.substring(pos, pos + mid);
			String body = buildCompactSyncChunkBody(subtype, requesterActorCode, requestId, probeTotal, probeTotal, part);
			String probe = buildCompactFrame(COMPACT_TYPE_SYNC, lane, seqProbe, actorCode, body, ackBlob);
			if (payloadFitsChatBudget(probe)) {
				best = mid;
				lo = mid + 1;
			} else {
				hi = mid - 1;
			}
		}
		return best;
	}

	private static String buildCompactSyncChunkBody(int subtype, int requesterActorCode, long requestId, int total, int idx, String chunk) {
		String safeChunk = chunk != null ? chunk : "";
		StringBuilder body = new StringBuilder(24 + safeChunk.length());
		appendCvUnsigned(body, subtype);
		appendCvUnsigned(body, Math.max(1, requesterActorCode));
		appendCvUnsigned(body, Math.max(1L, requestId));
		appendCvUnsigned(body, Math.max(1, total));
		appendCvUnsigned(body, Math.max(0, idx));
		appendCvBlob(body, safeChunk);
		return body.toString();
	}

	private void handleCompactSyncChunk(
		int responderActorCode,
		SenderIdentity sender,
		int targetActorCode,
		long requestId,
		int total,
		int idx,
		String chunk,
		boolean recentChunk
	) {
		// Non-requester peers cancel only pending full responses.
		// Keep recent-delta responses available from additional peers so late join catch-up can merge
		// across multiple clients instead of behaving strictly 1:1.
		if (targetActorCode > 0 && requestId > 0L && targetActorCode != localActorCode) {
			if (!recentChunk) {
				pendingCompactSyncResponses.remove(compactSyncKey(targetActorCode, requestId));
			}
			return;
		}
		// Only the requesting client applies the snapshot.
		if (targetActorCode <= 0 || targetActorCode != localActorCode || requestId <= 0L) {
			return;
		}
		long now = System.currentTimeMillis();
		if (requestId == lastCompletedCompactSyncRequestId
			&& now - lastCompletedCompactSyncAtMs <= COMPACT_SYNC_COMPLETED_SUPPRESS_MS) {
			return;
		}
		if (activeCompactSyncRequestId != 0L && activeCompactSyncRequestId != requestId) {
			return;
		}
		activeCompactSyncRequestId = requestId;
		if (activeCompactSyncRequestStartedAtMs <= 0L) {
			activeCompactSyncRequestStartedAtMs = now;
		}
		if (total <= 0 || idx < 0 || idx >= total) {
			return;
		}
		String key = (recentChunk ? "syncr:" : "sync:") + requestId + ":" + responderActorCode;
		activeCompactSyncLastProgressAtMs = now;
		activeCompactSyncRetryCount = 0;
		IncomingSyncAssembly assembly = incomingCompactSyncByKey.get(key);
		if (assembly == null || assembly.total != total) {
			assembly = new IncomingSyncAssembly(sender != null ? sender.nodeId : "peer", requestId, total, now);
			incomingCompactSyncByKey.put(key, assembly);
		}
		if (assembly.chunks[idx] == null) {
			assembly.chunks[idx] = chunk != null ? chunk : "";
			assembly.received++;
		}
		Minecraft mc = Minecraft.getInstance();
		String from = sender != null && sender.name != null && !sender.name.isBlank()
			? sender.name
			: displayNode(sender != null ? sender.nodeId : "peer");
		if (requestId == lastManualSyncRequestId && responderActorCode > 0 && activeCompactSyncResponderActorCodes.add(responderActorCode)) {
			activeCompactSyncResponderActorCode = responderActorCode;
			notifyClient("Sync reply from " + from + ".");
		}
		showReceiveProgress(mc, from, assembly.received, assembly.total, assembly.received >= assembly.total, false);
		if (assembly.received < assembly.total) {
			return;
		}
		incomingCompactSyncByKey.remove(key);
		StringBuilder merged = new StringBuilder();
		for (String part : assembly.chunks) {
			if (part == null) {
				activeCompactSyncRequestId = 0L;
				activeCompactSyncRequestStartedAtMs = 0L;
				activeCompactSyncLastProgressAtMs = 0L;
				activeCompactSyncRetryCount = 0;
				activeCompactSyncHasFullResponse = false;
				activeCompactSyncFirstFullAtMs = 0L;
				syncAuthoritativeResponderByRequest.remove(requestId);
				if (requestId == lastManualSyncRequestId) {
					notifyClient("Sync failed.");
					lastManualSyncRequestId = 0L;
					lastManualSyncRequestStartedAtMs = 0L;
				}
				activeCompactSyncExpectedPeerCount = 0;
				activeCompactSyncExpectedPeerSummary = "";
				activeCompactSyncResponderActorCodes.clear();
				return;
			}
			merged.append(part);
		}
		if (!recentChunk) {
			activeCompactSyncHasFullResponse = true;
			if (activeCompactSyncFirstFullAtMs <= 0L) {
				activeCompactSyncFirstFullAtMs = now;
			}
		}
		applyRemoteSnapshot(sender, merged.toString(), true, true);
		logEvent("Applied compact " + (recentChunk ? "recent " : "") + "sync snapshot from " + from);
		if (!recentChunk && activeCompactSyncFirstFullAtMs > 0L && now - activeCompactSyncFirstFullAtMs < COMPACT_SYNC_COLLECT_WINDOW_MS) {
			// Keep the request open briefly so additional peers can contribute missing ops/deletes.
			return;
		}
		if (requestId == lastManualSyncRequestId && !activeCompactSyncHasFullResponse) {
			// Do not complete manual sync from recent-only chunks; keep waiting for at least one full responder.
			logEvent("Manual sync waiting for full snapshot responder requestId=" + requestId);
			return;
		}
		if (!hasPendingSyncChunksForRequest(requestId)) {
			activeCompactSyncRequestId = 0L;
			activeCompactSyncRequestStartedAtMs = 0L;
			activeCompactSyncLastProgressAtMs = 0L;
			activeCompactSyncRetryCount = 0;
			activeCompactSyncHasFullResponse = false;
			activeCompactSyncFirstFullAtMs = 0L;
			lastCompletedCompactSyncRequestId = requestId;
			lastCompletedCompactSyncAtMs = now;
			syncAuthoritativeResponderByRequest.remove(requestId);
			if (requestId == lastManualSyncRequestId) {
				long elapsedMs = lastManualSyncRequestStartedAtMs > 0L
					? Math.max(0L, now - lastManualSyncRequestStartedAtMs)
					: 0L;
				String responders = summarizeSyncResponders();
				notifyClient("Sync complete"
					+ (responders.isBlank() ? "" : (" with " + responders))
					+ " (" + Math.max(0L, elapsedMs / 1000L) + "s).");
				lastManualSyncRequestId = 0L;
				lastManualSyncRequestStartedAtMs = 0L;
			}
			activeCompactSyncExpectedPeerCount = 0;
			activeCompactSyncExpectedPeerSummary = "";
			activeCompactSyncResponderActorCodes.clear();
		}
	}

	private void removeIncomingSyncAssembliesForRequest(long requestId) {
		if (requestId <= 0L || incomingCompactSyncByKey.isEmpty()) {
			return;
		}
		String fullPrefix = "sync:" + requestId + ":";
		String recentPrefix = "syncr:" + requestId + ":";
		List<String> remove = new ArrayList<>();
		for (String key : incomingCompactSyncByKey.keySet()) {
			if (key == null) {
				continue;
			}
			if (key.startsWith(fullPrefix) || key.startsWith(recentPrefix)) {
				remove.add(key);
			}
		}
		for (String key : remove) {
			incomingCompactSyncByKey.remove(key);
		}
	}

	private boolean hasPendingSyncChunksForRequest(long requestId) {
		if (requestId <= 0L || incomingCompactSyncByKey.isEmpty()) {
			return false;
		}
		String fullPrefix = "sync:" + requestId + ":";
		String recentPrefix = "syncr:" + requestId + ":";
		for (String key : incomingCompactSyncByKey.keySet()) {
			if (key == null) {
				continue;
			}
			if (key.startsWith(fullPrefix) || key.startsWith(recentPrefix)) {
				return true;
			}
		}
		return false;
	}

	private void handlePing(String[] parts, String sessionId) {
		if (!hasActiveSession()) {
			return;
		}
		String node = parts.length >= 3 ? parts[2] : "";
		if (parts.length >= 6) {
			Boolean mode = parseModeToken(parts[5]);
			if (mode != null) {
				applySessionMode(mode.booleanValue(), true);
			}
		}
		if (parts.length >= 8) {
			String uuid = decodeSafeString(parts[6]);
			String name = decodeSafeString(parts[7]);
			rememberPeerProfile(node, uuid, name);
		}
		boolean probe = parts.length >= 9 && "1".equals(parts[8]);
		if (probe) {
			Minecraft mc = Minecraft.getInstance();
			long now = System.currentTimeMillis();
			long lastReply = peerProbeReplyAtMs.getOrDefault(node, 0L);
			peerProbeReplyAtMs.put(node, now);
			if (mc != null
				&& mc.player != null
				&& mc.level != null
				&& isPartyLinkSendEnabled()
				&& isPartyLinkDimensionAllowed(mc)
				&& hasActiveSession()
				&& now - lastReply >= 5_000L) {
				sendOrQueueControlPayload(mc, buildPayload(
					TYPE_PING,
					localNodeId,
					activeSessionId,
					Long.toString(now),
					encodeModeToken(sessionAutoMode),
					encodeSafeString(resolveLocalUuid(mc)),
					encodeSafeString(resolveLocalName(mc)),
					"0"
				), false);
				lastPingAtMs = now;
				logEvent("Heartbeat reply sent to " + displayNode(node));
			}
		}
	}

	private void handleHello(String[] parts, String senderName) {
		if (parts.length < 6) {
			return;
		}
		String node = parts[2];
		String uuid = decodeSafeString(parts[4]);
		String name = decodeSafeString(parts[5]);
		if ((name == null || name.isBlank()) && senderName != null && !senderName.isBlank()) {
			name = senderName;
		}
		rememberPeerProfile(node, uuid, name);
	}

	private void handleProfileChunk(String[] parts, long now) {
		if (parts == null || parts.length < 3) {
			return;
		}
		String node = parts[2];
		ParsedSenderEnvelope envelope = parseDirectEnvelope(parts, node);
		int bodyIdx = envelope.bodyStart;
		if (parts.length <= bodyIdx) {
			return;
		}
		// WWPL4.1 direct profile mode: uuid,name,rev (single payload).
		if (parts.length >= bodyIdx + 3) {
			long maybeSeq = parseLong(parts[bodyIdx], Long.MIN_VALUE);
			int maybeTotal = parseInt(parts[bodyIdx + 1], -1);
			int maybeIdx = parseInt(parts[bodyIdx + 2], -1);
			boolean looksLikeChunked = maybeSeq != Long.MIN_VALUE
				&& maybeTotal > 0
				&& maybeIdx >= 0
				&& parts.length >= bodyIdx + 4;
			if (!looksLikeChunked) {
				String uuid = normalizeUuidString(decodeSafeString(parts[bodyIdx]));
				String name = decodeSafeString(parts[bodyIdx + 1]);
				long profileRev = fromBase36Long(parts[bodyIdx + 2], 0L);
				if (uuid.isBlank()) {
					uuid = envelope.sender.uuid;
				}
				if ((name == null || name.isBlank()) && envelope.sender.name != null && !envelope.sender.name.isBlank()) {
					name = envelope.sender.name;
				}
				if (profileRev <= 0L) {
					profileRev = envelope.sender.profileRev;
				}
				rememberPeerProfile(node, uuid, name, "", "", profileRev);
				logEvent("RX PROFILE(direct) from " + displayNode(node));
				return;
			}
		}
		// Legacy chunked profile mode (kept for migration safety).
		if (parts.length < bodyIdx + 4) {
			return;
		}
		long seq = parseLong(parts[bodyIdx], -1L);
		int total = parseInt(parts[bodyIdx + 1], -1);
		int idx = parseInt(parts[bodyIdx + 2], -1);
		String wire = parts[bodyIdx + 3];
		if (seq < 0L || total <= 0 || idx < 0 || idx >= total || wire == null) {
			return;
		}
		String key = node + "|P|" + seq;
		IncomingProfileAssembly assembly = incomingProfileByKey.get(key);
		if (assembly == null || assembly.total != total) {
			assembly = new IncomingProfileAssembly(node, seq, total, now);
			incomingProfileByKey.put(key, assembly);
		}
		if (assembly.chunks[idx] == null) {
			assembly.chunks[idx] = decodeWireChunk(wire);
			assembly.received++;
		}
		if (assembly.received < assembly.total) {
			return;
		}
		incomingProfileByKey.remove(key);
		StringBuilder merged = new StringBuilder();
		for (String chunk : assembly.chunks) {
			if (chunk == null) {
				return;
			}
			merged.append(chunk);
		}
		String[] p = merged.toString().split("!", 5);
		if (p.length < 3) {
			return;
		}
		String uuid = normalizeUuidString(decodeSafeString(p[0]));
		String name = decodeSafeString(p[1]);
		long profileRev = parseLong(p[2], 0L);
		// Legacy-compatible: old PROFILE frames may include textures/signature,
		// but compact PROFILE now sends identity only to avoid chat spam.
		String texturesValue = p.length >= 4 ? decodeSafeString(p[3]) : "";
		String texturesSignature = p.length >= 5 ? decodeSafeString(p[4]) : "";
		if (uuid.isBlank()) {
			uuid = envelope.sender.uuid;
		}
		if ((name == null || name.isBlank()) && envelope.sender.name != null && !envelope.sender.name.isBlank()) {
			name = envelope.sender.name;
		}
		if (profileRev <= 0L) {
			profileRev = envelope.sender.profileRev;
		}
		rememberPeerProfile(node, uuid, name, texturesValue, texturesSignature, profileRev);
		logEvent("RX PROFILE from " + displayNode(node));
	}

	private void queueProfileBroadcast(Minecraft mc, String reason, boolean force) {
		if (mc == null || mc.player == null || mc.level == null || !hasActiveSession() || !isPartyLinkSendEnabled()) {
			return;
		}
		long now = System.currentTimeMillis();
		if (!force && now - lastProfileBroadcastAtMs < PROFILE_REFRESH_INTERVAL_MS) {
			return;
		}
		LocalProfileSnapshot local = readLocalProfileSnapshot(mc);
		if (local.uuid.isBlank()) {
			return;
		}
		int actorCode = localActorCode > 0 ? localActorCode : resolveLocalActorCode(mc);
		localActorCode = Math.max(localActorCode, actorCode);
		rememberCompactActor(actorCode, local.uuid, local.name, localNodeId);
		StringBuilder body = new StringBuilder(48);
		appendCvUnsigned(body, actorCode);
		appendCvBlob(body, encodeRemoteIdToken(local.uuid));
		appendCvBlob(body, encodeSafeString(local.name));
		String payload = buildCompactOpPayload(COMPACT_TYPE_ACTOR, COMPACT_LANE_REPAIR, body.toString(), true);
		sendOrQueueControlPayload(mc, payload, false);
		rememberPeerProfile(localNodeId, local.uuid, local.name, "", "", local.profileRev);
		// Warm the local account skin once per session so local editor markers always show the real UUID skin
		// (not any nick/disguise skin that the server may apply to the tablist/playerinfo entry).
		maybeWarmPeerSkinFromMojang(localNodeId, local.uuid, local.name, now);
		lastProfileBroadcastAtMs = now;
		logEvent("Queued ACT broadcast (" + reason + ")");
	}

	private LocalProfileSnapshot readLocalProfileSnapshot(Minecraft mc) {
		String uuid = normalizeUuidString(resolveLocalUuid(mc));
		String name = resolveLocalName(mc);
		String texturesValue = "";
		String texturesSignature = "";
		long profileRev = System.currentTimeMillis();
		try {
			GameProfile profile = mc != null && mc.player != null ? mc.player.getGameProfile() : null;
			if (profile != null && profile.properties() != null) {
				var propList = profile.properties().get("textures");
				if (propList != null && !propList.isEmpty()) {
					Property property = propList.iterator().next();
					if (property != null) {
						texturesValue = property.value() != null ? property.value() : "";
						texturesSignature = property.signature() != null ? property.signature() : "";
					}
				}
			}
		} catch (Throwable ignored) {
		}
		return new LocalProfileSnapshot(uuid, name, texturesValue, texturesSignature, profileRev);
	}

	private static final class LocalProfileSnapshot {
		private final String uuid;
		private final String name;
		private final String texturesValue;
		private final String texturesSignature;
		private final long profileRev;

		private LocalProfileSnapshot(String uuid, String name, String texturesValue, String texturesSignature, long profileRev) {
			this.uuid = uuid != null ? uuid : "";
			this.name = name != null ? name : "";
			this.texturesValue = texturesValue != null ? texturesValue : "";
			this.texturesSignature = texturesSignature != null ? texturesSignature : "";
			this.profileRev = profileRev;
		}
	}

private void rememberPeerProfile(String node, String uuid, String name) {
	rememberPeerProfile(node, uuid, name, "", "", 0L);
}

private void rememberPeerProfile(
	String node,
	String uuid,
	String name,
	String texturesValue,
	String texturesSignature,
	long profileRev
) {
	if (node == null || node.isBlank()) {
		return;
	}
	// Keep a UUID-keyed cache for local too so editor markers can always resolve the real account skin,
	// even on servers that rewrite the in-world/tablist skin via nick/disguise systems. Avoid writing
	// local into prefix routing maps to prevent any possibility of colliding with peer prefix entries.
	boolean isLocalNode = localNodeId != null && !localNodeId.isBlank() && node.equals(localNodeId);
	String prefix = nodePrefix(node);
	String normalizedUuid = normalizeUuidString(uuid);
	String cleanName = name != null ? name.trim() : "";
	String cleanValue = texturesValue != null ? texturesValue : "";
	String cleanSignature = texturesSignature != null ? texturesSignature : "";
	boolean changed = false;
	if (!normalizedUuid.isBlank()) {
		if (!isLocalNode) {
			String prevNodeUuid = normalizeUuidString(peerUuidsByNode.put(node, normalizedUuid));
			if (!normalizedUuid.equals(prevNodeUuid)) {
				changed = true;
			}
			if (!prefix.isBlank()) {
				String prevPrefixUuid = normalizeUuidString(peerUuidsByNodePrefix.put(prefix, normalizedUuid));
				if (!normalizedUuid.equals(prevPrefixUuid)) {
					changed = true;
				}
			}
		}
	}
	if (!cleanName.isBlank()) {
		if (!isLocalNode) {
			String prevNodeName = peerNamesByNode.put(node, cleanName);
			if (!cleanName.equals(prevNodeName)) {
				changed = true;
			}
			if (!prefix.isBlank()) {
				String prevPrefixName = peerNamesByNodePrefix.put(prefix, cleanName);
				if (!cleanName.equals(prevPrefixName)) {
					changed = true;
				}
			}
		}
	}
	PeerProfile existing = !normalizedUuid.isBlank() ? peerProfileByUuid.get(normalizedUuid) : null;
	if (existing == null) {
		existing = peerProfileByNode.get(node);
	}
	long effectiveRev = Math.max(profileRev, existing != null ? existing.profileRev : 0L);
	String effectiveUuid = !normalizedUuid.isBlank()
		? normalizedUuid
		: (existing != null ? normalizeUuidString(existing.uuid) : "");
	String effectiveName = !cleanName.isBlank()
		? cleanName
		: (existing != null ? existing.name : "");
	String effectiveValue = !cleanValue.isBlank()
		? cleanValue
		: (existing != null ? existing.texturesValue : "");
	String effectiveSig = !cleanSignature.isBlank()
		? cleanSignature
		: (existing != null ? existing.texturesSignature : "");
	PeerProfile profile = new PeerProfile(
		node,
		effectiveUuid,
		effectiveName,
		effectiveValue,
		effectiveSig,
		effectiveRev,
		System.currentTimeMillis()
	);
	if (existing == null
		|| !profile.uuid.equals(existing.uuid)
		|| !profile.name.equals(existing.name)
		|| !profile.texturesValue.equals(existing.texturesValue)
		|| !profile.texturesSignature.equals(existing.texturesSignature)
		|| profile.profileRev != existing.profileRev) {
		changed = true;
	}
	peerProfileByNode.put(node, profile);
	if (!profile.uuid.isBlank()) {
		peerProfileByUuid.put(profile.uuid, profile);
	}
	if (!profile.uuid.isBlank()) {
		backfillWaypointEditorsForPeer(node, prefix, profile.uuid, profile.name);
	}
	if (changed && !loadingPeerProfilesFromDisk) {
		savePeerProfilesToDisk(Minecraft.getInstance());
	}
}

private static String normalizePlayerToken(String raw) {
	if (raw == null || raw.isBlank()) {
		return "";
	}
	String cleaned = raw.replace('\u00A0', ' ').replaceAll("(?i)\\u00A7[0-9A-FK-OR]", "").trim();
	if (cleaned.isBlank()) {
		return "";
	}
	String[] tokens = cleaned.split("\\s+");
	for (int i = tokens.length - 1; i >= 0; i--) {
		String token = tokens[i];
		if (token == null || token.isBlank()) {
			continue;
		}
		String reduced = token.replaceAll("[^A-Za-z0-9_]", "");
		if (reduced.length() >= 3 && reduced.length() <= 16) {
			return reduced;
		}
	}
	return "";
}

	private void rememberPeerDisplayNameHint(String node, String senderName) {
	if (node == null || node.isBlank() || senderName == null || senderName.isBlank()) {
		return;
	}
	peerDisplayHintsByNode.put(node, senderName);
	String prefix = nodePrefix(node);
	if (!prefix.isBlank()) {
		peerDisplayHintsByNodePrefix.put(prefix, senderName);
	}
}

	private void backfillWaypointEditorsForPeer(String node, String prefixKey, String uuid, String name) {
		if (uuid == null || uuid.isBlank()) {
			return;
		}
		WaypointManager mgr = wWaypointsClient.waypointManager;
		if (mgr == null) {
			return;
		}
		boolean changed = false;
		for (Waypoint waypoint : mgr.getWaypoints()) {
			if (waypoint == null) {
				continue;
			}
			String editorNode = waypoint.getPartyLastEditorNode();
			if (editorNode == null || editorNode.isBlank()) {
				continue;
			}
			boolean exactMatch = editorNode.equals(node);
			boolean prefixMatch = !prefixKey.isBlank() && nodePrefix(editorNode).equals(prefixKey);
			if (!exactMatch && !prefixMatch) {
				continue;
			}
			String existingUuid = normalizeUuidString(waypoint.getPartyLastEditorUuid());
			String existingName = waypoint.getPartyLastEditorName();
			String resolvedName = (name != null && !name.isBlank()) ? name : existingName;
			String resolvedNode = chooseStableEditorNode(editorNode, existingUuid, node, uuid);
			boolean nodeChanged = resolvedNode != null && !resolvedNode.equals(editorNode);
			if (uuid.equals(existingUuid) && (existingName != null && !existingName.isBlank()) && !nodeChanged) {
				continue;
			}
			waypoint.setPartyLastEditor(resolvedNode, uuid, resolvedName, waypoint.getPartyLastEditAtMs());
			changed = true;
		}
		if (changed) {
			wWaypointsClient.saveWaypoints();
		}
	}

	private static String nodePrefix(String node) {
		if (node == null || node.isBlank()) {
			return "";
		}
		String trimmed = node.trim();
		int dash = trimmed.indexOf('-');
		if (dash > 0) {
			return trimmed.substring(0, dash);
		}
		// Legacy/new node ids are often <stableNode><sessionSuffix6>.
		// Trimming the session suffix keeps peer mapping stable after relaunch.
		if (trimmed.length() > 10 && trimmed.matches("\\d+")) {
			return trimmed.substring(0, trimmed.length() - 6);
		}
		return trimmed;
	}

	private void handleSyncRequest(String[] parts, long now) {
		if (!hasActiveSession() || parts.length < 5) {
			return;
		}
		if (!isPartyLinkSendEnabled()) {
			logEvent("SYNC_REQ ignored: send_disabled");
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || mc.level == null || !isPartyLinkDimensionAllowed(mc)) {
			logEvent("SYNC_REQ ignored: unavailable_world");
			return;
		}
		String requesterNode = parts[2];
		String requestId = parts[4] != null ? parts[4] : "";
		String dedupeKey = requesterNode + "|" + requestId;
		Long seenAt = recentSyncRequests.get(dedupeKey);
		if (seenAt != null && now - seenAt < SYNC_REQUEST_RESPONSE_WINDOW_MS) {
			return;
		}
		recentSyncRequests.put(dedupeKey, now);
		Map<String, LocalSyncState> currentStates = collectLocalSyncStates();
		clearDeletedRemoteIds(currentStates.keySet());
		String requesterUuid = resolveKnownPeerUuid(requesterNode);
		Integer requesterActorCode = resolveActorCodeForPeer(requesterNode, requesterUuid);
		if (requesterActorCode == null || requesterActorCode <= 0 || requesterActorCode == localActorCode) {
			queueProfileBroadcast(mc, "legacy_sync_req_actor_refresh", true);
			logEvent("SYNC_REQ ignored: requester actor unresolved node=" + displayNode(requesterNode));
			return;
		}
		PeerCatchupPayload catchup = buildPeerCatchupPayload(requesterNode, currentStates, now);
		if (catchup == null || catchup.snapshot == null || catchup.snapshot.isBlank()) {
			return;
		}
		long compactRequestId = allocateSyntheticCompactSyncRequestId(requesterActorCode);
		queueCompactSyncSnapshot(mc, requesterActorCode, compactRequestId, catchup.snapshot, false);
		lastFullSyncAtMs = now;
		fullSyncPending = false;
		logEvent("Responding to SYNC_REQ from " + displayNode(requesterNode)
			+ " legacyId=" + requestId
			+ " compactRequestId=" + compactRequestId
			+ " mode=" + (catchup.fullSnapshot ? "full" : "delta")
			+ " items=" + catchup.itemCount
			+ " removed=" + catchup.removedCount);
	}

	private void handleSessionControl(String type, String node, String sessionId, Boolean autoMode, String inviterName) {
		if (node == null || node.isBlank() || node.equals(localNodeId)) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		long now = System.currentTimeMillis();
		notePeerResponsive(node, now, true);
		if (TYPE_SESS.equals(type)) {
			if (hasActiveSession() && autoMode != null) {
				applySessionMode(autoMode.booleanValue(), true);
			}
			maybeQueueWelcomeResync(mc, node, "peer_started");
			announceSessionJoinNoticeForNode(node, inviterName);
			return;
		}
		if (TYPE_JOIN.equals(type)) {
			if (hasActiveSession() && autoMode != null) {
				applySessionMode(autoMode.booleanValue(), true);
			}
			if (inviterName != null && !inviterName.isBlank()) {
				rememberPeerDisplayNameHint(node, inviterName);
			}
			maybeQueueWelcomeResync(mc, node, "peer_joined");
			announceSessionJoinNoticeForNode(node, inviterName);
			return;
		}
		if (TYPE_STOP.equals(type) && hasActiveSession()) {
			removePeerState(node);
			if (shouldNotifyReceiveChat()) {
				notifyClient(displayNode(node) + " stopped.");
				if (shouldPlayReceiveSounds()) {
					playNotifyDing();
				}
			}
		}
	}

	private void maybeQueueWelcomeResync(Minecraft mc, String peerNodeId, String reason) {
		if (mc == null
			|| mc.player == null
			|| !hasActiveSession()
			|| !isPartyLinkSendEnabled()
			|| peerNodeId == null
			|| peerNodeId.isBlank()
			|| isLikelyLocalNode(peerNodeId)) {
			return;
		}
		long now = System.currentTimeMillis();
		String canonical = canonicalPeerKey(peerNodeId);
		if (canonical == null || canonical.isBlank()) {
			return;
		}
		Long lastQueuedAt = recentWelcomeSyncByPeer.get(canonical);
		if (lastQueuedAt != null && now - lastQueuedAt < WELCOME_SYNC_DEDUPE_MS) {
			return;
		}
		String peerUuid = resolveKnownPeerUuid(peerNodeId);
		Integer requesterActorCode = resolveActorCodeForPeer(peerNodeId, peerUuid);
		if (requesterActorCode == null || requesterActorCode <= 0 || requesterActorCode == localActorCode) {
			pendingWelcomeSyncReasonByPeer.put(canonical, reason != null ? reason : "peer_sync");
			return;
		}
		pendingWelcomeSyncReasonByPeer.remove(canonical);
		Map<String, LocalSyncState> currentStates = collectLocalSyncStates();
		clearDeletedRemoteIds(currentStates.keySet());
		PeerCatchupPayload catchup = buildPeerCatchupPayload(peerNodeId, currentStates, now);
		if (catchup == null || catchup.snapshot.isBlank()) {
			return;
		}
		long requestId = computeWelcomeSyncRequestId(requesterActorCode, now);
		recentWelcomeSyncByPeer.put(canonical, now);
		queueCompactSyncSnapshot(mc, requesterActorCode, requestId, catchup.snapshot, false);
		logEvent("WELCOME_SYNC peer=" + displayNode(peerNodeId)
			+ " actor=" + requesterActorCode
			+ " requestId=" + requestId
			+ " reason=" + (reason == null ? "peer_sync" : reason)
			+ " mode=" + (catchup.fullSnapshot ? "full" : "delta")
			+ " items=" + catchup.itemCount
			+ " removed=" + catchup.removedCount);
	}

	private PeerCatchupPayload buildPeerCatchupPayload(String peerNodeId, Map<String, LocalSyncState> currentStates, long now) {
		DurableCatchupCache durable = usableDurableCatchupCache(now);
		boolean preferDurable = (currentStates == null || currentStates.isEmpty());
		if (!preferDurable && durable != null && pendingSessionStartValidation && durable.itemCount > currentStates.size()) {
			preferDurable = true;
		}
		if (preferDurable && durable != null && durable.snapshot != null && !durable.snapshot.isBlank()) {
			logEvent("CATCHUP using durable cache peer=" + displayNode(peerNodeId)
				+ " items=" + durable.itemCount
				+ " removed=" + durable.removedCount);
			return new PeerCatchupPayload(durable.snapshot, true, durable.itemCount, durable.removedCount);
		}
		Map<String, LocalSyncState> baseline = acknowledgedStateForPeer(peerNodeId);
		if (baseline.isEmpty()) {
			Map<String, Long> tombstones = collectDeletedRemoteIdsForSync(currentStates, 0L, 0, now);
			String snapshot = buildSnapshotPayload(currentStates, true, tombstones, Map.of(), Map.of(), null, Map.of(), Set.of());
			return new PeerCatchupPayload(snapshot, true, currentStates.size(), tombstones.size());
		}
		Map<String, LocalSyncState> deltaStates = new HashMap<>();
		Set<String> removedRemoteIds = new HashSet<>(baseline.keySet());
		removedRemoteIds.removeAll(currentStates.keySet());
		Set<String> includeClumpOffsets = new HashSet<>();
		for (Map.Entry<String, LocalSyncState> entry : currentStates.entrySet()) {
			String remoteId = entry.getKey();
			LocalSyncState current = entry.getValue();
			LocalSyncState previous = baseline.get(remoteId);
			if (previous != null && java.util.Objects.equals(previous.digest, current != null ? current.digest : null)) {
				removedRemoteIds.remove(remoteId);
				continue;
			}
			if (current != null) {
				deltaStates.put(remoteId, current);
				if (current.item != null && current.item.type == Waypoint.Type.CLUMP) {
					includeClumpOffsets.add(remoteId);
				}
			}
			removedRemoteIds.remove(remoteId);
		}
		if (deltaStates.isEmpty() && removedRemoteIds.isEmpty()) {
			return new PeerCatchupPayload("", false, 0, 0);
		}
		int changedCount = deltaStates.size() + removedRemoteIds.size();
		boolean preferFull = baseline.isEmpty()
			|| changedCount >= Math.max(8, (currentStates.size() * 2) / 3);
		if (preferFull) {
			Map<String, Long> tombstones = collectDeletedRemoteIdsForSync(currentStates, 0L, 0, now);
			String snapshot = buildSnapshotPayload(currentStates, true, tombstones, Map.of(), Map.of(), null, Map.of(), Set.of());
			return new PeerCatchupPayload(snapshot, true, currentStates.size(), tombstones.size());
		}
		String snapshot = buildSnapshotPayload(
			deltaStates,
			false,
			toRemovedRemoteIdMap(removedRemoteIds, now),
			Map.of(),
			Map.of(),
			includeClumpOffsets,
			Map.of(),
			Set.of()
		);
		return new PeerCatchupPayload(snapshot, false, deltaStates.size(), removedRemoteIds.size());
	}

	private Set<String> queueCompactCatchupSnapshotsForPeers(
		Minecraft mc,
		Collection<String> peerNodes,
		Map<String, LocalSyncState> currentStates,
		Collection<String> trackedRemoteIds,
		int lane,
		String reason,
		long now
	) {
		Set<String> targetedPeers = new HashSet<>();
		if (mc == null || mc.player == null || mc.level == null || peerNodes == null || peerNodes.isEmpty()) {
			return targetedPeers;
		}
		Map<String, Integer> actorCodesByPeer = new LinkedHashMap<>();
		for (String peerNode : peerNodes) {
			if (peerNode == null || peerNode.isBlank() || isLikelyLocalNode(peerNode)) {
				continue;
			}
			String peerUuid = resolveKnownPeerUuid(peerNode);
			Integer requesterActorCode = resolveActorCodeForPeer(peerNode, peerUuid);
			if (requesterActorCode == null || requesterActorCode <= 0 || requesterActorCode == localActorCode) {
				String canonical = canonicalPeerKey(peerNode);
				if (canonical != null && !canonical.isBlank()) {
					pendingWelcomeSyncReasonByPeer.put(canonical, reason != null ? reason : "peer_sync");
				}
				logEvent("CATCHUP skipped unresolved_actor peer=" + displayNode(peerNode)
					+ (reason == null || reason.isBlank() ? "" : (" reason=" + reason)));
				targetedPeers.clear();
				return targetedPeers;
			}
			actorCodesByPeer.put(peerNode, requesterActorCode);
		}
		for (Map.Entry<String, Integer> peerEntry : actorCodesByPeer.entrySet()) {
			String peerNode = peerEntry.getKey();
			int requesterActorCode = peerEntry.getValue() != null ? peerEntry.getValue() : 0;
			PeerCatchupPayload catchup = buildPeerCatchupPayload(peerNode, currentStates, now);
			if (catchup == null || catchup.snapshot == null || catchup.snapshot.isBlank()) {
				targetedPeers.add(peerNode);
				continue;
			}
			long requestId = allocateSyntheticCompactSyncRequestId(requesterActorCode);
			if (queueCompactSyncSnapshot(mc, requesterActorCode, requestId, catchup.snapshot, false, lane, trackedRemoteIds)) {
				targetedPeers.add(peerNode);
				logEvent("CATCHUP peer=" + displayNode(peerNode)
					+ " actor=" + requesterActorCode
					+ " requestId=" + requestId
					+ " lane=" + laneLabel(lane)
					+ " mode=" + (catchup.fullSnapshot ? "full" : "delta")
					+ " items=" + catchup.itemCount
					+ " removed=" + catchup.removedCount
					+ (reason == null || reason.isBlank() ? "" : (" reason=" + reason)));
			}
		}
		return targetedPeers;
	}

	private long computeWelcomeSyncRequestId(int requesterActorCode, long now) {
		long bucket = Math.max(1L, now / WELCOME_SYNC_DEDUPE_MS);
		long actorPart = Math.max(1, requesterActorCode) & 0xFFFL;
		long requestId = (bucket << 12) | actorPart;
		return Math.max(1L, requestId);
	}

	private boolean resetNavigationIfPartyLinkFocused() {
		var nav = wWaypointsClient.getWaypointMenuNavigationForCurrentContext();
		if (nav == null || nav.stack().isEmpty()) {
			return false;
		}
		boolean focusedPartyFolder = false;
		for (var entry : nav.stack()) {
			if (entry == null || entry.type() != WaypointMenuNavigation.ScopeType.FOLDER) {
				continue;
			}
			Waypoint folder = wWaypointsClient.waypointManager.getById(entry.id());
			if (isPartyLinkFolder(folder)) {
				focusedPartyFolder = true;
				break;
			}
		}
		if (!focusedPartyFolder) {
			return false;
		}
		nav.resetToRoot();
		wWaypointsClient.setWaypointMenuNavigationForCurrentContext(nav.stack());
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.screen instanceof com.wwaypoints.client.screen.WaypointListScreen screen) {
			screen.onExternalNavigationChanged();
		}
		return true;
	}

	private void maybePromptStartFromPayload(String payload, String senderName, long now) {
		if (payload == null || payload.isBlank()) {
			return;
		}
		boolean bypassCooldown = forceNextStartPrompt;
		if (isCompactWirePayload(payload)) {
			if (startPromptHiddenForSession || (!bypassCooldown && now - lastStartPromptAtMs < START_PROMPT_COOLDOWN_MS)) {
				return;
			}
			Minecraft mcCompact = Minecraft.getInstance();
			if (mcCompact == null || mcCompact.player == null) {
				return;
			}
			lastStartPromptAtMs = now;
			forceNextStartPrompt = false;
		showStartPrompt(resolveInvitePromptNameFromCompactPayload(payload, senderName), true, true);
			return;
		}
		String[] parts = payload.split("\\|", 6);
		if (parts.length < 3 || !PROTOCOL_PREFIX.equalsIgnoreCase(parts[0])) {
			return;
		}
		String type = decodeTypeToken(parts[1]);
		boolean explicitInvitePayload = TYPE_JOIN.equals(type);
		String inviterFromPayload = "";
		if (explicitInvitePayload && parts.length >= 6) {
			inviterFromPayload = decodeSafeString(parts[5]);
		}
		if (!(TYPE_SESS.equals(type)
			|| TYPE_JOIN.equals(type)
			|| TYPE_SYNC.equals(type)
			|| TYPE_SYNC_DELTA.equals(type)
			|| TYPE_SYNC_REQ.equals(type)
			|| TYPE_PING.equals(type)
			|| TYPE_HELLO.equals(type)
			|| TYPE_PROFILE.equals(type)
			|| TYPE_CREATE_DIRECT.equals(type)
			|| TYPE_DELETE_DIRECT.equals(type)
			|| TYPE_ITEM_PATCH_DIRECT.equals(type)
			|| TYPE_CLUMP_PATCH_DIRECT.equals(type)
			|| TYPE_MOVE_DIRECT.equals(type)
			|| TYPE_OPS.equals(type))) {
			return;
		}
		String node = parts[2];
		if (node == null || node.isBlank() || node.equals(localNodeId)) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (senderName != null && !senderName.isBlank() && !isLocalPlayerName(mc, senderName)) {
			rememberPeerDisplayNameHint(node, senderName);
		}
		if (startPromptHiddenForSession) {
			return;
		}
		if (!explicitInvitePayload && !bypassCooldown && now - lastStartPromptAtMs < START_PROMPT_COOLDOWN_MS) {
			return;
		}
		lastStartPromptAtMs = now;
		forceNextStartPrompt = false;
		if (mc == null || mc.player == null) {
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		boolean featureEnabled = cfg != null && cfg.partyLinkEnabled;
		String who = resolvePartyMemberName(inviterFromPayload != null && !inviterFromPayload.isBlank() ? inviterFromPayload : senderName, node, "A party member");
		showStartPrompt(who, featureEnabled, explicitInvitePayload);
	}

	private void maybePromptStartFromWireHint(String plain, long now) {
		if (plain == null || plain.isBlank()) {
			return;
		}
		boolean bypassCooldown = forceNextStartPrompt;
		if (startPromptHiddenForSession || (!bypassCooldown && now - lastStartPromptAtMs < START_PROMPT_COOLDOWN_MS)) {
			return;
		}
		String upper = plain.toUpperCase(Locale.ROOT);
		boolean likelyWire = looksLikeCompactPayloadFragment(plain, upper)
			|| looksLikeSanitizedPayloadLine(plain, upper)
			|| looksLikeLongWireBlob(plain, upper)
			|| looksLikeBareWireContinuation(plain, upper);
		if (!likelyWire) {
			return;
		}
		int payloadAt = plain.lastIndexOf(':');
		if (payloadAt < 0) {
			payloadAt = 0;
		}
		String senderName = extractPartySenderName(plain, payloadAt);
		Minecraft mc = Minecraft.getInstance();
		if (senderName != null && !senderName.isBlank() && isLocalPlayerName(mc, senderName)) {
			return;
		}
		lastStartPromptAtMs = now;
		forceNextStartPrompt = false;
		showStartPrompt(resolvePartyMemberName(senderName, null, "A party member"), true, false);
	}

	private boolean maybePromptStartFromInviteSignal(String plain, long now) {
		if (plain == null || plain.isBlank() || hasActiveSession()) {
			return false;
		}
		PartyChatMessage parsed = parsePartyChatMessage(plain);
		if (parsed == null || parsed.body == null || !PARTY_INVITE_SIGNAL.equalsIgnoreCase(parsed.body)) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && parsed.senderName != null && !parsed.senderName.isBlank() && isLocalPlayerName(mc, parsed.senderName)) {
			return false;
		}
		if (startPromptHiddenForSession) {
			return true;
		}
		lastStartPromptAtMs = now;
		forceNextStartPrompt = false;
		WwConfig cfg = wWaypointsClient.getConfig();
		boolean featureEnabled = cfg != null && cfg.partyLinkEnabled;
		String who = resolvePartyMemberName(parsed.senderName, null, "A party member");
		showStartPrompt(who, featureEnabled, true);
		logEvent("Invite prompt from party signal sender=" + who);
		return true;
	}

	private String resolveInvitePromptNameFromCompactPayload(String payload, String senderName) {
		if (payload == null || payload.isBlank()) {
			return resolvePartyMemberName(senderName, null, "A party member");
		}
		CompactParsedFrame frame = tryParseCompactFrame(payload, 0, false);
		if (frame == null) {
			return resolvePartyMemberName(senderName, null, "A party member");
		}
		String node = frame.actorCode > 0 ? ("actor:" + frame.actorCode) : null;
		if (frame.typeToken == COMPACT_TYPE_ACTOR) {
			CharVarReader reader = new CharVarReader(frame.body, 0);
			long announcedActor = readCvUnsigned(reader, -1L);
			String ignoredUuid = readCvBlob(reader);
			String nameToken = readCvBlob(reader);
			String embeddedName = decodeSafeString(nameToken);
			if (announcedActor > 0) {
				node = "actor:" + announcedActor;
			}
			if (ignoredUuid != null) {
				// keep parse alignment explicit; the uuid token is intentionally unused here.
			}
			return resolvePartyMemberName(
				embeddedName != null && !embeddedName.isBlank() ? embeddedName : senderName,
				node,
				"A party member"
			);
		}
		return resolvePartyMemberName(senderName, node, "A party member");
	}

	private String resolvePartyMemberName(String preferredName, String node, String fallback) {
		String name = preferredName;
		if (name == null || name.isBlank()) {
			name = resolveKnownPeerDisplayHint(node);
		}
		if (name == null || name.isBlank()) {
			name = resolveKnownPeerName(node);
		}
		if (name == null || name.isBlank() || name.startsWith("Peer ")) {
			name = displayNode(node);
		}
		if (name == null || name.isBlank() || name.startsWith("Peer ")) {
			name = fallback;
		}
		return name;
	}

	private static PartyChatMessage parsePartyChatMessage(String plain) {
		if (plain == null || plain.isBlank()) {
			return null;
		}
		String normalized = plain.replace('\u00A0', ' ').trim();
		int colon = normalized.lastIndexOf(':');
		if (colon <= 0 || colon + 1 >= normalized.length()) {
			return null;
		}
		String header = normalized.substring(0, colon).toUpperCase(Locale.ROOT);
		if (!header.contains("PARTY")) {
			return null;
		}
		String sender = extractPartySenderName(normalized, colon);
		String body = normalized.substring(colon + 1).trim();
		return new PartyChatMessage(sender, body);
	}

	private record PartyChatMessage(String senderName, String body) {}

	private void showStartPrompt(String who) {
		WwConfig cfg = wWaypointsClient.getConfig();
		boolean featureEnabled = cfg != null && cfg.partyLinkEnabled;
		showStartPrompt(who, featureEnabled, false);
	}

	private void showStartPrompt(String who, boolean featureEnabled) {
		showStartPrompt(who, featureEnabled, false);
	}

	private void showStartPrompt(String who, boolean featureEnabled, boolean explicitInvite) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null) {
			return;
		}
		MutableComponent prefix = Component.literal("[Party Link] ").withStyle(style -> style.withColor(PARTY_LINK_CHAT_COLOR));
		String message = explicitInvite
			? (who + " invited you to Party Link. ")
			: (who + " is sharing Party Link. ");
		MutableComponent body = Component.literal(message).withStyle(ChatFormatting.GRAY);
		MutableComponent start = Component.literal(featureEnabled ? "[Join]" : "[Enable and start]")
			.withStyle(style -> style
				.withColor(ChatFormatting.GREEN)
				.withBold(true)
				.withClickEvent(new ClickEvent.RunCommand("/wparty start"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(featureEnabled ? "Join Party Link session" : "Enable Party Link and start"))));
		MutableComponent nevermind = Component.literal(" [Not now]")
			.withStyle(style -> style
				.withColor(ChatFormatting.RED)
				.withClickEvent(new ClickEvent.RunCommand("/wparty stop"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Hide Party Link prompts for this session"))));
		displayClientMessage(prefix.append(body).append(start).append(nevermind));
	}

	private void handleSyncChunk(String[] parts, String frameType, long now) {
		String node = parts.length >= 3 ? parts[2] : "";
		ParsedSenderEnvelope envelope = parseDirectEnvelope(parts, node);
		int bodyIdx = envelope.bodyStart;
		if (parts.length < bodyIdx + 4) {
			return;
		}
		long seq = parseLong(parts[bodyIdx], -1L);
		int total = parseInt(parts[bodyIdx + 1], -1);
		int idx = parseInt(parts[bodyIdx + 2], -1);
		String chunk = parts[bodyIdx + 3];
		if (seq < 0 || total <= 0 || idx < 0 || idx >= total || chunk == null) {
			return;
		}
		long lastAppliedSeq = lastAppliedSyncSeqByNode.getOrDefault(node, -1L);
		if (seq <= lastAppliedSeq) {
			logEvent("Skip stale sync seq=" + seq + " last=" + lastAppliedSeq + " from " + displayNode(node));
			return;
		}
		String key = node + "|" + seq;
		IncomingSyncAssembly assembly = incomingSyncByKey.get(key);
		if (assembly == null || assembly.total != total) {
			assembly = new IncomingSyncAssembly(node, seq, total, now);
			incomingSyncByKey.put(key, assembly);
		}
		if (assembly.chunks[idx] == null) {
			assembly.chunks[idx] = decodeWireChunk(chunk);
			assembly.received++;
			boolean backgroundSync = TYPE_SYNC.equals(frameType);
			showReceiveProgress(Minecraft.getInstance(), displayNode(node), assembly.received, assembly.total, false, backgroundSync);
		}
		if (assembly.received < assembly.total) {
			return;
		}
		StringBuilder encoded = new StringBuilder();
		for (String c : assembly.chunks) {
			if (c == null) {
				return;
			}
			encoded.append(c);
		}
		incomingSyncByKey.remove(key);
		String decoded = encoded.toString();
		if (decoded == null || decoded.isBlank()) {
			return;
		}
		applyRemoteSnapshot(envelope.sender, decoded);
		lastAppliedSyncSeqByNode.put(node, seq);
		boolean backgroundSync = TYPE_SYNC.equals(frameType);
		showReceiveProgress(Minecraft.getInstance(), displayNode(node), assembly.total, assembly.total, true, backgroundSync);
	}

	private void handleDirectItemPatch(String[] parts, String ownerNodeId) {
		ParsedSenderEnvelope envelope = parseDirectEnvelope(parts, ownerNodeId);
		int bodyIdx = envelope.bodyStart;
		if (parts.length < bodyIdx + 2) {
			return;
		}
		String remoteId = decodeRemoteIdToken(parts[bodyIdx]);
		if (remoteId == null || remoteId.isBlank()) {
			return;
		}
		int mask = fromBase36(parts[bodyIdx + 1], 0);
		if (mask == 0) {
			return;
		}
		StringBuilder snapshot = new StringBuilder(128);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()))
			.append(SNAPSHOT_SEP)
			.append(TOKEN_ITEM_PATCH).append(',')
			.append(encodeRemoteIdToken(remoteId)).append(',')
			.append(toBase36(mask));
		int idx = bodyIdx + 2;
		if ((mask & PATCH_NAME) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		if ((mask & PATCH_COLOR) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		if ((mask & PATCH_ICON) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		if ((mask & PATCH_HIDDEN) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		if ((mask & PATCH_DISPLAY) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		if ((mask & PATCH_LABEL) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		if ((mask & PATCH_ICON_MODE) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		if ((mask & PATCH_GROUP_COLLAPSE) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		if ((mask & PATCH_RENDER_THROUGH) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		if ((mask & PATCH_PARENT_GROUP) != 0 && idx < parts.length) {
			snapshot.append(',').append(parts[idx++]);
		}
		logEvent("RX PATCH direct remote=" + shortNode(remoteId) + " mask=" + Integer.toHexString(mask));
		applyRemoteSnapshot(envelope.sender, snapshot.toString());
	}

	private void handleDirectCreate(String[] parts, String ownerNodeId) {
		ParsedSenderEnvelope envelope = parseDirectEnvelope(parts, ownerNodeId);
		int bodyIdx = envelope.bodyStart;
		if (parts.length < bodyIdx + 7) {
			return;
		}
		String remoteId = decodeRemoteIdToken(parts[bodyIdx]);
		Waypoint.Type type = parseTypeCode(parts[bodyIdx + 1]);
		if (remoteId == null || remoteId.isBlank() || type == null) {
			return;
		}
		int x = decodeSigned(parts[bodyIdx + 2], 0);
		int y = decodeSigned(parts[bodyIdx + 3], 64);
		int z = decodeSigned(parts[bodyIdx + 4], 0);
		int color = fromBase36(parts[bodyIdx + 5], 0xFFFFFF) & 0xFFFFFF;
		int createMask = fromBase36(parts[bodyIdx + 6], 0);
		int idx = bodyIdx + 7;
		String iconId = "minecraft:grass_block";
		boolean hidden = false;
		int display = Waypoint.DisplayMode.BOTH.ordinal();
		int label = Waypoint.LabelType.INITIAL.ordinal();
		int iconMode = Waypoint.IconLabelMode.BLOCK.ordinal();
		String parent = null;
		String collapse = SAFE_EMPTY;
		String renderThrough = encodeRenderThroughWallsToken(-1);
		String name = "";
		String clumpOffsets = SAFE_EMPTY;
		if ((createMask & CREATE_NAME) != 0 && idx < parts.length) {
			name = decodeSafeString(parts[idx++]);
		}
		if ((createMask & CREATE_ICON) != 0 && idx < parts.length) {
			String parsedIcon = decodeSafeString(parts[idx++]);
			if (parsedIcon != null && !parsedIcon.isBlank()) {
				iconId = parsedIcon;
			}
		}
		if ((createMask & CREATE_HIDDEN) != 0 && idx < parts.length) {
			hidden = "1".equals(parts[idx++]);
		}
		if ((createMask & CREATE_DISPLAY) != 0 && idx < parts.length) {
			display = fromBase36(parts[idx++], Waypoint.DisplayMode.BOTH.ordinal());
		}
		if ((createMask & CREATE_LABEL) != 0 && idx < parts.length) {
			label = fromBase36(parts[idx++], Waypoint.LabelType.INITIAL.ordinal());
		}
		if ((createMask & CREATE_ICON_MODE) != 0 && idx < parts.length) {
			iconMode = fromBase36(parts[idx++], Waypoint.IconLabelMode.BLOCK.ordinal());
		}
		if ((createMask & CREATE_PARENT_GROUP) != 0 && idx < parts.length) {
			String token = parts[idx++];
			parent = SAFE_EMPTY.equals(token) ? null : decodeRemoteIdToken(token);
		}
		if ((createMask & CREATE_GROUP_COLLAPSE) != 0 && idx < parts.length) {
			collapse = parts[idx++];
		}
		if ((createMask & CREATE_RENDER_THROUGH) != 0 && idx < parts.length) {
			renderThrough = parts[idx++];
		}
		if ((createMask & CREATE_CLUMP_OFFSETS) != 0 && idx < parts.length) {
			clumpOffsets = parts[idx++];
		}

		StringBuilder snapshot = new StringBuilder(192);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()))
			.append(SNAPSHOT_SEP)
			.append(TOKEN_ITEM).append(',')
			.append(encodeRemoteIdToken(remoteId)).append(',')
			.append(typeCode(type)).append(',')
			.append(encodeSafeString(name)).append(',')
			.append(encodeSigned(x)).append(',')
			.append(encodeSigned(y)).append(',')
			.append(encodeSigned(z)).append(',')
			.append(toBase36(color)).append(',')
			.append(encodeSafeString(iconId)).append(',')
			.append(hidden ? '1' : '0').append(',')
			.append(toBase36(display)).append(',')
			.append(toBase36(label)).append(',')
			.append(toBase36(iconMode)).append(',')
			.append(parent == null ? SAFE_EMPTY : encodeSafeString(parent)).append(',')
			.append(collapse == null || collapse.isBlank() ? SAFE_EMPTY : collapse).append(',')
			.append(renderThrough == null || renderThrough.isBlank() ? encodeRenderThroughWallsToken(-1) : renderThrough);
		if (type == Waypoint.Type.CLUMP) {
			snapshot.append(SNAPSHOT_SEP)
				.append(TOKEN_CLUMP_MEMBERS).append(',')
				.append(encodeRemoteIdToken(remoteId)).append(',')
				.append(clumpOffsets == null || clumpOffsets.isBlank() ? SAFE_EMPTY : clumpOffsets);
		}
		logEvent("RX CREATE direct remote=" + shortNode(remoteId) + " type=" + type.name());
		applyRemoteSnapshot(envelope.sender, snapshot.toString());
	}

	private void handleDirectDelete(String[] parts, String ownerNodeId) {
		ParsedSenderEnvelope envelope = parseDirectEnvelope(parts, ownerNodeId);
		int bodyIdx = envelope.bodyStart;
		if (parts.length < bodyIdx + 1) {
			return;
		}
		String idsToken = parts[bodyIdx];
		if (idsToken == null || idsToken.isBlank()) {
			return;
		}
		String[] idTokens = idsToken.split("!");
		StringBuilder snapshot = new StringBuilder(128);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()));
		int applied = 0;
		for (String token : idTokens) {
		String remoteId = decodeRemoteIdToken(token);
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			snapshot.append(SNAPSHOT_SEP)
				.append(TOKEN_REMOVE).append(',')
				.append(encodeRemoteIdToken(remoteId));
			applied++;
		}
		if (applied <= 0) {
			return;
		}
		logEvent("RX DELETE direct count=" + applied);
		applyRemoteSnapshot(envelope.sender, snapshot.toString());
	}

	private void handleDirectClumpPatch(String[] parts, String ownerNodeId) {
		ParsedSenderEnvelope envelope = parseDirectEnvelope(parts, ownerNodeId);
		int bodyIdx = envelope.bodyStart;
		if (parts.length < bodyIdx + 3) {
			return;
		}
		String remoteId = decodeRemoteIdToken(parts[bodyIdx]);
		if (remoteId == null || remoteId.isBlank()) {
			return;
		}
		int mask = fromBase36(parts[bodyIdx + 1], 0);
		int idx = bodyIdx + 2;
		String addRaw = SAFE_EMPTY;
		String removeRaw = SAFE_EMPTY;
		String beforeSig = SAFE_EMPTY;
		String afterSig = SAFE_EMPTY;
		if ((mask & CLUMP_PATCH_ADD) != 0 && idx < parts.length) {
			addRaw = parts[idx++];
		}
		if ((mask & CLUMP_PATCH_REMOVE) != 0 && idx < parts.length) {
			removeRaw = parts[idx++];
		}
		if ((mask & CLUMP_PATCH_BEFORE) != 0 && idx < parts.length) {
			beforeSig = parts[idx++];
		}
		if ((mask & CLUMP_PATCH_AFTER) != 0 && idx < parts.length) {
			afterSig = parts[idx++];
		}
		if ((addRaw == null || addRaw.isBlank()) && (removeRaw == null || removeRaw.isBlank())) {
			return;
		}
		StringBuilder snapshot = new StringBuilder(128);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()))
			.append(SNAPSHOT_SEP)
			.append(TOKEN_CLUMP_PATCH).append(',')
			.append(encodeRemoteIdToken(remoteId)).append(',')
			.append((addRaw == null || addRaw.isBlank()) ? SAFE_EMPTY : addRaw).append('!')
			.append((removeRaw == null || removeRaw.isBlank()) ? SAFE_EMPTY : removeRaw).append('!')
			.append((beforeSig == null || beforeSig.isBlank()) ? SAFE_EMPTY : beforeSig).append('!')
			.append((afterSig == null || afterSig.isBlank()) ? SAFE_EMPTY : afterSig);
		logEvent("RX CPATCH direct remote=" + shortNode(remoteId));
		applyRemoteSnapshot(envelope.sender, snapshot.toString());
	}

	private void handleDirectMove(String[] parts, String ownerNodeId) {
		ParsedSenderEnvelope envelope = parseDirectEnvelope(parts, ownerNodeId);
		int bodyIdx = envelope.bodyStart;
		if (parts.length < bodyIdx + 2) {
			return;
		}
		String parentToken = parts[bodyIdx];
		String idsToken = parts[bodyIdx + 1];
		if (idsToken == null || idsToken.isBlank()) {
			return;
		}
		String parentRemoteId = SAFE_EMPTY.equals(parentToken) ? null : decodeRemoteIdToken(parentToken);
		String[] idTokens = idsToken.split("!");
		StringBuilder snapshot = new StringBuilder(128);
		snapshot.append(TOKEN_HEADER_D2).append(',').append(toBase36(System.currentTimeMillis()));
		boolean hasAny = false;
		for (String idToken : idTokens) {
			String remoteId = decodeRemoteIdToken(idToken);
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			snapshot.append(SNAPSHOT_SEP)
				.append(TOKEN_PARENT).append(',')
				.append(encodeRemoteIdToken(remoteId)).append(',')
				.append(parentRemoteId == null ? SAFE_EMPTY : encodeRemoteIdToken(parentRemoteId));
			hasAny = true;
		}
		if (!hasAny) {
			return;
		}
		logEvent("RX MOVE direct count=" + idTokens.length + " parent=" + shortNode(parentRemoteId));
		applyRemoteSnapshot(envelope.sender, snapshot.toString());
	}

	private void handleBundledOps(String[] parts, String ownerNodeId) {
		ParsedSenderEnvelope envelope = parseDirectEnvelope(parts, ownerNodeId);
		int bodyIdx = envelope.bodyStart;
		if (parts.length < bodyIdx + 1) {
			return;
		}
		String encodedSnapshot = parts[bodyIdx];
		String decoded = decodeSafeString(encodedSnapshot);
		if (decoded == null || decoded.isBlank()) {
			return;
		}
		if (!decoded.regionMatches(true, 0, TOKEN_HEADER_D2 + ",", 0, (TOKEN_HEADER_D2 + ",").length())) {
			decoded = TOKEN_HEADER_D2 + "," + toBase36(System.currentTimeMillis()) + SNAPSHOT_SEP + decoded;
		}
		logEvent("RX OPS bundled");
		applyRemoteSnapshot(envelope.sender, decoded);
	}

	private void handleClearRequest(String[] parts, String sessionId, long now) {
		if (parts.length < 5) {
			return;
		}
		String requesterNode = parts[2];
		String requestId = parts[4];
		if (requestId == null || requestId.isBlank()) {
			return;
		}
		logEvent("RX CLR_REQ legacy id=" + requestId + " from " + displayNode(requesterNode));
		applyLocalClearCommit(now);
		notifyClient("Clear committed.");
	}

	private void handleClearAck(String[] parts) {
		// Legacy ACK flow retired in favor of one-click CLR_COMMIT.
	}

	private void handleClearCommit(String[] parts) {
		if (parts.length < 5) {
			return;
		}
		String requestId = parts[4];
		if (!hasActiveSession()) {
			return;
		}
		if (pendingClearCommitPayload != null && !pendingClearCommitPayload.isBlank() && pendingClearCommitPayload.contains("|" + requestId)) {
			pendingClearCommitPayload = "";
			pendingClearCommitUntilMs = 0L;
			pendingClearCommitAttempts = 0;
		}
		incomingClearById.remove(requestId);
		applyLocalClearCommit(System.currentTimeMillis());
		if (shouldNotifyReceiveChat()) {
			notifyClient("Clear committed.");
		}
		if (shouldPlayReceiveSounds()) {
			playNotifyDing();
		}
		logEvent("RX CLR_COMMIT id=" + requestId);
	}

	private void queueSyncPayload(
		String snapshot,
		long now,
		String frameType,
		String context,
		Map<String, LocalSyncState> targetStates,
		Collection<String> sendingRemoteIds
	) {
		String encoded = snapshot != null ? snapshot.trim() : "";
		if (encoded.isBlank()) {
			return;
		}
		if (outgoingIndex < outgoingChunks.size()) {
			deferredFullSyncAfterSend = true;
			deferredFullSyncContext = (context != null && !context.isBlank()) ? context : "Syncing";
			logEvent("Deferring sync while active queue runs; context=" + deferredFullSyncContext);
			return;
		}
		String syncType = TYPE_SYNC;
		long seq = nextSeq++;
		boolean strictWire = isStrictWireMode(now) || TYPE_SYNC.equals(syncType);
		int chunkSize = Math.max(MIN_SYNC_CHUNK_CHARS, Math.min(CHUNK_MAX_CHARS, computeSafeSyncChunkChars(seq, syncType, strictWire)));
		List<String> builtChunks = List.of();
		int total = 0;
		while (chunkSize >= MIN_SYNC_CHUNK_CHARS) {
			List<String> candidate = buildSyncChunkPayloads(syncType, seq, encoded, chunkSize, strictWire, WIRE_CHUNK_PREFIX_SAFE, now);
			if (!candidate.isEmpty() && allPayloadsFitBudget(candidate)) {
				builtChunks = candidate;
				total = candidate.size();
				break;
			}
			if (chunkSize == MIN_SYNC_CHUNK_CHARS) {
				break;
			}
			chunkSize = Math.max(MIN_SYNC_CHUNK_CHARS, chunkSize - 10);
		}
		if (builtChunks.isEmpty()) {
			logEvent("Drop " + syncType + " snapshot payload: unable to fit chat budget bytes=" + encoded.length());
			notifyClient("Sync payload too large for chat budget. Try Sync again.");
			return;
		}
		outgoingChunks.clear();
		outgoingIndex = 0;
		outgoingFrameType = syncType;
		outgoingQueueStartedAtMs = now;
		lastSentSyncChunkIndex = -1;
		syncChunkRejectStreak = 0;
		activeSyncRechunkAttempts = 0;
		lastSyncChunkRejectAtMs = 0L;
		strictWireRebuildNonce = 0L;
		pendingSentStateByRemoteId.clear();
		pendingSentPeerNodes.clear();
		outgoingChunks.addAll(builtChunks);
		for (String chunkPayload : builtChunks) {
			rememberTrackedRemoteIdsForPayload(chunkPayload, sendingRemoteIds);
		}
		lastChunkSentAtMs = now - CHUNK_INTERVAL_MS;
		progressTotalChunks = total;
		progressSentChunks = 0;
		progressActive = true;
		progressContext = context != null && !context.isBlank() ? context : "Syncing";
		stagePendingSentBaseline(targetStates, currentTrackedPeerNodes(now));
		markRemoteIdsSending(sendingRemoteIds, now);
		lastProgressHudAtMs = 0L;
		txSyncQueuedCount++;
		showProgress(Minecraft.getInstance(), false);
		logEvent("Queued " + syncType + " seq=" + seq + " chunks=" + total + " bytes=" + encoded.length() + " chunkSize=" + chunkSize);
	}

	private List<String> buildSyncChunkPayloads(
		String syncType,
		long seq,
		String encoded,
		int chunkSize,
		boolean strictWire,
		String modePrefix,
		long seedBase
	) {
		String body = encoded != null ? encoded : "";
		if (body.isBlank() || chunkSize <= 0) {
			return List.of();
		}
		int total = Math.max(1, (int) Math.ceil((double) body.length() / (double) chunkSize));
		List<String> chunks = new ArrayList<>(total);
		for (int i = 0; i < total; i++) {
			int from = i * chunkSize;
			int to = Math.min(body.length(), from + chunkSize);
			String chunk = body.substring(from, to);
			// Sync chunks are wrapped by transport on sendPartyCommand. Keep body chunk raw here so we do not
			// double-encode unicode and accidentally blow the chat budget on larger snapshots.
			chunks.add(buildOpPayload(syncType, Long.toString(seq), Integer.toString(total), Integer.toString(i), chunk));
		}
		return chunks;
	}

	private boolean allPayloadsFitBudget(List<String> payloads) {
		if (payloads == null || payloads.isEmpty()) {
			return false;
		}
		for (String payload : payloads) {
			if (!payloadFitsChatBudget(payload)) {
				return false;
			}
		}
		return true;
	}

	private boolean isStrictWireMode(long now) {
		return strictWireModeUntilMs > now;
	}

	private void rebuildPendingChunksForStrictWire(long now) {
		if (outgoingIndex >= outgoingChunks.size()) {
			return;
		}
		String[] strictModes = new String[] {
			WIRE_CHUNK_PREFIX_HEX,
			WIRE_CHUNK_PREFIX_SAFE
		};
		long rebuildNonce = ++strictWireRebuildNonce;
		String firstMode = strictModes[(int) Math.floorMod(rebuildNonce, strictModes.length)];
		for (int i = outgoingIndex; i < outgoingChunks.size(); i++) {
			String payload = outgoingChunks.get(i);
			String mode = strictModes[(int) Math.floorMod(rebuildNonce + (long) i, strictModes.length)];
			String rebuilt = rebuildPayloadWithStrictWireChunk(payload, mode, rebuildNonce + i);
			if (rebuilt != null && !rebuilt.isBlank()) {
				outgoingChunks.set(i, rebuilt);
			}
		}
		lastChunkSentAtMs = now - CHUNK_INTERVAL_MS;
		logEvent("Rebuilt pending chunks for strict wire mode; retryFrom=" + (outgoingIndex + 1) + " mode=" + firstMode + " nonce=" + rebuildNonce);
	}

	private boolean retryActiveSyncQueueWithSmallerChunks(long now) {
		if (outgoingIndex >= outgoingChunks.size()) {
			return false;
		}
		if (!TYPE_SYNC.equals(outgoingFrameType) && !TYPE_SYNC_DELTA.equals(outgoingFrameType)) {
			return false;
		}
		if (activeSyncRechunkAttempts >= 3) {
			return false;
		}
		StringBuilder merged = new StringBuilder();
		for (String payload : outgoingChunks) {
			if (payload == null || payload.isBlank()) {
				return false;
			}
			String[] parts = payload.split("\\|", -1);
			if (parts.length < 8) {
				return false;
			}
			String ownerNodeId = parts.length >= 3 ? parts[2] : "";
			int bodyIdx = parseDirectBodyStart(parts, ownerNodeId);
			int chunkIdx = bodyIdx + 3;
			if (parts.length <= chunkIdx) {
				return false;
			}
			merged.append(decodeWireChunk(parts[chunkIdx]));
		}
		String mergedBody = merged.toString();
		if (mergedBody.isBlank()) {
			return false;
		}
		int previousTotal = Math.max(1, outgoingChunks.size());
		int currentChunkSize = Math.max(MIN_SYNC_CHUNK_CHARS, (int) Math.ceil((double) mergedBody.length() / (double) previousTotal));
		int nextChunkSize = Math.max(MIN_SYNC_CHUNK_CHARS, currentChunkSize - 12);
		List<String> rebuilt = List.of();
		long seq = nextSeq++;
		boolean strictWire = isStrictWireMode(now) || TYPE_SYNC.equals(outgoingFrameType);
		int probeSize = nextChunkSize;
		while (probeSize >= MIN_SYNC_CHUNK_CHARS) {
			List<String> candidate = buildSyncChunkPayloads(outgoingFrameType, seq, mergedBody, probeSize, strictWire, WIRE_CHUNK_PREFIX_SAFE, now + activeSyncRechunkAttempts * 257L);
			if (!candidate.isEmpty() && allPayloadsFitBudget(candidate)) {
				rebuilt = candidate;
				nextChunkSize = probeSize;
				break;
			}
			if (probeSize == MIN_SYNC_CHUNK_CHARS) {
				break;
			}
			probeSize = Math.max(MIN_SYNC_CHUNK_CHARS, probeSize - 8);
		}
		if (rebuilt.isEmpty()) {
			return false;
		}
		activeSyncRechunkAttempts++;
		outgoingChunks.clear();
		outgoingChunks.addAll(rebuilt);
		outgoingIndex = 0;
		lastSentSyncChunkIndex = -1;
		syncChunkRejectStreak = 0;
		lastSyncChunkRejectAtMs = 0L;
		strictWireRebuildNonce = 0L;
		lastChunkSentAtMs = now - CHUNK_INTERVAL_MS;
		progressTotalChunks = rebuilt.size();
		progressSentChunks = 0;
		progressActive = true;
		lastProgressHudAtMs = 0L;
		logEvent("Rechunked active sync queue after payload_too_long attempt=" + activeSyncRechunkAttempts
			+ " newSeq=" + seq
			+ " chunks=" + rebuilt.size()
			+ " chunkSize=" + nextChunkSize);
		return true;
	}

	private String rebuildPayloadWithStrictWireChunk(String payload, String modePrefix, long seed) {
		if (payload == null || payload.isBlank()) {
			return payload;
		}
		String[] parts = payload.split("\\|", -1);
		if (parts.length < 8) {
			return payload;
		}
		String ownerNodeId = parts.length >= 3 ? parts[2] : "";
		int bodyIdx = parseDirectBodyStart(parts, ownerNodeId);
		int chunkIdx = bodyIdx + 3;
		if (parts.length <= chunkIdx) {
			return payload;
		}
		String decoded = decodeWireChunk(parts[chunkIdx]);
		String strictChunk = encodeWireChunk(decoded, true, modePrefix, seed);
		parts[chunkIdx] = strictChunk;
		String rebuilt = String.join("|", parts);
		if (payloadFitsChatBudget(rebuilt)) {
			return rebuilt;
		}
		String safeChunk = encodeWireChunk(decoded, true, WIRE_CHUNK_PREFIX_SAFE, seed);
		parts[chunkIdx] = safeChunk;
		rebuilt = String.join("|", parts);
		if (payloadFitsChatBudget(rebuilt)) {
			return rebuilt;
		}
		return payload;
	}

	private boolean shouldPreemptActiveSyncForLocalChanges(long now) {
		if (outgoingIndex >= outgoingChunks.size()) {
			return false;
		}
		if (!TYPE_SYNC.equals(outgoingFrameType) && !TYPE_SYNC_DELTA.equals(outgoingFrameType)) {
			return false;
		}
		if (isBackgroundProgressContext(progressContext)) {
			// Background/resync traffic should never block immediate user edits.
			return true;
		}
		if (localHashChangedAtMs <= 0L || localHashChangedAtMs < outgoingQueueStartedAtMs) {
			return false;
		}
		if (now - outgoingQueueStartedAtMs < 300L) {
			return false;
		}
		return (outgoingChunks.size() - outgoingIndex) > 0;
	}

	private void preemptActiveSyncQueue(long now) {
		int remaining = Math.max(0, outgoingChunks.size() - outgoingIndex);
		outgoingChunks.clear();
		outgoingIndex = 0;
		outgoingFrameType = "";
		outgoingQueueStartedAtMs = 0L;
		lastSentSyncChunkIndex = -1;
		syncChunkRejectStreak = 0;
		lastSyncChunkRejectAtMs = 0L;
		strictWireRebuildNonce = 0L;
		pendingSentStateByRemoteId.clear();
		clearWaypointSendingMarkers();
		progressActive = false;
		progressTotalChunks = 0;
		progressSentChunks = 0;
		clearControlProgress();
		lastChunkSentAtMs = now - CHUNK_INTERVAL_MS;
		deferredFullSyncAfterSend = false;
		deferredFullSyncContext = "Syncing";
		// Force immediate delta send for the latest local edits.
		localHashChangedAtMs = now - SYNC_DEBOUNCE_MS;
		lastSyncSentAtMs = now - SYNC_MIN_INTERVAL_MS;
		logEvent("Preempted active sync queue to prioritize local changes; droppedRemaining=" + remaining);
	}

	private void commitPendingSentBaseline() {
		if (pendingSentStateByRemoteId.isEmpty()) {
			pendingSentPeerNodes.clear();
			return;
		}
		lastSentStateByRemoteId.clear();
		lastSentStateByRemoteId.putAll(pendingSentStateByRemoteId);
		pendingSentStateByRemoteId.clear();
		pendingSentPeerNodes.clear();
	}

	private Map<String, LocalSyncState> effectiveSentStateByRemoteId() {
		return pendingSentStateByRemoteId.isEmpty() ? lastSentStateByRemoteId : pendingSentStateByRemoteId;
	}

	private Map<String, LocalSyncState> copyEffectiveSentStateByRemoteId() {
		return new HashMap<>(effectiveSentStateByRemoteId());
	}

	private void stagePendingSentBaseline(Map<String, LocalSyncState> targetStates) {
		stagePendingSentBaseline(targetStates, null);
	}

	private void stagePendingSentBaseline(Map<String, LocalSyncState> targetStates, Collection<String> peerNodes) {
		pendingSentStateByRemoteId.clear();
		pendingSentPeerNodes.clear();
		if (targetStates == null || targetStates.isEmpty()) {
			return;
		}
		pendingSentStateByRemoteId.putAll(targetStates);
		if (peerNodes == null || peerNodes.isEmpty()) {
			return;
		}
		for (String peerNode : peerNodes) {
			if (peerNode == null || peerNode.isBlank() || isLikelyLocalNode(peerNode)) {
				continue;
			}
			pendingSentPeerNodes.add(peerNode);
		}
	}

	private boolean hasVisiblePendingDeliveryWork() {
		return progressActive
			|| outgoingIndex < outgoingChunks.size()
			|| totalVisibleControlQueueSize() > 0
			|| totalVisibleInflightCount() > 0;
	}

	private void updatePeerAcknowledgedBaseline(Collection<String> peerNodes, Map<String, LocalSyncState> targetStates) {
		if (peerNodes == null || peerNodes.isEmpty() || targetStates == null) {
			return;
		}
		for (String peerNode : peerNodes) {
			if (peerNode == null || peerNode.isBlank() || isLikelyLocalNode(peerNode)) {
				continue;
			}
			String canonical = canonicalPeerKey(peerNode);
			if (canonical == null || canonical.isBlank()) {
				continue;
			}
			Map<String, LocalSyncState> baseline = acknowledgedStateByPeerCanonical.computeIfAbsent(canonical, k -> new HashMap<>());
			baseline.clear();
			baseline.putAll(targetStates);
		}
	}

	private Map<String, LocalSyncState> acknowledgedStateForPeer(String peerNode) {
		if (peerNode == null || peerNode.isBlank()) {
			return Map.of();
		}
		Map<String, LocalSyncState> baseline = acknowledgedStateByPeerCanonical.get(canonicalPeerKey(peerNode));
		return baseline != null ? baseline : Map.of();
	}

	private void maybeCommitPendingSentBaseline(long now) {
		if (pendingSentStateByRemoteId.isEmpty() || hasVisiblePendingDeliveryWork() || !remoteAckProblemUntilMs.isEmpty()) {
			return;
		}
		Set<String> peers = !pendingSentPeerNodes.isEmpty() ? new HashSet<>(pendingSentPeerNodes) : currentTrackedPeerNodes(now);
		if (!peers.isEmpty()) {
			updatePeerAcknowledgedBaseline(peers, pendingSentStateByRemoteId);
		}
		commitPendingSentBaseline();
	}

	private Set<String> collectOutboundRemoteIds(
		Map<String, LocalSyncState> upsertStates,
		Set<String> removedRemoteIds,
		Map<String, SyncItemPatchPayload> itemPatchByRemoteId,
		Map<String, ClumpDeltaPayload> clumpDeltaByRemoteId,
		Map<String, List<String>> parentMovesByParentRemoteId
	) {
		Set<String> outboundRemoteIds = new HashSet<>();
		if (upsertStates != null && !upsertStates.isEmpty()) {
			outboundRemoteIds.addAll(upsertStates.keySet());
		}
		if (removedRemoteIds != null && !removedRemoteIds.isEmpty()) {
			outboundRemoteIds.addAll(removedRemoteIds);
		}
		if (itemPatchByRemoteId != null && !itemPatchByRemoteId.isEmpty()) {
			outboundRemoteIds.addAll(itemPatchByRemoteId.keySet());
		}
		if (clumpDeltaByRemoteId != null && !clumpDeltaByRemoteId.isEmpty()) {
			outboundRemoteIds.addAll(clumpDeltaByRemoteId.keySet());
		}
		if (parentMovesByParentRemoteId != null && !parentMovesByParentRemoteId.isEmpty()) {
			for (List<String> movedRemoteIds : parentMovesByParentRemoteId.values()) {
				if (movedRemoteIds == null || movedRemoteIds.isEmpty()) {
					continue;
				}
				outboundRemoteIds.addAll(movedRemoteIds);
			}
		}
		outboundRemoteIds.removeIf(remoteId -> remoteId == null || remoteId.isBlank());
		return outboundRemoteIds;
	}

	private Map<String, LocalSyncState> collectLocalSyncStates() {
		WaypointManager mgr = wWaypointsClient.waypointManager;
		Waypoint partyFolder = findPartyFolder(mgr);
		String partyFolderId = partyFolder != null ? partyFolder.getId() : null;
		Map<String, LocalSyncState> states = new HashMap<>();
		for (Waypoint wp : mgr.getWaypoints()) {
			if (!shouldSyncWaypoint(wp, mgr, partyFolderId)) {
				continue;
			}
			Waypoint.Type type = wp.getType();
			if (type == Waypoint.Type.GROUP || type == Waypoint.Type.NORMAL || type == Waypoint.Type.CLUMP) {
				String remoteId = toSyncRemoteId(wp.getId());
				String parentGroup = toSyncRemoteIdOrNull(mgr.getGroupIdForWaypoint(wp.getId()));
				SyncItem item = new SyncItem(
					remoteId,
					type,
					wp.getName() != null ? wp.getName() : "",
					wp.getX(),
					wp.getY(),
					wp.getZ(),
					wp.getColor() & 0xFFFFFF,
					wp.getIconId() != null ? wp.getIconId() : "minecraft:grass_block",
					wp.isHidden(),
					wp.getDisplayMode(),
					wp.getLabelType(),
					wp.getIconLabelMode(),
					parentGroup,
					(type == Waypoint.Type.GROUP && wp.hasGroupCollapseDistanceOverride())
						? Math.round(wp.getGroupCollapseDistanceOverride() * 100.0f)
						: Integer.MIN_VALUE,
					encodeRenderThroughWallsState(wp),
					syncEditedAtMs(wp),
					wp.getPartyLastEditorNode(),
					normalizeUuidString(wp.getPartyLastEditorUuid()),
					wp.getPartyLastEditorName()
				);
				String clumpOffsets = SAFE_EMPTY;
				if (type == Waypoint.Type.CLUMP) {
					clumpOffsets = encodeClumpOffsets(mgr.getClumpData(wp.getId()), wp.getX(), wp.getY(), wp.getZ());
				}
				states.put(remoteId, new LocalSyncState(item, clumpOffsets, digestSyncState(item, clumpOffsets)));
			}
		}
		return states;
	}

	private LocalSyncState captureStateForWaypoint(Waypoint wp) {
		WaypointManager mgr = wWaypointsClient.waypointManager;
		if (wp == null || mgr == null) {
			return null;
		}
		Waypoint partyFolder = findPartyFolder(mgr);
		String partyFolderId = partyFolder != null ? partyFolder.getId() : null;
		if (!shouldSyncWaypoint(wp, mgr, partyFolderId)) {
			return null;
		}
		Waypoint.Type type = wp.getType();
		if (type != Waypoint.Type.GROUP && type != Waypoint.Type.NORMAL && type != Waypoint.Type.CLUMP) {
			return null;
		}
		String remoteId = toSyncRemoteId(wp.getId());
		String parentGroup = toSyncRemoteIdOrNull(mgr.getGroupIdForWaypoint(wp.getId()));
		SyncItem item = new SyncItem(
			remoteId,
			type,
			wp.getName() != null ? wp.getName() : "",
			wp.getX(),
			wp.getY(),
			wp.getZ(),
			wp.getColor() & 0xFFFFFF,
			wp.getIconId() != null ? wp.getIconId() : "minecraft:grass_block",
			wp.isHidden(),
			wp.getDisplayMode(),
			wp.getLabelType(),
			wp.getIconLabelMode(),
			parentGroup,
			(type == Waypoint.Type.GROUP && wp.hasGroupCollapseDistanceOverride())
				? Math.round(wp.getGroupCollapseDistanceOverride() * 100.0f)
				: Integer.MIN_VALUE,
			encodeRenderThroughWallsState(wp),
			syncEditedAtMs(wp),
			wp.getPartyLastEditorNode(),
			normalizeUuidString(wp.getPartyLastEditorUuid()),
			wp.getPartyLastEditorName()
		);
		String clumpOffsets = SAFE_EMPTY;
		if (type == Waypoint.Type.CLUMP) {
			clumpOffsets = encodeClumpOffsets(mgr.getClumpData(wp.getId()), wp.getX(), wp.getY(), wp.getZ());
		}
		return new LocalSyncState(item, clumpOffsets, digestSyncState(item, clumpOffsets));
	}


	private Map<String, Long> toRemovedRemoteIdMap(Collection<String> remoteIds, long now) {
		if (remoteIds == null || remoteIds.isEmpty()) {
			return Map.of();
		}
		Map<String, Long> out = new LinkedHashMap<>();
		for (String remoteId : remoteIds) {
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			Long tombstoneAt = deletedRemoteTombstones.get(remoteId);
			out.put(remoteId, tombstoneAt != null && tombstoneAt.longValue() > 0L ? tombstoneAt.longValue() : now);
		}
		return out;
	}

	private Map<String, LocalSyncState> collectRecentSyncStates(Map<String, LocalSyncState> currentStates, long sinceMs, int maxItems) {
		if (currentStates == null || currentStates.isEmpty() || sinceMs <= 0L || maxItems <= 0) {
			return Map.of();
		}
		WaypointManager mgr = wWaypointsClient.waypointManager;
		if (mgr == null) {
			return Map.of();
		}
		Waypoint partyFolder = findPartyFolder(mgr);
		String partyFolderId = partyFolder != null ? partyFolder.getId() : null;
		List<Map.Entry<String, Long>> ranked = new ArrayList<>();
		for (Waypoint wp : mgr.getWaypoints()) {
			if (wp == null || wp.getId() == null) {
				continue;
			}
			if (!shouldSyncWaypoint(wp, mgr, partyFolderId)) {
				continue;
			}
			long editedAt = wp.getPartyLastEditAtMs();
			if (editedAt <= sinceMs) {
				continue;
			}
			String remoteId = toSyncRemoteId(wp.getId());
			if (remoteId == null || remoteId.isBlank() || !currentStates.containsKey(remoteId)) {
				continue;
			}
			ranked.add(Map.entry(remoteId, editedAt));
		}
		if (ranked.isEmpty()) {
			return Map.of();
		}
		ranked.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
		Map<String, LocalSyncState> out = new LinkedHashMap<>();
		for (Map.Entry<String, Long> e : ranked) {
			if (out.size() >= maxItems) {
				break;
			}
			LocalSyncState state = currentStates.get(e.getKey());
			if (state != null) {
				out.putIfAbsent(e.getKey(), state);
			}
		}
		return out;
	}

	private long computeKnownPartyEditWatermarkMs() {
		long now = System.currentTimeMillis();
		// For manual sync we need a conservative lower-bound ("changes I may have missed since..."),
		// not the newest local edit timestamp. Using max(local edits) can hide older missed deletes/updates.
		long watermark = 0L;
		if (lastCompletedCompactSyncAtMs > 0L) {
			watermark = lastCompletedCompactSyncAtMs;
		}
		if (lastDisconnectAtMs > 0L) {
			watermark = (watermark <= 0L) ? lastDisconnectAtMs : Math.min(watermark, lastDisconnectAtMs);
		}
		if (watermark <= 0L && lastRxAtMs > 0L) {
			watermark = lastRxAtMs;
		}
		if (watermark <= 0L) {
			watermark = Math.max(0L, now - COMPACT_SYNC_RECENT_FALLBACK_WINDOW_MS);
		}
		// Small overlap to absorb clock drift / ordering jitter across peers.
		return Math.max(0L, watermark - 3_000L);
	}

	private String buildSnapshotPayload(
		Map<String, LocalSyncState> states,
		boolean fullSnapshot,
		Map<String, Long> removedRemoteIds,
		Map<String, String> parentOnlyByRemoteId,
		Map<String, SyncItemPatchPayload> itemPatchesByRemoteId,
		Set<String> includeClumpOffsetsByRemoteId,
		Map<String, ClumpDeltaPayload> clumpDeltaByRemoteId,
		Set<String> clumpPatchOnlyRemoteIds
	) {
		Map<String, LocalSyncState> safeStates = states != null ? states : Map.of();
		Map<String, String> safeParentOnly = parentOnlyByRemoteId != null ? parentOnlyByRemoteId : Map.of();
		Map<String, SyncItemPatchPayload> safeItemPatches = itemPatchesByRemoteId != null ? itemPatchesByRemoteId : Map.of();
		Map<String, Long> safeRemoved = removedRemoteIds != null ? removedRemoteIds : Map.of();
		Map<String, ClumpDeltaPayload> safeClumpDelta = clumpDeltaByRemoteId != null ? clumpDeltaByRemoteId : Map.of();
		Set<String> safeClumpPatchOnly = clumpPatchOnlyRemoteIds != null ? clumpPatchOnlyRemoteIds : Set.of();
		String header = fullSnapshot ? TOKEN_HEADER_S2 : TOKEN_HEADER_D2;
		StringBuilder out = new StringBuilder(96 + safeStates.size() * 120);
		out.append(header).append(',').append(toBase36(System.currentTimeMillis()));
		Set<String> emittedClumpPayloadIds = new HashSet<>();
		for (LocalSyncState state : orderSnapshotStates(safeStates)) {
			SyncItem it = state.item;
			boolean patchOnly = !fullSnapshot && safeClumpPatchOnly.contains(it.remoteId);
			if (!patchOnly) {
				out.append(SNAPSHOT_SEP)
					.append(TOKEN_ITEM).append(',')
					.append(encodeRemoteIdToken(it.remoteId)).append(',')
					.append(typeCode(it.type)).append(',')
					.append(encodeSafeString(it.name)).append(',')
					.append(encodeSigned(it.x)).append(',')
					.append(encodeSigned(it.y)).append(',')
					.append(encodeSigned(it.z)).append(',')
					.append(toBase36(it.color & 0xFFFFFF)).append(',')
					.append(encodeSafeString(it.iconId)).append(',')
					.append(it.hidden ? '1' : '0').append(',')
					.append(toBase36(it.displayMode.ordinal())).append(',')
					.append(toBase36(it.labelType.ordinal())).append(',')
					.append(toBase36(it.iconLabelMode.ordinal())).append(',')
					.append(it.parentGroupRemoteId == null ? SAFE_EMPTY : encodeRemoteIdToken(it.parentGroupRemoteId)).append(',')
					.append(it.groupCollapseDistanceCm == Integer.MIN_VALUE ? SAFE_EMPTY : encodeSigned(it.groupCollapseDistanceCm)).append(',')
					.append(encodeRenderThroughWallsToken(it.renderThroughWallsState)).append(',')
					.append(toBase36(it.editedAtMs)).append(',')
					.append(it.editorNodeId == null || it.editorNodeId.isBlank() ? SAFE_EMPTY : encodeSafeString(it.editorNodeId)).append(',')
					.append(it.editorUuid == null || it.editorUuid.isBlank() ? SAFE_EMPTY : encodeSafeString(it.editorUuid)).append(',')
					.append(it.editorName == null || it.editorName.isBlank() ? SAFE_EMPTY : encodeSafeString(it.editorName));
			}
			boolean includeClumpOffsets = fullSnapshot
				|| includeClumpOffsetsByRemoteId == null
				|| includeClumpOffsetsByRemoteId.contains(it.remoteId);
			ClumpDeltaPayload deltaPayload = !fullSnapshot ? safeClumpDelta.get(it.remoteId) : null;
			if (it.type == Waypoint.Type.CLUMP && (includeClumpOffsets || (deltaPayload != null && !deltaPayload.isEmpty()))) {
				if (deltaPayload != null && !deltaPayload.isEmpty()) {
					out.append(SNAPSHOT_SEP)
						.append(TOKEN_CLUMP_PATCH).append(',')
						.append(encodeRemoteIdToken(it.remoteId)).append(',')
						.append(deltaPayload.addOffsets).append('!')
						.append(deltaPayload.removeOffsets).append('!')
						.append(deltaPayload.beforeSignature).append('!')
						.append(deltaPayload.afterSignature);
					emittedClumpPayloadIds.add(it.remoteId);
				} else {
					out.append(SNAPSHOT_SEP)
						.append(TOKEN_CLUMP_MEMBERS).append(',')
						.append(encodeRemoteIdToken(it.remoteId)).append(',')
						.append(state.clumpOffsets != null && !state.clumpOffsets.isBlank() ? state.clumpOffsets : SAFE_EMPTY);
					emittedClumpPayloadIds.add(it.remoteId);
				}
			}
		}
		if (!fullSnapshot && !safeClumpDelta.isEmpty()) {
			for (Map.Entry<String, ClumpDeltaPayload> patchEntry : safeClumpDelta.entrySet()) {
				String remoteId = patchEntry.getKey();
				ClumpDeltaPayload deltaPayload = patchEntry.getValue();
				if (remoteId == null || remoteId.isBlank() || deltaPayload == null || deltaPayload.isEmpty()) {
					continue;
				}
				if (emittedClumpPayloadIds.contains(remoteId)) {
					continue;
				}
				out.append(SNAPSHOT_SEP)
					.append(TOKEN_CLUMP_PATCH).append(',')
					.append(encodeRemoteIdToken(remoteId)).append(',')
					.append(deltaPayload.addOffsets).append('!')
					.append(deltaPayload.removeOffsets).append('!')
					.append(deltaPayload.beforeSignature).append('!')
					.append(deltaPayload.afterSignature);
			}
		}
		if (!fullSnapshot) {
			for (Map.Entry<String, SyncItemPatchPayload> e : safeItemPatches.entrySet()) {
				String remoteId = e.getKey();
				SyncItemPatchPayload patch = e.getValue();
				if (remoteId == null || remoteId.isBlank() || patch == null || patch.isEmpty()) {
					continue;
				}
				out.append(SNAPSHOT_SEP)
					.append(TOKEN_ITEM_PATCH).append(',')
					.append(encodeRemoteIdToken(remoteId)).append(',')
					.append(toBase36(patch.mask));
				if ((patch.mask & PATCH_NAME) != 0) {
					out.append(',').append(encodeSafeString(patch.name != null ? patch.name : ""));
				}
				if ((patch.mask & PATCH_COLOR) != 0) {
					out.append(',').append(toBase36((patch.color != null ? patch.color : 0xFFFFFF) & 0xFFFFFF));
				}
				if ((patch.mask & PATCH_ICON) != 0) {
					out.append(',').append(encodeSafeString(patch.iconId != null ? patch.iconId : "minecraft:grass_block"));
				}
				if ((patch.mask & PATCH_HIDDEN) != 0) {
					out.append(',').append(Boolean.TRUE.equals(patch.hidden) ? '1' : '0');
				}
				if ((patch.mask & PATCH_DISPLAY) != 0) {
					int ord = patch.displayModeOrdinal != null ? patch.displayModeOrdinal : Waypoint.DisplayMode.BOTH.ordinal();
					out.append(',').append(toBase36(ord));
				}
				if ((patch.mask & PATCH_LABEL) != 0) {
					int ord = patch.labelTypeOrdinal != null ? patch.labelTypeOrdinal : Waypoint.LabelType.INITIAL.ordinal();
					out.append(',').append(toBase36(ord));
				}
				if ((patch.mask & PATCH_ICON_MODE) != 0) {
					int ord = patch.iconLabelModeOrdinal != null ? patch.iconLabelModeOrdinal : Waypoint.IconLabelMode.BLOCK.ordinal();
					out.append(',').append(toBase36(ord));
				}
				if ((patch.mask & PATCH_GROUP_COLLAPSE) != 0) {
					int value = patch.groupCollapseDistanceCm != null ? patch.groupCollapseDistanceCm : Integer.MIN_VALUE;
					out.append(',').append(value == Integer.MIN_VALUE ? SAFE_EMPTY : encodeSigned(value));
				}
				if ((patch.mask & PATCH_RENDER_THROUGH) != 0) {
					int value = patch.renderThroughWallsState != null ? patch.renderThroughWallsState : -1;
					out.append(',').append(encodeRenderThroughWallsToken(value));
				}
				if ((patch.mask & PATCH_PARENT_GROUP) != 0) {
					out.append(',').append(patch.parentGroupRemoteId == null ? SAFE_EMPTY : encodeRemoteIdToken(patch.parentGroupRemoteId));
				}
			}
			for (Map.Entry<String, String> e : safeParentOnly.entrySet()) {
				String remoteId = e.getKey();
				if (remoteId == null || remoteId.isBlank()) {
					continue;
				}
				String parentRemoteId = e.getValue();
				out.append(SNAPSHOT_SEP)
					.append(TOKEN_PARENT).append(',')
					.append(encodeRemoteIdToken(remoteId)).append(',')
					.append(parentRemoteId == null ? SAFE_EMPTY : encodeRemoteIdToken(parentRemoteId));
			}
			for (Map.Entry<String, Long> removeEntry : safeRemoved.entrySet()) {
				String remoteId = removeEntry.getKey();
				if (remoteId == null || remoteId.isBlank()) {
					continue;
				}
				long removedAtMs = removeEntry.getValue() != null ? removeEntry.getValue() : System.currentTimeMillis();
				out.append(SNAPSHOT_SEP)
					.append(TOKEN_REMOVE).append(',')
					.append(encodeRemoteIdToken(remoteId)).append(',')
					.append(toBase36(removedAtMs));
			}
		}
		return out.toString();
	}

	private List<LocalSyncState> orderSnapshotStates(Map<String, LocalSyncState> states) {
		if (states == null || states.isEmpty()) {
			return List.of();
		}
		Map<String, LocalSyncState> byRemoteId = new HashMap<>();
		List<String> remoteIds = new ArrayList<>();
		for (Map.Entry<String, LocalSyncState> entry : states.entrySet()) {
			LocalSyncState state = entry.getValue();
			SyncItem item = state != null ? state.item : null;
			String remoteId = item != null ? item.remoteId : entry.getKey();
			if (remoteId == null || remoteId.isBlank() || item == null) {
				continue;
			}
			byRemoteId.put(remoteId, state);
			remoteIds.add(remoteId);
		}
		remoteIds.sort((a, b) -> compareSnapshotStateOrder(byRemoteId.get(a), byRemoteId.get(b)));
		List<LocalSyncState> ordered = new ArrayList<>(remoteIds.size());
		Set<String> visiting = new HashSet<>();
		Set<String> visited = new HashSet<>();
		for (String remoteId : remoteIds) {
			appendOrderedSnapshotState(remoteId, byRemoteId, visiting, visited, ordered);
		}
		return ordered;
	}

	private void appendOrderedSnapshotState(
		String remoteId,
		Map<String, LocalSyncState> byRemoteId,
		Set<String> visiting,
		Set<String> visited,
		List<LocalSyncState> ordered
	) {
		if (remoteId == null || remoteId.isBlank() || visited.contains(remoteId)) {
			return;
		}
		LocalSyncState state = byRemoteId.get(remoteId);
		if (state == null || state.item == null) {
			return;
		}
		if (!visiting.add(remoteId)) {
			return;
		}
		String parentRemoteId = state.item.parentGroupRemoteId;
		if (parentRemoteId != null && !parentRemoteId.isBlank() && byRemoteId.containsKey(parentRemoteId)) {
			appendOrderedSnapshotState(parentRemoteId, byRemoteId, visiting, visited, ordered);
		}
		visiting.remove(remoteId);
		if (visited.add(remoteId)) {
			ordered.add(state);
		}
	}

	private int compareSnapshotStateOrder(LocalSyncState a, LocalSyncState b) {
		SyncItem left = a != null ? a.item : null;
		SyncItem right = b != null ? b.item : null;
		int leftRank = snapshotStateRank(left);
		int rightRank = snapshotStateRank(right);
		if (leftRank != rightRank) {
			return Integer.compare(leftRank, rightRank);
		}
		String leftParent = left != null && left.parentGroupRemoteId != null ? left.parentGroupRemoteId : "";
		String rightParent = right != null && right.parentGroupRemoteId != null ? right.parentGroupRemoteId : "";
		int parentCmp = leftParent.compareTo(rightParent);
		if (parentCmp != 0) {
			return parentCmp;
		}
		String leftId = left != null && left.remoteId != null ? left.remoteId : "";
		String rightId = right != null && right.remoteId != null ? right.remoteId : "";
		return leftId.compareTo(rightId);
	}

	private int snapshotStateRank(SyncItem item) {
		if (item == null) {
			return Integer.MAX_VALUE;
		}
		boolean hasParent = item.parentGroupRemoteId != null && !item.parentGroupRemoteId.isBlank();
		if (item.type == Waypoint.Type.GROUP) {
			return hasParent ? 1 : 0;
		}
		return hasParent ? 3 : 2;
	}

	private static String digestSyncState(SyncItem item, String clumpOffsets) {
		if (item == null) {
			return "";
		}
		StringBuilder out = new StringBuilder(160);
		out.append(item.remoteId).append('|')
			.append(typeCode(item.type)).append('|')
			.append(item.name != null ? item.name : "").append('|')
			.append(item.x).append('|').append(item.y).append('|').append(item.z).append('|')
			.append(item.color).append('|')
			.append(item.iconId != null ? item.iconId : "").append('|')
			.append(item.hidden ? '1' : '0').append('|')
			.append(item.displayMode.ordinal()).append('|')
			.append(item.labelType.ordinal()).append('|')
			.append(item.iconLabelMode.ordinal()).append('|')
			.append(item.parentGroupRemoteId != null ? item.parentGroupRemoteId : "").append('|')
			.append(item.groupCollapseDistanceCm).append('|')
			.append(item.renderThroughWallsState).append('|')
			.append(clumpOffsets != null ? clumpOffsets : SAFE_EMPTY);
		return out.toString();
	}

	private static boolean areSyncItemsEquivalent(SyncItem a, SyncItem b) {
		if (a == b) {
			return true;
		}
		if (a == null || b == null) {
			return false;
		}
		return a.type == b.type
			&& a.x == b.x
			&& a.y == b.y
			&& a.z == b.z
			&& (a.color & 0xFFFFFF) == (b.color & 0xFFFFFF)
			&& a.hidden == b.hidden
			&& a.displayMode == b.displayMode
			&& a.labelType == b.labelType
			&& a.iconLabelMode == b.iconLabelMode
			&& a.groupCollapseDistanceCm == b.groupCollapseDistanceCm
			&& a.renderThroughWallsState == b.renderThroughWallsState
			&& java.util.Objects.equals(a.remoteId, b.remoteId)
			&& java.util.Objects.equals(a.name, b.name)
			&& java.util.Objects.equals(a.iconId, b.iconId)
			&& java.util.Objects.equals(a.parentGroupRemoteId, b.parentGroupRemoteId);
	}

	private static boolean canUseLightweightItemPatch(SyncItem previous, SyncItem current) {
		// Ship favoring determinism over micro-optimizations: lightweight item patches assume
		// the receiver already has the same base item. If a peer misses earlier state, a later patch
		// can preserve stale fields. Full item tokens are slightly larger but converge more reliably.
		return false;
	}

	private static boolean isParentOnlyChange(SyncItem previous, SyncItem current) {
		if (previous == null || current == null) {
			return false;
		}
		return previous.type == current.type
			&& previous.x == current.x
			&& previous.y == current.y
			&& previous.z == current.z
			&& (previous.color & 0xFFFFFF) == (current.color & 0xFFFFFF)
			&& previous.hidden == current.hidden
			&& previous.displayMode == current.displayMode
			&& previous.labelType == current.labelType
			&& previous.iconLabelMode == current.iconLabelMode
			&& previous.groupCollapseDistanceCm == current.groupCollapseDistanceCm
			&& previous.renderThroughWallsState == current.renderThroughWallsState
			&& java.util.Objects.equals(previous.remoteId, current.remoteId)
			&& java.util.Objects.equals(previous.name, current.name)
			&& java.util.Objects.equals(previous.iconId, current.iconId)
			&& !java.util.Objects.equals(previous.parentGroupRemoteId, current.parentGroupRemoteId);
	}

	private static SyncItemPatchPayload buildSyncItemPatchPayload(SyncItem previous, SyncItem current) {
		if (previous == null || current == null) {
			return null;
		}
		SyncItemPatchPayload patch = new SyncItemPatchPayload();
		if (!java.util.Objects.equals(previous.name, current.name)) {
			patch.mask |= PATCH_NAME;
			patch.name = current.name;
		}
		if ((previous.color & 0xFFFFFF) != (current.color & 0xFFFFFF)) {
			patch.mask |= PATCH_COLOR;
			patch.color = current.color & 0xFFFFFF;
		}
		if (!java.util.Objects.equals(previous.iconId, current.iconId)) {
			patch.mask |= PATCH_ICON;
			patch.iconId = current.iconId;
		}
		if (previous.hidden != current.hidden) {
			patch.mask |= PATCH_HIDDEN;
			patch.hidden = current.hidden;
		}
		if (previous.displayMode != current.displayMode) {
			patch.mask |= PATCH_DISPLAY;
			patch.displayModeOrdinal = current.displayMode.ordinal();
		}
		if (previous.labelType != current.labelType) {
			patch.mask |= PATCH_LABEL;
			patch.labelTypeOrdinal = current.labelType.ordinal();
		}
		if (previous.iconLabelMode != current.iconLabelMode) {
			patch.mask |= PATCH_ICON_MODE;
			patch.iconLabelModeOrdinal = current.iconLabelMode.ordinal();
		}
		if (previous.groupCollapseDistanceCm != current.groupCollapseDistanceCm) {
			patch.mask |= PATCH_GROUP_COLLAPSE;
			patch.groupCollapseDistanceCm = current.groupCollapseDistanceCm;
		}
		if (previous.renderThroughWallsState != current.renderThroughWallsState) {
			patch.mask |= PATCH_RENDER_THROUGH;
			patch.renderThroughWallsState = current.renderThroughWallsState;
		}
		if (!java.util.Objects.equals(previous.parentGroupRemoteId, current.parentGroupRemoteId)) {
			patch.mask |= PATCH_PARENT_GROUP;
			patch.parentGroupRemoteId = current.parentGroupRemoteId;
		}
		return patch.isEmpty() ? null : patch;
	}

	private String buildDirectItemPatchPayload(String remoteId, SyncItemPatchPayload patch) {
		if (remoteId == null || remoteId.isBlank() || patch == null || patch.isEmpty()) {
			return "";
		}
		StringBuilder body = new StringBuilder(96);
		appendCvBlob(body, encodeRemoteIdToken(remoteId));
		appendCvUnsigned(body, patch.mask & 0xFFFFFFFFL);
		if ((patch.mask & PATCH_NAME) != 0) {
			appendCvBlob(body, encodeSafeString(patch.name != null ? patch.name : ""));
		}
		if ((patch.mask & PATCH_COLOR) != 0) {
			appendCvUnsigned(body, (patch.color != null ? patch.color : 0xFFFFFF) & 0xFFFFFFL);
		}
		if ((patch.mask & PATCH_ICON) != 0) {
			appendCvBlob(body, encodeSafeString(patch.iconId != null ? patch.iconId : "minecraft:grass_block"));
		}
		if ((patch.mask & PATCH_HIDDEN) != 0) {
			appendCvUnsigned(body, Boolean.TRUE.equals(patch.hidden) ? 1L : 0L);
		}
		if ((patch.mask & PATCH_DISPLAY) != 0) {
			int ord = patch.displayModeOrdinal != null ? patch.displayModeOrdinal : Waypoint.DisplayMode.BOTH.ordinal();
			appendCvUnsigned(body, ord);
		}
		if ((patch.mask & PATCH_LABEL) != 0) {
			int ord = patch.labelTypeOrdinal != null ? patch.labelTypeOrdinal : Waypoint.LabelType.INITIAL.ordinal();
			appendCvUnsigned(body, ord);
		}
		if ((patch.mask & PATCH_ICON_MODE) != 0) {
			int ord = patch.iconLabelModeOrdinal != null ? patch.iconLabelModeOrdinal : Waypoint.IconLabelMode.BLOCK.ordinal();
			appendCvUnsigned(body, ord);
		}
		if ((patch.mask & PATCH_GROUP_COLLAPSE) != 0) {
			int value = patch.groupCollapseDistanceCm != null ? patch.groupCollapseDistanceCm : Integer.MIN_VALUE;
			appendCvSigned(body, value == Integer.MIN_VALUE ? Integer.MIN_VALUE : value);
		}
		if ((patch.mask & PATCH_RENDER_THROUGH) != 0) {
			int value = patch.renderThroughWallsState != null ? patch.renderThroughWallsState : -1;
			appendCvSigned(body, value);
		}
		if ((patch.mask & PATCH_PARENT_GROUP) != 0) {
			appendCvBlob(body, patch.parentGroupRemoteId == null ? SAFE_EMPTY : encodeRemoteIdToken(patch.parentGroupRemoteId));
		}
		return buildCompactOpPayload(COMPACT_TYPE_PATCH, COMPACT_LANE_FOREGROUND, body.toString(), true);
	}

	private String buildDirectClumpPatchPayload(String remoteId, ClumpDeltaPayload patch) {
		String body = buildDirectClumpPatchBody(remoteId, patch);
		if (body == null || body.isBlank()) {
			return "";
		}
		return buildCompactOpPayload(COMPACT_TYPE_CLUMP_PATCH, COMPACT_LANE_FOREGROUND, body, true);
	}

	private String buildDirectMovePayload(String parentRemoteId, List<String> remoteIds) {
		if (remoteIds == null || remoteIds.isEmpty()) {
			return "";
		}
		String parentToken = parentRemoteId == null || parentRemoteId.isBlank() ? SAFE_EMPTY : encodeRemoteIdToken(parentRemoteId);
		StringBuilder body = new StringBuilder(96);
		appendCvBlob(body, parentToken);
		int count = 0;
		int countPos = body.length();
		appendCvUnsigned(body, 0L);
		StringBuilder ids = new StringBuilder();
		for (String remoteId : remoteIds) {
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			appendCvBlob(ids, encodeRemoteIdToken(remoteId));
			count++;
		}
		if (count <= 0) {
			return "";
		}
		body.setLength(countPos);
		appendCvUnsigned(body, count);
		body.append(ids);
		return buildCompactOpPayload(COMPACT_TYPE_MOVE, COMPACT_LANE_FOREGROUND, body.toString(), true);
	}

	private String buildItemPatchToken(String remoteId, SyncItemPatchPayload patch) {
		if (remoteId == null || remoteId.isBlank() || patch == null || patch.isEmpty()) {
			return "";
		}
		StringBuilder out = new StringBuilder(96);
		out.append(TOKEN_ITEM_PATCH).append(',')
			.append(encodeRemoteIdToken(remoteId)).append(',')
			.append(toBase36(patch.mask));
		if ((patch.mask & PATCH_NAME) != 0) {
			out.append(',').append(encodeSafeString(patch.name != null ? patch.name : ""));
		}
		if ((patch.mask & PATCH_COLOR) != 0) {
			out.append(',').append(toBase36((patch.color != null ? patch.color : 0xFFFFFF) & 0xFFFFFF));
		}
		if ((patch.mask & PATCH_ICON) != 0) {
			out.append(',').append(encodeSafeString(patch.iconId != null ? patch.iconId : "minecraft:grass_block"));
		}
		if ((patch.mask & PATCH_HIDDEN) != 0) {
			out.append(',').append(Boolean.TRUE.equals(patch.hidden) ? '1' : '0');
		}
		if ((patch.mask & PATCH_DISPLAY) != 0) {
			out.append(',').append(toBase36(patch.displayModeOrdinal != null ? patch.displayModeOrdinal : Waypoint.DisplayMode.BOTH.ordinal()));
		}
		if ((patch.mask & PATCH_LABEL) != 0) {
			out.append(',').append(toBase36(patch.labelTypeOrdinal != null ? patch.labelTypeOrdinal : Waypoint.LabelType.INITIAL.ordinal()));
		}
		if ((patch.mask & PATCH_ICON_MODE) != 0) {
			out.append(',').append(toBase36(patch.iconLabelModeOrdinal != null ? patch.iconLabelModeOrdinal : Waypoint.IconLabelMode.BLOCK.ordinal()));
		}
		if ((patch.mask & PATCH_GROUP_COLLAPSE) != 0) {
			int value = patch.groupCollapseDistanceCm != null ? patch.groupCollapseDistanceCm : Integer.MIN_VALUE;
			out.append(',').append(value == Integer.MIN_VALUE ? SAFE_EMPTY : encodeSigned(value));
		}
		if ((patch.mask & PATCH_RENDER_THROUGH) != 0) {
			out.append(',').append(encodeRenderThroughWallsToken(patch.renderThroughWallsState != null ? patch.renderThroughWallsState : -1));
		}
		if ((patch.mask & PATCH_PARENT_GROUP) != 0) {
			out.append(',').append(patch.parentGroupRemoteId == null ? SAFE_EMPTY : encodeRemoteIdToken(patch.parentGroupRemoteId));
		}
		return out.toString();
	}

	private String buildClumpPatchToken(String remoteId, ClumpDeltaPayload patch) {
		if (remoteId == null || remoteId.isBlank() || patch == null || patch.isEmpty()) {
			return "";
		}
		String addRaw = patch.addOffsets != null && !patch.addOffsets.isBlank() ? patch.addOffsets : SAFE_EMPTY;
		String removeRaw = patch.removeOffsets != null && !patch.removeOffsets.isBlank() ? patch.removeOffsets : SAFE_EMPTY;
		String beforeSig = patch.beforeSignature != null && !patch.beforeSignature.isBlank() ? patch.beforeSignature : SAFE_EMPTY;
		String afterSig = patch.afterSignature != null && !patch.afterSignature.isBlank() ? patch.afterSignature : SAFE_EMPTY;
		return TOKEN_CLUMP_PATCH + ","
			+ encodeRemoteIdToken(remoteId) + ","
			+ addRaw + "!"
			+ removeRaw + "!"
			+ beforeSig + "!"
			+ afterSig;
	}

	private List<String> collectBundledOpPayloads(
		Map<String, SyncItemPatchPayload> itemPatches,
		Map<String, ClumpDeltaPayload> clumpPatches,
		Map<String, List<String>> parentMoves
	) {
		List<String> opTokens = new ArrayList<>();
		if (itemPatches != null && !itemPatches.isEmpty()) {
			for (Map.Entry<String, SyncItemPatchPayload> entry : itemPatches.entrySet()) {
				String token = buildItemPatchToken(entry.getKey(), entry.getValue());
				if (token != null && !token.isBlank()) {
					opTokens.add(token);
				}
			}
		}
		if (clumpPatches != null && !clumpPatches.isEmpty()) {
			for (Map.Entry<String, ClumpDeltaPayload> entry : clumpPatches.entrySet()) {
				String token = buildClumpPatchToken(entry.getKey(), entry.getValue());
				if (token != null && !token.isBlank()) {
					opTokens.add(token);
				}
			}
		}
		if (parentMoves != null && !parentMoves.isEmpty()) {
			for (Map.Entry<String, List<String>> entry : parentMoves.entrySet()) {
				String parentToken = entry.getKey() == null || entry.getKey().isBlank() ? SAFE_EMPTY : encodeRemoteIdToken(entry.getKey());
				List<String> ids = entry.getValue();
				if (ids == null || ids.isEmpty()) {
					continue;
				}
				for (String remoteId : ids) {
					if (remoteId == null || remoteId.isBlank()) {
						continue;
					}
					opTokens.add(TOKEN_PARENT + "," + encodeRemoteIdToken(remoteId) + "," + parentToken);
				}
			}
		}
		if (opTokens.isEmpty()) {
			return List.of();
		}
		List<String> payloads = new ArrayList<>();
		String header = TOKEN_HEADER_D2 + "," + toBase36(System.currentTimeMillis());
		StringBuilder snapshot = new StringBuilder(header);
		for (String token : opTokens) {
			if (token == null || token.isBlank()) {
				continue;
			}
			int beforeLen = snapshot.length();
			snapshot.append(SNAPSHOT_SEP).append(token);
			String payload = buildOpPayload(TYPE_OPS, encodeSafeString(snapshot.toString()));
			if (payloadFitsChatBudget(payload)) {
				continue;
			}
			// Start a new bundled frame when this token no longer fits.
			snapshot.setLength(beforeLen);
			if (snapshot.length() > header.length()) {
				String packed = buildOpPayload(TYPE_OPS, encodeSafeString(snapshot.toString()));
				if (!payloadFitsChatBudget(packed)) {
					return List.of();
				}
				payloads.add(packed);
			}
			snapshot.setLength(0);
			snapshot.append(header).append(SNAPSHOT_SEP).append(token);
			String single = buildOpPayload(TYPE_OPS, encodeSafeString(snapshot.toString()));
			if (!payloadFitsChatBudget(single)) {
				return List.of();
			}
		}
		if (snapshot.length() > header.length()) {
			payloads.add(buildOpPayload(TYPE_OPS, encodeSafeString(snapshot.toString())));
		}
		return payloads;
	}

	private List<String> collectDirectMovePayloads(Map<String, List<String>> parentMoves) {
		if (parentMoves == null || parentMoves.isEmpty()) {
			return List.of();
		}
		List<String> payloads = new ArrayList<>(parentMoves.size());
		int actorCode = Math.max(1, localActorCode);
		String ackBlob = buildCompactAckBlob(false);
		for (Map.Entry<String, List<String>> entry : parentMoves.entrySet()) {
			String parentToken = entry.getKey() == null || entry.getKey().isBlank() ? SAFE_EMPTY : encodeRemoteIdToken(entry.getKey());
			List<String> ids = entry.getValue();
			if (ids == null || ids.isEmpty()) {
				continue;
			}
			List<String> encodedIds = new ArrayList<>(ids.size());
			for (String remoteId : ids) {
				if (remoteId == null || remoteId.isBlank()) {
					continue;
				}
				encodedIds.add(encodeRemoteIdToken(remoteId));
			}
			if (encodedIds.isEmpty()) {
				continue;
			}
			int start = 0;
			while (start < encodedIds.size()) {
				int remaining = encodedIds.size() - start;
				int lo = 1;
				int hi = remaining;
				int best = 0;
				while (lo <= hi) {
					int mid = (lo + hi) >>> 1;
					String probeBody = buildDirectMoveBody(parentToken, encodedIds, start, mid);
					long seqProbe = currentCompactSeq(COMPACT_LANE_FOREGROUND) + payloads.size();
					String probe = buildCompactFrame(COMPACT_TYPE_MOVE, COMPACT_LANE_FOREGROUND, seqProbe, actorCode, probeBody, ackBlob);
					if (payloadFitsChatBudget(probe)) {
						best = mid;
						lo = mid + 1;
					} else {
						hi = mid - 1;
					}
				}
				if (best <= 0) {
					return List.of();
				}
				String body = buildDirectMoveBody(parentToken, encodedIds, start, best);
				payloads.add(buildCompactOpPayload(COMPACT_TYPE_MOVE, COMPACT_LANE_FOREGROUND, body, true));
				start += best;
			}
		}
		return payloads;
	}

	private String buildDirectMoveBody(String parentToken, List<String> encodedIds, int start, int count) {
		StringBuilder body = new StringBuilder(96 + Math.max(0, count) * 8);
		appendCvBlob(body, parentToken == null || parentToken.isBlank() ? SAFE_EMPTY : parentToken);
		appendCvUnsigned(body, Math.max(0, count));
		int end = Math.min(encodedIds.size(), start + Math.max(0, count));
		for (int i = Math.max(0, start); i < end; i++) {
			String idToken = encodedIds.get(i);
			if (idToken == null || idToken.isBlank()) {
				continue;
			}
			appendCvBlob(body, idToken);
		}
		return body.toString();
	}

	private List<String> collectDirectCreatePayloads(Map<String, LocalSyncState> createdStates) {
		if (createdStates == null || createdStates.isEmpty()) {
			return List.of();
		}
		List<Map.Entry<String, LocalSyncState>> ordered = new ArrayList<>(createdStates.entrySet());
	ordered.sort((a, b) -> {
		Waypoint.Type ta = (a.getValue() != null && a.getValue().item != null) ? a.getValue().item.type : Waypoint.Type.NORMAL;
		Waypoint.Type tb = (b.getValue() != null && b.getValue().item != null) ? b.getValue().item.type : Waypoint.Type.NORMAL;
		int ra = ta == Waypoint.Type.GROUP ? 0 : 1;
		int rb = tb == Waypoint.Type.GROUP ? 0 : 1;
		if (ra != rb) {
			return Integer.compare(ra, rb);
		}
		String ka = a.getKey() != null ? a.getKey() : "";
		String kb = b.getKey() != null ? b.getKey() : "";
		return ka.compareTo(kb);
	});
	List<String> payloads = new ArrayList<>(ordered.size());
		int actorCode = Math.max(1, localActorCode);
		String ackBlob = buildCompactAckBlob(false);
		for (Map.Entry<String, LocalSyncState> entry : ordered) {
			LocalSyncState state = entry.getValue();
			String body = buildDirectCreateBody(state, true);
			if (body == null || body.isBlank()) {
				return List.of();
			}
			long seqProbe = currentCompactSeq(COMPACT_LANE_FOREGROUND);
			String probe = buildCompactFrame(COMPACT_TYPE_CREATE, COMPACT_LANE_FOREGROUND, seqProbe, actorCode, body, ackBlob);
			if (payloadFitsChatBudget(probe)) {
				payloads.add(buildCompactOpPayload(COMPACT_TYPE_CREATE, COMPACT_LANE_FOREGROUND, body, true));
				continue;
			}
			SyncItem item = state != null ? state.item : null;
			boolean isClump = item != null && item.type == Waypoint.Type.CLUMP;
			boolean hasOffsets = state != null && state.clumpOffsets != null && !state.clumpOffsets.isBlank() && !SAFE_EMPTY.equals(state.clumpOffsets);
			if (!isClump || !hasOffsets) {
				return List.of();
			}
			String baseBody = buildDirectCreateBody(state, false);
			if (baseBody == null || baseBody.isBlank()) {
				return List.of();
			}
			ClumpDeltaPayload clumpDelta = buildClumpDeltaPayload(SAFE_EMPTY, state.clumpOffsets);
			String clumpBody = buildDirectClumpPatchBody(item.remoteId, clumpDelta);
			if (clumpBody == null || clumpBody.isBlank()) {
				return List.of();
			}
			String baseProbe = buildCompactFrame(COMPACT_TYPE_CREATE, COMPACT_LANE_FOREGROUND, seqProbe, actorCode, baseBody, ackBlob);
			String clumpProbe = buildCompactFrame(COMPACT_TYPE_CLUMP_PATCH, COMPACT_LANE_FOREGROUND, seqProbe + 1L, actorCode, clumpBody, ackBlob);
			if (!payloadFitsChatBudget(baseProbe) || !payloadFitsChatBudget(clumpProbe)) {
				return List.of();
			}
			payloads.add(buildCompactOpPayload(COMPACT_TYPE_CREATE, COMPACT_LANE_FOREGROUND, baseBody, true));
			payloads.add(buildCompactOpPayload(COMPACT_TYPE_CLUMP_PATCH, COMPACT_LANE_FOREGROUND, clumpBody, true));
		}
		return payloads;
	}

	private String buildDirectCreateBody(LocalSyncState state, boolean includeClumpOffsets) {
		if (state == null || state.item == null) {
			return "";
		}
		SyncItem item = state.item;
		String clumpOffsets = includeClumpOffsets && item.type == Waypoint.Type.CLUMP
			? ((state.clumpOffsets == null || state.clumpOffsets.isBlank()) ? SAFE_EMPTY : state.clumpOffsets)
			: SAFE_EMPTY;
		int mask = 0;
		StringBuilder body = new StringBuilder(160);
		appendCvBlob(body, encodeRemoteIdToken(item.remoteId));
		appendCvUnsigned(body, typeCodeToOrdinal(item.type));
		appendCvSigned(body, item.x);
		appendCvSigned(body, item.y);
		appendCvSigned(body, item.z);
		appendCvUnsigned(body, item.color & 0xFFFFFFL); // keep color always for deterministic visuals
		if (item.name != null && !item.name.isBlank()) {
			mask |= CREATE_NAME;
		}
		if (item.iconId != null && !item.iconId.isBlank() && !"minecraft:grass_block".equals(item.iconId)) {
			mask |= CREATE_ICON;
		}
		if (item.hidden) {
			mask |= CREATE_HIDDEN;
		}
		if (item.displayMode != Waypoint.DisplayMode.BOTH) {
			mask |= CREATE_DISPLAY;
		}
		if (item.labelType != Waypoint.LabelType.INITIAL) {
			mask |= CREATE_LABEL;
		}
		if (item.iconLabelMode != Waypoint.IconLabelMode.BLOCK) {
			mask |= CREATE_ICON_MODE;
		}
		if (item.parentGroupRemoteId != null && !item.parentGroupRemoteId.isBlank()) {
			mask |= CREATE_PARENT_GROUP;
		}
		if (item.groupCollapseDistanceCm != Integer.MIN_VALUE) {
			mask |= CREATE_GROUP_COLLAPSE;
		}
		if (item.renderThroughWallsState != -1) {
			mask |= CREATE_RENDER_THROUGH;
		}
		if (item.type == Waypoint.Type.CLUMP && !SAFE_EMPTY.equals(clumpOffsets)) {
			mask |= CREATE_CLUMP_OFFSETS;
		}
		appendCvUnsigned(body, mask & 0xFFFFFFFFL);
		if ((mask & CREATE_NAME) != 0) {
			appendCvBlob(body, encodeSafeString(item.name));
		}
		if ((mask & CREATE_ICON) != 0) {
			appendCvBlob(body, encodeSafeString(item.iconId));
		}
		if ((mask & CREATE_HIDDEN) != 0) {
			appendCvUnsigned(body, 1L);
		}
		if ((mask & CREATE_DISPLAY) != 0) {
			appendCvUnsigned(body, item.displayMode.ordinal());
		}
		if ((mask & CREATE_LABEL) != 0) {
			appendCvUnsigned(body, item.labelType.ordinal());
		}
		if ((mask & CREATE_ICON_MODE) != 0) {
			appendCvUnsigned(body, item.iconLabelMode.ordinal());
		}
		if ((mask & CREATE_PARENT_GROUP) != 0) {
			appendCvBlob(body, encodeRemoteIdToken(item.parentGroupRemoteId));
		}
		if ((mask & CREATE_GROUP_COLLAPSE) != 0) {
			appendCvSigned(body, item.groupCollapseDistanceCm);
		}
		if ((mask & CREATE_RENDER_THROUGH) != 0) {
			appendCvSigned(body, item.renderThroughWallsState);
		}
		if ((mask & CREATE_CLUMP_OFFSETS) != 0) {
			appendCvBlob(body, clumpOffsets);
		}
		return body.toString();
	}

	private String buildDirectCreatePayload(LocalSyncState state) {
		return buildDirectCreatePayload(state, true);
	}

	private String buildDirectCreatePayload(LocalSyncState state, boolean includeClumpOffsets) {
		String body = buildDirectCreateBody(state, includeClumpOffsets);
		if (body == null || body.isBlank()) {
			return "";
		}
		return buildCompactOpPayload(COMPACT_TYPE_CREATE, COMPACT_LANE_FOREGROUND, body, true);
	}

	private String buildDirectClumpPatchBody(String remoteId, ClumpDeltaPayload patch) {
		if (remoteId == null || remoteId.isBlank() || patch == null || patch.isEmpty()) {
			return "";
		}
		int mask = 0;
		StringBuilder body = new StringBuilder(96);
		appendCvBlob(body, encodeRemoteIdToken(remoteId));
		if (patch.addOffsets != null && !patch.addOffsets.isBlank() && !SAFE_EMPTY.equals(patch.addOffsets)) {
			mask |= CLUMP_PATCH_ADD;
		}
		if (patch.removeOffsets != null && !patch.removeOffsets.isBlank() && !SAFE_EMPTY.equals(patch.removeOffsets)) {
			mask |= CLUMP_PATCH_REMOVE;
		}
		if (patch.beforeSignature != null && !patch.beforeSignature.isBlank() && !SAFE_EMPTY.equals(patch.beforeSignature)) {
			mask |= CLUMP_PATCH_BEFORE;
		}
		if (patch.afterSignature != null && !patch.afterSignature.isBlank() && !SAFE_EMPTY.equals(patch.afterSignature)) {
			mask |= CLUMP_PATCH_AFTER;
		}
		appendCvUnsigned(body, mask & 0xFFFFFFFFL);
		if ((mask & CLUMP_PATCH_ADD) != 0) {
			appendCvBlob(body, patch.addOffsets);
		}
		if ((mask & CLUMP_PATCH_REMOVE) != 0) {
			appendCvBlob(body, patch.removeOffsets);
		}
		if ((mask & CLUMP_PATCH_BEFORE) != 0) {
			appendCvBlob(body, patch.beforeSignature);
		}
		if ((mask & CLUMP_PATCH_AFTER) != 0) {
			appendCvBlob(body, patch.afterSignature);
		}
		return body.toString();
	}

	private List<String> collectDirectDeletePayloads(Set<String> removedRemoteIds) {
		if (removedRemoteIds == null || removedRemoteIds.isEmpty()) {
			return List.of();
		}
		List<String> sortedRemoteIds = new ArrayList<>();
		for (String remoteId : removedRemoteIds) {
			if (remoteId != null && !remoteId.isBlank()) {
				sortedRemoteIds.add(remoteId);
			}
		}
		if (sortedRemoteIds.isEmpty()) {
			return List.of();
		}
		sortedRemoteIds.sort(String::compareTo);
		List<String> payloads = new ArrayList<>();
		List<String> batch = new ArrayList<>();
		for (String remoteId : sortedRemoteIds) {
			String encodedId = encodeRemoteIdToken(remoteId);
			List<String> probeBatch = new ArrayList<>(batch.size() + 1);
			probeBatch.addAll(batch);
			probeBatch.add(encodedId);
			String probePayload = buildDirectDeleteBatchPayloadPreview(probeBatch);
			if (!probePayload.isBlank() && payloadFitsChatBudget(probePayload)) {
				batch = probeBatch;
				continue;
			}
			if (batch.isEmpty()) {
				return List.of();
			}
			String payload = buildDirectDeleteBatchPayload(batch);
			if (payload.isBlank()) {
				return List.of();
			}
			payloads.add(payload);
			batch = new ArrayList<>();
			batch.add(encodedId);
		}
		if (!batch.isEmpty()) {
			String payload = buildDirectDeleteBatchPayload(batch);
			if (payload.isBlank()) {
				return List.of();
			}
			payloads.add(payload);
		}
		return payloads;
	}

	private List<String> collectDirectItemPatchPayloads(Map<String, SyncItemPatchPayload> patches) {
		if (patches == null || patches.isEmpty()) {
			return List.of();
		}
		List<String> payloads = new ArrayList<>(patches.size());
		for (Map.Entry<String, SyncItemPatchPayload> entry : patches.entrySet()) {
			String payload = buildDirectItemPatchPayload(entry.getKey(), entry.getValue());
			if (payload == null || payload.isBlank() || !payloadFitsChatBudget(payload)) {
				return List.of();
			}
			payloads.add(payload);
		}
		return payloads;
	}

	private List<String> collectDirectClumpPatchPayloads(Map<String, ClumpDeltaPayload> patches) {
		if (patches == null || patches.isEmpty()) {
			return List.of();
		}
		List<String> payloads = new ArrayList<>(patches.size());
		for (Map.Entry<String, ClumpDeltaPayload> entry : patches.entrySet()) {
			String payload = buildDirectClumpPatchPayload(entry.getKey(), entry.getValue());
			if (payload == null || payload.isBlank() || !payloadFitsChatBudget(payload)) {
				return List.of();
			}
			payloads.add(payload);
		}
		return payloads;
	}

	private boolean shouldSyncWaypoint(Waypoint wp, WaypointManager mgr, String partyFolderId) {
		if (!isBaseShareableWaypoint(wp)) {
			return false;
		}
		if (isAutoMode()) {
			return true;
		}
		return isInPartyFolderScope(wp, mgr, partyFolderId);
	}

	private boolean isBaseShareableWaypoint(Waypoint wp) {
		if (wp == null) {
			return false;
		}
		if (wp.getType() == Waypoint.Type.TRAP || wp.getType() == Waypoint.Type.FOLDER) {
			return false;
		}
		if (wWaypointsClient.isSystemDeathsFolder(wp) || wp.isDeathWaypoint() || wp.isAutoSupplyDrop() || wp.isAutoPickWaypoint()) {
			return false;
		}
		if (isPartyLinkFolder(wp)) {
			return false;
		}
		return true;
	}

	private boolean isInPartyFolderScope(Waypoint wp, WaypointManager mgr, String partyFolderId) {
		if (partyFolderId == null || partyFolderId.isBlank()) {
			return false;
		}
		String folderId = mgr.getFolderIdForWaypoint(wp.getId());
		if (partyFolderId.equals(folderId)) {
			return true;
		}
		String groupId = mgr.getGroupIdForWaypoint(wp.getId());
		while (groupId != null && !groupId.isBlank()) {
			String gFolder = mgr.getFolderIdForWaypoint(groupId);
			if (partyFolderId.equals(gFolder)) {
				return true;
			}
			groupId = mgr.getGroupIdForWaypoint(groupId);
		}
		return false;
	}

	private Waypoint resolveLocalWaypointForRemoteId(WaypointManager mgr, String ownerNodeId, String remoteId) {
		if (mgr == null || remoteId == null || remoteId.isBlank()) {
			return null;
		}
		String localId = managedLocalId(ownerNodeId, remoteId);
		Waypoint wp = mgr.getById(localId);
		if (wp != null) {
			return wp;
		}
		Waypoint legacy = mgr.getById(localIdFromRemoteId(remoteId));
		if (legacy != null) {
			return legacy;
		}
		Waypoint raw = mgr.getById(remoteId);
		if (raw != null && isBaseShareableWaypoint(raw)) {
			return raw;
		}
		return null;
	}

	private long syncEditedAtMs(Waypoint waypoint) {
		if (waypoint == null) {
			return 0L;
		}
		long editedAt = waypoint.getPartyLastEditAtMs();
		return editedAt > 0L ? editedAt : 1L;
	}

	private boolean incomingEditWins(long incomingEditedAtMs, SenderIdentity sender, Waypoint waypoint) {
		if (waypoint == null) {
			return true;
		}
		long localEditedAtMs = syncEditedAtMs(waypoint);
		if (incomingEditedAtMs > localEditedAtMs) {
			return true;
		}
		if (incomingEditedAtMs < localEditedAtMs) {
			return false;
		}
		EditorIdentity localIdentity = resolveEditorIdentity(
			waypoint.getPartyLastEditorNode(),
			waypoint.getPartyLastEditorUuid(),
			waypoint.getPartyLastEditorName()
		);
		EditorIdentity incomingIdentity = resolveEditorIdentity(sender);
		if (!localIdentity.hasCanonicalIdentity()) {
			return incomingIdentity.hasCanonicalIdentity();
		}
		if (!incomingIdentity.hasCanonicalIdentity()) {
			return false;
		}
		if (localIdentity.canonicalKey.equals(incomingIdentity.canonicalKey)) {
			return true;
		}
		return incomingIdentity.canonicalKey.compareToIgnoreCase(localIdentity.canonicalKey) >= 0;
	}

	private SyncItem syncItemFromWaypoint(Waypoint wp, WaypointManager mgr) {
		if (wp == null || mgr == null || !isBaseShareableWaypoint(wp)) {
			return null;
		}
		Waypoint.Type type = wp.getType();
		if (type != Waypoint.Type.GROUP && type != Waypoint.Type.NORMAL && type != Waypoint.Type.CLUMP) {
			return null;
		}
		String remoteId = toSyncRemoteId(wp.getId());
		String parentGroup = toSyncRemoteIdOrNull(mgr.getGroupIdForWaypoint(wp.getId()));
		return new SyncItem(
			remoteId,
			type,
			wp.getName() != null ? wp.getName() : "",
			wp.getX(),
			wp.getY(),
			wp.getZ(),
			wp.getColor() & 0xFFFFFF,
			wp.getIconId() != null ? wp.getIconId() : "minecraft:grass_block",
			wp.isHidden(),
			wp.getDisplayMode(),
			wp.getLabelType(),
			wp.getIconLabelMode(),
			parentGroup,
			(type == Waypoint.Type.GROUP && wp.hasGroupCollapseDistanceOverride())
				? Math.round(wp.getGroupCollapseDistanceOverride() * 100.0f)
				: Integer.MIN_VALUE,
			encodeRenderThroughWallsState(wp),
			syncEditedAtMs(wp),
			wp.getPartyLastEditorNode(),
			normalizeUuidString(wp.getPartyLastEditorUuid()),
			wp.getPartyLastEditorName()
		);
	}

	private SyncItem applySyncItemPatch(SyncItem base, SyncItemPatchPayload patch, long editedAtMs) {
		if (base == null || patch == null || patch.isEmpty()) {
			return base;
		}
		String name = ((patch.mask & PATCH_NAME) != 0) ? (patch.name != null ? patch.name : "") : base.name;
		int color = ((patch.mask & PATCH_COLOR) != 0)
			? ((patch.color != null ? patch.color : base.color) & 0xFFFFFF)
			: (base.color & 0xFFFFFF);
		String iconId = ((patch.mask & PATCH_ICON) != 0)
			? (patch.iconId != null ? patch.iconId : base.iconId)
			: base.iconId;
		boolean hidden = ((patch.mask & PATCH_HIDDEN) != 0)
			? Boolean.TRUE.equals(patch.hidden)
			: base.hidden;
		Waypoint.DisplayMode displayMode = ((patch.mask & PATCH_DISPLAY) != 0)
			? parseDisplayMode(patch.displayModeOrdinal != null ? patch.displayModeOrdinal : base.displayMode.ordinal())
			: base.displayMode;
		Waypoint.LabelType labelType = ((patch.mask & PATCH_LABEL) != 0)
			? parseLabelType(patch.labelTypeOrdinal != null ? patch.labelTypeOrdinal : base.labelType.ordinal())
			: base.labelType;
		Waypoint.IconLabelMode iconMode = ((patch.mask & PATCH_ICON_MODE) != 0)
			? parseIconLabelMode(patch.iconLabelModeOrdinal != null ? patch.iconLabelModeOrdinal : base.iconLabelMode.ordinal())
			: base.iconLabelMode;
		int collapseCm = ((patch.mask & PATCH_GROUP_COLLAPSE) != 0)
			? (patch.groupCollapseDistanceCm != null ? patch.groupCollapseDistanceCm : base.groupCollapseDistanceCm)
			: base.groupCollapseDistanceCm;
		int renderThrough = ((patch.mask & PATCH_RENDER_THROUGH) != 0)
			? (patch.renderThroughWallsState != null ? patch.renderThroughWallsState : base.renderThroughWallsState)
			: base.renderThroughWallsState;
		String parentGroupRemoteId = ((patch.mask & PATCH_PARENT_GROUP) != 0)
			? patch.parentGroupRemoteId
			: base.parentGroupRemoteId;
		return new SyncItem(
			base.remoteId,
			base.type,
			name,
			base.x,
			base.y,
			base.z,
			color,
			iconId,
			hidden,
			displayMode,
			labelType,
			iconMode,
			parentGroupRemoteId,
			collapseCm,
			renderThrough,
			editedAtMs > 0L ? editedAtMs : base.editedAtMs,
			base.editorNodeId,
			base.editorUuid,
			base.editorName
		);
	}

	private SenderIdentity senderIdentityFromNode(String ownerNodeId) {
		String node = ownerNodeId != null ? ownerNodeId : "";
		String uuid = resolveNodeUuid(node);
		String name = resolveKnownPeerName(node);
		if (name == null || name.isBlank()) {
			name = resolveKnownPeerDisplayHint(node);
		}
		return new SenderIdentity(node, uuid, name, 0L);
	}

	private SenderIdentity senderIdentityForSyncItem(SenderIdentity fallback, SyncItem item) {
		if (item == null) {
			return fallback;
		}
		EditorIdentity itemIdentity = resolveEditorIdentity(item.editorNodeId, item.editorUuid, item.editorName);
		if (!itemIdentity.hasCanonicalIdentity() && (itemIdentity.name == null || itemIdentity.name.isBlank())) {
			return fallback;
		}
		EditorIdentity fallbackIdentity = resolveEditorIdentity(fallback);
		boolean fallbackMatches = itemIdentity.hasCanonicalIdentity()
			&& fallbackIdentity.hasCanonicalIdentity()
			&& itemIdentity.canonicalKey.equals(fallbackIdentity.canonicalKey);
		String node = itemIdentity.nodeId;
		String uuid = itemIdentity.uuid;
		String name = itemIdentity.name;
		if ((node == null || node.isBlank()) && fallback != null && (!itemIdentity.hasCanonicalIdentity() || fallbackMatches)) {
			node = fallback.nodeId;
		}
		if ((uuid == null || uuid.isBlank()) && fallback != null && (!itemIdentity.hasCanonicalIdentity() || fallbackMatches)) {
			uuid = fallback.uuid;
		}
		if ((name == null || name.isBlank()) && fallback != null && (!itemIdentity.hasCanonicalIdentity() || fallbackMatches)) {
			name = fallback.name;
		}
		long profileRev = fallback != null ? fallback.profileRev : 0L;
		return new SenderIdentity(node != null ? node : "", uuid, name, profileRev);
	}

	private void applyRemoteSnapshot(String ownerNodeId, String snapshot) {
		applyRemoteSnapshot(senderIdentityFromNode(ownerNodeId), snapshot, false);
	}

	private void applyRemoteSnapshot(SenderIdentity sender, String snapshot) {
		applyRemoteSnapshot(sender, snapshot, false);
	}

	private void applyRemoteSnapshot(SenderIdentity sender, String snapshot, boolean mergeOnlyFullSnapshots) {
		applyRemoteSnapshot(sender, snapshot, mergeOnlyFullSnapshots, false);
	}

	private void applyRemoteSnapshot(
		SenderIdentity sender,
		String snapshot,
		boolean mergeOnlyFullSnapshots,
		boolean preserveExistingEditorAttribution
	) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) {
			return;
		}
		String ownerNodeId = sender != null ? sender.nodeId : "";
		long applyStartedAtMs = System.currentTimeMillis();
		WaypointManager mgr = wWaypointsClient.waypointManager;
		ParsedSnapshot parsed = parseSnapshot(snapshot);
		if (parsed == null) {
			return;
		}
		List<SyncItem> items = parsed.items;
		Map<String, SyncItemPatchPayload> itemPatchesByRemoteId = parsed.itemPatchesByRemoteId != null ? parsed.itemPatchesByRemoteId : Map.of();
		Map<String, List<BlockPos>> clumpOffsetsByRemoteId = parsed.clumpOffsetsByRemoteId;
		Map<String, ClumpDeltaPatch> clumpDeltaByRemoteId = parsed.clumpDeltaByRemoteId != null ? parsed.clumpDeltaByRemoteId : Map.of();
		Map<String, String> parentGroupByRemoteId = parsed.parentGroupByRemoteId != null ? parsed.parentGroupByRemoteId : Map.of();
		Map<String, Long> removedRemoteIds = parsed.removedRemoteIds != null ? parsed.removedRemoteIds : Map.of();
		boolean fullSnapshot = parsed.fullSnapshot;
		long snapshotAtMs = parsed.snapshotAtMs > 0L ? parsed.snapshotAtMs : applyStartedAtMs;
		if (fullSnapshot && !pendingParentMovesByRemoteId.isEmpty()) {
			pendingParentMovesByRemoteId.clear();
		}
		prunePendingParentMoves(applyStartedAtMs);
		// Never infer deletes from snapshot omission. Partial/lagging responders can otherwise cause
		// silent data loss. Deletes must come from explicit delete deltas / tombstones.
		boolean allowSnapshotRemovals = false;
		boolean protectLocalMutations = allowSnapshotRemovals;
		applyingRemote = true;
		try {
			Waypoint partyFolder = ensurePartyFolder(mgr);
			if (partyFolder == null) {
				return;
			}
			if (!itemPatchesByRemoteId.isEmpty()) {
				Set<String> explicitRemoteIds = new HashSet<>();
				for (SyncItem item : items) {
					if (item != null && item.remoteId != null && !item.remoteId.isBlank()) {
						explicitRemoteIds.add(item.remoteId);
					}
				}
				if (items.isEmpty()) {
					items = new ArrayList<>();
				}
				for (Map.Entry<String, SyncItemPatchPayload> patchEntry : itemPatchesByRemoteId.entrySet()) {
					String remoteId = patchEntry.getKey();
					SyncItemPatchPayload patch = patchEntry.getValue();
					if (remoteId == null || remoteId.isBlank() || patch == null || patch.isEmpty()) {
						continue;
					}
					if (explicitRemoteIds.contains(remoteId)) {
						continue;
					}
					Waypoint local = resolveLocalWaypointForRemoteId(mgr, ownerNodeId, remoteId);
					SyncItem base = syncItemFromWaypoint(local, mgr);
					if (base == null) {
						logEvent("Item patch missing base remote=" + shortNode(remoteId) + " owner=" + displayNode(ownerNodeId));
						requestResyncFromPeers(mc, false, "auto_item_patch_missing", 1);
						continue;
					}
					SyncItem patched = applySyncItemPatch(base, patch, parsed.snapshotAtMs);
					if (patched != null) {
						items.add(patched);
					}
				}
			}
			String partyFolderId = partyFolder.getId();
			Map<String, String> localByRemote = new HashMap<>();
			Set<String> desiredLocalIds = new HashSet<>();
			Set<String> incomingRemoteIds = new HashSet<>();
			int createdCount = 0;
			int updatedCount = 0;
			Map<Waypoint.Type, Integer> createdByType = new HashMap<>();
			Map<Waypoint.Type, Integer> updatedByType = new HashMap<>();
			Map<Waypoint.Type, Integer> removedByType = new HashMap<>();
			Map<Waypoint.Type, String> createdSampleByType = new HashMap<>();
			Map<Waypoint.Type, String> updatedSampleByType = new HashMap<>();
			Map<Waypoint.Type, String> updatedDetailByType = new HashMap<>();
			Set<String> handledClumpPatchRemoteIds = new HashSet<>();
			Set<String> appliedIncomingRemoteIds = new HashSet<>();

			for (SyncItem item : items) {
				if (item != null && item.remoteId != null && !item.remoteId.isBlank()) {
					incomingRemoteIds.add(item.remoteId);
				}
				long incomingEditedAtMs = item != null && item.editedAtMs > 0L ? item.editedAtMs : snapshotAtMs;
				SenderIdentity itemEditor = senderIdentityForSyncItem(sender, item);
				long deletedAtMs = item != null && item.remoteId != null ? deletedRemoteTombstones.getOrDefault(item.remoteId, 0L) : 0L;
				if (deletedAtMs > 0L && incomingEditedAtMs <= deletedAtMs) {
					logEvent("Skip stale snapshot item behind tombstone id=" + item.remoteId + " incomingAt=" + incomingEditedAtMs + " tombstoneAt=" + deletedAtMs);
					continue;
				}
				String localId = managedLocalId(ownerNodeId, item.remoteId);
				localByRemote.put(item.remoteId, localId);
				desiredLocalIds.add(localId);
				Waypoint wp = mgr.getById(localId);
				if (wp == null) {
					Waypoint localRaw = mgr.getById(item.remoteId);
					if (localRaw != null && localRaw.getType() == item.type && isBaseShareableWaypoint(localRaw)) {
						wp = localRaw;
						localId = localRaw.getId();
						localByRemote.put(item.remoteId, localId);
						desiredLocalIds.add(localId);
					}
				}
				if (wp == null) {
					Waypoint legacy = mgr.getById(localIdFromRemoteId(item.remoteId));
					if (legacy != null) {
						wp = legacy;
						localId = legacy.getId();
						localByRemote.put(item.remoteId, localId);
						desiredLocalIds.add(localId);
					}
				}
				boolean created = false;
				WaypointEditorState previousEditorState = preserveExistingEditorAttribution ? captureWaypointEditorState(wp) : null;
				SyncItem beforeItem = null;
				String beforeName = null;
				int beforeColor = 0;
				Waypoint.LabelType beforeLabelType = null;
				Waypoint.IconLabelMode beforeIconLabelMode = null;
				Waypoint.DisplayMode beforeDisplayMode = null;
				boolean beforeHidden = false;
				String beforeIconId = null;
				int beforeX = 0;
				int beforeY = 0;
				int beforeZ = 0;
				int beforeRenderThroughWallsState = Integer.MIN_VALUE;
				String beforeClumpSignature = null;
				boolean clumpShapeChanged = false;
				if (wp == null) {
					wp = mgr.createWaypointWithId(
						localId,
						new BlockPos(item.x, item.y, item.z),
						item.name,
						item.color,
						item.iconId,
						false,
						item.type
					);
					if (wp == null) {
						continue;
					}
					created = true;
				} else {
					beforeItem = syncItemFromWaypoint(wp, mgr);
					beforeName = wp.getName();
					beforeColor = wp.getColor() & 0xFFFFFF;
					beforeLabelType = wp.getLabelType();
					beforeIconLabelMode = wp.getIconLabelMode();
					beforeDisplayMode = wp.getDisplayMode();
					beforeHidden = wp.isHidden();
					beforeIconId = wp.getIconId();
					beforeX = wp.getX();
					beforeY = wp.getY();
					beforeZ = wp.getZ();
					beforeRenderThroughWallsState = encodeRenderThroughWallsState(wp);
					if (item.type == Waypoint.Type.CLUMP) {
						beforeClumpSignature = clumpMemberSignature(mgr.getClumpData(localId));
					}
				}
				if (!created && protectLocalMutations && isRecentLocalEdit(wp, applyStartedAtMs)) {
					logEvent("Skip FULL overwrite for recent local edit id=" + item.remoteId);
					continue;
				}
				if (!created && !incomingEditWins(incomingEditedAtMs, itemEditor, wp)) {
					logEvent("Skip stale snapshot item id=" + item.remoteId + " incomingAt=" + incomingEditedAtMs + " localAt=" + syncEditedAtMs(wp));
					continue;
				}
				wp.setName(item.name);
				wp.setPosition(new BlockPos(item.x, item.y, item.z));
				wp.setColor(item.color);
				wp.setIconId(item.iconId);
				wp.setHidden(item.hidden);
				wp.setLocked(false);
				wp.setDisplayMode(item.displayMode);
				wp.setLabelType(item.labelType);
				wp.setIconLabelMode(item.iconLabelMode);
				applyRenderThroughWallsState(wp, item.renderThroughWallsState);
				ensureWaypointInPartyFolderIfUngrouped(mgr, partyFolder, wp);
				appliedIncomingRemoteIds.add(item.remoteId);
				if (item.type == Waypoint.Type.GROUP) {
					if (item.groupCollapseDistanceCm != Integer.MIN_VALUE) {
						wp.setGroupCollapseDistanceOverride(item.groupCollapseDistanceCm / 100.0f);
					} else {
						wp.clearGroupCollapseDistanceOverride();
					}
				}
				if (item.type == Waypoint.Type.CLUMP) {
					ClumpData clump = mgr.getClumpData(localId);
					if (clump != null && clumpOffsetsByRemoteId.containsKey(item.remoteId)) {
						boolean protectRecentLocalClumpEdits =
							!created
								&& fullSnapshot
								&& isRecentLocalEdit(wp, applyStartedAtMs);
						Set<BlockPos> incomingPositions = new HashSet<>();
						List<BlockPos> offsets = clumpOffsetsByRemoteId.get(item.remoteId);
						if (offsets == null || offsets.isEmpty()) {
							incomingPositions.add(wp.getPosition());
						} else {
							for (BlockPos off : offsets) {
								BlockPos mPos = new BlockPos(item.x + off.getX(), item.y + off.getY(), item.z + off.getZ());
								incomingPositions.add(mPos);
							}
						}
						if (protectRecentLocalClumpEdits) {
							// During active local edits, merge incoming state additively to prevent revert/trade-off races.
							incomingPositions.addAll(clump.getMembersByPos().keySet());
							logEvent("Merge full clump snapshot during local-mutation guard remote=" + item.remoteId);
						} else {
							clump.clear();
						}
						List<BlockPos> sorted = new ArrayList<>(incomingPositions);
						sorted.sort((a, b) -> {
							int cx = Integer.compare(a.getX(), b.getX());
							if (cx != 0) return cx;
							int cy = Integer.compare(a.getY(), b.getY());
							if (cy != 0) return cy;
							return Integer.compare(a.getZ(), b.getZ());
						});
						for (BlockPos mPos : sorted) {
							clump.putMember(new ClumpData.Member(mPos, wp.getName(), wp.getColor(), wp.getIconId()));
						}
						String afterClumpSignature = clumpMemberSignature(clump);
						clumpShapeChanged = !java.util.Objects.equals(beforeClumpSignature, afterClumpSignature);
					} else if (clump != null && clumpDeltaByRemoteId.containsKey(item.remoteId)) {
						ClumpDeltaPatch patch = clumpDeltaByRemoteId.get(item.remoteId);
						if (patch != null) {
							handledClumpPatchRemoteIds.add(item.remoteId);
							String localBeforeSig = clumpOffsetsFingerprint(encodeClumpOffsets(clump, item.x, item.y, item.z));
							boolean beforeMismatch = !SAFE_EMPTY.equals(patch.beforeSignature) && !patch.beforeSignature.equals(localBeforeSig);
							if (beforeMismatch) {
								logEvent("Clump patch pre-check mismatch; merging patch anyway remote=" + patch.beforeSignature + " local=" + localBeforeSig + " id=" + item.remoteId);
							}
							if (patch.removeOffsets != null) {
								for (BlockPos off : patch.removeOffsets) {
									if (off == null) continue;
									BlockPos mPos = new BlockPos(item.x + off.getX(), item.y + off.getY(), item.z + off.getZ());
									clump.removeMember(mPos);
								}
							}
							if (patch.addOffsets != null) {
								for (BlockPos off : patch.addOffsets) {
									if (off == null) continue;
									BlockPos mPos = new BlockPos(item.x + off.getX(), item.y + off.getY(), item.z + off.getZ());
									clump.putMember(new ClumpData.Member(mPos, wp.getName(), wp.getColor(), wp.getIconId()));
								}
							}
							if (clump.getMembersByPos().isEmpty()) {
								clump.putMember(new ClumpData.Member(wp.getPosition(), wp.getName(), wp.getColor(), wp.getIconId()));
							}
							String localAfterSig = clumpOffsetsFingerprint(encodeClumpOffsets(clump, item.x, item.y, item.z));
							if (!SAFE_EMPTY.equals(patch.afterSignature) && !patch.afterSignature.equals(localAfterSig)) {
								logEvent("Clump patch post-check mismatch remote=" + patch.afterSignature + " local=" + localAfterSig + " id=" + item.remoteId);
								requestResyncFromPeers(mc, false, "auto_clump_patch_postcheck", 1);
							}
							if (beforeMismatch) {
								requestResyncFromPeers(mc, false, "auto_clump_patch_merge", 1);
							}
							String afterClumpSignature = clumpMemberSignature(clump);
							clumpShapeChanged = !java.util.Objects.equals(beforeClumpSignature, afterClumpSignature);
						}
					}
				}
				if (created) {
					markWaypointLastEditor(wp, itemEditor, incomingEditedAtMs, buildCreatedChangeSummary(item.type));
					createdCount++;
					createdByType.merge(item.type, 1, Integer::sum);
					createdSampleByType.putIfAbsent(item.type, displayName(item.type, item.name, item.x, item.y, item.z));
				} else {
					List<String> changes = new ArrayList<>();
					if (!java.util.Objects.equals(beforeName, item.name)) {
						changes.add("name");
					}
					if (beforeColor != (item.color & 0xFFFFFF)) {
						changes.add("color #" + String.format(Locale.ROOT, "%06X", item.color & 0xFFFFFF));
					}
					if (beforeLabelType != item.labelType) {
						changes.add("label " + item.labelType.name());
					}
					if (beforeIconLabelMode != item.iconLabelMode) {
						changes.add("icon mode " + item.iconLabelMode.name());
					}
					if (beforeDisplayMode != item.displayMode) {
						changes.add("display " + item.displayMode.name());
					}
					if (beforeHidden != item.hidden) {
						changes.add(item.hidden ? "hidden" : "visible");
					}
					if (!java.util.Objects.equals(beforeIconId, item.iconId)) {
						changes.add("icon");
					}
					if (beforeX != item.x || beforeY != item.y || beforeZ != item.z) {
						changes.add("position");
					}
					if (beforeRenderThroughWallsState != Integer.MIN_VALUE && beforeRenderThroughWallsState != item.renderThroughWallsState) {
						changes.add("through walls");
					}
					if (clumpShapeChanged) {
						changes.add("shape");
					}
					if (!changes.isEmpty()) {
						String changeSummary = clumpShapeChanged
							? "Edited clump"
							: buildChangeSummary(beforeItem, item, null);
						if (preserveExistingEditorAttribution
							&& shouldPreserveExistingEditorState(previousEditorState, item, incomingEditedAtMs)) {
							restoreWaypointEditorState(wp, previousEditorState);
						} else {
							markWaypointLastEditor(wp, itemEditor, incomingEditedAtMs, changeSummary);
						}
						updatedCount++;
						updatedByType.merge(item.type, 1, Integer::sum);
						updatedSampleByType.putIfAbsent(item.type, displayName(item.type, item.name, item.x, item.y, item.z));
						updatedDetailByType.putIfAbsent(item.type, String.join(", ", changes.subList(0, Math.min(2, changes.size()))));
					}
				}
			}

			if (!clumpDeltaByRemoteId.isEmpty()) {
				for (Map.Entry<String, ClumpDeltaPatch> patchEntry : clumpDeltaByRemoteId.entrySet()) {
					String remoteId = patchEntry.getKey();
					ClumpDeltaPatch patch = patchEntry.getValue();
					if (remoteId == null || remoteId.isBlank() || patch == null || handledClumpPatchRemoteIds.contains(remoteId)) {
						continue;
					}
					String localId = managedLocalId(ownerNodeId, remoteId);
					Waypoint wp = mgr.getById(localId);
					if (wp == null) {
						Waypoint legacy = mgr.getById(localIdFromRemoteId(remoteId));
						if (legacy != null) {
							wp = legacy;
						}
					}
					if (wp == null) {
						Waypoint raw = mgr.getById(remoteId);
						if (raw != null && raw.getType() == Waypoint.Type.CLUMP && isBaseShareableWaypoint(raw)) {
							wp = raw;
						}
					}
					if (wp == null || wp.getType() != Waypoint.Type.CLUMP) {
						requestResyncFromPeers(mc, false, "auto_clump_patch_missing", 1);
						continue;
					}
					ClumpData clump = mgr.getClumpData(wp.getId());
					if (clump == null) {
						continue;
					}
					String localBeforeSig = clumpOffsetsFingerprint(encodeClumpOffsets(clump, wp.getX(), wp.getY(), wp.getZ()));
					boolean beforeMismatch = !SAFE_EMPTY.equals(patch.beforeSignature) && !patch.beforeSignature.equals(localBeforeSig);
					if (patch.removeOffsets != null) {
						for (BlockPos off : patch.removeOffsets) {
							if (off == null) continue;
							BlockPos mPos = new BlockPos(wp.getX() + off.getX(), wp.getY() + off.getY(), wp.getZ() + off.getZ());
							clump.removeMember(mPos);
						}
					}
					if (patch.addOffsets != null) {
						for (BlockPos off : patch.addOffsets) {
							if (off == null) continue;
							BlockPos mPos = new BlockPos(wp.getX() + off.getX(), wp.getY() + off.getY(), wp.getZ() + off.getZ());
							clump.putMember(new ClumpData.Member(mPos, wp.getName(), wp.getColor(), wp.getIconId()));
						}
					}
					if (clump.getMembersByPos().isEmpty()) {
						clump.putMember(new ClumpData.Member(wp.getPosition(), wp.getName(), wp.getColor(), wp.getIconId()));
					}
					String localAfterSig = clumpOffsetsFingerprint(encodeClumpOffsets(clump, wp.getX(), wp.getY(), wp.getZ()));
					if (!SAFE_EMPTY.equals(patch.afterSignature) && !patch.afterSignature.equals(localAfterSig)) {
						requestResyncFromPeers(mc, false, "auto_clump_patch_only_postcheck", 1);
					}
					if (beforeMismatch) {
						requestResyncFromPeers(mc, false, "auto_clump_patch_only_merge", 1);
					}
					String changeSummary = buildClumpChangeSummary(new ClumpDeltaPayload(encodeOffsetList(patch.addOffsets), encodeOffsetList(patch.removeOffsets)));
					WaypointEditorState previousEditorState = preserveExistingEditorAttribution ? captureWaypointEditorState(wp) : null;
					if (preserveExistingEditorAttribution && previousEditorState != null && previousEditorState.hasEditorIdentity()) {
						restoreWaypointEditorState(wp, previousEditorState);
					} else {
						markWaypointLastEditor(wp, sender, snapshotAtMs, changeSummary != null ? changeSummary : "Edited clump");
					}
					updatedCount++;
					updatedByType.merge(Waypoint.Type.CLUMP, 1, Integer::sum);
					updatedSampleByType.putIfAbsent(Waypoint.Type.CLUMP, displayName(Waypoint.Type.CLUMP, wp.getName(), wp.getX(), wp.getY(), wp.getZ()));
					updatedDetailByType.putIfAbsent(Waypoint.Type.CLUMP, "shape");
				}
			}

			Map<String, String> desiredParentByRemoteId = new HashMap<>();
			for (SyncItem item : items) {
				if (item != null && item.remoteId != null && !item.remoteId.isBlank()) {
					desiredParentByRemoteId.put(item.remoteId, item.parentGroupRemoteId);
				}
			}
			desiredParentByRemoteId.putAll(parentGroupByRemoteId);
			boolean unresolvedParentMoves = false;
			for (Map.Entry<String, String> parentEntry : desiredParentByRemoteId.entrySet()) {
				String remoteId = parentEntry.getKey();
				String desiredParentRemoteId = parentEntry.getValue();
				Waypoint member = resolveLocalWaypointForRemoteId(mgr, ownerNodeId, remoteId);
				if (member == null) {
					unresolvedParentMoves = true;
					pendingParentMovesByRemoteId.put(remoteId, new PendingParentMove(sender, desiredParentRemoteId, snapshotAtMs));
					continue;
				}
				String beforeParentRemoteId = toSyncRemoteIdOrNull(mgr.getGroupIdForWaypoint(member.getId()));
				if (desiredParentRemoteId != null && !desiredParentRemoteId.isBlank()) {
					Waypoint group = resolveLocalWaypointForRemoteId(mgr, ownerNodeId, desiredParentRemoteId);
					if (group != null && group.getType() == Waypoint.Type.GROUP) {
						mgr.removeWaypointFromFolder(member.getId());
						mgr.addMemberToGroup(group, member);
					} else {
						ensureWaypointInPartyFolderIfUngrouped(mgr, partyFolder, member);
						unresolvedParentMoves = true;
						pendingParentMovesByRemoteId.put(remoteId, new PendingParentMove(sender, desiredParentRemoteId, snapshotAtMs));
						continue;
					}
				} else {
					mgr.removeWaypointFromGroup(member.getId());
					mgr.addMemberToFolder(partyFolder, member);
				}
				String effectiveGroupId = mgr.getGroupIdForWaypoint(member.getId());
				String afterParentRemoteId = toSyncRemoteIdOrNull(effectiveGroupId);
				if (!java.util.Objects.equals(beforeParentRemoteId, afterParentRemoteId)) {
					String moveSummary = buildParentChangeSummary(beforeParentRemoteId, afterParentRemoteId);
					WaypointEditorState previousEditorState = preserveExistingEditorAttribution ? captureWaypointEditorState(member) : null;
					if (preserveExistingEditorAttribution && previousEditorState != null && previousEditorState.hasEditorIdentity()) {
						restoreWaypointEditorState(member, previousEditorState);
					} else {
						markWaypointLastEditor(member, sender, snapshotAtMs, moveSummary != null ? moveSummary : "Moved");
					}
					updatedCount++;
					updatedByType.merge(member.getType(), 1, Integer::sum);
					updatedSampleByType.putIfAbsent(
						member.getType(),
						displayName(member.getType(), member.getName(), member.getX(), member.getY(), member.getZ())
					);
					updatedDetailByType.putIfAbsent(member.getType(), "group");
				}
				if (effectiveGroupId != null && !effectiveGroupId.isBlank()) {
					mgr.removeWaypointFromFolder(member.getId());
				}
				pendingParentMovesByRemoteId.remove(remoteId);
			}
			if (unresolvedParentMoves) {
				logEvent("Deferred parent moves pending=" + pendingParentMovesByRemoteId.size());
			}
			applyPendingParentMovesIfPossible(mgr, partyFolder, partyFolderId, ownerNodeId, applyStartedAtMs);

			List<Waypoint> stale = new ArrayList<>();
			for (Waypoint wp : mgr.getWaypoints()) {
				if (wp == null || wp.getId() == null) {
					continue;
				}
				String remoteId = toSyncRemoteId(wp.getId());
				boolean removeBySnapshot = allowSnapshotRemovals && isPartyLinkManagedId(wp.getId()) && !desiredLocalIds.contains(wp.getId());
				if (removeBySnapshot && protectLocalMutations && isRecentLocalEdit(wp, applyStartedAtMs)) {
					removeBySnapshot = false;
				}
				long removedAtMs = removedRemoteIds.getOrDefault(remoteId, 0L);
				boolean removeByDelta = removedAtMs > 0L && removedAtMs > syncEditedAtMs(wp);
				if (removeBySnapshot || removeByDelta) {
					stale.add(wp);
				}
			}
			for (Waypoint wp : stale) {
				removedByType.merge(wp.getType(), 1, Integer::sum);
				mgr.removeWaypoint(wp);
			}
			if (!removedRemoteIds.isEmpty()) {
				rememberDeletedRemoteIds(removedRemoteIds, applyStartedAtMs);
			}
			if (!appliedIncomingRemoteIds.isEmpty()) {
				clearDeletedRemoteIds(appliedIncomingRemoteIds);
			}
			for (Waypoint wp : new ArrayList<>(mgr.getWaypoints())) {
				if (wp == null || wp.getId() == null) {
					continue;
				}
				if (!wp.getId().startsWith(MANAGED_ID_PREFIX)) {
					continue;
				}
				String raw = wp.getId().substring(MANAGED_ID_PREFIX.length());
				if (raw.indexOf(':') >= 0) {
					removedByType.merge(wp.getType(), 1, Integer::sum);
					mgr.removeWaypoint(wp);
				}
			}
			removeDuplicatePartyMembersByRemoteId(mgr, partyFolderId);
			removeDuplicatePartyMembers(mgr, partyFolderId);
			removeDuplicatePartyMembersAcrossScope(mgr, partyFolderId);
			int removedCount = stale.size();

			// Keep the Party Link folder rooted and unlocked while feature is ON.
			mgr.removeWaypointFromFolder(partyFolderId);
			mgr.removeWaypointFromGroup(partyFolderId);
			partyFolder.setLocked(false);
			wWaypointsClient.saveWaypoints();
			requestWaypointListScreenRefresh();
			boolean suppressBackgroundInboundNoise = fullSnapshot && shouldSuppressBackgroundFeedback("Background sync", applyStartedAtMs);
			if (shouldNotifyReceiveChat() && !suppressBackgroundInboundNoise) {
				emitTypedNotifications("Received", createdByType, createdSampleByType, null);
				emitTypedNotifications("Received update for", updatedByType, updatedSampleByType, updatedDetailByType);
				emitRemovedNotifications("Received delete for", removedByType);
				if (createdCount == 0 && updatedCount == 0 && removedCount == 0 && !fullSnapshot) {
					notifyClient("Already synced.");
				}
			}
			if (shouldPlayReceiveSounds() && !suppressBackgroundInboundNoise) {
				if (createdCount > 0 || removedCount > 0) {
					playNotifyMajor();
				} else if (updatedCount > 0) {
					playNotifyMinor();
				} else {
					playNotifyDing();
				}
			}
			logEvent("Applied " + (fullSnapshot ? (mergeOnlyFullSnapshots ? "FULL_MERGE" : "FULL") : "DELTA") + " from " + displayNode(ownerNodeId) + " items=" + items.size() + " created=" + createdCount + " updated=" + updatedCount + " removed=" + removedCount);
			localHashLast = computeLocalSyncHash();
			durableCatchupCacheDirty = true;
			if (fullSnapshot || createdCount > 0 || updatedCount > 0 || removedCount > 0) {
				autoLateJoinCatchupSatisfiedAtMs = applyStartedAtMs;
			}
			boolean pendingLocalOutbound = hasPendingLocalOutboundWork();
			if (pendingLocalOutbound) {
				localHashChangedAtMs = Math.max(localHashChangedAtMs, applyStartedAtMs - SYNC_DEBOUNCE_MS);
				logEvent("Preserved local dirty state after remote apply.");
			} else {
				localHashChangedAtMs = 0L;
				lastSentStateByRemoteId.clear();
				lastSentStateByRemoteId.putAll(collectLocalSyncStates());
				pendingSentStateByRemoteId.clear();
				pendingSentPeerNodes.clear();
			}
		} finally {
			applyingRemote = false;
		}
	}

	private ParsedSnapshot parseSnapshot(String snapshot) {
		if (snapshot == null || snapshot.isBlank()) {
			return new ParsedSnapshot(List.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), true, 0L);
		}
		String normalized = snapshot.trim();
		String compact = normalized.replaceAll("\\s+", "");
		// Backward compatibility with line-based payloads.
		if (compact.regionMatches(true, 0, TOKEN_HEADER_S2 + ",", 0, (TOKEN_HEADER_S2 + ",").length())) {
			return parseS2LikeSnapshot(compact, true);
		}
		if (compact.regionMatches(true, 0, TOKEN_HEADER_D2 + ",", 0, (TOKEN_HEADER_D2 + ",").length())) {
			return parseS2LikeSnapshot(compact, false);
		}
		if (compact.regionMatches(true, 0, TOKEN_HEADER_S1 + ",", 0, (TOKEN_HEADER_S1 + ",").length())) {
			logCompatibilityPathHit("snapshot_s1");
			return parseS1Snapshot(compact);
		}
		if (normalized.indexOf('\n') >= 0 || normalized.indexOf('|') >= 0) {
			logCompatibilityPathHit("snapshot_legacy_lines");
			return parseLegacySnapshot(normalized);
		}
		logCompatibilityPathHit("snapshot_s1_fallback");
		return parseS1Snapshot(compact);
	}

	private void prunePendingParentMoves(long now) {
		if (pendingParentMovesByRemoteId.isEmpty()) {
			return;
		}
		List<String> remove = new ArrayList<>();
		for (Map.Entry<String, PendingParentMove> entry : pendingParentMovesByRemoteId.entrySet()) {
			String remoteId = entry.getKey();
			PendingParentMove pending = entry.getValue();
			if (remoteId == null || remoteId.isBlank() || pending == null) {
				if (remoteId != null) {
					remove.add(remoteId);
				}
				continue;
			}
			if (pending.receivedAtMs <= 0L || now - pending.receivedAtMs > PENDING_PARENT_MOVE_TTL_MS) {
				remove.add(remoteId);
			}
		}
		if (remove.isEmpty()) {
			return;
		}
		for (String remoteId : remove) {
			pendingParentMovesByRemoteId.remove(remoteId);
		}
		logEvent("Pruned pending parent moves count=" + remove.size());
		requestResyncFromPeers(Minecraft.getInstance(), false, "auto_parent_move_pruned", 1);
	}

	private void applyPendingParentMovesIfPossible(WaypointManager mgr, Waypoint partyFolder, String partyFolderId, String ownerNodeId, long now) {
		if (mgr == null || partyFolder == null) {
			return;
		}
		if (pendingParentMovesByRemoteId.isEmpty()) {
			return;
		}
		prunePendingParentMoves(now);
		if (pendingParentMovesByRemoteId.isEmpty()) {
			return;
		}
		int applied = 0;
		for (Map.Entry<String, PendingParentMove> entry : new ArrayList<>(pendingParentMovesByRemoteId.entrySet())) {
			String remoteId = entry.getKey();
			PendingParentMove pending = entry.getValue();
			if (remoteId == null || remoteId.isBlank() || pending == null) {
				continue;
			}
			Waypoint member = resolveLocalWaypointForRemoteId(mgr, ownerNodeId, remoteId);
			if (member == null) {
				continue;
			}
			String desiredParentRemoteId = pending.desiredParentRemoteId;
			String beforeParentRemoteId = toSyncRemoteIdOrNull(mgr.getGroupIdForWaypoint(member.getId()));
			if (desiredParentRemoteId != null && !desiredParentRemoteId.isBlank()) {
				Waypoint group = resolveLocalWaypointForRemoteId(mgr, ownerNodeId, desiredParentRemoteId);
				if (group == null || group.getType() != Waypoint.Type.GROUP) {
					ensureWaypointInPartyFolderIfUngrouped(mgr, partyFolder, member);
					continue;
				}
				mgr.removeWaypointFromFolder(member.getId());
				mgr.addMemberToGroup(group, member);
			} else {
				mgr.removeWaypointFromGroup(member.getId());
				mgr.addMemberToFolder(partyFolder, member);
			}
			String afterParentRemoteId = toSyncRemoteIdOrNull(mgr.getGroupIdForWaypoint(member.getId()));
			if (!java.util.Objects.equals(beforeParentRemoteId, afterParentRemoteId)) {
				String moveSummary = buildParentChangeSummary(beforeParentRemoteId, afterParentRemoteId);
				markWaypointLastEditor(member, pending.sender, now, moveSummary != null ? moveSummary : "Moved");
			}
			if (mgr.getGroupIdForWaypoint(member.getId()) != null) {
				mgr.removeWaypointFromFolder(member.getId());
			}
			pendingParentMovesByRemoteId.remove(remoteId);
			applied++;
		}
		if (applied > 0) {
			logEvent("Applied pending parent moves count=" + applied);
		}
	}

	private void ensureWaypointInPartyFolderIfUngrouped(WaypointManager mgr, Waypoint partyFolder, Waypoint waypoint) {
		if (mgr == null || partyFolder == null || waypoint == null || !isBaseShareableWaypoint(waypoint)) {
			return;
		}
		if (mgr.getGroupIdForWaypoint(waypoint.getId()) != null) {
			return;
		}
		String currentFolderId = mgr.getFolderIdForWaypoint(waypoint.getId());
		if (partyFolder.getId().equals(currentFolderId)) {
			return;
		}
		mgr.addMemberToFolder(partyFolder, waypoint);
	}

	private ParsedSnapshot parseS2LikeSnapshot(String snapshot, boolean fullSnapshot) {
		String[] tokens = snapshot.split(java.util.regex.Pattern.quote(SNAPSHOT_SEP));
		List<SyncItem> out = new ArrayList<>();
		Map<String, SyncItemPatchPayload> itemPatchesByRemoteId = new HashMap<>();
		Map<String, List<BlockPos>> clumpOffsetsByRemoteId = new HashMap<>();
		Map<String, ClumpDeltaPatch> clumpDeltaByRemoteId = new HashMap<>();
		Map<String, String> parentGroupByRemoteId = new HashMap<>();
		Map<String, Long> removedRemoteIds = new HashMap<>();
		long snapshotAtMs = 0L;
		for (String token : tokens) {
			if (token == null || token.isBlank()) {
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_HEADER_S2 + ",", 0, (TOKEN_HEADER_S2 + ",").length())
				|| token.regionMatches(true, 0, TOKEN_HEADER_D2 + ",", 0, (TOKEN_HEADER_D2 + ",").length())) {
				String[] headerParts = token.split(",", 2);
				if (headerParts.length >= 2) {
					snapshotAtMs = fromBase36Long(headerParts[1], 0L);
				}
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_ITEM + ",", 0, (TOKEN_ITEM + ",").length())) {
				String[] p = token.split(",", -1);
				if (p.length < 14) {
					continue;
				}
				String remoteId = decodeRemoteIdToken(p[1]);
				Waypoint.Type type = parseTypeCode(p[2]);
				String name = decodeSafeString(p[3]);
				int x = decodeSigned(p[4], 0);
				int y = decodeSigned(p[5], 64);
				int z = decodeSigned(p[6], 0);
				int color = fromBase36(p[7], 0xFFFFFF) & 0xFFFFFF;
				String iconId = decodeSafeString(p[8]);
				boolean hidden = "1".equals(p[9]);
				Waypoint.DisplayMode displayMode = parseDisplayMode(fromBase36(p[10], Waypoint.DisplayMode.BOTH.ordinal()));
				Waypoint.LabelType labelType = parseLabelType(fromBase36(p[11], Waypoint.LabelType.INITIAL.ordinal()));
				Waypoint.IconLabelMode iconMode = parseIconLabelMode(fromBase36(p[12], Waypoint.IconLabelMode.BLOCK.ordinal()));
				String parent = SAFE_EMPTY.equals(p[13]) ? null : decodeRemoteIdToken(p[13]);
				int groupCollapseDistanceCm = Integer.MIN_VALUE;
				int renderThroughWallsState = -1;
				if (p.length >= 15 && p[14] != null && !p[14].isBlank() && !SAFE_EMPTY.equals(p[14])) {
					groupCollapseDistanceCm = decodeSigned(p[14], Integer.MIN_VALUE);
				}
				if (p.length >= 16) {
					renderThroughWallsState = decodeRenderThroughWallsToken(p[15]);
				}
				if (remoteId == null || remoteId.isBlank() || type == null) {
					continue;
				}
				long editedAtMs = p.length >= 17 ? fromBase36Long(p[16], 0L) : 0L;
				String editorNodeId = p.length >= 18 && p[17] != null && !p[17].isBlank() && !SAFE_EMPTY.equals(p[17])
					? decodeSafeString(p[17])
					: null;
				String editorUuid = p.length >= 19 && p[18] != null && !p[18].isBlank() && !SAFE_EMPTY.equals(p[18])
					? normalizeUuidString(decodeSafeString(p[18]))
					: null;
				String editorName = p.length >= 20 && p[19] != null && !p[19].isBlank() && !SAFE_EMPTY.equals(p[19])
					? decodeSafeString(p[19])
					: null;
				out.add(new SyncItem(remoteId, type, name, x, y, z, color, iconId, hidden, displayMode, labelType, iconMode, parent, groupCollapseDistanceCm, renderThroughWallsState, editedAtMs, editorNodeId, editorUuid, editorName));
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_ITEM_PATCH + ",", 0, (TOKEN_ITEM_PATCH + ",").length())) {
				String[] p = token.split(",", -1);
				if (p.length < 3) {
					continue;
				}
				String remoteId = decodeRemoteIdToken(p[1]);
				if (remoteId == null || remoteId.isBlank()) {
					continue;
				}
				int mask = fromBase36(p[2], 0);
				if (mask == 0) {
					continue;
				}
				int idx = 3;
				SyncItemPatchPayload patch = new SyncItemPatchPayload();
				patch.mask = mask;
				if ((mask & PATCH_NAME) != 0 && idx < p.length) {
					patch.name = decodeSafeString(p[idx++]);
				}
				if ((mask & PATCH_COLOR) != 0 && idx < p.length) {
					patch.color = fromBase36(p[idx++], 0xFFFFFF) & 0xFFFFFF;
				}
				if ((mask & PATCH_ICON) != 0 && idx < p.length) {
					patch.iconId = decodeSafeString(p[idx++]);
				}
				if ((mask & PATCH_HIDDEN) != 0 && idx < p.length) {
					patch.hidden = "1".equals(p[idx++]);
				}
				if ((mask & PATCH_DISPLAY) != 0 && idx < p.length) {
					patch.displayModeOrdinal = fromBase36(p[idx++], Waypoint.DisplayMode.BOTH.ordinal());
				}
				if ((mask & PATCH_LABEL) != 0 && idx < p.length) {
					patch.labelTypeOrdinal = fromBase36(p[idx++], Waypoint.LabelType.INITIAL.ordinal());
				}
				if ((mask & PATCH_ICON_MODE) != 0 && idx < p.length) {
					patch.iconLabelModeOrdinal = fromBase36(p[idx++], Waypoint.IconLabelMode.BLOCK.ordinal());
				}
				if ((mask & PATCH_GROUP_COLLAPSE) != 0 && idx < p.length) {
					String tokenValue = p[idx++];
					patch.groupCollapseDistanceCm = SAFE_EMPTY.equals(tokenValue)
						? Integer.MIN_VALUE
						: decodeSigned(tokenValue, Integer.MIN_VALUE);
				}
				if ((mask & PATCH_RENDER_THROUGH) != 0 && idx < p.length) {
					patch.renderThroughWallsState = decodeRenderThroughWallsToken(p[idx++]);
				}
				if ((mask & PATCH_PARENT_GROUP) != 0 && idx < p.length) {
					String tokenValue = p[idx++];
					patch.parentGroupRemoteId = SAFE_EMPTY.equals(tokenValue) ? null : decodeRemoteIdToken(tokenValue);
				}
				itemPatchesByRemoteId.put(remoteId, patch);
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_CLUMP_MEMBERS + ",", 0, (TOKEN_CLUMP_MEMBERS + ",").length())) {
				String[] p = token.split(",", 3);
				if (p.length < 3) {
					continue;
				}
				String remoteId = decodeRemoteIdToken(p[1]);
				if (remoteId == null || remoteId.isBlank()) {
					continue;
				}
				clumpOffsetsByRemoteId.put(remoteId, decodeClumpOffsets(p[2]));
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_CLUMP_PATCH + ",", 0, (TOKEN_CLUMP_PATCH + ",").length())) {
				String[] p = token.split(",", 3);
				if (p.length < 3) {
					continue;
				}
				String remoteId = decodeRemoteIdToken(p[1]);
				if (remoteId == null || remoteId.isBlank()) {
					continue;
				}
				String payload = p[2] != null ? p[2] : "";
				String[] seg = payload.split("!", 4);
				String addRaw = seg.length >= 1 ? seg[0] : SAFE_EMPTY;
				String removeRaw = seg.length >= 2 ? seg[1] : SAFE_EMPTY;
				String beforeSig = seg.length >= 3 ? seg[2] : SAFE_EMPTY;
				String afterSig = seg.length >= 4 ? seg[3] : SAFE_EMPTY;
				clumpDeltaByRemoteId.put(
					remoteId,
					new ClumpDeltaPatch(
						decodeClumpOffsets(addRaw),
						decodeClumpOffsets(removeRaw),
						(beforeSig == null || beforeSig.isBlank()) ? SAFE_EMPTY : beforeSig,
						(afterSig == null || afterSig.isBlank()) ? SAFE_EMPTY : afterSig
					)
				);
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_PARENT + ",", 0, (TOKEN_PARENT + ",").length())) {
				String[] p = token.split(",", 3);
				if (p.length < 3) {
					continue;
				}
				String remoteId = decodeRemoteIdToken(p[1]);
				if (remoteId == null || remoteId.isBlank()) {
					continue;
				}
				String parentRemoteId = SAFE_EMPTY.equals(p[2]) ? null : decodeRemoteIdToken(p[2]);
				parentGroupByRemoteId.put(remoteId, parentRemoteId);
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_REMOVE + ",", 0, (TOKEN_REMOVE + ",").length())) {
				String[] p = token.split(",", 3);
				if (p.length < 2) {
					continue;
				}
				String remoteId = decodeRemoteIdToken(p[1]);
				if (remoteId == null || remoteId.isBlank()) {
					continue;
				}
				long removedAtMs = p.length >= 3 ? fromBase36Long(p[2], snapshotAtMs) : snapshotAtMs;
				removedRemoteIds.put(remoteId, removedAtMs > 0L ? removedAtMs : snapshotAtMs);
			}
		}
		return new ParsedSnapshot(out, itemPatchesByRemoteId, clumpOffsetsByRemoteId, clumpDeltaByRemoteId, parentGroupByRemoteId, removedRemoteIds, fullSnapshot, snapshotAtMs);
	}

	private ParsedSnapshot parseS1Snapshot(String snapshot) {
		String[] tokens = snapshot.split(java.util.regex.Pattern.quote(SNAPSHOT_SEP));
		List<SyncItem> out = new ArrayList<>();
		Map<String, List<BlockPos>> clumpOffsetsByRemoteId = new HashMap<>();
		long snapshotAtMs = 0L;
		for (String token : tokens) {
			if (token == null || token.isBlank()) {
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_HEADER_S1 + ",", 0, (TOKEN_HEADER_S1 + ",").length())) {
				String[] headerParts = token.split(",", 2);
				if (headerParts.length >= 2) {
					snapshotAtMs = fromBase36Long(headerParts[1], 0L);
				}
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_ITEM + ",", 0, (TOKEN_ITEM + ",").length())) {
				String[] p = token.split(",", -1);
				if (p.length < 14) {
					continue;
				}
				String remoteId = unescape(p[1]);
				Waypoint.Type type = parseTypeCode(p[2]);
				String name = decodeString(p[3]);
				int x = fromBase36(p[4], 0);
				int y = fromBase36(p[5], 64);
				int z = fromBase36(p[6], 0);
				int color = fromBase36(p[7], 0xFFFFFF) & 0xFFFFFF;
				String iconId = decodeString(p[8]);
				boolean hidden = "1".equals(p[9]);
				Waypoint.DisplayMode displayMode = parseDisplayMode(fromBase36(p[10], Waypoint.DisplayMode.BOTH.ordinal()));
				Waypoint.LabelType labelType = parseLabelType(fromBase36(p[11], Waypoint.LabelType.INITIAL.ordinal()));
				Waypoint.IconLabelMode iconMode = parseIconLabelMode(fromBase36(p[12], Waypoint.IconLabelMode.BLOCK.ordinal()));
				String parent = "-".equals(p[13]) ? null : unescape(p[13]);
				int groupCollapseDistanceCm = Integer.MIN_VALUE;
				int renderThroughWallsState = -1;
				if (p.length >= 15 && p[14] != null && !p[14].isBlank() && !"-".equals(p[14]) && !SAFE_EMPTY.equals(p[14])) {
					groupCollapseDistanceCm = decodeSigned(p[14], Integer.MIN_VALUE);
				}
				if (p.length >= 16) {
					renderThroughWallsState = decodeRenderThroughWallsToken(p[15]);
				}
				if (remoteId == null || remoteId.isBlank() || type == null) {
					continue;
				}
				long editedAtMs = p.length >= 17 ? fromBase36Long(p[16], 0L) : 0L;
				String editorNodeId = p.length >= 18 && p[17] != null && !p[17].isBlank() && !"-".equals(p[17]) && !SAFE_EMPTY.equals(p[17])
					? decodeString(p[17])
					: null;
				String editorUuid = p.length >= 19 && p[18] != null && !p[18].isBlank() && !"-".equals(p[18]) && !SAFE_EMPTY.equals(p[18])
					? normalizeUuidString(decodeString(p[18]))
					: null;
				String editorName = p.length >= 20 && p[19] != null && !p[19].isBlank() && !"-".equals(p[19]) && !SAFE_EMPTY.equals(p[19])
					? decodeString(p[19])
					: null;
				out.add(new SyncItem(remoteId, type, name, x, y, z, color, iconId, hidden, displayMode, labelType, iconMode, parent, groupCollapseDistanceCm, renderThroughWallsState, editedAtMs, editorNodeId, editorUuid, editorName));
				continue;
			}
			if (token.regionMatches(true, 0, TOKEN_CLUMP_MEMBERS + ",", 0, (TOKEN_CLUMP_MEMBERS + ",").length())) {
				String[] p = token.split(",", 3);
				if (p.length < 3) {
					continue;
				}
				String remoteId = unescape(p[1]);
				if (remoteId == null || remoteId.isBlank()) {
					continue;
				}
				clumpOffsetsByRemoteId.put(remoteId, decodeClumpOffsets(p[2]));
			}
		}
		return new ParsedSnapshot(out, Map.of(), clumpOffsetsByRemoteId, Map.of(), Map.of(), Map.of(), true, snapshotAtMs);
	}

	private ParsedSnapshot parseLegacySnapshot(String snapshot) {
		String[] lines = snapshot.split("\n");
		List<SyncItem> out = new ArrayList<>();
		for (String raw : lines) {
			if (raw == null || raw.isBlank() || raw.startsWith("S|")) {
				continue;
			}
			String[] p = raw.split("\\|", 14);
			if (p.length < 14 || !"I".equals(p[0])) {
				continue;
			}
			String remoteId = unescape(p[1]);
			Waypoint.Type type = parseTypeCode(p[2]);
			String name = decodeString(p[3]);
			int x = parseInt(p[4], 0);
			int y = parseInt(p[5], 64);
			int z = parseInt(p[6], 0);
			int color = parseInt(p[7], 0xFFFFFF, 16) & 0xFFFFFF;
			String iconId = decodeString(p[8]);
			boolean hidden = "1".equals(p[9]);
			Waypoint.DisplayMode displayMode = parseDisplayMode(parseInt(p[10], Waypoint.DisplayMode.BOTH.ordinal()));
			Waypoint.LabelType labelType = parseLabelType(parseInt(p[11], Waypoint.LabelType.INITIAL.ordinal()));
			Waypoint.IconLabelMode iconMode = parseIconLabelMode(parseInt(p[12], Waypoint.IconLabelMode.BLOCK.ordinal()));
			String parent = "-".equals(p[13]) ? null : unescape(p[13]);
			if (remoteId == null || remoteId.isBlank() || type == null) {
				continue;
			}
			out.add(new SyncItem(remoteId, type, name, x, y, z, color, iconId, hidden, displayMode, labelType, iconMode, parent, Integer.MIN_VALUE, -1, 0L, null, null, null));
		}
		return new ParsedSnapshot(out, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), true, 0L);
	}

	private long computeLocalSyncHash() {
		long h = 17L;
		WaypointManager mgr = wWaypointsClient.waypointManager;
		Waypoint partyFolder = findPartyFolder(mgr);
		String partyFolderId = partyFolder != null ? partyFolder.getId() : null;
		for (Waypoint wp : mgr.getWaypoints()) {
			if (!shouldSyncWaypoint(wp, mgr, partyFolderId)) {
				continue;
			}
			h = h * 31L + wp.getId().hashCode();
			h = h * 31L + wp.getType().ordinal();
			h = h * 31L + wp.getX();
			h = h * 31L + wp.getY();
			h = h * 31L + wp.getZ();
			h = h * 31L + (wp.getName() != null ? wp.getName().hashCode() : 0);
			h = h * 31L + wp.getColor();
			h = h * 31L + (wp.getIconId() != null ? wp.getIconId().hashCode() : 0);
			h = h * 31L + (wp.isHidden() ? 1 : 0);
			h = h * 31L + wp.getDisplayMode().ordinal();
			h = h * 31L + wp.getLabelType().ordinal();
			h = h * 31L + wp.getIconLabelMode().ordinal();
			h = h * 31L + encodeRenderThroughWallsState(wp);
			String groupId = toSyncRemoteIdOrNull(mgr.getGroupIdForWaypoint(wp.getId()));
			h = h * 31L + (groupId != null ? groupId.hashCode() : 0);
			if (wp.getType() == Waypoint.Type.CLUMP) {
				String offsets = encodeClumpOffsets(mgr.getClumpData(wp.getId()), wp.getX(), wp.getY(), wp.getZ());
				h = h * 31L + offsets.hashCode();
			}
		}
		return h;
	}

	private Waypoint ensurePartyFolder(WaypointManager mgr) {
		Waypoint existing = findPartyFolder(mgr);
		if (existing != null) {
			existing.setName(PARTY_FOLDER_NAME);
			existing.setIconId(PARTY_FOLDER_ICON_ID);
			return existing;
		}
		Waypoint folder = mgr.createEmptyFolder(PARTY_FOLDER_NAME, 0x4C9AFF);
		if (folder == null) {
			return null;
		}
		folder.setIconId(PARTY_FOLDER_ICON_ID);
		folder.setLocked(false);
		return folder;
	}

	private Waypoint findPartyFolder(WaypointManager mgr) {
		for (Waypoint wp : mgr.getWaypoints()) {
			if (isPartyLinkFolder(wp)) {
				return wp;
			}
		}
		return null;
	}

	private void removePartyFolderNow() {
		WaypointManager mgr = wWaypointsClient.waypointManager;
		Waypoint folder = findPartyFolder(mgr);
		if (folder == null) {
			return;
		}
		mgr.removeWaypoint(folder);
		wWaypointsClient.saveWaypoints();
	}

	private Set<String> activePeers(long now) {
		Set<String> peers = new HashSet<>();
		for (String node : knownSessionPeerNodes(now)) {
			SessionMemberState state = computePeerSessionState(node, now);
			if (state == SessionMemberState.JOINED_ACTIVE
				|| state == SessionMemberState.AWAITING_ACK) {
				peers.add(node);
			}
		}
		return peers;
	}

	private long peerLastActivityAtMs(String node) {
		if (node == null || node.isBlank()) {
			return 0L;
		}
		long lastSeen = Math.max(0L, peerLastSeenMs.getOrDefault(node, 0L));
		long lastProbeReply = Math.max(0L, peerProbeReplyAtMs.getOrDefault(node, 0L));
		return Math.max(lastSeen, lastProbeReply);
	}

	private String canonicalPeerKey(String node) {
		if (node == null || node.isBlank()) {
			return "";
		}
		String uuid = normalizeUuidString(resolveKnownPeerUuid(node));
		if (uuid != null && !uuid.isBlank()) {
			return "uuid:" + uuid;
		}
		String prefix = nodePrefix(node);
		if (prefix != null && !prefix.isBlank()) {
			return "prefix:" + prefix;
		}
		return "node:" + node.trim();
	}

	private boolean peerIdentityMatches(String left, String right) {
		if (left == null || left.isBlank() || right == null || right.isBlank()) {
			return false;
		}
		return canonicalPeerKey(left).equals(canonicalPeerKey(right));
	}

	private Set<String> peerIdentityAliases(String node) {
		Set<String> aliases = new HashSet<>();
		if (node == null || node.isBlank()) {
			return aliases;
		}
		aliases.add(node);
		String canonical = canonicalPeerKey(node);
		for (String candidate : peerLastSeenMs.keySet()) {
			if (candidate != null && !candidate.isBlank() && canonical.equals(canonicalPeerKey(candidate))) {
				aliases.add(candidate);
			}
		}
		for (String candidate : peerNamesByNode.keySet()) {
			if (candidate != null && !candidate.isBlank() && canonical.equals(canonicalPeerKey(candidate))) {
				aliases.add(candidate);
			}
		}
		for (String candidate : peerDisplayHintsByNode.keySet()) {
			if (candidate != null && !candidate.isBlank() && canonical.equals(canonicalPeerKey(candidate))) {
				aliases.add(candidate);
			}
		}
		for (String candidate : peerUuidsByNode.keySet()) {
			if (candidate != null && !candidate.isBlank() && canonical.equals(canonicalPeerKey(candidate))) {
				aliases.add(candidate);
			}
		}
		for (SenderIdentity sender : compactActorByCode.values()) {
			if (sender != null && sender.nodeId != null && !sender.nodeId.isBlank()
				&& canonical.equals(canonicalPeerKey(sender.nodeId))) {
				aliases.add(sender.nodeId);
			}
		}
		for (Map.Entry<Integer, SenderIdentity> entry : compactActorByCode.entrySet()) {
			Integer actorCode = entry.getKey();
			SenderIdentity sender = entry.getValue();
			if (actorCode == null || sender == null) {
				continue;
			}
			String actorAlias = "actor:" + actorCode;
			if (canonical.equals(canonicalPeerKey(actorAlias))
				|| (sender.nodeId != null && !sender.nodeId.isBlank() && canonical.equals(canonicalPeerKey(sender.nodeId)))) {
				aliases.add(actorAlias);
				if (sender.nodeId != null && !sender.nodeId.isBlank()) {
					aliases.add(sender.nodeId);
				}
			}
		}
		return aliases;
	}

	private String selectPreferredPeerNode(String current, String candidate) {
		if (candidate == null || candidate.isBlank() || isLikelyLocalNode(candidate)) {
			return current;
		}
		if (current == null || current.isBlank()) {
			return candidate;
		}
		boolean currentActorAlias = current.startsWith("actor:");
		boolean candidateActorAlias = candidate.startsWith("actor:");
		if (currentActorAlias != candidateActorAlias) {
			return candidateActorAlias ? current : candidate;
		}
		boolean currentNamed = !resolveKnownPeerName(current).isBlank() || !resolveKnownPeerDisplayHint(current).isBlank();
		boolean candidateNamed = !resolveKnownPeerName(candidate).isBlank() || !resolveKnownPeerDisplayHint(candidate).isBlank();
		if (currentNamed != candidateNamed) {
			return candidateNamed ? candidate : current;
		}
		boolean currentUuid = !resolveKnownPeerUuid(current).isBlank();
		boolean candidateUuid = !resolveKnownPeerUuid(candidate).isBlank();
		if (currentUuid != candidateUuid) {
			return candidateUuid ? candidate : current;
		}
		long currentSeen = peerLastActivityAtMs(current);
		long candidateSeen = peerLastActivityAtMs(candidate);
		if (candidateSeen != currentSeen) {
			return candidateSeen > currentSeen ? candidate : current;
		}
		return candidate.length() < current.length() ? candidate : current;
	}

	private void notePeerResponsive(String peerNode, long now, boolean rearm) {
		if (peerNode == null || peerNode.isBlank() || isLikelyLocalNode(peerNode)) {
			return;
		}
		registerSessionPeer(peerNode);
		Set<String> aliases = peerIdentityAliases(peerNode);
		if (aliases.isEmpty()) {
			aliases = Set.of(peerNode);
		}
		for (String alias : aliases) {
			if (alias == null || alias.isBlank() || isLikelyLocalNode(alias)) {
				continue;
			}
			peerLastSeenMs.put(alias, Math.max(peerLastSeenMs.getOrDefault(alias, 0L), now));
			peerProbeReplyAtMs.put(alias, Math.max(peerProbeReplyAtMs.getOrDefault(alias, 0L), now));
			if (rearm) {
				rearmPendingFramesForPeer(alias);
			}
		}
		clearPeerAckProblem(peerNode);
	}

	private void registerSessionPeer(String node) {
		if (node == null || node.isBlank() || isLikelyLocalNode(node)) {
			return;
		}
		String canonical = canonicalPeerKey(node);
		sessionPeerNodeByCanonical.merge(canonical, node, this::selectPreferredPeerNode);
	}

	private void unregisterSessionPeer(String node) {
		if (node == null || node.isBlank()) {
			return;
		}
		Set<String> aliases = peerIdentityAliases(node);
		if (aliases.isEmpty()) {
			aliases = Set.of(node);
		}
		Set<String> canonicalKeys = new HashSet<>();
		for (String alias : aliases) {
			if (alias == null || alias.isBlank()) {
				continue;
			}
			canonicalKeys.add(canonicalPeerKey(alias));
		}
		canonicalKeys.add(canonicalPeerKey(node));
		for (String canonical : canonicalKeys) {
			sessionPeerNodeByCanonical.remove(canonical);
		}
	}

	private boolean hasPeerAliasForCanonical(String canonical, String excludedNode) {
		if (canonical == null || canonical.isBlank()) {
			return false;
		}
		for (String candidate : sessionPeerNodeByCanonical.values()) {
			if (candidate != null
				&& !candidate.isBlank()
				&& !candidate.equals(excludedNode)
				&& canonical.equals(canonicalPeerKey(candidate))) {
				return true;
			}
		}
		for (SenderIdentity sender : compactActorByCode.values()) {
			if (sender != null
				&& sender.nodeId != null
				&& !sender.nodeId.isBlank()
				&& !sender.nodeId.equals(excludedNode)
				&& canonical.equals(canonicalPeerKey(sender.nodeId))) {
				return true;
			}
		}
		for (String candidate : peerLastSeenMs.keySet()) {
			if (candidate != null
				&& !candidate.isBlank()
				&& !candidate.equals(excludedNode)
				&& canonical.equals(canonicalPeerKey(candidate))) {
				return true;
			}
		}
		return false;
	}

	private boolean isKnownSessionPeer(String node) {
		if (node == null || node.isBlank() || isLikelyLocalNode(node)) {
			return false;
		}
		return sessionPeerNodeByCanonical.containsKey(canonicalPeerKey(node));
	}

	private boolean isPeerActiveNow(String node, long now) {
		long lastActivity = peerLastActivityAtMs(node);
		return lastActivity > 0L && now - lastActivity <= PEER_ACTIVE_MS;
	}

	private boolean isPeerRetainedNow(String node, long now) {
		long lastActivity = peerLastActivityAtMs(node);
		return lastActivity > 0L && now - lastActivity <= PEER_MEMBER_RETENTION_MS;
	}

	private long peerAckProblemUntil(String node) {
		if (node == null || node.isBlank()) {
			return 0L;
		}
		long until = Math.max(0L, peerAckProblemUntilMs.getOrDefault(node, 0L));
		for (String alias : peerIdentityAliases(node)) {
			if (alias == null || alias.isBlank()) {
				continue;
			}
			until = Math.max(until, peerAckProblemUntilMs.getOrDefault(alias, 0L));
		}
		return until;
	}

	private long peerAckProblemSince(String node) {
		if (node == null || node.isBlank()) {
			return 0L;
		}
		long since = Math.max(0L, peerAckProblemSinceMs.getOrDefault(node, 0L));
		for (String alias : peerIdentityAliases(node)) {
			if (alias == null || alias.isBlank()) {
				continue;
			}
			long aliasSince = Math.max(0L, peerAckProblemSinceMs.getOrDefault(alias, 0L));
			if (aliasSince <= 0L) {
				continue;
			}
			since = since <= 0L ? aliasSince : Math.min(since, aliasSince);
		}
		return since;
	}

	private boolean isPeerMarkedOffline(String node, long now) {
		if (node == null || node.isBlank()) {
			return false;
		}
		long ackProblemUntil = peerAckProblemUntil(node);
		if (ackProblemUntil <= now) {
			return false;
		}
		long problemSince = peerAckProblemSince(node);
		long lastActivity = peerLastActivityAtMs(node);
		return lastActivity <= 0L || lastActivity <= problemSince;
	}

	private boolean isPeerProbePending(String node, long now) {
		if (node == null || node.isBlank()) {
			return false;
		}
		long sentAt = Math.max(0L, peerProbeSentAtMs.getOrDefault(node, 0L));
		long replyAt = Math.max(0L, peerProbeReplyAtMs.getOrDefault(node, 0L));
		return sentAt > 0L && sentAt > replyAt && now - sentAt <= Math.max(PING_INTERVAL_MS * 2L, 12_000L);
	}

	private boolean isUserVisiblePeerAckFrame(CompactTxFrameState state) {
		if (state == null || state.expectedPeerNodes.isEmpty() || state.lane != COMPACT_LANE_FOREGROUND || state.remoteIds.isEmpty()) {
			return false;
		}
		if (state.payload == null || state.payload.isBlank()) {
			return true;
		}
		CompactParsedFrame frame = tryParseCompactFrame(state.payload, 0, false);
		if (frame == null) {
			return true;
		}
		return frame.typeToken != COMPACT_TYPE_ACTOR
			&& frame.typeToken != COMPACT_TYPE_ACTOR_REQ
			&& frame.typeToken != COMPACT_TYPE_ACK;
	}

	private boolean shouldWaitForVisibleAckFromPeer(String node, long now) {
		if (node == null || node.isBlank() || isLikelyLocalNode(node)) {
			return false;
		}
		if (isPeerMarkedOffline(node, now)) {
			return false;
		}
		return isPeerActiveNow(node, now);
	}

	private boolean hasUnackedVisiblePeers(CompactTxFrameState state, long now) {
		if (!isUserVisiblePeerAckFrame(state)) {
			return false;
		}
		for (String expectedPeer : state.expectedPeerNodes) {
			if (!shouldWaitForVisibleAckFromPeer(expectedPeer, now)) {
				continue;
			}
			boolean acked = state.ackPeerNodes.stream().anyMatch(ackedPeer -> peerIdentityMatches(ackedPeer, expectedPeer));
			if (!acked) {
				return true;
			}
		}
		return false;
	}

	private boolean isPeerAwaitingAcknowledgement(String node) {
		if (node == null || node.isBlank()) {
			return false;
		}
		long now = System.currentTimeMillis();
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			for (CompactTxFrameState state : laneMap.values()) {
				if (!isUserVisiblePeerAckFrame(state)) {
					continue;
				}
				boolean expected = state.expectedPeerNodes.stream().anyMatch(expectedPeer ->
					shouldWaitForVisibleAckFromPeer(expectedPeer, now) && peerIdentityMatches(expectedPeer, node));
				boolean acked = state.ackPeerNodes.stream().anyMatch(ackedPeer -> peerIdentityMatches(ackedPeer, node));
				if (expected && !acked) {
					return true;
				}
			}
		}
		return false;
	}

	private void markRemoteIdsAckProblem(Collection<String> remoteIds, long now) {
		if (remoteIds == null || remoteIds.isEmpty()) {
			return;
		}
		long until = now + PEER_ACK_PROBLEM_MS;
		for (String remoteId : remoteIds) {
			if (remoteId != null && !remoteId.isBlank()) {
				remoteAckProblemUntilMs.put(remoteId, until);
			}
		}
	}

	private boolean isLikelyPartyLinkPromptCommandError(String plain, String upper, long now) {
		if (upper == null || upper.isBlank()) {
			return false;
		}
		boolean recentPrompt = lastStartPromptAtMs > 0L && now - lastStartPromptAtMs <= 20_000L;
		boolean recentPartyLinkReject = lastRejectAtMs > 0L && now - lastRejectAtMs <= 12_000L
			&& ("command_unavailable".equals(lastRejectReason) || "chat_unavailable".equals(lastRejectReason));
		if (!recentPrompt && !recentPartyLinkReject) {
			return false;
		}
		if (upper.contains("UNKNOWN OR INCOMPLETE COMMAND")
			|| upper.contains("UNKNOWN COMMAND")
			|| upper.contains("SEE BELOW FOR ERROR")
			|| upper.contains("<--[HERE]")) {
			return true;
		}
		if (plain != null && plain.length() >= 12 && upper.contains("HERE") && looksLikeSanitizedPayloadLine(plain, upper)) {
			return true;
		}
		return false;
	}

	public void cancelManualSync() {
		if (!isManualSyncActive()) {
			return;
		}
		activeCompactSyncRequestId = 0L;
		activeCompactSyncRequestStartedAtMs = 0L;
		activeCompactSyncLastProgressAtMs = 0L;
		activeCompactSyncRetryCount = 0;
		activeCompactSyncHasFullResponse = false;
		activeCompactSyncFirstFullAtMs = 0L;
		activeCompactSyncResponderActorCode = 0;
		activeCompactSyncExpectedPeerCount = 0;
		activeCompactSyncExpectedPeerSummary = "";
		activeCompactSyncResponderActorCodes.clear();
		incomingCompactSyncByKey.clear();
		pendingCompactSyncResponses.clear();
		if (lastManualSyncRequestId > 0L) {
			notifyClient("Sync cancelled.");
		}
		lastManualSyncRequestId = 0L;
		lastManualSyncRequestStartedAtMs = 0L;
	}

	private Set<String> knownSessionPeerNodes(long now) {
		Set<String> peers = new HashSet<>(sessionPeerNodeByCanonical.values());
		peers.removeIf(node -> node == null || node.isBlank() || isLikelyLocalNode(node));
		return peers;
	}

	private SessionMemberState computePeerSessionState(String node, long now) {
		if (node == null || node.isBlank()) {
			return SessionMemberState.LEFT_SESSION;
		}
		if (!isKnownSessionPeer(node)) {
			return SessionMemberState.LEFT_SESSION;
		}
		if (isPeerMarkedOffline(node, now)) {
			return SessionMemberState.OFFLINE_CONFIRMED;
		}
		String uuid = resolveKnownPeerUuid(node);
		boolean awaitingSync = isManualSyncActive() && isPeerAwaitingSyncReply(node, uuid, true);
		if (awaitingSync || isPeerAwaitingAcknowledgement(node)) {
			return SessionMemberState.AWAITING_ACK;
		}
		return SessionMemberState.JOINED_ACTIVE;
	}

	private String compactTxKey(int lane, long seq) {
		return lane + ":" + seq;
	}

	private Set<String> currentTrackedPeerNodes(long now) {
		Set<String> peers = new HashSet<>();
		for (String node : knownSessionPeerNodes(now)) {
			if (node == null || node.isBlank() || isLikelyLocalNode(node)) {
				continue;
			}
			if (!isPeerActiveNow(node, now) || isPeerMarkedOffline(node, now)) {
				continue;
			}
			peers.add(node);
		}
		return peers;
	}

	private void rememberTrackedRemoteIdsForPayload(String payload, Collection<String> remoteIds) {
		if (payload == null || payload.isBlank() || remoteIds == null || remoteIds.isEmpty()) {
			return;
		}
		CompactParsedFrame frame = tryParseCompactFrame(payload, 0, true);
		if (frame == null || frame.seq <= 0L || !isKnownLane(frame.lane)) {
			return;
		}
		Set<String> ids = trackedRemoteIdsByCompactKey.computeIfAbsent(compactTxKey(frame.lane, frame.seq), k -> new HashSet<>());
		for (String remoteId : remoteIds) {
			if (remoteId != null && !remoteId.isBlank()) {
				ids.add(remoteId);
			}
		}
	}

	private void rearmPendingFramesForPeer(String peerNode) {
		if (peerNode == null || peerNode.isBlank() || isLikelyLocalNode(peerNode)) {
			return;
		}
		Set<String> aliases = peerIdentityAliases(peerNode);
		final Set<String> aliasSet = aliases.isEmpty() ? Set.of(peerNode) : aliases;
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			for (CompactTxFrameState state : laneMap.values()) {
				if (state == null) {
					continue;
				}
				boolean alreadyExpected = state.expectedPeerNodes.stream().anyMatch(expectedPeer ->
					aliasSet.stream().anyMatch(alias -> peerIdentityMatches(expectedPeer, alias)));
				if (!alreadyExpected) {
					continue;
				}
				state.expectedPeerNodes.addAll(aliasSet);
				boolean acked = state.ackPeerNodes.stream().anyMatch(ackedPeer ->
					aliasSet.stream().anyMatch(alias -> peerIdentityMatches(ackedPeer, alias)));
				if (!acked) {
					state.lastSentAtMs = 0L;
				}
			}
		}
	}

	private void markPeerAckProblem(Collection<String> peerNodes, long now) {
		if (peerNodes == null || peerNodes.isEmpty()) {
			return;
		}
		long until = now + PEER_ACK_PROBLEM_MS;
		for (String peerNode : peerNodes) {
			if (peerNode != null && !peerNode.isBlank() && !isLikelyLocalNode(peerNode)) {
				for (String alias : peerIdentityAliases(peerNode)) {
					if (alias != null && !alias.isBlank() && !isLikelyLocalNode(alias)) {
						peerAckProblemUntilMs.put(alias, until);
						peerAckProblemSinceMs.put(alias, now);
					}
				}
			}
		}
	}

	private void clearPeerAckProblem(String peerNode) {
		if (peerNode == null || peerNode.isBlank()) {
			return;
		}
		for (String alias : peerIdentityAliases(peerNode)) {
			peerAckProblemUntilMs.remove(alias);
			peerAckProblemSinceMs.remove(alias);
		}
	}

	private int countMissingAckPeersForRemoteId(String remoteId) {
		if (remoteId == null || remoteId.isBlank()) {
			return 0;
		}
		Set<String> missingPeers = new HashSet<>();
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			for (CompactTxFrameState state : laneMap.values()) {
				if (state == null || !state.remoteIds.contains(remoteId)) {
					continue;
				}
				for (String expectedPeer : state.expectedPeerNodes) {
					if (expectedPeer == null || expectedPeer.isBlank()) {
						continue;
					}
					boolean acked = state.ackPeerNodes.stream().anyMatch(ackedPeer -> peerIdentityMatches(ackedPeer, expectedPeer));
					if (!acked) {
						missingPeers.add(canonicalPeerKey(expectedPeer));
					}
				}
			}
		}
		return missingPeers.size();
	}

	private List<String> activePeerNames(long now) {
		List<String> names = new ArrayList<>();
		for (String node : activePeers(now)) {
			if (node == null || node.isBlank() || isLikelyLocalNode(node)) {
				continue;
			}
			String name = resolveKnownPeerName(node);
			if (name == null || name.isBlank()) {
				name = resolveKnownPeerDisplayHint(node);
			}
			if (name == null || name.isBlank()) {
				name = displayNode(node);
			}
			if (name != null && !name.isBlank()) {
				names.add(name);
			}
		}
		names.sort(String.CASE_INSENSITIVE_ORDER);
		return names;
	}

	private String summarizeNames(List<String> names, int maxNames) {
		if (names == null || names.isEmpty()) {
			return "";
		}
		int limit = Math.max(1, maxNames);
		List<String> shown = names.size() <= limit ? names : names.subList(0, limit);
		String summary = String.join(", ", shown);
		int extra = Math.max(0, names.size() - shown.size());
		if (extra > 0) {
			summary += " +" + extra + " more";
		}
		return summary;
	}

	private boolean isSingleplayerContext(Minecraft mc) {
		return mc != null && mc.getSingleplayerServer() != null && mc.getCurrentServer() == null;
	}

	private String normalizeSessionServerAddress(String raw) {
		if (raw == null) {
			return "";
		}
		String normalized = raw.trim().toLowerCase(Locale.ROOT);
		if (normalized.isBlank()) {
			return "";
		}
		if (normalized.startsWith("https://")) {
			normalized = normalized.substring(8);
		} else if (normalized.startsWith("http://")) {
			normalized = normalized.substring(7);
		}
		int slash = normalized.indexOf('/');
		if (slash >= 0) {
			normalized = normalized.substring(0, slash);
		}
		while (normalized.endsWith(".")) {
			normalized = normalized.substring(0, normalized.length() - 1);
		}
		int portSep = normalized.lastIndexOf(':');
		if (portSep > 0 && normalized.indexOf(':') == portSep) {
			String portPart = normalized.substring(portSep + 1);
			if (!portPart.isBlank() && portPart.chars().allMatch(Character::isDigit)) {
				normalized = normalized.substring(0, portSep);
			}
		}
		if (normalized.equals("hoplite.gg") || normalized.endsWith(".hoplite.gg")) {
			return "hoplite.gg";
		}
		return normalized;
	}

	private String resolveSessionServerKey(Minecraft mc) {
		if (mc == null) {
			return "";
		}
		if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null) {
			return "mp:" + normalizeSessionServerAddress(mc.getCurrentServer().ip);
		}
		if (isSingleplayerContext(mc)) {
			String name = "";
			try {
				if (mc.getSingleplayerServer() != null && mc.getSingleplayerServer().getWorldData() != null) {
					name = mc.getSingleplayerServer().getWorldData().getLevelName();
				}
			} catch (Exception ignored) {
			}
			return "sp:" + (name == null ? "" : name.trim().toLowerCase(Locale.ROOT));
		}
		return "";
	}

	private String resolveSessionServerLabel(Minecraft mc) {
		if (mc == null) {
			return "";
		}
		if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null) {
			return mc.getCurrentServer().ip.trim();
		}
		if (isSingleplayerContext(mc)) {
			try {
				if (mc.getSingleplayerServer() != null && mc.getSingleplayerServer().getWorldData() != null) {
					String name = mc.getSingleplayerServer().getWorldData().getLevelName();
					if (name != null && !name.isBlank()) {
						return name;
					}
				}
			} catch (Exception ignored) {
			}
			return "singleplayer";
		}
		return "";
	}

	private boolean shouldStopSessionForNewContext(Minecraft mc) {
		if (!hasActiveSession()) {
			return false;
		}
		String currentKey = resolveSessionServerKey(mc);
		if (currentKey == null || currentKey.isBlank()) {
			return false;
		}
		if (isSingleplayerContext(mc)) {
			return true;
		}
		return activeSessionServerKey != null
			&& !activeSessionServerKey.isBlank()
			&& !activeSessionServerKey.equals(currentKey);
	}

	private String summarizeActivePeerNames(long now, int maxNames) {
		return summarizeNames(activePeerNames(now), maxNames);
	}

	private Integer resolveActorCodeForPeer(String node, String uuid) {
		String normalizedUuid = normalizeUuidString(uuid);
		if (normalizedUuid != null && !normalizedUuid.isBlank()) {
			Integer actorCode = compactActorCodeByUuid.get(normalizedUuid);
			if (actorCode != null && actorCode > 0) {
				return actorCode;
			}
		}
		if (node == null || node.isBlank()) {
			return null;
		}
		for (Map.Entry<Integer, SenderIdentity> entry : compactActorByCode.entrySet()) {
			SenderIdentity sender = entry.getValue();
			if (sender != null && node.equals(sender.nodeId)) {
				return entry.getKey();
			}
		}
		return null;
	}

	private boolean isPeerAwaitingSyncReply(String node, String uuid, boolean active) {
		if (!active || activeCompactSyncRequestId <= 0L || activeCompactSyncRequestId != lastManualSyncRequestId) {
			return false;
		}
		Integer actorCode = resolveActorCodeForPeer(node, uuid);
		if (actorCode != null && actorCode > 0) {
			return !activeCompactSyncResponderActorCodes.contains(actorCode);
		}
		return true;
	}

	private List<String> waitingSyncPeerNames(long now) {
		if (activeCompactSyncRequestId <= 0L || activeCompactSyncRequestId != lastManualSyncRequestId || activeCompactSyncExpectedPeerCount <= 0) {
			return List.of();
		}
		List<String> names = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (String node : knownSessionPeerNodes(now)) {
			if (node == null || node.isBlank() || isLikelyLocalNode(node)) {
				continue;
			}
			String uuid = resolveKnownPeerUuid(node);
			if (!isPeerAwaitingSyncReply(node, uuid, true)) {
				continue;
			}
			String name = resolveKnownPeerName(node);
			if (name == null || name.isBlank()) {
				name = resolveKnownPeerDisplayHint(node);
			}
			if (name == null || name.isBlank()) {
				name = displayNode(node);
			}
			if (name != null && !name.isBlank() && seen.add(name.toLowerCase(Locale.ROOT))) {
				names.add(name);
			}
		}
		names.sort(String.CASE_INSENSITIVE_ORDER);
		return names;
	}

	private boolean isManualSyncStalled(long now) {
		return activeCompactSyncRequestId > 0L
			&& activeCompactSyncRequestId == lastManualSyncRequestId
			&& activeCompactSyncExpectedPeerCount > 0
			&& activeCompactSyncResponderActorCodes.isEmpty()
			&& activeCompactSyncRequestStartedAtMs > 0L
			&& now - activeCompactSyncRequestStartedAtMs >= Math.max(8_000L, 2L * requiredChatCooldownMs());
	}

	private boolean maybeProbeStalePeers(Minecraft mc, long now) {
		if (mc == null
			|| mc.player == null
			|| mc.level == null
			|| !hasActiveSession()
			|| !isPartyLinkSendEnabled()
			|| !isPartyLinkDimensionAllowed(mc)
			|| (!pendingSessionStartValidation
				&& !isManualSyncActive()
				&& totalVisibleControlQueueSize() <= 0
				&& totalVisibleInflightCount() <= 0
				&& !progressActive)) {
			return false;
		}
		for (String node : knownSessionPeerNodes(now)) {
			if (node == null || node.isBlank() || isLikelyLocalNode(node)) {
				continue;
			}
			long lastSeen = Math.max(0L, peerLastActivityAtMs(node));
			if (lastSeen <= 0L || now - lastSeen < PEER_ACTIVE_MS) {
				continue;
			}
			long lastProbe = peerProbeSentAtMs.getOrDefault(node, 0L);
			long lastReply = peerProbeReplyAtMs.getOrDefault(node, 0L);
			if (lastProbe > lastReply && now - lastProbe >= Math.max(PING_INTERVAL_MS * 2L, 12_000L)) {
				markPeerAckProblem(List.of(node), now);
				continue;
			}
			if (now - lastProbe < PING_INTERVAL_MS) {
				continue;
			}
			String payload = buildPayload(
				TYPE_PING,
				localNodeId,
				activeSessionId,
				Long.toString(now),
				encodeModeToken(sessionAutoMode),
				encodeSafeString(resolveLocalUuid(mc)),
				encodeSafeString(resolveLocalName(mc)),
				"1"
			);
			sendOrQueueControlPayload(mc, payload, false);
			peerProbeSentAtMs.put(node, now);
			lastPingAtMs = now;
			logEvent("Heartbeat probe queued for " + displayNode(node));
			return true;
		}
		return false;
	}

	private String describeRootCauseFriendly(String rootCause) {
		return switch (rootCause) {
			case "scheduler_stalled" -> "Send queue stalled";
			case "rejection_loop" -> "Server is blocking payloads";
			case "chat_not_available" -> "Party chat unavailable";
			case "payload_budget_overflow" -> "Payload exceeded chat budget";
			case "kick_risk_exceeded" -> "Fast mode downgraded for safety";
			case "missing_actor_dependency" -> "Waiting for sender identity";
			case "parse_failure" -> "Incoming payload parse failed";
			case "ack_gaps_not_healing" -> "Waiting on missing replies";
			default -> "";
		};
	}

	private boolean hasLocalAttentionRootCause(String rootCause) {
		return "scheduler_stalled".equals(rootCause)
			|| "rejection_loop".equals(rootCause)
			|| "chat_not_available".equals(rootCause)
			|| "payload_budget_overflow".equals(rootCause)
			|| "parse_failure".equals(rootCause);
	}

	private SessionStatus computeSessionStatus(long now) {
		if (!isPartyLinkEnabled()) {
			return new SessionStatus("Disabled", 0xFFB05A5A, "Enable Party Link to use shared waypoints.");
		}
		if (!hasActiveSession()) {
			return new SessionStatus("Idle", 0xFF8FA0B3, "Run /wparty start to begin a session.");
		}
		List<String> peers = activePeerNames(now);
		int knownPeerCount = 0;
		for (String node : knownSessionPeerNodes(now)) {
			if (node != null && !node.isBlank() && !isLikelyLocalNode(node) && computePeerSessionState(node, now) != SessionMemberState.LEFT_SESSION) {
				knownPeerCount++;
			}
		}
		String peerSummary = summarizeNames(peers, 3);
		String peerDetail = knownPeerCount <= 0
			? "No linked members yet."
			: ("Linked with " + peerSummary + ".");
		String rootCause = classifyDoctorRootCause(now);
		String rootCauseFriendly = describeRootCauseFriendly(rootCause);
		if (hasLocalAttentionRootCause(rootCause)) {
			String detail = rootCauseFriendly.isBlank() ? peerDetail : (rootCauseFriendly + ". " + peerDetail);
			return new SessionStatus("Needs attention", 0xFFCF7B4B, detail);
		}
		if (!isPartyLinkSendEnabled()) {
			return new SessionStatus("Read-only", 0xFFCC8B4A, peerDetail);
		}
		if (isManualSyncActive()) {
			String detail;
			if (activeCompactSyncExpectedPeerCount > 0) {
				int responders = activeCompactSyncResponderActorCodes.size();
				String waitingFor = summarizeNames(waitingSyncPeerNames(now), 4);
				if (responders <= 0) {
					detail = "Syncing. Waiting for " + activeCompactSyncExpectedPeerCount + " linked member"
						+ (activeCompactSyncExpectedPeerCount == 1 ? "" : "s")
						+ (waitingFor == null || waitingFor.isBlank() ? " to reply." : (": " + waitingFor + "."));
				} else {
					detail = "Syncing. " + responders + "/" + activeCompactSyncExpectedPeerCount + " replied"
						+ (waitingFor == null || waitingFor.isBlank() ? "." : ("; waiting on " + waitingFor + "."));
				}
			} else {
				detail = "Syncing. Waiting for linked members to reply.";
			}
			return new SessionStatus("Syncing", 0xFF6FB6FF, detail);
		}
		if (isActivelyRateLimited(now)) {
			String detail = "Rate-limited."
				+ (rootCauseFriendly.isBlank() ? "" : (" " + rootCauseFriendly + "."))
				+ (peerDetail.isBlank() ? "" : (" " + peerDetail));
			return new SessionStatus("Rate-limited", 0xFFE0B85C, detail.trim());
		}
		if (totalVisibleControlQueueSize() > 0) {
			return new SessionStatus("Sending", 0xFF7EDC98, peerDetail);
		}
		if (totalVisibleInflightCount() > 0) {
			return new SessionStatus("Awaiting reply", 0xFFF0D26A, peerDetail);
		}
		if (knownPeerCount <= 0) {
			if (hasRecentManualInvite(now)) {
				long remainingMs = Math.max(0L, PARTY_INVITE_BUTTON_COOLDOWN_MS - (now - lastManualInviteAtMs));
				int remainingSec = (int) Math.ceil(remainingMs / 1000.0);
				String detail = remainingSec > 0
					? ("Invitation sent. Waiting for party members to join (" + remainingSec + "s cooldown).")
					: "Invitation sent. Waiting for party members to join.";
				return new SessionStatus("Sent invitation", 0xFFBFC7D0, detail);
			}
			return new SessionStatus("Waiting for members", 0xFFBFC7D0, "Nobody else has joined yet. Use + to invite party members.");
		}
		return new SessionStatus("Connected", 0xFF7EDC98, peerDetail);
	}

	private boolean isActivelyRateLimited(long now) {
		boolean transportBusy = progressActive
			|| totalVisibleControlQueueSize() > 0
			|| totalVisibleInflightCount() > 0
			|| isManualSyncActive();
		if (!transportBusy) {
			return false;
		}
		if (now < nonRetryBackoffUntilMs || now < resendSuspendUntilMs) {
			return true;
		}
		return now < vipFastSafetyPenaltyUntilMs;
	}

	public boolean hasLocalTransportAttention() {
		return hasLocalAttentionRootCause(classifyDoctorRootCause(System.currentTimeMillis()));
	}

	public boolean hasVisibleDeliveryActivity() {
		long now = System.currentTimeMillis();
		return progressActive
			|| totalVisibleControlQueueSize() > 0
			|| totalVisibleInflightCount() > 0
			|| isManualSyncActive()
			|| isActivelyRateLimited(now);
	}

	public boolean isLocallyRateLimited() {
		return isActivelyRateLimited(System.currentTimeMillis());
	}

	private boolean hasActiveOutboundWaypointWork() {
		return totalPendingOutboundCount() > 0
			|| totalInflightCount() > 0
			|| pendingAcceptance
			|| progressActive
			|| controlProgressActive;
	}

	private void markRemoteIdsSending(Collection<String> remoteIds, long now) {
		if (remoteIds == null || remoteIds.isEmpty()) {
			return;
		}
		long holdUntil = now + WAYPOINT_SENDING_BADGE_MIN_MS;
		for (String remoteId : remoteIds) {
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			remoteAckProblemUntilMs.remove(remoteId);
			WaypointSendMarker marker = sendingRemoteIdsUntilMs.get(remoteId);
			if (marker == null) {
				sendingRemoteIdsUntilMs.put(remoteId, new WaypointSendMarker(false, holdUntil));
				continue;
			}
			marker.sent = false;
			marker.untilMs = Math.max(marker.untilMs, holdUntil);
		}
	}

	private void markQueuedLocalChanges(long now) {
		Map<String, LocalSyncState> currentStates = collectLocalSyncStates();
		Map<String, LocalSyncState> baselineStates = effectiveSentStateByRemoteId();
		Set<String> changedRemoteIds = new HashSet<>();
		for (Map.Entry<String, LocalSyncState> entry : currentStates.entrySet()) {
			if (entry == null || entry.getKey() == null || entry.getKey().isBlank()) {
				continue;
			}
			LocalSyncState previous = baselineStates.get(entry.getKey());
			if (previous == null || !java.util.Objects.equals(previous.digest, entry.getValue() != null ? entry.getValue().digest : null)) {
				changedRemoteIds.add(entry.getKey());
			}
		}
		if (!baselineStates.isEmpty()) {
			for (String remoteId : baselineStates.keySet()) {
				if (remoteId != null && !remoteId.isBlank() && !currentStates.containsKey(remoteId)) {
					changedRemoteIds.add(remoteId);
				}
			}
		}
		markRemoteIdsSending(changedRemoteIds, now);
	}

	private boolean isRemoteIdAwaitingPeerAck(String remoteId) {
		if (remoteId == null || remoteId.isBlank()) {
			return false;
		}
		long now = System.currentTimeMillis();
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			for (CompactTxFrameState state : laneMap.values()) {
				if (!isUserVisiblePeerAckFrame(state) || !state.remoteIds.contains(remoteId)) {
					continue;
				}
				for (String expectedPeer : state.expectedPeerNodes) {
					if (!shouldWaitForVisibleAckFromPeer(expectedPeer, now)) {
						continue;
					}
					boolean acked = state.ackPeerNodes.stream().anyMatch(ackedPeer -> peerIdentityMatches(ackedPeer, expectedPeer));
					if (!acked) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private boolean hasRemoteIdAckProblem(String remoteId, long now) {
		if (remoteId == null || remoteId.isBlank()) {
			return false;
		}
		long lingering = Math.max(0L, remoteAckProblemUntilMs.getOrDefault(remoteId, 0L));
		if (lingering > now) {
			return true;
		}
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			for (CompactTxFrameState state : laneMap.values()) {
				if (!isUserVisiblePeerAckFrame(state) || !state.remoteIds.contains(remoteId)) {
					continue;
				}
				for (String expectedPeer : state.expectedPeerNodes) {
					if (expectedPeer == null || expectedPeer.isBlank()) {
						continue;
					}
					boolean acked = state.ackPeerNodes.stream().anyMatch(ackedPeer -> peerIdentityMatches(ackedPeer, expectedPeer));
					if (!acked && isPeerMarkedOffline(expectedPeer, now)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private void refreshWaypointSendingMarkers(long now) {
		if (sendingRemoteIdsUntilMs.isEmpty()) {
			return;
		}
		sendingRemoteIdsUntilMs.entrySet().removeIf(entry -> {
			if (entry == null || entry.getKey() == null || entry.getKey().isBlank()) {
				return true;
			}
			WaypointSendMarker marker = entry.getValue();
			if (marker == null) {
				return true;
			}
			if (isRemoteIdAwaitingPeerAck(entry.getKey())) {
				marker.sent = false;
				marker.untilMs = Math.max(marker.untilMs, now + WAYPOINT_SENDING_BADGE_MIN_MS);
				return false;
			}
			if (!marker.sent) {
				marker.sent = true;
				marker.untilMs = now + WAYPOINT_SENT_BADGE_TOTAL_MS;
				return false;
			}
			return marker.untilMs <= now;
		});
	}

	private void clearWaypointSendingMarkers() {
		sendingRemoteIdsUntilMs.clear();
		remoteAckProblemUntilMs.clear();
	}

	private boolean hasPendingLocalWaypointChange(Waypoint waypoint, String remoteId) {
		if (waypoint == null || remoteId == null || remoteId.isBlank()) {
			return false;
		}
		if (!hasActiveSession() || !isPartyLinkEnabled() || !isPartyLinkSendEnabled()) {
			return false;
		}
		LocalSyncState current = captureStateForWaypoint(waypoint);
		if (current == null) {
			return false;
		}
		LocalSyncState previous = effectiveSentStateByRemoteId().get(remoteId);
		return previous == null || !java.util.Objects.equals(previous.digest, current.digest);
	}

	public WaypointSendVisual getWaypointSendVisual(Waypoint waypoint) {
		if (waypoint == null || waypoint.getType() == Waypoint.Type.FOLDER) {
			return null;
		}
		long now = System.currentTimeMillis();
		refreshWaypointSendingMarkers(now);
		String remoteId = toSyncRemoteId(waypoint.getId());
		if (remoteId == null || remoteId.isBlank()) {
			return null;
		}
		WaypointSendMarker marker = sendingRemoteIdsUntilMs.get(remoteId);
		if (hasPendingLocalWaypointChange(waypoint, remoteId)) {
			markRemoteIdsSending(java.util.List.of(remoteId), now);
			return new WaypointSendVisual("[Sending]", 0xFF8FCBFF, 1.0f);
		}
		if (hasRemoteIdAckProblem(remoteId, now) && currentTrackedPeerNodes(now).size() > 1) {
			return new WaypointSendVisual("[!]", 0xFFFF7A7A, 1.0f);
		}
		if (marker != null && marker.sent && marker.untilMs > now) {
			long remainingMs = Math.max(0L, marker.untilMs - now);
			float alpha = 1.0f;
			if (remainingMs < WAYPOINT_SENT_BADGE_FADE_MS) {
				alpha = Math.max(0.0f, remainingMs / (float) WAYPOINT_SENT_BADGE_FADE_MS);
			}
			if (alpha > 0.0f) {
				return new WaypointSendVisual("[Sent]", 0xFF9FE8B2, alpha);
			}
		}
		if (isRemoteIdAwaitingPeerAck(remoteId)) {
			markRemoteIdsSending(java.util.List.of(remoteId), now);
			return new WaypointSendVisual("[Sending]", 0xFF8FCBFF, 1.0f);
		}
		if (marker == null) {
			return null;
		}
		if (!marker.sent) {
			return new WaypointSendVisual("[Sending]", 0xFF8FCBFF, 1.0f);
		}
		long remainingMs = Math.max(0L, marker.untilMs - now);
		float alpha = 1.0f;
		if (remainingMs < WAYPOINT_SENT_BADGE_FADE_MS) {
			alpha = Math.max(0.0f, remainingMs / (float) WAYPOINT_SENT_BADGE_FADE_MS);
		}
		if (alpha <= 0.0f) {
			return null;
		}
		return new WaypointSendVisual("[Sent]", 0xFF9FE8B2, alpha);
	}

	public String getSessionStatusLabel() {
		return computeSessionStatus(System.currentTimeMillis()).label();
	}

	public int getSessionStatusColor() {
		return computeSessionStatus(System.currentTimeMillis()).color();
	}

	public String getSessionStatusDetail() {
		return computeSessionStatus(System.currentTimeMillis()).detail();
	}

	public String getSessionStatusCountdownTag() {
		long now = System.currentTimeMillis();
		if (!hasActiveSession()) {
			return "";
		}
		int visibleQueued = totalVisibleControlQueueSize();
		if (visibleQueued > 0) {
			long remainingMs = Math.max(0L, nextSendGateMs(now) - now);
			long remainingSec = (long) Math.ceil(remainingMs / 1000.0);
			return "[" + remainingSec + "s]";
		}
		return "";
	}

	private String formatProgressEta(long etaMs) {
		long etaSec = Math.max(0L, (Math.max(0L, etaMs) + 999L) / 1000L);
		if (etaSec >= 100L) {
			return "99+s";
		}
		return etaSec + "s";
	}

	private SessionMemberState resolveLocalMemberState(long now) {
		if (!hasActiveSession()) {
			return SessionMemberState.LEFT_SESSION;
		}
		if (hasVisibleDeliveryActivity() || isManualSyncStalled(now)) {
			return SessionMemberState.AWAITING_ACK;
		}
		return SessionMemberState.JOINED_ACTIVE;
	}

	private int sessionMemberStateSortRank(SessionMemberState state) {
		if (state == null) {
			return 99;
		}
		return switch (state) {
			case JOINED_ACTIVE -> 0;
			case AWAITING_ACK, PROBE_PENDING -> 1;
			case OFFLINE_CONFIRMED -> 2;
			case LEFT_SESSION -> 3;
		};
	}

	public boolean isManualSyncStalled() {
		return isManualSyncStalled(System.currentTimeMillis());
	}

	public int getActivePeerCount() {
		return activePeerNames(System.currentTimeMillis()).size();
	}

	public String getActivePeerSummary() {
		return summarizeActivePeerNames(System.currentTimeMillis(), 4);
	}

	public boolean shouldShowInviteButton() {
		if (!hasActiveSession() || !isPartyLinkSendEnabled()) {
			return false;
		}
		long now = System.currentTimeMillis();
		int peerCount = 0;
		for (String node : knownSessionPeerNodes(now)) {
			if (node != null && !node.isBlank() && !isLikelyLocalNode(node) && computePeerSessionState(node, now) != SessionMemberState.LEFT_SESSION) {
				peerCount++;
			}
		}
		return peerCount < 2;
	}

	public boolean isInviteButtonCoolingDown() {
		return getInviteCooldownRemainingMs() > 0L;
	}

	public long getInviteCooldownRemainingMs() {
		long now = System.currentTimeMillis();
		if (!hasRecentManualInvite(now)) {
			return 0L;
		}
		return Math.max(0L, PARTY_INVITE_BUTTON_COOLDOWN_MS - (now - lastManualInviteAtMs));
	}

	private boolean hasRecentManualInvite(long now) {
		return lastManualInviteAtMs > 0L && now - lastManualInviteAtMs < PARTY_INVITE_BUTTON_COOLDOWN_MS;
	}

	public List<SessionMemberBadge> getSessionMemberBadges(int maxMembers) {
		int limit = Math.max(0, maxMembers);
		if (limit <= 0 || !hasActiveSession()) {
			return List.of();
		}
		long now = System.currentTimeMillis();
		List<SessionMemberBadge> members = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		String localUuid = resolveLocalUuid(mc);
		String localName = resolveLocalName(mc);
		Set<String> seenPeerKeys = new HashSet<>();
		String normalizedLocalUuid = normalizeUuidString(localUuid);
		if (normalizedLocalUuid != null && !normalizedLocalUuid.isBlank()) {
			seenPeerKeys.add("uuid:" + normalizedLocalUuid);
		}
		if (localNodeId != null && !localNodeId.isBlank()) {
			seenPeerKeys.add("node:" + nodePrefix(localNodeId));
		}
		members.add(new SessionMemberBadge(
			localNodeId != null ? localNodeId : "",
			localUuid != null ? localUuid : "",
			(localName != null && !localName.isBlank()) ? localName : "You",
			true,
			resolveLocalMemberState(now),
			now
		));

		Set<String> remoteNodes = new HashSet<>(knownSessionPeerNodes(now));

		List<SessionMemberBadge> peers = new ArrayList<>();
		for (String node : remoteNodes) {
			if (node == null || node.isBlank() || isLikelyLocalNode(node)) {
				continue;
			}
			long lastSeen = peerLastActivityAtMs(node);
			SessionMemberState state = computePeerSessionState(node, now);
			if (state == SessionMemberState.LEFT_SESSION) {
				continue;
			}
			String uuid = resolveKnownPeerUuid(node);
			String name = resolveKnownPeerName(node);
			if (name == null || name.isBlank()) {
				name = resolveKnownPeerDisplayHint(node);
			}
			if (name == null || name.isBlank()) {
				name = displayNode(node);
			}
			String normalizedUuid = normalizeUuidString(uuid);
			String dedupeKey = (normalizedUuid != null && !normalizedUuid.isBlank())
				? ("uuid:" + normalizedUuid)
				: ("node:" + nodePrefix(node));
			if (!seenPeerKeys.add(dedupeKey)) {
				continue;
			}
			peers.add(new SessionMemberBadge(node, uuid, name, false, state, lastSeen));
		}
		peers.sort((left, right) -> {
			int leftRank = sessionMemberStateSortRank(left.state());
			int rightRank = sessionMemberStateSortRank(right.state());
			if (leftRank != rightRank) {
				return Integer.compare(leftRank, rightRank);
			}
			int lastSeenCompare = Long.compare(right.lastSeenAtMs(), left.lastSeenAtMs());
			if (lastSeenCompare != 0) {
				return lastSeenCompare;
			}
			String leftName = left.name() != null ? left.name() : "";
			String rightName = right.name() != null ? right.name() : "";
			return String.CASE_INSENSITIVE_ORDER.compare(leftName, rightName);
		});
		for (SessionMemberBadge badge : peers) {
			if (members.size() >= limit) {
				break;
			}
			members.add(badge);
		}
		return members;
	}

	private void removePeerState(String node) {
		if (node == null || node.isBlank()) {
			return;
		}
		String canonical = canonicalPeerKey(node);
		String normalizedUuid = normalizeUuidString(resolveKnownPeerUuid(node));
		unregisterSessionPeer(node);
		acknowledgedStateByPeerCanonical.remove(canonical);
		recentWelcomeSyncByPeer.remove(canonical);
		pendingWelcomeSyncReasonByPeer.remove(canonical);
		String prefix = nodePrefix(node);
		peerLastSeenMs.remove(node);
		peerProbeSentAtMs.remove(node);
		peerProbeReplyAtMs.remove(node);
		peerAckProblemUntilMs.remove(node);
		peerAckProblemSinceMs.remove(node);
		peerNamesByNode.remove(node);
		peerDisplayHintsByNode.remove(node);
		peerUuidsByNode.remove(node);
		peerProfileByNode.remove(node);
		List<Integer> removeActors = new ArrayList<>();
		for (Map.Entry<Integer, SenderIdentity> entry : compactActorByCode.entrySet()) {
			SenderIdentity sender = entry.getValue();
			if (sender != null && node.equals(sender.nodeId)) {
				removeActors.add(entry.getKey());
			}
		}
		for (Integer actor : removeActors) {
			SenderIdentity sender = compactActorByCode.remove(actor);
			if (sender != null && sender.uuid != null && !sender.uuid.isBlank()) {
				String senderUuid = normalizeUuidString(sender.uuid);
				Integer mappedActor = compactActorCodeByUuid.get(senderUuid);
				if (mappedActor != null && mappedActor.equals(actor)) {
					compactActorCodeByUuid.remove(senderUuid);
				}
			}
			if (actor != null) {
				activeCompactSyncResponderActorCodes.remove(actor);
				sessionJoinAnnouncedActors.remove(actor);
			}
		}
		if (!prefix.isBlank() && !hasPeerAliasForCanonical(canonical, node)) {
			peerNamesByNodePrefix.remove(prefix);
			peerDisplayHintsByNodePrefix.remove(prefix);
			peerUuidsByNodePrefix.remove(prefix);
		}
		if (normalizedUuid != null && !normalizedUuid.isBlank()) {
			boolean keepUuidActor = compactActorByCode.values().stream().anyMatch(sender ->
				sender != null
					&& sender.uuid != null
					&& normalizedUuid.equals(normalizeUuidString(sender.uuid)));
			if (!keepUuidActor) {
				Integer mappedActor = compactActorCodeByUuid.get(normalizedUuid);
				if (mappedActor != null && removeActors.contains(mappedActor)) {
					compactActorCodeByUuid.remove(normalizedUuid);
				}
			}
		}
		sessionJoinAnnouncedNodes.remove(node);
	}

	private void expireOldState(long now) {
		pruneDeletedRemoteTombstones(now);
		List<String> dead = new ArrayList<>();
		for (Map.Entry<String, Long> e : peerLastSeenMs.entrySet()) {
			if (e.getValue() == null || now - e.getValue() > PEER_MEMBER_RETENTION_MS) {
				dead.add(e.getKey());
			}
		}
		for (String key : dead) {
			peerLastSeenMs.remove(key);
			peerProbeSentAtMs.remove(key);
			peerProbeReplyAtMs.remove(key);
			peerAckProblemUntilMs.remove(key);
			peerAckProblemSinceMs.remove(key);
		}
		peerAckProblemUntilMs.entrySet().removeIf(entry -> entry == null || entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null || entry.getValue() <= now);
		peerAckProblemSinceMs.entrySet().removeIf(entry -> entry == null || entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null);
		remoteAckProblemUntilMs.entrySet().removeIf(entry -> entry == null || entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null || entry.getValue() <= now);
		sessionPeerNodeByCanonical.entrySet().removeIf(entry -> {
			if (entry == null) {
				return true;
			}
			String node = entry.getValue();
			return node == null || node.isBlank() || !isPeerRetainedNow(node, now);
		});
		List<String> staleSync = new ArrayList<>();
		for (Map.Entry<String, IncomingSyncAssembly> e : incomingSyncByKey.entrySet()) {
			if (now - e.getValue().firstSeenMs > INCOMING_SYNC_EXPIRE_MS) {
				staleSync.add(e.getKey());
			}
		}
		for (String key : staleSync) {
			incomingSyncByKey.remove(key);
		}
		List<String> staleCompactSync = new ArrayList<>();
		for (Map.Entry<String, IncomingSyncAssembly> e : incomingCompactSyncByKey.entrySet()) {
			if (now - e.getValue().firstSeenMs > INCOMING_SYNC_EXPIRE_MS) {
				staleCompactSync.add(e.getKey());
			}
		}
		for (String key : staleCompactSync) {
			incomingCompactSyncByKey.remove(key);
		}
		List<String> staleCompactResponses = new ArrayList<>();
		for (Map.Entry<String, PendingCompactSyncResponse> e : pendingCompactSyncResponses.entrySet()) {
			PendingCompactSyncResponse state = e.getValue();
			if (state == null || now - state.firstSeenMs > 15_000L) {
				staleCompactResponses.add(e.getKey());
			}
		}
		for (String key : staleCompactResponses) {
			pendingCompactSyncResponses.remove(key);
		}
		List<String> staleProfiles = new ArrayList<>();
		for (Map.Entry<String, IncomingProfileAssembly> e : incomingProfileByKey.entrySet()) {
			if (now - e.getValue().firstSeenMs > INCOMING_PROFILE_EXPIRE_MS) {
				staleProfiles.add(e.getKey());
			}
		}
		for (String key : staleProfiles) {
			incomingProfileByKey.remove(key);
		}
		List<String> staleClear = new ArrayList<>();
		for (Map.Entry<String, IncomingClearRequest> e : incomingClearById.entrySet()) {
			if (now - e.getValue().atMs > CLEAR_TIMEOUT_MS) {
				staleClear.add(e.getKey());
			}
		}
		for (String key : staleClear) {
			incomingClearById.remove(key);
		}
	}

	private boolean sendPartyCommand(Minecraft mc, String payload) {
		if (mc == null || mc.player == null || mc.player.connection == null || payload == null || payload.isBlank()) {
			lastSendFailureReason = "invalid";
			return false;
		}
		long now = System.currentTimeMillis();
		String wirePayload = payload;
		boolean compact = isCompactWirePayload(payload);
		WwConfig.PartyLinkCooldownMode mode = currentCooldownMode();
		boolean strictBlockedMode = compact && isStrictWireMode(now);
		if ((mode == WwConfig.PartyLinkCooldownMode.NON && compact) || strictBlockedMode) {
			// NON mode: always perturb payload text to avoid server-side "similar message" blocking.
			// Strict mode: server content filter false-positives were detected; wrap compact frames so retries are dissimilar.
			duplicatePayloadNonce = (duplicatePayloadNonce + 1) & 0x7FF;
			String base = withCompactRepeatSuffix(payload, duplicatePayloadNonce);
			if (mode == WwConfig.PartyLinkCooldownMode.NON && compact) {
				wirePayload = wrapCompactPayloadForNonMode(base, now);
			} else if (strictBlockedMode) {
				// Strict mode should not strand frames in an oversize send loop. If the NON wrapper would
				// push this payload over the command limit, fall back to the minimal repeat suffix only.
				String wrapped = wrapCompactPayloadForNonMode(base, now);
				String probe = wrapCompactPayloadForWireTransport(wrapped);
				if (("pc " + probe).length() <= MAX_PC_COMMAND_CHARS) {
					wirePayload = wrapped;
				} else {
					wirePayload = base;
				}
			} else {
				wirePayload = base;
			}
			lastPayloadBase = payload;
			lastPayloadBaseAtMs = now;
		} else {
			// Other modes: only perturb exact near-term duplicates.
			if (payload.equals(lastPayloadBase) && now - lastPayloadBaseAtMs <= 12_000L) {
				duplicatePayloadNonce = (duplicatePayloadNonce + 1) & 0x7FF;
				if (compact) {
					wirePayload = withCompactRepeatSuffix(payload, duplicatePayloadNonce);
				} else {
					wirePayload = payload + "|N" + toBase36(duplicatePayloadNonce);
				}
			} else {
				lastPayloadBase = payload;
				lastPayloadBaseAtMs = now;
				duplicatePayloadNonce = 0;
			}
		}
		// Wrap compact frames into transport-safe encoding.
		if (compact) {
			wirePayload = wrapCompactPayloadForWireTransportAdaptive(wirePayload, now, strictBlockedMode);
		} else if (isLegacyWirePayload(payload)) {
			wirePayload = wrapLegacyPayloadForWireTransport(payload);
		}
		String outbound = "pc " + wirePayload;
		if (outbound.length() > MAX_PC_COMMAND_CHARS) {
			lastSendFailureReason = "payload_too_long";
			recordSkip("payload_too_long");
			logEvent("drop payload_too_long len=" + outbound.length() + " type=" + payloadType(payload));
			return false;
		}
		int lane = laneForPayload(payload, false);
		if (!isPartyLinkSendEnabled() || !canSendNow(now) || !canSendLaneNow(lane, now)) {
			if (!isPartyLinkSendEnabled()) {
				lastSendFailureReason = "send_disabled";
				recordSkip("send_disabled");
			} else if (!canSendNow(now)) {
				lastSendFailureReason = isVipFastBurstGuardActive(now) ? "vip_fast_guard" : "chat_cooldown";
				recordSkip(isVipFastBurstGuardActive(now) ? "vip_fast_guard" : "chat_cooldown");
			} else {
				lastSendFailureReason = "lane_cooldown";
				recordSkip("lane_cooldown");
			}
			return false;
		}
		if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.VIP_FAST && !vipFastDisabledForSession && exceedsVipFastWindow(outbound.length(), now)) {
			lastSendFailureReason = "vip_fast_window";
			disableVipFastForSession(now, "window_limit");
			return false;
		}
		CompactParsedFrame trackedFrame = compact ? tryParseCompactFrame(payload, 0, true) : null;
		lastSendAttemptAtMs = now;
		String payloadType = payloadType(payload);
		if (shouldTrackPendingAcceptance(trackedFrame, compact, payloadType)) {
			pendingAcceptance = true;
			pendingAcceptanceUntilMs = now + Math.max(1_500L, requiredChatCooldownMs());
			pendingAcceptanceLane = (trackedFrame != null && trackedFrame.seq > 0L && isKnownLane(trackedFrame.lane))
				? trackedFrame.lane
				: -1;
			pendingAcceptanceSeq = trackedFrame != null ? trackedFrame.seq : -1L;
		} else if (pendingAcceptanceLane < 0) {
			pendingAcceptance = false;
			pendingAcceptanceUntilMs = 0L;
			pendingAcceptanceLane = -1;
			pendingAcceptanceSeq = -1L;
		}
		lastTxAtMs = now;
		lastAnyChatSentAtMs = now;
		lastTxPayloadPreview = previewPayload(wirePayload);
		String type = payloadType;
		if (TYPE_PING.equals(type)) {
			txPingCount++;
		} else if (TYPE_SYNC.equals(type) || TYPE_SYNC_DELTA.equals(type) || TYPE_OPS.equals(type)) {
			txChunkCount++;
		} else if (compact) {
			txChunkCount++;
		}
		mc.player.connection.sendCommand(outbound);
		lastSendFailureReason = "";
		writeSessionLogLine("TX_RAW " + outbound + "\n");
		addDoctorEvent("TX_ATTEMPT", laneForPayload(payload, false), -1L, localActorCode, type, "", "");
		markCompactSentIfTracked(payload, now);
		noteLaneSend(lane, type, now);
		recordVipFastWindowSend(outbound.length(), now);
		recordVipFastSend(now);
		if (mode == WwConfig.PartyLinkCooldownMode.NON) {
			nonCooldownJitterMs = nextNonCooldownJitterMs(now);
		}
		// NON/CUSTOM must always consume the full chat slot after every /pc send.
		// Compact ACT/ACK/control frames are still real chat messages, and letting them rely on
		// ACK-driven pacing can stack two sends inside the server's strict 3s wall.
		if (trackedFrame == null
			|| mode == WwConfig.PartyLinkCooldownMode.NON
			|| mode == WwConfig.PartyLinkCooldownMode.CUSTOM) {
			nextSendAtMs = Math.max(nextSendAtMs, now + requiredChatCooldownMs());
		}
		return true;
	}

	private void recordVipFastWindowSend(int chars, long now) {
		if (chars <= 0) {
			return;
		}
		vipFastWindowSendAtMs.addLast(now);
		vipFastWindowChars.addLast(chars);
		pruneVipFastWindow(now);
	}

	private void pruneVipFastWindow(long now) {
		while (!vipFastWindowSendAtMs.isEmpty() && now - vipFastWindowSendAtMs.peekFirst() > 10_000L) {
			vipFastWindowSendAtMs.removeFirst();
			if (!vipFastWindowChars.isEmpty()) {
				vipFastWindowChars.removeFirst();
			}
		}
	}

	private boolean exceedsVipFastWindow(int nextChars, long now) {
		pruneVipFastWindow(now);
		int msgCount = vipFastWindowSendAtMs.size() + 1;
		int charCount = nextChars;
		for (Integer n : vipFastWindowChars) {
			if (n != null) {
				charCount += n;
			}
		}
		return msgCount > VIP_FAST_WINDOW_MAX_MSGS || charCount > VIP_FAST_WINDOW_MAX_CHARS;
	}

	private void disableVipFastForSession(long now, String reason) {
		if (vipFastDisabledForSession) {
			return;
		}
		vipFastDisabledForSession = true;
		vipFastDisabledAtMs = now;
		vipFastSafetyPenaltyUntilMs = Math.max(vipFastSafetyPenaltyUntilMs, now + VIP_FAST_SAFETY_PENALTY_MS);
		nextSendAtMs = Math.max(nextSendAtMs, now + CHAT_COOLDOWN_VIP_MS);
		logEvent("VIP_FAST disabled for session reason=" + reason);
		Minecraft mc = Minecraft.getInstance();
		if (payloadProgressEnabled() && mc != null && mc.player != null) {
			displayClientMessage(
				Component.literal("[Party Link] ").withStyle(style -> style.withColor(PARTY_LINK_CHAT_COLOR))
					.append(Component.literal("VIP fast disabled (spam risk)").withStyle(ChatFormatting.GOLD))
			);
		}
	}

	private int maxPayloadCharsForCurrentMode() {
		// sendCommand uses "pc " prefix; payload budget is command budget minus that prefix.
		return Math.max(1, MAX_PC_COMMAND_CHARS - 3);
	}

	private long nextNonCooldownJitterMs(long now) {
		long span = CHAT_COOLDOWN_NON_JITTER_MAX_MS - CHAT_COOLDOWN_NON_JITTER_MIN_MS;
		if (span <= 0L) {
			return CHAT_COOLDOWN_NON_JITTER_MIN_MS;
		}
		long seed = now ^ (long) localActorCode * 131L ^ (long) duplicatePayloadNonce * 17L ^ nonWireSaltCounter;
		long offset = Math.floorMod(seed, span + 1L);
		return CHAT_COOLDOWN_NON_JITTER_MIN_MS + offset;
	}

	private int maxPayloadCharsForWireCommand() {
		int budget = maxPayloadCharsForCurrentMode();
		WwConfig.PartyLinkCooldownMode mode = currentCooldownMode();
		boolean nonMode = mode == WwConfig.PartyLinkCooldownMode.NON || mode == WwConfig.PartyLinkCooldownMode.CUSTOM;
		boolean duplicateSuffixWorstCase = !nonMode;
		int lo = 8;
		int hi = Math.max(8, budget);
		while (lo < hi) {
			int mid = (lo + hi + 1) >>> 1;
			int estimated = estimateCompactWirePayloadLength(mid, nonMode, duplicateSuffixWorstCase);
			if (estimated <= budget) {
				lo = mid;
			} else {
				hi = mid - 1;
			}
		}
		return Math.max(8, lo);
	}

	private int estimateCompactWirePayloadLength(int compactPayloadChars, boolean nonMode, boolean duplicateSuffixWorstCase) {
		int innerLen = Math.max(0, compactPayloadChars);
		if (nonMode) {
			innerLen += 2; // repeat suffix (~x)
			innerLen += 2 + 1 + NON_WIRE_SALT_MAX_LEN; // WN + saltLen + salt
		} else if (duplicateSuffixWorstCase) {
			innerLen += 2; // occasional duplicate suffix in VIP profiles
		}
		// Wire wrapper: leading 'W' + unicode-chunk prefix + unicode encoded payload.
		return 1 + (1 + estimateUnicodeWireLength(innerLen));
	}

	private String wrapCompactPayloadForWireTransport(String compactPayload) {
		return wrapCompactPayloadForWireTransport(compactPayload, WIRE_CHUNK_PREFIX_SAFE, 0L);
	}

	private String wrapCompactPayloadForWireTransport(String compactPayload, String modePrefix, long seed) {
		if (compactPayload == null || compactPayload.isBlank()) {
			return compactPayload;
		}
		if (isWireWrappedCompactPayload(compactPayload)) {
			return compactPayload;
		}
		return COMPACT_PREFIX + encodeWireChunk(compactPayload, true, modePrefix, seed);
	}

	private boolean isLegacyWirePayload(String payload) {
		return payload != null && !payload.isBlank() && payload.startsWith(PROTOCOL_PREFIX + "|");
	}

	private String wrapLegacyPayloadForWireTransport(String payload) {
		if (payload == null || payload.isBlank()) {
			return payload;
		}
		if (isWireWrappedCompactPayload(payload)) {
			return payload;
		}
		return COMPACT_PREFIX + encodeWireChunk(payload, true, WIRE_CHUNK_PREFIX_SAFE, 0L);
	}

	private String wrapCompactPayloadForWireTransportAdaptive(String compactPayload, long now, boolean strictBlockedMode) {
		if (compactPayload == null || compactPayload.isBlank()) {
			return compactPayload;
		}
		String defaultWrapped = wrapCompactPayloadForWireTransport(compactPayload);
		if (!strictBlockedMode || !"server_block".equals(lastRejectReason) || nonConsecutiveRejects <= 0) {
			return defaultWrapped;
		}
		String hexWrapped = wrapCompactPayloadForWireTransport(compactPayload, WIRE_CHUNK_PREFIX_HEX, now);
		if (hexWrapped != null
			&& !hexWrapped.isBlank()
			&& ("pc " + hexWrapped).length() <= MAX_PC_COMMAND_CHARS) {
			return hexWrapped;
		}
		return defaultWrapped;
	}

	private boolean isWireWrappedCompactPayload(String payload) {
		if (payload == null || payload.length() < 4 || Character.toUpperCase(payload.charAt(0)) != COMPACT_PREFIX) {
			return false;
		}
		if (!isWireChunkPrefix(payload.charAt(1))) {
			return false;
		}
		String decoded = decodeWireChunk(payload.substring(1));
		return normalizeIncomingCompactPayload(decoded) != null;
	}

	private String withCompactRepeatSuffix(String payload, int nonce) {
		if (payload == null || payload.isBlank()) {
			return payload;
		}
		char nonceChar = CHARVAR_ALPHABET[Math.floorMod(nonce, CHARVAR_ALPHABET.length)];
		String suffixed = payload + COMPACT_REPEAT_SUFFIX_PREFIX + nonceChar;
		if (("pc " + suffixed).length() <= MAX_PC_COMMAND_CHARS) {
			return suffixed;
		}
		String minimal = payload + nonceChar;
		if (("pc " + minimal).length() <= MAX_PC_COMMAND_CHARS) {
			return minimal;
		}
		return payload;
	}

	private String wrapCompactPayloadForNonMode(String payload, long now) {
		if (payload == null || payload.isBlank() || payload.charAt(0) != COMPACT_PREFIX) {
			return payload;
		}
		int saltLen = NON_WIRE_SALT_MIN_LEN + (int) Math.floorMod(++nonWireSaltCounter, (NON_WIRE_SALT_MAX_LEN - NON_WIRE_SALT_MIN_LEN + 1));
		String salt = buildNonWireSalt(saltLen, now);
		char[] perm = buildNonWirePermutation(salt);
		StringBuilder out = new StringBuilder(payload.length() + saltLen + 8);
		out.append(COMPACT_PREFIX).append(COMPACT_TYPE_NON_WRAPPED);
		appendCvUnsigned(out, saltLen);
		out.append(salt);
		for (int i = 0; i < payload.length(); i++) {
			char c = payload.charAt(i);
			int idx = charVarIndex(c);
			if (idx >= 0) {
				out.append(perm[idx]);
			} else {
				out.append(c);
			}
		}
		return out.toString();
	}

	private String buildNonWireSalt(int len, long now) {
		int saltLen = Math.max(NON_WIRE_SALT_MIN_LEN, Math.min(NON_WIRE_SALT_MAX_LEN, len));
		StringBuilder salt = new StringBuilder(saltLen);
		long seed = now
			^ (long) duplicatePayloadNonce * 31L
			^ (long) localActorCode * 131L
			^ compactSessionNumeric();
		java.util.Random rnd = new java.util.Random(seed);
		for (int i = 0; i < saltLen; i++) {
			salt.append(CHARVAR_ALPHABET[rnd.nextInt(CHARVAR_ALPHABET.length)]);
		}
		return salt.toString();
	}

	private static char[] buildNonWirePermutation(String salt) {
		char[] perm = Arrays.copyOf(CHARVAR_ALPHABET, CHARVAR_ALPHABET.length);
		long seed = 0x9E3779B97F4A7C15L;
		if (salt != null) {
			for (int i = 0; i < salt.length(); i++) {
				seed ^= (long) salt.charAt(i) + 0x9E3779B9L + (seed << 6) + (seed >>> 2);
			}
		}
		java.util.Random rnd = new java.util.Random(seed);
		for (int i = perm.length - 1; i > 0; i--) {
			int j = rnd.nextInt(i + 1);
			char tmp = perm[i];
			perm[i] = perm[j];
			perm[j] = tmp;
		}
		return perm;
	}

	private static int charVarIndex(char c) {
		return c < CHARVAR_LOOKUP.length ? CHARVAR_LOOKUP[c] : -1;
	}

	private String tryDecodeNonWrappedCompact(String raw) {
		if (raw == null || raw.length() < 5 || Character.toUpperCase(raw.charAt(0)) != COMPACT_PREFIX) {
			return raw;
		}
		char token = Character.toUpperCase(raw.charAt(1));
		if (token != COMPACT_TYPE_NON_WRAPPED) {
			return raw;
		}
		CharVarReader reader = new CharVarReader(raw, 2);
		int saltLen = (int) readCvUnsigned(reader, -1L);
		if (saltLen < NON_WIRE_SALT_MIN_LEN || saltLen > NON_WIRE_SALT_MAX_LEN || reader.remaining() < saltLen) {
			return null;
		}
		String salt = reader.readFixed(saltLen);
		String mapped = raw.substring(reader.position());
		if (mapped.isBlank()) {
			return null;
		}
		char[] perm = buildNonWirePermutation(salt);
		char[] inverse = new char[CHARVAR_ALPHABET.length];
		for (int i = 0; i < perm.length; i++) {
			int idx = charVarIndex(perm[i]);
			if (idx >= 0) {
				inverse[idx] = CHARVAR_ALPHABET[i];
			}
		}
		StringBuilder decoded = new StringBuilder(mapped.length());
		for (int i = 0; i < mapped.length(); i++) {
			char c = mapped.charAt(i);
			int idx = charVarIndex(c);
			if (idx >= 0) {
				char restored = inverse[idx];
				decoded.append(restored == 0 ? c : restored);
			} else {
				decoded.append(c);
			}
		}
		String payload = decoded.toString();
		return tryParseCompactFrame(payload, 0, true) != null ? payload : null;
	}

	private void sendOrQueueControlPayload(Minecraft mc, String payload) {
		sendOrQueueControlPayload(mc, payload, false);
	}

	private void sendOrQueueControlPayload(Minecraft mc, String payload, boolean highPriority) {
		if (payload == null || payload.isBlank()) {
			return;
		}
		boolean visiblePayload = isUserVisibleControlPayload(payload);
		if (mc != null
			&& shouldPreannounceActor(payload)
			&& System.currentTimeMillis() - lastProfileBroadcastAtMs > 30_000L) {
			queueProfileBroadcast(mc, "pre_mutation", true);
		}
		if (!payloadFitsChatBudget(payload)) {
			logEvent("Drop CTRL oversize type=" + payloadType(payload) + " len=" + payload.length());
			forceSnapshotFallbackOnce = true;
			long now = System.currentTimeMillis();
			localHashChangedAtMs = Math.max(localHashChangedAtMs, now - SYNC_DEBOUNCE_MS);
			lastSyncSentAtMs = Math.min(lastSyncSentAtMs, now - SYNC_MIN_INTERVAL_MS);
			return;
		}
		if (sendPartyCommand(mc, payload)) {
			if (visiblePayload) {
				showImmediateControlProgress(mc, payload);
			}
			return;
		}
		if ("payload_too_long".equals(lastSendFailureReason)) {
			logEvent("Drop CTRL payload_too_long type=" + payloadType(payload) + " len=" + payload.length() + " -> force compact catchup fallback");
			forceSnapshotFallbackOnce = true;
			long now = System.currentTimeMillis();
			localHashChangedAtMs = Math.max(localHashChangedAtMs, now - SYNC_DEBOUNCE_MS);
			lastSyncSentAtMs = Math.min(lastSyncSentAtMs, now - SYNC_MIN_INTERVAL_MS);
			return;
		}
		int lane = laneForPayload(payload, highPriority);
		pushControlPayload(payload, lane, highPriority);
		long now = System.currentTimeMillis();
		if (isKnownLane(lane) && lane <= COMPACT_LANE_REPAIR && outgoingIndex < outgoingChunks.size()) {
			preemptActiveSyncQueue(now);
		}
		if (visiblePayload) {
			controlProgressActive = true;
			controlProgressContext = resolveControlProgressContext(payload);
			controlProgressSentChunks = 0;
			controlProgressTotalChunks = Math.max(1, totalVisibleControlQueueSize());
			lastProgressHudAtMs = 0L;
			showControlProgress(mc, false);
		}
		String itemToken = extractPrimaryItemToken(payload);
		logEvent("ENQUEUE lane=" + laneLabel(lane)
			+ " op=" + payloadType(payload)
			+ " item=" + (itemToken == null || itemToken.isBlank() ? "-" : itemToken)
			+ " qP0=" + controlPayloadQueueP0.size()
			+ " qP1=" + controlPayloadQueueP1.size()
			+ " qP2=" + controlPayloadQueueP2.size()
			+ " inFlight=" + totalInflightCount()
			+ " nextSendAtMs=" + nextSendAtMs
			+ (highPriority ? " [hi]" : ""));
	}

	private boolean shouldPreannounceActor(String payload) {
		CompactParsedFrame frame = tryParseCompactFrame(payload, 0, false);
		if (frame == null) {
			return false;
		}
		return isUserVisibleCompactFrame(frame) && frame.seq > 0L;
	}

	private boolean isUserVisibleCompactFrame(CompactParsedFrame frame) {
		if (frame == null) {
			return false;
		}
		if (frame.typeToken == COMPACT_TYPE_ACTOR
			|| frame.typeToken == COMPACT_TYPE_ACTOR_REQ
			|| frame.typeToken == COMPACT_TYPE_ACK) {
			return false;
		}
		return frame.lane == COMPACT_LANE_FOREGROUND;
	}

	private boolean shouldTrackPendingAcceptance(CompactParsedFrame frame, boolean compact, String payloadType) {
		if (!compact) {
			return !TYPE_PING.equals(payloadType) && !TYPE_HELLO.equals(payloadType);
		}
		return isUserVisibleCompactFrame(frame);
	}

	private boolean payloadFitsChatBudget(String payload) {
		if (payload == null || payload.isBlank()) {
			return false;
		}
		int budget = maxPayloadCharsForCurrentMode();
		if (isCompactWirePayload(payload)) {
			WwConfig.PartyLinkCooldownMode mode = currentCooldownMode();
			boolean nonMode = mode == WwConfig.PartyLinkCooldownMode.NON || mode == WwConfig.PartyLinkCooldownMode.CUSTOM;
			boolean duplicateSuffixWorstCase = !nonMode;
			return estimateCompactWirePayloadLength(payload.length(), nonMode, duplicateSuffixWorstCase) <= budget;
		}
		if (isLegacyWirePayload(payload)) {
			// Transport encoding operates on UTF-8 bytes, not Java char count.
			// This prevents false positives where unicode-heavy payloads look short by chars but overflow on wire.
			int utf8Bytes = payload.getBytes(StandardCharsets.UTF_8).length;
			return (1 + estimateSafeWireLength(utf8Bytes, WIRE_SAFE_HEX_GROUP_BYTES)) <= budget;
		}
		return payload.length() <= budget;
	}

	private void showImmediateControlProgress(Minecraft mc, String payload) {
		if (!payloadProgressEnabled() || mc == null || mc.player == null || payload == null || payload.isBlank()) {
			return;
		}
		String ctx = resolveControlProgressContext(payload);
		if (shouldSuppressBackgroundFeedback(ctx, System.currentTimeMillis())) {
			return;
		}
		String text = "Sending " + (ctx != null && !ctx.isBlank() ? ctx.toLowerCase(Locale.ROOT) : "update") + " 1/1 (0s)";
		displayClientMessage(
			Component.literal("[Party Link] ").withStyle(style -> style.withColor(PARTY_LINK_CHAT_COLOR))
				.append(Component.literal(text).withStyle(ChatFormatting.GRAY))
		);
	}

	private boolean hasControlQueueWork() {
		return !controlPayloadQueueP0.isEmpty()
			|| !controlPayloadQueueP1.isEmpty()
			|| !controlPayloadQueueP2.isEmpty();
	}

	private boolean hasVisibleControlQueueWork() {
		return totalVisibleControlQueueSize() > 0;
	}

	private int totalControlQueueSize() {
		return controlPayloadQueueP0.size() + controlPayloadQueueP1.size() + controlPayloadQueueP2.size();
	}

	private boolean isUserVisibleControlPayload(String payload) {
		if (payload == null || payload.isBlank()) {
			return false;
		}
		CompactParsedFrame frame = tryParseCompactFrame(payload, 0, false);
		if (frame != null) {
			return isUserVisibleCompactFrame(frame);
		}
		String type = payloadType(payload);
		return !TYPE_PING.equals(type)
			&& !TYPE_HELLO.equals(type)
			&& !TYPE_PROFILE.equals(type)
			&& !TYPE_SYNC.equals(type)
			&& !TYPE_SYNC_DELTA.equals(type)
			&& !TYPE_SYNC_REQ.equals(type);
	}

	private int totalVisibleControlQueueSize() {
		int total = 0;
		for (String payload : controlPayloadQueueP0) {
			if (isUserVisibleControlPayload(payload)) {
				total++;
			}
		}
		for (String payload : controlPayloadQueueP1) {
			if (isUserVisibleControlPayload(payload)) {
				total++;
			}
		}
		for (String payload : controlPayloadQueueP2) {
			if (isUserVisibleControlPayload(payload)) {
				total++;
			}
		}
		return total;
	}

	private void clearControlQueues() {
		controlPayloadQueueP0.clear();
		controlPayloadQueueP1.clear();
		controlPayloadQueueP2.clear();
	}

	private String peekNextControlPayload() {
		if (!controlPayloadQueueP0.isEmpty()) {
			return controlPayloadQueueP0.peekFirst();
		}
		if (!controlPayloadQueueP1.isEmpty()) {
			return controlPayloadQueueP1.peekFirst();
		}
		return controlPayloadQueueP2.peekFirst();
	}

	private String pollNextControlPayload() {
		if (!controlPayloadQueueP0.isEmpty()) {
			return controlPayloadQueueP0.pollFirst();
		}
		if (!controlPayloadQueueP1.isEmpty()) {
			return controlPayloadQueueP1.pollFirst();
		}
		return controlPayloadQueueP2.pollFirst();
	}

	private void pushControlPayloadFront(String payload, int lane) {
		if (payload == null || payload.isBlank()) {
			return;
		}
		ArrayDeque<String> queue = queueForLane(lane);
		queue.addFirst(payload);
	}

	private void pushControlPayload(String payload, int lane, boolean highPriority) {
		if (payload == null || payload.isBlank()) {
			return;
		}
		ArrayDeque<String> queue = queueForLane(lane);
		// Preserve enqueue order within each lane; priority is handled by lane selection (P0 > P1 > P2).
		queue.addLast(payload);
	}

	private ArrayDeque<String> queueForLane(int lane) {
		if (lane == COMPACT_LANE_FOREGROUND) {
			return controlPayloadQueueP0;
		}
		if (lane == COMPACT_LANE_REPAIR) {
			return controlPayloadQueueP1;
		}
		return controlPayloadQueueP2;
	}

	private static boolean isKnownLane(int lane) {
		return lane == COMPACT_LANE_FOREGROUND
			|| lane == COMPACT_LANE_REPAIR
			|| lane == COMPACT_LANE_BACKGROUND;
	}

	private int laneForPayload(String payload, boolean highPriority) {
		if (highPriority) {
			return COMPACT_LANE_FOREGROUND;
		}
		CompactParsedFrame frame = tryParseCompactFrame(payload, 0, false);
		if (frame != null && isKnownLane(frame.lane)) {
			return frame.lane;
		}
		String type = payloadType(payload);
		if (TYPE_SYNC_REQ.equals(type) || TYPE_CLR_REQ.equals(type) || TYPE_CLR_ACK.equals(type) || TYPE_CLR_COMMIT.equals(type)) {
			return COMPACT_LANE_REPAIR;
		}
		if (TYPE_SYNC.equals(type) || TYPE_SYNC_DELTA.equals(type) || TYPE_OPS.equals(type)) {
			return COMPACT_LANE_BACKGROUND;
		}
		return COMPACT_LANE_REPAIR;
	}

	private static String laneLabel(int lane) {
		return switch (lane) {
			case COMPACT_LANE_FOREGROUND -> "P0";
			case COMPACT_LANE_REPAIR -> "P1";
			case COMPACT_LANE_BACKGROUND -> "P2";
			default -> "?";
		};
	}

	private void applyLocalClearCommit(long now) {
		clearPartyLinkDataNow();
		outgoingChunks.clear();
		clearControlQueues();
			compactPendingTxByLane.clear();
			trackedRemoteIdsByCompactKey.clear();
		pendingCompactAcks.clear();
		outgoingIndex = 0;
		outgoingFrameType = "";
		outgoingQueueStartedAtMs = 0L;
		pendingClear = null;
		progressActive = false;
		progressTotalChunks = 0;
		progressSentChunks = 0;
		clearControlProgress();
		lastProgressHudAtMs = 0L;
		rxProgressShownUntilMs = 0L;
		rxProgressDone = false;
		rxProgressSeenChunks = 0;
		rxProgressTotalChunks = 0;
		rxProgressContext = "Receiving";
		deferredFullSyncAfterSend = false;
		deferredFullSyncContext = "Syncing";
		incomingSyncByKey.clear();
		incomingClearById.clear();
		lastSentStateByRemoteId.clear();
		pendingSentStateByRemoteId.clear();
		pendingSentPeerNodes.clear();
		acknowledgedStateByPeerCanonical.clear();
		remoteAckProblemUntilMs.clear();
		clearWaypointSendingMarkers();
		fullSyncPending = false;
		lastFullSyncAtMs = 0L;
		localHashLast = 0L;
		localHashChangedAtMs = 0L;
		lastSyncSentAtMs = now;
		skipBufferedCompactRxFramesAfterTerminal();
		clearGuardUntilMs = now + CLEAR_GUARD_MS;
	}

	private void skipBufferedCompactRxFramesAfterTerminal() {
		int dropped = 0;
		int advanced = 0;
		for (Map<Integer, CompactLaneRxState> byActor : compactRxByLaneByActor.values()) {
			if (byActor == null || byActor.isEmpty()) {
				continue;
			}
			for (CompactLaneRxState state : byActor.values()) {
				if (state == null) {
					continue;
				}
				long maxSeen = Math.max(0L, state.nextSeq - 1L);
				for (Long seq : state.buffered.keySet()) {
					if (seq != null) {
						maxSeen = Math.max(maxSeen, seq);
					}
				}
				if (maxSeen >= state.nextSeq) {
					state.nextSeq = maxSeen + 1L;
					advanced++;
				}
				dropped += state.buffered.size();
				state.buffered.clear();
				state.ackDirty = true;
			}
		}
		if (dropped > 0 || advanced > 0) {
			logEvent("terminal drop buffered frames dropped=" + dropped + " advancedStates=" + advanced);
		}
	}

	private void applyCompactClear(SenderIdentity sender) {
		long now = System.currentTimeMillis();
		applyLocalClearCommit(now);
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.player != null && mc.level != null) {
			queueProfileBroadcast(mc, "post_clear_remote", true);
		}
		String from = sender != null && sender.name != null && !sender.name.isBlank()
			? sender.name
			: displayNode(sender != null ? sender.nodeId : "peer");
		logEvent("RX CLEAR terminal from " + from);
		notifyClient("Party Link cleared by " + from + ".");
	}

	private Path peerProfilesFile(Minecraft mc) {
		Path gameDir = (mc != null && mc.gameDirectory != null)
			? mc.gameDirectory.toPath()
			: Path.of(".");
		return gameDir.resolve("wWaypoints").resolve("party-link").resolve(PROFILE_CACHE_FILE);
	}

	private void loadPeerProfilesFromDisk(Minecraft mc) {
		loadingPeerProfilesFromDisk = true;
		try {
			Path file = peerProfilesFile(mc);
			if (!Files.exists(file)) {
				return;
			}
			String raw = Files.readString(file, StandardCharsets.UTF_8);
			if (raw == null || raw.isBlank()) {
				return;
			}
			JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
			JsonArray arr = root.has("profiles") && root.get("profiles").isJsonArray()
				? root.getAsJsonArray("profiles")
				: new JsonArray();
			for (int i = 0; i < arr.size(); i++) {
				if (!arr.get(i).isJsonObject()) {
					continue;
				}
				JsonObject obj = arr.get(i).getAsJsonObject();
				String node = obj.has("node") ? obj.get("node").getAsString() : "";
				String uuid = obj.has("uuid") ? normalizeUuidString(obj.get("uuid").getAsString()) : "";
				String name = obj.has("name") ? obj.get("name").getAsString() : "";
				String value = obj.has("texturesValue") ? obj.get("texturesValue").getAsString() : "";
				String sig = obj.has("texturesSignature") ? obj.get("texturesSignature").getAsString() : "";
				long rev = obj.has("profileRev") ? obj.get("profileRev").getAsLong() : 0L;
				if ((node == null || node.isBlank()) && (uuid == null || uuid.isBlank())) {
					continue;
				}
				rememberPeerProfile(node, uuid, name, value, sig, rev);
			}
		} catch (Exception ignored) {
		} finally {
			loadingPeerProfilesFromDisk = false;
		}
	}

	private void savePeerProfilesToDisk(Minecraft mc) {
		try {
			Path file = peerProfilesFile(mc);
			Files.createDirectories(file.getParent());
			JsonArray arr = new JsonArray();
			Set<String> seen = new HashSet<>();
			for (PeerProfile profile : peerProfileByNode.values()) {
				if (profile == null) {
					continue;
				}
				String dedupeKey = profile.nodeId + "|" + profile.uuid;
				if (!seen.add(dedupeKey)) {
					continue;
				}
				JsonObject obj = new JsonObject();
				obj.addProperty("node", profile.nodeId);
				obj.addProperty("uuid", profile.uuid);
				obj.addProperty("name", profile.name);
				obj.addProperty("texturesValue", profile.texturesValue);
				obj.addProperty("texturesSignature", profile.texturesSignature);
				obj.addProperty("profileRev", profile.profileRev);
				obj.addProperty("updatedAtMs", profile.updatedAtMs);
				arr.add(obj);
			}
			JsonObject root = new JsonObject();
			root.addProperty("version", 1);
			root.add("profiles", arr);
			Files.writeString(file, root.toString(), StandardCharsets.UTF_8);
		} catch (Exception ignored) {
		}
	}

	private Path lateJoinCatchupFile(Minecraft mc) {
		Path gameDir = mc != null && mc.gameDirectory != null
			? mc.gameDirectory.toPath()
			: Path.of(".");
		return gameDir.resolve("wWaypoints").resolve("party-link").resolve(CATCHUP_CACHE_FILE);
	}

	private void loadDurableCatchupCacheFromDisk(Minecraft mc) {
		try {
			Path file = lateJoinCatchupFile(mc);
			if (!Files.exists(file)) {
				return;
			}
			String raw = Files.readString(file, StandardCharsets.UTF_8);
			if (raw == null || raw.isBlank()) {
				return;
			}
			JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
			if (root == null) {
				return;
			}
			durableCatchupCache = new DurableCatchupCache(
				root.has("sessionId") ? root.get("sessionId").getAsString() : "",
				root.has("serverKey") ? root.get("serverKey").getAsString() : "",
				root.has("worldId") ? root.get("worldId").getAsString() : "",
				root.has("snapshot") ? root.get("snapshot").getAsString() : "",
				root.has("updatedAtMs") ? root.get("updatedAtMs").getAsLong() : 0L,
				root.has("itemCount") ? root.get("itemCount").getAsInt() : 0,
				root.has("removedCount") ? root.get("removedCount").getAsInt() : 0,
				root.has("localHash") ? root.get("localHash").getAsLong() : 0L
			);
			lastDurableCatchupCacheHash = durableCatchupCache.localHash;
		} catch (Exception ignored) {
		}
	}

	private DurableCatchupCache usableDurableCatchupCache(long now) {
		DurableCatchupCache cache = durableCatchupCache;
		if (cache == null || cache.snapshot == null || cache.snapshot.isBlank()) {
			return null;
		}
		if (cache.updatedAtMs > 0L && now - cache.updatedAtMs > CATCHUP_CACHE_MAX_AGE_MS) {
			return null;
		}
		if (activeSessionId != null && !activeSessionId.isBlank()
			&& cache.sessionId != null && !cache.sessionId.isBlank()
			&& !activeSessionId.equals(cache.sessionId)) {
			return null;
		}
		if (activeSessionServerKey != null && !activeSessionServerKey.isBlank()
			&& cache.serverKey != null && !cache.serverKey.isBlank()
			&& !activeSessionServerKey.equals(cache.serverKey)) {
			return null;
		}
		String currentWorldId = wWaypointsClient.getCurrentWorldId();
		if (currentWorldId != null && !currentWorldId.isBlank()
			&& cache.worldId != null && !cache.worldId.isBlank()
			&& !currentWorldId.equals(cache.worldId)) {
			return null;
		}
		return cache;
	}

	private void maybePersistDurableCatchupCache(Minecraft mc, long now) {
		if (mc == null || mc.player == null || !hasActiveSession()) {
			return;
		}
		String worldId = wWaypointsClient.getCurrentWorldId();
		if (worldId == null || worldId.isBlank()) {
			return;
		}
		long localHash = localHashLast != 0L ? localHashLast : computeLocalSyncHash();
		boolean hashChanged = localHash != lastDurableCatchupCacheHash;
		if (!durableCatchupCacheDirty && !hashChanged) {
			return;
		}
		if (now - lastDurableCatchupCacheSaveAtMs < CATCHUP_CACHE_WRITE_INTERVAL_MS) {
			return;
		}
		Map<String, LocalSyncState> currentStates = collectLocalSyncStates();
		clearDeletedRemoteIds(currentStates.keySet());
		Map<String, Long> tombstones = collectDeletedRemoteIdsForSync(currentStates, 0L, 0, now);
		DurableCatchupCache existing = usableDurableCatchupCache(now);
		if (pendingSessionStartValidation
			&& currentStates.isEmpty()
			&& tombstones.isEmpty()
			&& existing != null
			&& existing.itemCount > 0) {
			return;
		}
		String snapshot = buildSnapshotPayload(currentStates, true, tombstones, Map.of(), Map.of(), null, Map.of(), Set.of());
		DurableCatchupCache next = new DurableCatchupCache(
			activeSessionId,
			activeSessionServerKey,
			worldId,
			snapshot,
			now,
			currentStates.size(),
			tombstones.size(),
			localHash
		);
		try {
			Path file = lateJoinCatchupFile(mc);
			Files.createDirectories(file.getParent());
			JsonObject root = new JsonObject();
			root.addProperty("version", 1);
			root.addProperty("sessionId", next.sessionId);
			root.addProperty("serverKey", next.serverKey);
			root.addProperty("worldId", next.worldId);
			root.addProperty("updatedAtMs", next.updatedAtMs);
			root.addProperty("itemCount", next.itemCount);
			root.addProperty("removedCount", next.removedCount);
			root.addProperty("localHash", next.localHash);
			root.addProperty("snapshot", next.snapshot);
			Files.writeString(file, root.toString(), StandardCharsets.UTF_8);
			durableCatchupCache = next;
			durableCatchupCacheDirty = false;
			lastDurableCatchupCacheHash = localHash;
			lastDurableCatchupCacheSaveAtMs = now;
		} catch (Exception ignored) {
		}
	}

	private void maybeRequestAutomaticLateJoinCatchup(Minecraft mc, long now) {
		if (mc == null
			|| mc.player == null
			|| mc.level == null
			|| !hasActiveSession()
			|| !isPartyLinkSendEnabled()
			|| !pendingSessionStartValidation) {
			return;
		}
		if (autoLateJoinCatchupSatisfiedAtMs > 0L) {
			return;
		}
		if (pendingSessionStartAtMs > 0L && now - pendingSessionStartAtMs < AUTO_LATE_JOIN_CATCHUP_DELAY_MS) {
			return;
		}
		if (autoLateJoinCatchupRequestedAtMs > 0L && now - autoLateJoinCatchupRequestedAtMs < AUTO_LATE_JOIN_CATCHUP_RETRY_MS) {
			return;
		}
		if (isManualSyncActive()
			|| hasPendingLocalOutboundWork()
			|| totalVisibleInflightCount() > 0
			|| rxProgressShownUntilMs > now
			|| !incomingCompactSyncByKey.isEmpty()
			|| !incomingSyncByKey.isEmpty()) {
			return;
		}
		Set<String> peers = currentTrackedPeerNodes(now);
		if (peers.isEmpty()) {
			return;
		}
		if (!collectLocalSyncStates().isEmpty()) {
			return;
		}
		autoLateJoinCatchupRequestedAtMs = now;
		requestResyncFromPeers(mc, false, "auto_late_join", 1);
		logEvent("AUTO_LATE_JOIN_CATCHUP requested peers=" + peers.size());
	}

	public String buildDebugReport1() {
		return "";
	}

	public String buildDebugReport2() {
		return "";
	}

	public void dumpDebugSnapshotNow() {
		notifyClient("Diagnostics disabled in release build.");
	}

	public String buildDoctorReport() {
		return "";
	}

	public void copyDiagnosticsToClipboard() {
		notifyClient("Diagnostics disabled in release build.");
	}

	private String classifyDoctorRootCause(long now) {
		if (totalPendingOutboundCount() > 0
			&& totalInflightCount() <= 0
			&& now - lastSendAttemptAtMs > Math.max(1_200L, 2L * requiredChatCooldownMs())) {
			return "scheduler_stalled";
		}
		if (nonConsecutiveRejects >= 3) {
			return "rejection_loop";
		}
		if ("chat_unavailable".equals(lastRejectReason)) {
			return "chat_not_available";
		}
		if ("payload_too_long".equals(lastSendFailureReason) || containsDoctorEventKeyword("payload_too_long")) {
			return "payload_budget_overflow";
		}
		if (vipFastDisabledForSession || now < vipFastSafetyPenaltyUntilMs) {
			return "kick_risk_exceeded";
		}
		if (hasMissingActorDependency()) {
			return "missing_actor_dependency";
		}
		if (containsDoctorEventKeyword("decode_fail") || containsDoctorEventKeyword("checksum")) {
			return "parse_failure";
		}
		if (totalCompactResendBufferSize() > 0 && now - lastAcceptedSendAtMs > Math.max(4_000L, 3L * requiredChatCooldownMs())) {
			return "ack_gaps_not_healing";
		}
		return "none";
	}

	private String recommendedDoctorAction(String rootCause) {
		return switch (rootCause) {
			case "scheduler_stalled" -> "restart session";
			case "rejection_loop", "chat_not_available" -> "switch to VIP pacing";
			case "payload_budget_overflow" -> "press Sync";
			case "kick_risk_exceeded" -> "keep VIP fast disabled and retry";
			case "missing_actor_dependency" -> "press Sync";
			case "parse_failure" -> "restart session";
			case "ack_gaps_not_healing" -> "press Sync";
			default -> "none";
		};
	}

	private boolean containsDoctorEventKeyword(String keyword) {
		if (keyword == null || keyword.isBlank()) {
			return false;
		}
		String needle = keyword.toLowerCase(Locale.ROOT);
		for (String event : doctorEvents) {
			if (event != null && event.toLowerCase(Locale.ROOT).contains(needle)) {
				return true;
			}
		}
		return false;
	}

	private boolean hasMissingActorDependency() {
		WaypointManager mgr = wWaypointsClient.waypointManager;
		if (mgr == null) {
			return false;
		}
		for (Waypoint waypoint : mgr.getWaypoints()) {
			if (waypoint == null || !wWaypointsClient.isInPartyLinkFolder(waypoint)) {
				continue;
			}
			String node = waypoint.getPartyLastEditorNode();
			if (node != null && node.startsWith("actor:") && (waypoint.getPartyLastEditorUuid() == null || waypoint.getPartyLastEditorUuid().isBlank())) {
				return true;
			}
		}
		return false;
	}

	private void openSessionLogFile(Minecraft mc, String sessionId) {
		activeSessionLogFile = null;
	}

	private static String sanitizeLogToken(String raw) {
		if (raw == null || raw.isBlank()) {
			return "session";
		}
		String cleaned = raw.replaceAll("[^A-Za-z0-9._-]", "_");
		return cleaned.isBlank() ? "session" : cleaned;
	}

	private void writePeriodicSessionSnapshot(long now) {
		// Release build: Party Link diagnostics are disabled.
	}

	private int countPartyScopeItems() {
		WaypointManager mgr = wWaypointsClient.waypointManager;
		if (mgr == null) {
			return 0;
		}
		int count = 0;
		for (Waypoint waypoint : mgr.getWaypoints()) {
			if (wWaypointsClient.isInPartyLinkFolder(waypoint)) {
				count++;
			}
		}
		return count;
	}

	private int totalCompactResendBufferSize() {
		int total = 0;
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap != null) {
				total += laneMap.size();
			}
		}
		return total;
	}

	private void writeSessionLogLine(String text) {
		// Release build: Party Link diagnostics are disabled.
	}

	private static String buildPayload(String type, String... fields) {
		StringBuilder out = new StringBuilder(96);
		out.append(PROTOCOL_PREFIX).append('|').append(encodeTypeToken(type));
		if (fields != null) {
			for (String f : fields) {
				out.append('|').append(f != null ? f : "");
			}
		}
		return out.toString();
	}

	private long nextCompactSeq(int lane) {
		long next = compactNextSeqByLane.getOrDefault(lane, 1L);
		compactNextSeqByLane.put(lane, next + 1L);
		return next;
	}

	private long currentCompactSeq(int lane) {
		return compactNextSeqByLane.getOrDefault(lane, 1L);
	}

	private long compactSessionNumeric() {
		String raw = activeSessionId != null ? activeSessionId : GLOBAL_SESSION_ID;
		long n = fromBase36Long(raw, 1L);
		if (n <= 0L) {
			n = parseLong(raw, 1L);
		}
		return Math.max(1L, n);
	}

	private String buildCompactFrame(
		char typeToken,
		int lane,
		long seq,
		int actorCode,
		String body,
		String ackBlob
	) {
		String safeBody = body != null ? body : "";
		String safeAck = ackBlob != null ? ackBlob : "";
		StringBuilder frame = new StringBuilder(32 + safeBody.length() + safeAck.length());
		frame.append(COMPACT_PREFIX).append(typeToken);
		appendCvUnsigned(frame, compactSessionNumeric());
		appendCvUnsigned(frame, lane);
		appendCvUnsigned(frame, Math.max(0L, seq));
		appendCvUnsigned(frame, Math.max(1, actorCode));
		appendCvBlob(frame, safeBody);
		appendCvBlob(frame, safeAck);
		String checksum = encodeCompactChecksum(frame.toString());
		frame.append(checksum);
		return frame.toString();
	}

	private String buildCompactOpPayload(char typeToken, int lane, String body, boolean reliable) {
		int actorCode = Math.max(1, localActorCode);
		long seq = reliable ? nextCompactSeq(lane) : 0L;
		String ackBlob = buildCompactAckBlob(false);
		String payload = buildCompactFrame(typeToken, lane, seq, actorCode, body, ackBlob);
		return payload;
	}

	private String buildCompactOpPayloadPreview(char typeToken, int lane, String body) {
		int actorCode = Math.max(1, localActorCode);
		long seq = currentCompactSeq(lane);
		return buildCompactFrame(typeToken, lane, seq, actorCode, body, "");
	}

	private void markCompactSentIfTracked(String payload, long now) {
		CompactParsedFrame frame = tryParseCompactFrame(payload, 0, true);
		if (frame == null) {
			return;
		}
		if (frame.seq > 0L && isKnownLane(frame.lane)) {
			lastSentCompactLane = frame.lane;
			lastSentCompactSeq = frame.seq;
			laneLastSentSeq[frame.lane] = Math.max(laneLastSentSeq[frame.lane], frame.seq);
		}
			if (frame.ackEntries != null && !frame.ackEntries.isEmpty()) {
				for (Map<Integer, CompactLaneRxState> byActor : compactRxByLaneByActor.values()) {
					if (byActor == null || byActor.isEmpty()) {
						continue;
					}
					for (CompactLaneRxState state : byActor.values()) {
						if (state != null) {
							state.ackDirty = false;
						}
					}
				}
			}
		if (frame.seq <= 0L || !isKnownLane(frame.lane) || !isReliableCompactTypeToken(frame.typeToken)) {
			return;
		}
		LinkedHashMap<Long, CompactTxFrameState> laneMap = compactPendingTxByLane.computeIfAbsent(frame.lane, k -> new LinkedHashMap<>());
		CompactTxFrameState state = laneMap.get(frame.seq);
		if (state == null) {
			state = new CompactTxFrameState(frame.lane, frame.seq, frame.actorCode, payload);
			laneMap.put(frame.seq, state);
		}
		state.expectedPeerNodes.addAll(currentTrackedPeerNodes(now));
		state.expectedPeerNodes.removeIf(this::isLikelyLocalNode);
		Set<String> trackedIds = trackedRemoteIdsByCompactKey.remove(compactTxKey(frame.lane, frame.seq));
		if (trackedIds != null && !trackedIds.isEmpty()) {
			state.remoteIds.addAll(trackedIds);
		}
		if (state.expectedPeerNodes.isEmpty()) {
			laneMap.remove(frame.seq);
			if (pendingAcceptance && pendingAcceptanceLane == frame.lane && pendingAcceptanceSeq == frame.seq) {
				pendingAcceptance = false;
				pendingAcceptanceUntilMs = 0L;
				pendingAcceptanceLane = -1;
				pendingAcceptanceSeq = -1L;
				lastAcceptedSendAtMs = Math.max(lastAcceptedSendAtMs, now);
			}
			return;
		}
		state.lastSentAtMs = now;
		state.sendAttempts++;
		while (laneMap.size() > 2048) {
			Long first = laneMap.keySet().stream().findFirst().orElse(null);
			if (first == null) {
				break;
			}
			laneMap.remove(first);
		}
	}

	private String buildCompactAckBlob(boolean clearDirty) {
		List<CompactAckEntry> entries = new ArrayList<>(6);
		for (int lane : List.of(COMPACT_LANE_FOREGROUND, COMPACT_LANE_REPAIR, COMPACT_LANE_BACKGROUND)) {
			Map<Integer, CompactLaneRxState> byActor = compactRxByLaneByActor.get(lane);
			if (byActor == null || byActor.isEmpty()) {
				continue;
			}
			for (Map.Entry<Integer, CompactLaneRxState> entry : byActor.entrySet()) {
				int actor = entry.getKey() != null ? entry.getKey() : 0;
				CompactLaneRxState state = entry.getValue();
				if (state == null || (!state.ackDirty && pendingCompactAcks.isEmpty())) {
					continue;
				}
				long base = Math.max(0L, state.nextSeq - 1L);
				int bitmap = 0;
				for (int i = 0; i < COMPACT_ACK_BITS; i++) {
					long seq = state.nextSeq + i;
					if (state.buffered.containsKey(seq)) {
						bitmap |= (1 << i);
					}
				}
				entries.add(new CompactAckEntry(actor, lane, base, bitmap));
				if (clearDirty) {
					state.ackDirty = false;
				}
			}
		}
		if (entries.isEmpty()) {
			return "";
		}
		StringBuilder ack = new StringBuilder(32);
		appendCvUnsigned(ack, entries.size());
		for (CompactAckEntry e : entries) {
			appendCvUnsigned(ack, e.actorCode);
			appendCvUnsigned(ack, e.lane);
			appendCvUnsigned(ack, e.baseSeq);
			appendCvUnsigned(ack, e.bitmap & 0xFFFFFFFFL);
		}
		return ack.toString();
	}

	private List<CompactAckEntry> parseCompactAckBlob(String raw) {
		if (raw == null || raw.isBlank()) {
			return List.of();
		}
		CharVarReader reader = new CharVarReader(raw, 0);
		long count = readCvUnsigned(reader, -1L);
		if (count <= 0L) {
			return List.of();
		}
		List<CompactAckEntry> out = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			int actor = (int) readCvUnsigned(reader, -1L);
			int lane = (int) readCvUnsigned(reader, -1L);
			long base = readCvUnsigned(reader, -1L);
			int bitmap = (int) readCvUnsigned(reader, 0L);
			if (actor < 0 || lane < 0 || base < 0L) {
				break;
			}
			out.add(new CompactAckEntry(actor, lane, base, bitmap));
		}
		return out;
	}

	private boolean areAllExpectedPeersAcked(CompactTxFrameState state) {
		if (state == null || state.expectedPeerNodes.isEmpty()) {
			return true;
		}
		for (String expectedPeer : state.expectedPeerNodes) {
			if (expectedPeer == null || expectedPeer.isBlank()) {
				continue;
			}
			boolean acked = state.ackPeerNodes.stream().anyMatch(ackedPeer -> peerIdentityMatches(ackedPeer, expectedPeer));
			if (!acked) {
				return false;
			}
		}
		return true;
	}

	private void applyCompactAckEntries(List<CompactAckEntry> entries, String ackPeerNode) {
		if (entries == null || entries.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		for (CompactAckEntry ack : entries) {
			if (ack == null) {
				continue;
			}
			// ACK blobs can include entries for multiple senders; only apply ACKs that target us.
			if (ack.actorCode <= 0 || ack.actorCode != localActorCode) {
				continue;
			}
			LinkedHashMap<Long, CompactTxFrameState> laneMap = compactPendingTxByLane.get(ack.lane);
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			List<Long> remove = new ArrayList<>();
			for (Long seq : laneMap.keySet()) {
				if (seq == null) {
					continue;
				}
				if (seq <= ack.baseSeq) {
					remove.add(seq);
					continue;
				}
				long offset = seq - (ack.baseSeq + 1L);
				if (offset >= 0 && offset < COMPACT_ACK_BITS && ((ack.bitmap >>> (int) offset) & 1) == 1) {
					remove.add(seq);
				}
			}
			for (Long seq : remove) {
				CompactTxFrameState state = laneMap.get(seq);
				if (state == null) {
					laneMap.remove(seq);
					continue;
				}
				if (ackPeerNode != null && !ackPeerNode.isBlank() && !isLikelyLocalNode(ackPeerNode)) {
					state.ackPeerNodes.addAll(peerIdentityAliases(ackPeerNode));
					clearPeerAckProblem(ackPeerNode);
				}
				boolean allAcked = areAllExpectedPeersAcked(state);
				if (!allAcked) {
					continue;
				}
				for (String remoteId : state.remoteIds) {
					if (remoteId != null && !remoteId.isBlank()) {
						remoteAckProblemUntilMs.remove(remoteId);
					}
				}
				laneMap.remove(seq);
				if (pendingAcceptance
					&& pendingAcceptanceLane == ack.lane
					&& pendingAcceptanceSeq > 0L
					&& seq != null
					&& seq == pendingAcceptanceSeq) {
					pendingAcceptance = false;
					pendingAcceptanceUntilMs = 0L;
					pendingAcceptanceLane = -1;
					pendingAcceptanceSeq = -1L;
					lastAcceptedSendAtMs = Math.max(lastAcceptedSendAtMs, now);
					nextSendAtMs = Math.max(nextSendAtMs, now + requiredChatCooldownMs());
					if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.NON) {
						nonConsecutiveRejects = 0;
						nonRetryBackoffUntilMs = 0L;
					}
					pendingSessionStartValidation = false;
					pendingSessionStartAtMs = 0L;
					pendingSessionStartUntilMs = 0L;
					addDoctorEvent("TX_ACCEPT", ack.lane, seq, localActorCode, "", "", "ack");
				}
			}
		}
		maybeCommitPendingSentBaseline(now);
	}

	private boolean trySendCompactResend(Minecraft mc, long now) {
		// True preemption: never let resend traffic block foreground or queued control work.
		if (hasControlQueueWork() || outgoingIndex < outgoingChunks.size() || pendingClearCommitPayload != null && !pendingClearCommitPayload.isBlank()) {
			return false;
		}
		if (pendingAcceptance && now < pendingAcceptanceUntilMs) {
			return false;
		}
		if (resendSuspendUntilMs > now) {
			return false;
		}
		// Avoid startup spam loops when no active peers have been seen recently.
		if (activePeers(now).isEmpty()) {
			return false;
		}
		for (int lane : List.of(COMPACT_LANE_FOREGROUND, COMPACT_LANE_REPAIR, COMPACT_LANE_BACKGROUND)) {
			LinkedHashMap<Long, CompactTxFrameState> laneMap = compactPendingTxByLane.get(lane);
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			java.util.Iterator<Map.Entry<Long, CompactTxFrameState>> it = laneMap.entrySet().iterator();
			while (it.hasNext()) {
				Map.Entry<Long, CompactTxFrameState> entry = it.next();
				CompactTxFrameState state = entry.getValue();
				if (state == null || state.payload == null || state.payload.isBlank()) {
					continue;
				}
				if (isUserVisiblePeerAckFrame(state) && !hasUnackedVisiblePeers(state, now)) {
					for (String remoteId : state.remoteIds) {
						if (remoteId != null && !remoteId.isBlank()) {
							remoteAckProblemUntilMs.remove(remoteId);
						}
					}
					it.remove();
					maybeCommitPendingSentBaseline(now);
					continue;
				}
				int maxAttempts = maxResendAttemptsForState(state);
					if (state.sendAttempts >= maxAttempts) {
						it.remove();
						dropResendFrame(lane, state, "retry_cap_" + maxAttempts);
						continue;
					}
					long resendAfter = compactResendDelayMs(state, now);
					if (state.lastSentAtMs > 0L && now - state.lastSentAtMs < resendAfter) {
						continue;
					}
					if (!canSendNow(now)) {
					return false;
				}
				if (sendPartyCommand(mc, state.payload)) {
					state.lastSentAtMs = now;
					state.sendAttempts++;
					if (isKnownLane(lane)) {
						laneResendCount[lane]++;
					}
					logEvent("TX RESEND lane=" + lane + " seq=" + state.seq + " attempt=" + state.sendAttempts);
					return true;
				}
				return false;
			}
		}
		return false;
	}

	private long compactResendDelayMs(CompactTxFrameState state, long now) {
		if (state == null) {
			return Math.max(COMPACT_RESEND_MIN_MS, requiredChatCooldownMs());
		}
		String type = payloadType(state.payload);
		boolean syncLike = TYPE_SYNC.equals(type)
			|| TYPE_SYNC_DELTA.equals(type)
			|| TYPE_OPS.equals(type);
		long delay = Math.max(COMPACT_RESEND_MIN_MS, requiredLaneCooldownMs(state.lane, type, now) + 600L);
		WwConfig.PartyLinkCooldownMode mode = currentCooldownMode();
		if (syncLike || state.lane == COMPACT_LANE_REPAIR) {
			delay = Math.max(delay, mode == WwConfig.PartyLinkCooldownMode.NON ? requiredChatCooldownMs() + 1_200L : 2_500L);
		}
		if (mode == WwConfig.PartyLinkCooldownMode.VIP_FAST && (syncLike || state.lane != COMPACT_LANE_FOREGROUND)) {
			delay = Math.max(delay, CHAT_COOLDOWN_VIP_FAST_PENALTY_MS + 700L);
		}
		if (isTransportUnstableRejectReason(lastRejectReason) || now < resendSuspendUntilMs || nonConsecutiveRejects > 0) {
			delay = Math.max(delay, mode == WwConfig.PartyLinkCooldownMode.NON ? requiredChatCooldownMs() + 1_800L : 4_500L);
		}
		if ("kicked_spam".equals(lastRejectReason) || "too_fast".equals(lastRejectReason) || "chat_unavailable".equals(lastRejectReason)) {
			delay = Math.max(delay, mode == WwConfig.PartyLinkCooldownMode.NON ? requiredChatCooldownMs() + 2_500L : 6_500L);
		}
		if (mode == WwConfig.PartyLinkCooldownMode.NON && nonSimilarityWarningUntilMs > now) {
			delay = Math.max(delay, requiredChatCooldownMs() + 900L);
		}
		return delay;
	}

	private long compactAckOnlyFastGapMs(long now) {
		long base = switch (currentCooldownMode()) {
			case NON, CUSTOM -> ACK_ONLY_FAST_GAP_NON_MS;
			case VIP -> ACK_ONLY_FAST_GAP_VIP_MS;
			case VIP_FAST -> ACK_ONLY_FAST_GAP_VIP_FAST_MS;
		};
		if (lastUserChatAtMs > 0L && now - lastUserChatAtMs < CHAT_COOLDOWN_RECENT_USER_CHAT_MS) {
			base = Math.max(base, requiredChatCooldownMs());
		}
		if (isTransportUnstableRejectReason(lastRejectReason)
			|| now < resendSuspendUntilMs
			|| now < nonRetryBackoffUntilMs
			|| now < vipFastSafetyPenaltyUntilMs
			|| isVipFastBurstGuardActive(now)
			|| isVipFastReconnectGuardActive(now)) {
			base = Math.max(base, requiredChatCooldownMs());
		}
		return Math.max(120L, base);
	}

	private boolean canFastSendCompactAckOnly(long now) {
		WwConfig.PartyLinkCooldownMode mode = currentCooldownMode();
		if (mode == WwConfig.PartyLinkCooldownMode.NON || mode == WwConfig.PartyLinkCooldownMode.CUSTOM) {
			return false;
		}
		if (pendingAcceptance) {
			return false;
		}
		if (hasControlQueueWork() || outgoingIndex < outgoingChunks.size()) {
			return false;
		}
		if (pendingClearCommitPayload != null && !pendingClearCommitPayload.isBlank()) {
			return false;
		}
		if (totalVisibleInflightCount() > 0 || totalPendingOutboundCount() > 0) {
			return false;
		}
		if (lastRejectAtMs > 0L && now - lastRejectAtMs < Math.max(1_250L, requiredChatCooldownMs() / 2L)) {
			return false;
		}
		return now >= lastCompactAckOnlySentAtMs + compactAckOnlyFastGapMs(now);
	}

	private boolean sendCompactAckOnlyFast(Minecraft mc, String payload, long now) {
		if (mc == null || mc.player == null || mc.player.connection == null || payload == null || payload.isBlank()) {
			lastSendFailureReason = "invalid";
			return false;
		}
		String wirePayload = payload;
		WwConfig.PartyLinkCooldownMode mode = currentCooldownMode();
		boolean strictBlockedMode = isStrictWireMode(now);
		if ((mode == WwConfig.PartyLinkCooldownMode.NON) || strictBlockedMode) {
			duplicatePayloadNonce = (duplicatePayloadNonce + 1) & 0x7FF;
			String base = withCompactRepeatSuffix(payload, duplicatePayloadNonce);
			if (mode == WwConfig.PartyLinkCooldownMode.NON) {
				wirePayload = wrapCompactPayloadForNonMode(base, now);
			} else if (strictBlockedMode) {
				String wrapped = wrapCompactPayloadForNonMode(base, now);
				String probe = wrapCompactPayloadForWireTransport(wrapped);
				wirePayload = ("pc " + probe).length() <= MAX_PC_COMMAND_CHARS ? wrapped : base;
			} else {
				wirePayload = base;
			}
			lastPayloadBase = payload;
			lastPayloadBaseAtMs = now;
		} else {
			if (payload.equals(lastPayloadBase) && now - lastPayloadBaseAtMs <= 12_000L) {
				duplicatePayloadNonce = (duplicatePayloadNonce + 1) & 0x7FF;
				wirePayload = withCompactRepeatSuffix(payload, duplicatePayloadNonce);
			} else {
				lastPayloadBase = payload;
				lastPayloadBaseAtMs = now;
				duplicatePayloadNonce = 0;
			}
		}
		wirePayload = wrapCompactPayloadForWireTransportAdaptive(wirePayload, now, strictBlockedMode);
		String outbound = "pc " + wirePayload;
		if (outbound.length() > MAX_PC_COMMAND_CHARS) {
			lastSendFailureReason = "payload_too_long";
			recordSkip("payload_too_long");
			logEvent("drop payload_too_long len=" + outbound.length() + " type=ACK fast=true");
			return false;
		}
		if (mode == WwConfig.PartyLinkCooldownMode.VIP_FAST
			&& !vipFastDisabledForSession
			&& exceedsVipFastWindow(outbound.length(), now)) {
			lastSendFailureReason = "vip_fast_window";
			disableVipFastForSession(now, "window_limit");
			return false;
		}
		lastTxAtMs = now;
		lastAnyChatSentAtMs = now;
		lastCompactAckOnlySentAtMs = now;
		lastTxPayloadPreview = previewPayload(wirePayload);
		mc.player.connection.sendCommand(outbound);
		lastSendFailureReason = "";
		writeSessionLogLine("TX_RAW " + outbound + "\n");
		addDoctorEvent("TX_ATTEMPT", COMPACT_LANE_REPAIR, 0L, localActorCode, "ACK", "", "fast_ack");
		recordVipFastWindowSend(outbound.length(), now);
		recordVipFastSend(now);
		logEvent("TX ACK fast");
		return true;
	}

	private boolean trySendCompactAckOnly(Minecraft mc, long now) {
		String ackBlob = buildCompactAckBlob(false);
		if (ackBlob.isBlank()) {
			return false;
		}
		if (activePeers(now).isEmpty()) {
			return false;
		}
		boolean fastBypass = false;
		if (!canSendNow(now)) {
			if (!canFastSendCompactAckOnly(now)) {
				return false;
			}
			fastBypass = true;
		}
		if (!fastBypass && !canSendLaneNow(COMPACT_LANE_REPAIR, now)) {
			return false;
		}
		String payload = buildCompactFrame(COMPACT_TYPE_ACK, COMPACT_LANE_REPAIR, 0L, Math.max(1, localActorCode), "", ackBlob);
			boolean sent = fastBypass ? sendCompactAckOnlyFast(mc, payload, now) : sendPartyCommand(mc, payload);
			if (sent) {
				lastCompactAckOnlySentAtMs = now;
				// Mark clean after we actually push the ACK.
				for (Map<Integer, CompactLaneRxState> byActor : compactRxByLaneByActor.values()) {
					if (byActor == null || byActor.isEmpty()) {
						continue;
					}
					for (CompactLaneRxState state : byActor.values()) {
						if (state != null) {
							state.ackDirty = false;
						}
					}
				}
			}
			return sent;
		}

	private static void appendCvUnsigned(StringBuilder out, long value) {
		long v = Math.max(0L, value);
		do {
			int chunk = (int) (v & 0x1F);
			v >>>= 5;
			if (v != 0L) {
				chunk |= 0x20;
			}
			out.append(CHARVAR_ALPHABET[chunk]);
		} while (v != 0L);
	}

	private static void appendCvSigned(StringBuilder out, long value) {
		long zigzag = value >= 0 ? (value << 1) : ((-value << 1) - 1);
		appendCvUnsigned(out, zigzag);
	}

	private static void appendCvBlob(StringBuilder out, String blob) {
		String safe = blob != null ? blob : "";
		appendCvUnsigned(out, safe.length());
		out.append(safe);
	}

	private static long readCvUnsigned(CharVarReader reader, long fallback) {
		if (reader == null) {
			return fallback;
		}
		long value = 0L;
		int shift = 0;
		int guard = 0;
		while (reader.hasRemaining() && guard++ < 16) {
			char c = reader.readChar();
			int idx = (c < CHARVAR_LOOKUP.length) ? CHARVAR_LOOKUP[c] : -1;
			if (idx < 0) {
				return fallback;
			}
			value |= (long) (idx & 0x1F) << shift;
			if ((idx & 0x20) == 0) {
				return value;
			}
			shift += 5;
			if (shift > 60) {
				return fallback;
			}
		}
		return fallback;
	}

	private static long readCvSigned(CharVarReader reader, long fallback) {
		long zigzag = readCvUnsigned(reader, Long.MIN_VALUE);
		if (zigzag == Long.MIN_VALUE) {
			return fallback;
		}
		return ((zigzag & 1L) == 0L) ? (zigzag >>> 1) : -((zigzag >>> 1) + 1L);
	}

	private static String readCvBlob(CharVarReader reader) {
		long lenLong = readCvUnsigned(reader, -1L);
		if (lenLong < 0L || lenLong > Integer.MAX_VALUE) {
			return null;
		}
		int len = (int) lenLong;
		if (reader.remaining() < len) {
			return null;
		}
		return reader.readFixed(len);
	}

	private static String encodeCompactChecksum(String frameWithoutChecksum) {
		int crc = computeCompactCrc16(frameWithoutChecksum);
		StringBuilder out = new StringBuilder(4);
		appendCvUnsigned(out, crc & 0xFFFFL);
		return out.toString();
	}

	private static int computeCompactCrc16(String frameWithoutChecksum) {
		int crc = 0xFFFF;
		String raw = frameWithoutChecksum != null ? frameWithoutChecksum : "";
		for (int i = 0; i < raw.length(); i++) {
			crc ^= raw.charAt(i) & 0xFF;
			for (int j = 0; j < 8; j++) {
				if ((crc & 1) != 0) {
					crc = (crc >>> 1) ^ 0xA001;
				} else {
					crc >>>= 1;
				}
			}
		}
		return crc & 0xFFFF;
	}

	private static boolean verifyCompactChecksum(String frameWithoutChecksum, long decodedChecksum) {
		if (decodedChecksum < 0L || decodedChecksum > 0xFFFFL) {
			return false;
		}
		int expected = computeCompactCrc16(frameWithoutChecksum);
		return (expected & 0xFFFFL) == (decodedChecksum & 0xFFFFL);
	}

	private static boolean isCompactTypeToken(char token) {
		return token == COMPACT_TYPE_ACTOR
			|| token == COMPACT_TYPE_ACTOR_REQ
			|| token == COMPACT_TYPE_ACK
			|| token == COMPACT_TYPE_CREATE
			|| token == COMPACT_TYPE_DELETE
			|| token == COMPACT_TYPE_PATCH
			|| token == COMPACT_TYPE_CLUMP_PATCH
			|| token == COMPACT_TYPE_MOVE
			|| token == COMPACT_TYPE_CLEAR
			|| token == COMPACT_TYPE_SYNC;
	}

	private static boolean isReliableCompactTypeToken(char token) {
		return token == COMPACT_TYPE_ACTOR
			|| token == COMPACT_TYPE_ACTOR_REQ
			|| token == COMPACT_TYPE_CREATE
			|| token == COMPACT_TYPE_DELETE
			|| token == COMPACT_TYPE_PATCH
			|| token == COMPACT_TYPE_CLUMP_PATCH
			|| token == COMPACT_TYPE_MOVE
			|| token == COMPACT_TYPE_CLEAR
			|| token == COMPACT_TYPE_SYNC;
	}

	private CompactParsedFrame tryParseCompactFrame(String raw, int start, boolean strictChecksum) {
		if (raw == null || raw.length() < start + 2) {
			return null;
		}
		char rawPrefix = raw.charAt(start);
		if (Character.toUpperCase(rawPrefix) != COMPACT_PREFIX) {
			return null;
		}
		char rawType = raw.charAt(start + 1);
		char type = Character.toUpperCase(rawType);
		if (!isCompactTypeToken(type)) {
			return null;
		}
		CharVarReader reader = new CharVarReader(raw, start + 2);
		long session = readCvUnsigned(reader, -1L);
		int lane = (int) readCvUnsigned(reader, -1L);
		long seq = readCvUnsigned(reader, -1L);
		int actor = (int) readCvUnsigned(reader, -1L);
		String body = readCvBlob(reader);
		String ackBlob = readCvBlob(reader);
		if (session < 0L || lane < 0 || seq < 0L || actor < 0 || body == null || ackBlob == null) {
			return null;
		}
		if (reader.remaining() <= 0) {
			return null;
		}
		int checksumPos = reader.position();
		long checksum = readCvUnsigned(reader, -1L);
		if (checksum < 0L) {
			return null;
		}
		String head = raw.substring(start, checksumPos);
		if (strictChecksum && !verifyCompactChecksum(head, checksum)) {
			if ((rawType != type || rawPrefix != COMPACT_PREFIX) && head.length() >= 2) {
				String normalizedHead = COMPACT_PREFIX + Character.toString(type) + head.substring(2);
				if (!verifyCompactChecksum(normalizedHead, checksum)) {
					return null;
				}
			} else {
				return null;
			}
		}
		List<CompactAckEntry> ackEntries = parseCompactAckBlob(ackBlob);
		return new CompactParsedFrame(type, session, lane, seq, actor, body, ackEntries, reader.position() - start);
	}

	private String extractCompactPayload(String plain) {
		if (plain == null || plain.length() < 4) {
			return null;
		}
		for (int i = 0; i < plain.length() - 3; i++) {
			if (Character.toUpperCase(plain.charAt(i)) != COMPACT_PREFIX) {
				continue;
			}
			CompactParsedFrame frame = tryParseCompactFrame(plain, i, true);
			if (frame != null && frame.consumedChars > 0) {
				String normalized = normalizeIncomingCompactPayload(plain.substring(i, i + frame.consumedChars));
				if (normalized != null) {
					return normalized;
				}
			}
			int wrappedChars = tryReadWrappedCompactChars(plain, i);
			if (wrappedChars > 0 && i + wrappedChars <= plain.length()) {
				String normalized = normalizeIncomingCompactPayload(plain.substring(i, i + wrappedChars));
				if (normalized != null) {
					return normalized;
				}
			}
			String wrappedWire = tryDecodeWireWrappedCompactPayload(plain, i);
			if (wrappedWire != null) {
				return wrappedWire;
			}
		}
		return null;
	}

	private String normalizeIncomingCompactPayload(String payload) {
		if (payload == null || payload.isBlank()) {
			return null;
		}
		String direct = tryDecodeNonWrappedCompact(payload);
		if (direct != null && !direct.isBlank()) {
			CompactParsedFrame frame = tryParseCompactFrame(direct, 0, true);
			if (frame != null && frame.consumedChars > 0 && frame.consumedChars <= direct.length()) {
				return direct.substring(0, frame.consumedChars);
			}
		}
		if (payload.length() >= 3
			&& Character.toUpperCase(payload.charAt(0)) == COMPACT_PREFIX
			&& isWireChunkPrefix(payload.charAt(1))) {
			String decoded = decodeWireChunk(payload.substring(1));
			if (decoded != null && !decoded.isBlank()) {
				String nested = tryDecodeNonWrappedCompact(decoded);
				if (nested != null && !nested.isBlank()) {
					CompactParsedFrame frame = tryParseCompactFrame(nested, 0, true);
					if (frame != null && frame.consumedChars > 0 && frame.consumedChars <= nested.length()) {
						return nested.substring(0, frame.consumedChars);
					}
				}
			}
		}
		return null;
	}

	private String tryDecodeWireWrappedCompactPayload(String raw, int start) {
		if (raw == null || start < 0 || raw.length() < start + 4) {
			return null;
		}
		if (Character.toUpperCase(raw.charAt(start)) != COMPACT_PREFIX || !isWireChunkPrefix(raw.charAt(start + 1))) {
			return null;
		}
		int end = start + 2;
		while (end < raw.length() && isCompactWireChar(raw.charAt(end))) {
			end++;
		}
		if (end <= start + 2) {
			return null;
		}
		String candidate = raw.substring(start, end);
		return normalizeIncomingCompactPayload(candidate);
	}

	private String extractWrappedWirePayload(String plain) {
		if (plain == null || plain.isBlank()) {
			return null;
		}
		for (int i = 0; i < plain.length() - 3; i++) {
			if (Character.toUpperCase(plain.charAt(i)) != COMPACT_PREFIX) {
				continue;
			}
			if (!isWireChunkPrefix(plain.charAt(i + 1))) {
				continue;
			}
			int end = i + 2;
			while (end < plain.length() && isCompactWireChar(plain.charAt(end))) {
				end++;
			}
			if (end <= i + 2) {
				continue;
			}
			String wire = plain.substring(i + 1, end);
			String decoded = decodeWireChunk(wire);
			if (decoded == null || decoded.isBlank()) {
				continue;
			}
			String compactDecoded = tryDecodeNonWrappedCompact(decoded);
			if (compactDecoded != null && !compactDecoded.isBlank()) {
				return compactDecoded;
			}
			return decoded;
		}
		return null;
	}

	private static boolean isWireChunkPrefix(char rawPrefix) {
		char prefix = Character.toUpperCase(rawPrefix);
		return prefix == WIRE_CHUNK_PREFIX_PLAIN.charAt(0)
			|| prefix == WIRE_CHUNK_PREFIX_SHIELDED.charAt(0)
			|| prefix == WIRE_CHUNK_PREFIX_HEX.charAt(0)
			|| prefix == WIRE_CHUNK_PREFIX_DECIMAL.charAt(0)
			|| prefix == WIRE_CHUNK_PREFIX_SAFE.charAt(0);
	}

	private int tryReadWrappedCompactChars(String raw, int start) {
		if (raw == null || start < 0 || raw.length() < start + 5 || Character.toUpperCase(raw.charAt(start)) != COMPACT_PREFIX) {
			return -1;
		}
		char token = Character.toUpperCase(raw.charAt(start + 1));
		if (token != COMPACT_TYPE_NON_WRAPPED) {
			return -1;
		}
		CharVarReader reader = new CharVarReader(raw, start + 2);
		int saltLen = (int) readCvUnsigned(reader, -1L);
		if (saltLen < NON_WIRE_SALT_MIN_LEN || saltLen > NON_WIRE_SALT_MAX_LEN || reader.remaining() < saltLen) {
			return -1;
		}
		reader.readFixed(saltLen);
		int j = reader.position();
		while (j < raw.length() && isCompactWireChar(raw.charAt(j))) {
			j++;
		}
		if (j <= reader.position()) {
			return -1;
		}
		String candidate = raw.substring(start, j);
		String decoded = tryDecodeNonWrappedCompact(candidate);
		if (decoded == null || decoded.isBlank()) {
			return -1;
		}
		return j - start;
	}

	private int resolveLocalActorCode(Minecraft mc) {
		String uuid = normalizeUuidString(resolveLocalUuid(mc));
		if (uuid == null || uuid.isBlank()) {
			return 1;
		}
		int code = Math.abs(uuid.hashCode());
		code = (code % 1_000_000) + 1;
		return code;
	}

	private void rememberCompactActor(int actorCode, String uuid, String name, String nodeId) {
		if (actorCode <= 0) {
			return;
		}
		String normalizedUuid = normalizeUuidString(uuid);
		SenderIdentity existing = compactActorByCode.get(actorCode);
		String chosenNode = nodeId != null ? nodeId : ("actor:" + actorCode);
		if (existing != null) {
			chosenNode = chooseStableEditorNode(existing.nodeId, existing.uuid, chosenNode, normalizedUuid);
		}
		SenderIdentity sender = new SenderIdentity(chosenNode, normalizedUuid, name, 0L);
		compactActorByCode.put(actorCode, sender);
		if (normalizedUuid != null && !normalizedUuid.isBlank()) {
			compactActorCodeByUuid.put(normalizedUuid, actorCode);
		}
		backfillPendingEditorMarkers(actorCode, sender);
	}

	private void backfillPendingEditorMarkers(int actorCode, SenderIdentity sender) {
		if (actorCode <= 0 || sender == null || sender.uuid == null || sender.uuid.isBlank()) {
			return;
		}
		WaypointManager mgr = wWaypointsClient.waypointManager;
		if (mgr == null) {
			return;
		}
		String actorNode = "actor:" + actorCode;
		long now = System.currentTimeMillis();
		boolean changed = false;
		for (Waypoint waypoint : mgr.getWaypoints()) {
			if (waypoint == null || !wWaypointsClient.isInPartyLinkFolder(waypoint)) {
				continue;
			}
			String node = waypoint.getPartyLastEditorNode();
			if (node == null || node.isBlank() || (!node.equals(actorNode) && !node.equals(sender.nodeId))) {
				continue;
			}
			String uuid = waypoint.getPartyLastEditorUuid();
			if (uuid != null && !uuid.isBlank()) {
				continue;
			}
			String name = sender.name != null && !sender.name.isBlank() ? sender.name : waypoint.getPartyLastEditorName();
			long stamp = waypoint.getPartyLastEditAtMs() > 0L ? waypoint.getPartyLastEditAtMs() : now;
			String resolvedNode = chooseStableEditorNode(node, uuid, sender.nodeId, sender.uuid);
			waypoint.setPartyLastEditor(resolvedNode, sender.uuid, name, stamp);
			changed = true;
		}
		if (changed) {
			requestWaypointListScreenRefresh();
		}
	}

	private SenderIdentity resolveCompactSender(int actorCode, String senderNameFallback) {
		SenderIdentity actor = compactActorByCode.get(actorCode);
		if (actor != null) {
			String uuid = actor.uuid != null ? actor.uuid : "";
			String name = actor.name != null && !actor.name.isBlank() ? actor.name : (senderNameFallback != null ? senderNameFallback : "");
			return new SenderIdentity(actor.nodeId, uuid, name, actor.profileRev);
		}
		String fallbackName = senderNameFallback != null ? senderNameFallback : "";
		return new SenderIdentity("actor:" + actorCode, "", fallbackName, 0L);
	}

	private int typeCodeToOrdinal(Waypoint.Type type) {
		if (type == null) {
			return 0;
		}
		return switch (type) {
			case NORMAL -> 0;
			case GROUP -> 1;
			case CLUMP -> 2;
			default -> 0;
		};
	}

	private Waypoint.Type typeFromOrdinal(int ord) {
		return switch (ord) {
			case 1 -> Waypoint.Type.GROUP;
			case 2 -> Waypoint.Type.CLUMP;
			default -> Waypoint.Type.NORMAL;
		};
	}

	private String buildDirectDeleteBatchPayload(List<String> encodedIds) {
		if (encodedIds == null || encodedIds.isEmpty()) {
			return "";
		}
		StringBuilder body = new StringBuilder(64);
		appendCvUnsigned(body, encodedIds.size());
		for (String id : encodedIds) {
			if (id == null || id.isBlank()) {
				continue;
			}
			appendCvBlob(body, id);
		}
		return buildCompactOpPayload(COMPACT_TYPE_DELETE, COMPACT_LANE_FOREGROUND, body.toString(), true);
	}

	private String buildDirectDeleteBatchPayloadPreview(List<String> encodedIds) {
		if (encodedIds == null || encodedIds.isEmpty()) {
			return "";
		}
		StringBuilder body = new StringBuilder(64);
		appendCvUnsigned(body, encodedIds.size());
		for (String id : encodedIds) {
			if (id == null || id.isBlank()) {
				continue;
			}
			appendCvBlob(body, id);
		}
		return buildCompactOpPayloadPreview(COMPACT_TYPE_DELETE, COMPACT_LANE_FOREGROUND, body.toString());
	}

	private String buildOpPayload(String type, String... bodyFields) {
		Minecraft mc = Minecraft.getInstance();
		int bodyCount = bodyFields != null ? bodyFields.length : 0;
		if (isCompactOpEnvelope(type)) {
			// Compact envelope for high-frequency mutation ops:
			// node | session | senderUuid | flags | body...
			// Sender UUID is compact-encoded so every mutation can stamp faces deterministically.
			String[] fields = new String[bodyCount + 4];
			fields[0] = localNodeId;
			fields[1] = activeSessionId;
			fields[2] = encodeEnvelopeUuidToken(resolveLocalUuid(mc));
			fields[3] = "0";
			if (bodyCount > 0) {
				System.arraycopy(bodyFields, 0, fields, 4, bodyCount);
			}
			return buildPayload(type, fields);
		}
		String uid = encodeSafeString(resolveLocalUuid(mc));
		String name = encodeSafeString(resolveLocalName(mc));
		String[] fields = new String[bodyCount + 6];
		fields[0] = localNodeId;
		fields[1] = activeSessionId;
		fields[2] = uid;
		fields[3] = name;
		fields[4] = toBase36(System.currentTimeMillis());
		fields[5] = "0"; // flags (reserved)
		if (bodyCount > 0) {
			System.arraycopy(bodyFields, 0, fields, 6, bodyCount);
		}
		return buildPayload(type, fields);
	}

	private static boolean isCompactOpEnvelope(String type) {
		if (type == null || type.isBlank()) {
			return false;
		}
		return TYPE_CREATE_DIRECT.equals(type)
			|| TYPE_DELETE_DIRECT.equals(type)
			|| TYPE_ITEM_PATCH_DIRECT.equals(type)
			|| TYPE_CLUMP_PATCH_DIRECT.equals(type)
			|| TYPE_MOVE_DIRECT.equals(type)
			|| TYPE_OPS.equals(type)
			// Snapshot/delta payloads are still used as fallback paths.
			// Keep them on the compact envelope to reduce wire size and avoid budget drops.
			|| TYPE_SYNC.equals(type)
			|| TYPE_SYNC_DELTA.equals(type);
	}

	private ParsedSenderEnvelope parseDirectEnvelope(String[] parts, String ownerNodeId) {
		String node = ownerNodeId != null ? ownerNodeId : (parts != null && parts.length >= 3 ? parts[2] : "");
		if (parts == null || parts.length < 4) {
			return new ParsedSenderEnvelope(new SenderIdentity(node, "", "", 0L), 4);
		}
		// Compact op envelope: node|session|senderUuid|flags|body...
		if (parts.length >= 7 && "0".equals(parts[5])) {
			String uuid = normalizeUuidString(decodeEnvelopeUuidToken(parts[4]));
			if (uuid == null || uuid.isBlank()) {
				uuid = resolveNodeUuid(node);
			}
			String name = resolveKnownPeerName(node);
			if (name == null || name.isBlank()) {
				name = resolveKnownPeerDisplayHint(node);
			}
			return new ParsedSenderEnvelope(new SenderIdentity(node, uuid, name, 0L), 6);
		}
		if (parts.length < 7) {
			return new ParsedSenderEnvelope(new SenderIdentity(node, "", "", 0L), 4);
		}
		String uuid = normalizeUuidString(decodeSafeString(parts[4]));
		String name = decodeSafeString(parts[5]);
		long profileRev = 0L;
		int bodyIdx = -1;
		// WWPL4.1 envelope: node|session|uid|name|profileRev(base36)|flags|body...
		if (parts.length >= 8 && "0".equals(parts[7])) {
			profileRev = fromBase36Long(parts[6], 0L);
			bodyIdx = 8;
		} else if ("0".equals(parts[6])) {
			// Legacy fallback: node|session|uid|name|flags|body...
			logCompatibilityPathHit("legacy_direct_envelope");
			bodyIdx = 7;
		}
		if (bodyIdx < 0) {
			return new ParsedSenderEnvelope(new SenderIdentity(node, uuid, name, profileRev), 4);
		}
		rememberPeerProfile(node, uuid, name, "", "", profileRev);
		return new ParsedSenderEnvelope(new SenderIdentity(node, uuid, name, profileRev), bodyIdx);
	}

	private int parseDirectBodyStart(String[] parts, String ownerNodeId) {
		return parseDirectEnvelope(parts, ownerNodeId).bodyStart;
	}

	private static String encodeWireChunk(String chunk, boolean strictMode) {
		return encodeWireChunk(chunk, strictMode, WIRE_CHUNK_PREFIX_SAFE, 0L);
	}

	private static String encodeWireChunk(String chunk, boolean strictMode, String modePrefix, long seed) {
		if (chunk == null || chunk.isEmpty()) {
			return WIRE_CHUNK_PREFIX_SAFE;
		}
		byte[] raw = chunk.getBytes(StandardCharsets.UTF_8);
		String prefix = modePrefix != null && !modePrefix.isBlank() ? modePrefix.toUpperCase(Locale.ROOT) : WIRE_CHUNK_PREFIX_SAFE;
		if (WIRE_CHUNK_PREFIX_SHIELDED.equals(prefix)) {
			int group = 6 + (int) Math.floorMod(seed, 7L); // 6..12
			StringBuilder out = new StringBuilder(1 + chunk.length() + (chunk.length() / Math.max(1, group)));
			out.append(WIRE_CHUNK_PREFIX_SHIELDED);
			for (int i = 0; i < chunk.length(); i++) {
				if (i > 0 && (i % group) == 0) {
					out.append(WIRE_CHUNK_SHIELD_SEPARATOR);
				}
				out.append(chunk.charAt(i));
			}
			return out.toString();
		}
		if (WIRE_CHUNK_PREFIX_DECIMAL.equals(prefix)) {
			int group = 5 + (int) Math.floorMod(seed, 5L); // 5..9
			StringBuilder out = new StringBuilder(1 + raw.length * 3 + (raw.length / Math.max(1, group)));
			out.append(WIRE_CHUNK_PREFIX_DECIMAL);
			for (int i = 0; i < raw.length; i++) {
				if (i > 0 && (i % group) == 0) {
					out.append(WIRE_CHUNK_DECIMAL_SEPARATOR);
				}
				int v = raw[i] & 0xFF;
				out.append((char) ('0' + (v / 100)));
				out.append((char) ('0' + ((v / 10) % 10)));
				out.append((char) ('0' + (v % 10)));
			}
			return out.toString();
		}
		if (WIRE_CHUNK_PREFIX_HEX.equals(prefix)) {
			StringBuilder out = new StringBuilder(1 + raw.length * 2);
			out.append(WIRE_CHUNK_PREFIX_HEX);
			for (byte b : raw) {
				out.append(HEX_ALPHABET[(b >>> 4) & 0xF]);
				out.append(HEX_ALPHABET[b & 0xF]);
			}
			return out.toString();
		}
		// Default: Unicode base64-style payload (Minecraft-safe CJK codepoints).
		// This keeps wire text away from latin word-like patterns that can trigger false moderation checks.
		StringBuilder out = new StringBuilder(1 + estimateUnicodeWireLength(raw.length));
		out.append(WIRE_CHUNK_PREFIX_SAFE);
		out.append(encodeWireUnicodePayload(raw));
		return out.toString();
	}

	private static String decodeWireChunk(String wireChunk) {
		if (wireChunk == null || wireChunk.isEmpty()) {
			return "";
		}
		String normalized = wireChunk;
		char prefix = wireChunk.charAt(0);
		if (prefix >= 'a' && prefix <= 'z') {
			prefix = Character.toUpperCase(prefix);
			normalized = prefix + wireChunk.substring(1);
		}
		if (normalized.startsWith(WIRE_CHUNK_PREFIX_PLAIN)) {
			return normalized.substring(1);
		}
		if (normalized.startsWith(WIRE_CHUNK_PREFIX_SHIELDED)) {
			return normalized.substring(1).replace(String.valueOf(WIRE_CHUNK_SHIELD_SEPARATOR), "");
		}
		if (normalized.startsWith(WIRE_CHUNK_PREFIX_SAFE)) {
			String safe = normalized.substring(1);
			if (safe.isEmpty()) {
				return "";
			}
			String compact = safe.replace(String.valueOf(WIRE_CHUNK_SAFE_SEPARATOR), "");
			// Backward compatibility: older builds encoded "U" chunks as grouped hex.
			boolean looksLegacyHex = true;
			for (int i = 0; i < compact.length(); i++) {
				char c = compact.charAt(i);
				if (Character.digit(c, 16) < 0) {
					looksLegacyHex = false;
					break;
				}
			}
			if (looksLegacyHex) {
				int len = compact.length();
				if ((len & 1) != 0) {
					return "";
				}
				byte[] out = new byte[len / 2];
				for (int i = 0; i < len; i += 2) {
					int hi = Character.digit(compact.charAt(i), 16);
					int lo = Character.digit(compact.charAt(i + 1), 16);
					if (hi < 0 || lo < 0) {
						return "";
					}
					out[i / 2] = (byte) ((hi << 4) | lo);
				}
				return new String(out, StandardCharsets.UTF_8);
			}
			byte[] out = decodeWireUnicodePayload(compact);
			if (out == null) {
				return "";
			}
			return new String(out, StandardCharsets.UTF_8);
		}
		if (normalized.startsWith(WIRE_CHUNK_PREFIX_DECIMAL)) {
			String dec = normalized.substring(1);
			if (dec.isEmpty()) {
				return "";
			}
			String compact = dec
				.replace(String.valueOf(WIRE_CHUNK_DECIMAL_SEPARATOR), "")
				.replace(String.valueOf(WIRE_CHUNK_SAFE_SEPARATOR), "")
				.replace(" ", "");
			int len = compact.length();
			if (len % 3 != 0) {
				return "";
			}
			byte[] out = new byte[len / 3];
			for (int i = 0; i < len; i += 3) {
				String triplet = compact.substring(i, i + 3);
				int value;
				try {
					value = Integer.parseInt(triplet, 10);
				} catch (Exception ignored) {
					return "";
				}
				if (value < 0 || value > 255) {
					return "";
				}
				out[i / 3] = (byte) value;
			}
			return new String(out, StandardCharsets.UTF_8);
		}
		if (normalized.startsWith(WIRE_CHUNK_PREFIX_HEX)) {
			String hex = normalized.substring(1);
			if (hex.isEmpty()) {
				return "";
			}
			int len = hex.length();
			if ((len & 1) != 0) {
				return "";
			}
			byte[] out = new byte[len / 2];
			for (int i = 0; i < len; i += 2) {
				int hi = Character.digit(hex.charAt(i), 16);
				int lo = Character.digit(hex.charAt(i + 1), 16);
				if (hi < 0 || lo < 0) {
					return "";
				}
				out[i / 2] = (byte) ((hi << 4) | lo);
			}
			return new String(out, StandardCharsets.UTF_8);
		}
		// Backward fallback for malformed/mutated chunks.
		if (wireChunk.startsWith(WIRE_CHUNK_PREFIX_PLAIN)) {
			return wireChunk.substring(1);
		}
		if (wireChunk.startsWith(WIRE_CHUNK_PREFIX_SHIELDED)) {
			return wireChunk.substring(1).replace(String.valueOf(WIRE_CHUNK_SHIELD_SEPARATOR), "");
		}
		return wireChunk;
	}

	private static int estimateUnicodeWireLength(int rawBytes) {
		if (rawBytes <= 0) {
			return 0;
		}
		return (rawBytes * 4 + 2) / 3;
	}

	private static String encodeWireUnicodePayload(byte[] raw) {
		if (raw == null || raw.length == 0) {
			return "";
		}
		StringBuilder out = new StringBuilder(estimateUnicodeWireLength(raw.length));
		int bitBuffer = 0;
		int bitCount = 0;
		for (byte b : raw) {
			bitBuffer = (bitBuffer << 8) | (b & 0xFF);
			bitCount += 8;
			while (bitCount >= 6) {
				bitCount -= 6;
				int idx = (bitBuffer >>> bitCount) & 0x3F;
				out.append((char) (WIRE_UNICODE_BASE + idx));
			}
		}
		if (bitCount > 0) {
			int idx = (bitBuffer << (6 - bitCount)) & 0x3F;
			out.append((char) (WIRE_UNICODE_BASE + idx));
		}
		return out.toString();
	}

	private static byte[] decodeWireUnicodePayload(String encoded) {
		if (encoded == null || encoded.isEmpty()) {
			return new byte[0];
		}
		ByteBuffer out = ByteBuffer.allocate((encoded.length() * 3 + 3) / 4 + 4);
		int bitBuffer = 0;
		int bitCount = 0;
		for (int i = 0; i < encoded.length(); i++) {
			char c = encoded.charAt(i);
			int idx = c < WIRE_UNICODE_LOOKUP.length ? WIRE_UNICODE_LOOKUP[c] : -1;
			if (idx < 0) {
				return null;
			}
			bitBuffer = (bitBuffer << 6) | (idx & 0x3F);
			bitCount += 6;
			while (bitCount >= 8) {
				bitCount -= 8;
				out.put((byte) ((bitBuffer >>> bitCount) & 0xFF));
			}
		}
		byte[] data = new byte[out.position()];
		out.flip();
		out.get(data);
		return data;
	}

	private static String resolveLocalNodeId(Minecraft mc) {
		try {
			if (mc != null && mc.getUser() != null && mc.getUser().getProfileId() != null) {
				String rawHex = mc.getUser().getProfileId().toString().replace("-", "").toUpperCase(Locale.ROOT);
				String rawDec = new BigInteger(rawHex, 16).toString();
				return rawDec.length() > 10 ? rawDec.substring(rawDec.length() - 10) : rawDec;
			}
			if (mc != null && mc.player != null && mc.player.getUUID() != null) {
				String rawHex = mc.player.getUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
				String rawDec = new BigInteger(rawHex, 16).toString();
				return rawDec.length() > 10 ? rawDec.substring(rawDec.length() - 10) : rawDec;
			}
		} catch (Throwable ignored) {
		}
		String rawHex = UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
		String rawDec;
		try {
			rawDec = new BigInteger(rawHex, 16).toString();
		} catch (Throwable ignored) {
			rawDec = Long.toUnsignedString(System.nanoTime());
		}
		return rawDec.length() > 10 ? rawDec.substring(rawDec.length() - 10) : rawDec;
	}

	private static String managedLocalId(String ownerNodeId, String remoteId) {
		String rid = toSyncRemoteId(remoteId != null ? remoteId : UUID.randomUUID().toString());
		return MANAGED_ID_PREFIX + rid;
	}

	private static String localIdFromRemoteId(String remoteId) {
		return MANAGED_ID_PREFIX + toSyncRemoteId(remoteId);
	}

	private static String toSyncRemoteIdOrNull(String localId) {
		if (localId == null || localId.isBlank()) {
			return null;
		}
		if (!localId.startsWith(MANAGED_ID_PREFIX)) {
			return localId;
		}
		String raw = localId.substring(MANAGED_ID_PREFIX.length());
		int colon = raw.indexOf(':');
		if (colon >= 0 && colon + 1 < raw.length()) {
			String resolved = raw.substring(colon + 1);
			return resolved.isBlank() ? null : resolved;
		}
		return raw.isBlank() ? null : raw;
	}

	private static String toSyncRemoteId(String localId) {
		String resolved = toSyncRemoteIdOrNull(localId);
		return resolved != null ? resolved : UUID.randomUUID().toString();
	}

	private static String displayName(Waypoint.Type type, String name, int x, int y, int z) {
		if (name != null && !name.isBlank()) {
			return name;
		}
		if (type == Waypoint.Type.CLUMP) {
			return "Clump";
		}
		if (type == Waypoint.Type.GROUP) {
			return "Group";
		}
		return "(" + x + ", " + y + ", " + z + ")";
	}

	private static String buildCreatedChangeSummary(Waypoint.Type type) {
		if (type == Waypoint.Type.CLUMP) {
			return "Created clump";
		}
		if (type == Waypoint.Type.GROUP) {
			return "Created group";
		}
		if (type == Waypoint.Type.FOLDER) {
			return "Created folder";
		}
		return "Created";
	}

	private static String buildChangeSummary(SyncItem previous, SyncItem current, ClumpDeltaPayload clumpDelta) {
		if (previous == null || current == null) {
			return current != null ? buildCreatedChangeSummary(current.type) : "Updated";
		}
		String parentSummary = buildParentChangeSummary(previous.parentGroupRemoteId, current.parentGroupRemoteId);
		if (parentSummary != null) {
			return parentSummary;
		}
		if (previous.x != current.x || previous.y != current.y || previous.z != current.z) {
			return "Adjusted coordinates";
		}
		String clumpSummary = buildClumpChangeSummary(clumpDelta);
		if (clumpSummary != null) {
			return clumpSummary;
		}
		if (!java.util.Objects.equals(previous.name, current.name)) {
			return "Changed name";
		}
		if (previous.color != current.color) {
			return "Changed color";
		}
		if (previous.renderThroughWallsState != current.renderThroughWallsState) {
			if (current.renderThroughWallsState > 0) {
				return "Enabled Render Through Walls";
			}
			if (current.renderThroughWallsState == 0) {
				return "Disabled Render Through Walls";
			}
			return "Reset Render Through Walls";
		}
		String displaySummary = buildDisplayModeChangeSummary(previous.displayMode, current.displayMode);
		if (displaySummary != null) {
			return displaySummary;
		}
		if (previous.labelType != current.labelType) {
			return "Set label type to " + formatLabelType(current.labelType);
		}
		if (!java.util.Objects.equals(previous.iconId, current.iconId)) {
			String iconName = formatIconName(current.iconId);
			if (current.labelType == Waypoint.LabelType.ICON) {
				return "Set label icon to " + iconName;
			}
			return "Changed icon to " + iconName;
		}
		if (previous.iconLabelMode != current.iconLabelMode) {
			return "Set icon label mode to " + formatIconLabelMode(current.iconLabelMode);
		}
		if (previous.hidden != current.hidden) {
			return current.hidden ? "Hidden waypoint" : "Shown waypoint";
		}
		if (previous.groupCollapseDistanceCm != current.groupCollapseDistanceCm) {
			return "Adjusted collapse distance";
		}
		return "Updated";
	}

	private static String buildClumpChangeSummary(ClumpDeltaPayload clumpDelta) {
		if (clumpDelta == null || clumpDelta.isEmpty()) {
			return null;
		}
		int addCount = countOffsetEntries(clumpDelta.addOffsets);
		int removeCount = countOffsetEntries(clumpDelta.removeOffsets);
		if (addCount > 0 && removeCount <= 0) {
			return addCount == 1 ? "Added to clump" : "Added blocks to clump";
		}
		if (removeCount > 0 && addCount <= 0) {
			return removeCount == 1 ? "Removed from clump" : "Removed blocks from clump";
		}
		if (addCount > 0 || removeCount > 0) {
			return "Edited clump";
		}
		return null;
	}

	private static int countOffsetEntries(String offsets) {
		if (offsets == null || offsets.isBlank() || SAFE_EMPTY.equals(offsets) || "-".equals(offsets)) {
			return 0;
		}
		return decodeClumpOffsets(offsets).size();
	}

	private static String buildDisplayModeChangeSummary(Waypoint.DisplayMode previous, Waypoint.DisplayMode current) {
		if (previous == null || current == null || previous == current) {
			return null;
		}
		if (previous.includesLabel() != current.includesLabel() && previous.includesBlock() == current.includesBlock()) {
			return current.includesLabel() ? "Enabled label" : "Disabled label";
		}
		if (previous.includesBlock() != current.includesBlock() && previous.includesLabel() == current.includesLabel()) {
			return current.includesBlock() ? "Enabled block" : "Disabled block";
		}
		if (current.includesLabel() && current.includesBlock()) {
			return "Enabled label and block";
		}
		if (!current.includesLabel() && !current.includesBlock()) {
			return "Hidden label and block";
		}
		return "Changed display mode";
	}

	private static String buildParentChangeSummary(String previousParentRemoteId, String currentParentRemoteId) {
		boolean hadParent = previousParentRemoteId != null && !previousParentRemoteId.isBlank();
		boolean hasParent = currentParentRemoteId != null && !currentParentRemoteId.isBlank();
		if (!hadParent && hasParent) {
			return "Added to group";
		}
		if (hadParent && !hasParent) {
			return "Moved to Party Link";
		}
		if (hadParent && hasParent && !java.util.Objects.equals(previousParentRemoteId, currentParentRemoteId)) {
			return "Moved to another group";
		}
		return null;
	}

	private static String formatLabelType(Waypoint.LabelType labelType) {
		if (labelType == null) {
			return "Default";
		}
		return switch (labelType) {
			case NONE -> "None";
			case TEXT -> "Text";
			case ICON -> "Icon";
			case INITIAL -> "Initial";
		};
	}

	private static String formatIconLabelMode(Waypoint.IconLabelMode iconLabelMode) {
		if (iconLabelMode == null) {
			return "Default";
		}
		return switch (iconLabelMode) {
			case BLOCK -> "Block";
			case FIRST_LETTER -> "Initial";
		};
	}

	private static String formatIconName(String iconId) {
		String iconName = WaypointIcons.displayName(iconId);
		return (iconName != null && !iconName.isBlank()) ? iconName : "icon";
	}

	private static int encodeRenderThroughWallsState(Waypoint waypoint) {
		if (waypoint == null || !waypoint.hasRenderThroughWallsOverride()) {
			return -1;
		}
		Boolean value = waypoint.getRenderThroughWallsOverride();
		return Boolean.TRUE.equals(value) ? 1 : 0;
	}

	private static String encodeRenderThroughWallsToken(int value) {
		if (value > 0) {
			return "1";
		}
		if (value == 0) {
			return "0";
		}
		return SAFE_EMPTY;
	}

	private static int decodeRenderThroughWallsToken(String token) {
		if (token == null || token.isBlank() || SAFE_EMPTY.equals(token)) {
			return -1;
		}
		return "1".equals(token) ? 1 : ("0".equals(token) ? 0 : -1);
	}

	private static void applyRenderThroughWallsState(Waypoint waypoint, int state) {
		if (waypoint == null) {
			return;
		}
		if (state > 0) {
			waypoint.setRenderThroughWallsOverride(Boolean.TRUE);
		} else if (state == 0) {
			waypoint.setRenderThroughWallsOverride(Boolean.FALSE);
		} else {
			waypoint.clearRenderThroughWallsOverride();
		}
	}

	private void emitTypedNotifications(
		String verb,
		Map<Waypoint.Type, Integer> counts,
		Map<Waypoint.Type, String> samples,
		Map<Waypoint.Type, String> details
	) {
		if (counts == null || counts.isEmpty()) {
			return;
		}
		emitTypedNotification(verb, Waypoint.Type.GROUP, counts.get(Waypoint.Type.GROUP), samples, details);
		emitTypedNotification(verb, Waypoint.Type.CLUMP, counts.get(Waypoint.Type.CLUMP), samples, details);
		emitTypedNotification(verb, Waypoint.Type.NORMAL, counts.get(Waypoint.Type.NORMAL), samples, details);
	}

	private void emitTypedNotification(
		String verb,
		Waypoint.Type type,
		Integer countObj,
		Map<Waypoint.Type, String> samples,
		Map<Waypoint.Type, String> details
	) {
		int count = countObj != null ? countObj.intValue() : 0;
		if (count <= 0) {
			return;
		}
		String noun = typeNoun(type, count);
		String sample = samples != null ? samples.get(type) : null;
		String detail = details != null ? details.get(type) : null;
		StringBuilder msg = new StringBuilder();
		msg.append(verb).append(' ').append(noun);
		if (sample != null && !sample.isBlank()) {
			msg.append(" \"").append(sample).append('"');
		}
		if (detail != null && !detail.isBlank()) {
			msg.append(": ").append(detail);
		}
		if (count > 1) {
			msg.append(" +").append(count - 1).append(" more");
		}
		msg.append('.');
		notifyClient(msg.toString());
	}

	private void emitRemovedNotifications(String verb, Map<Waypoint.Type, Integer> removedByType) {
		if (removedByType == null || removedByType.isEmpty()) {
			return;
		}
		for (Waypoint.Type type : List.of(Waypoint.Type.GROUP, Waypoint.Type.CLUMP, Waypoint.Type.NORMAL)) {
			int count = removedByType.getOrDefault(type, 0);
			if (count <= 0) {
				continue;
			}
			notifyClient((verb != null ? verb : "Removed") + " " + count + " " + typeNoun(type, count) + ".");
		}
	}

	private static String typeNoun(Waypoint.Type type, int count) {
		boolean plural = count != 1;
		if (type == Waypoint.Type.GROUP) {
			return plural ? "groups" : "group";
		}
		if (type == Waypoint.Type.CLUMP) {
			return plural ? "clumps" : "clump";
		}
		return plural ? "waypoints" : "waypoint";
	}

	private static String typeCode(Waypoint.Type type) {
		return switch (type) {
			case GROUP -> "G";
			case CLUMP -> "C";
			default -> "N";
		};
	}

	private static Waypoint.Type parseTypeCode(String code) {
		if (code == null || code.isBlank()) {
			return null;
		}
		code = code.toUpperCase(Locale.ROOT);
		if ("G".equals(code)) {
			return Waypoint.Type.GROUP;
		}
		if ("C".equals(code)) {
			return Waypoint.Type.CLUMP;
		}
		if ("N".equals(code)) {
			return Waypoint.Type.NORMAL;
		}
		return null;
	}

	private static Waypoint.DisplayMode parseDisplayMode(int ord) {
		Waypoint.DisplayMode[] all = Waypoint.DisplayMode.values();
		if (ord < 0 || ord >= all.length) {
			return Waypoint.DisplayMode.BOTH;
		}
		return all[ord];
	}

	private static Waypoint.LabelType parseLabelType(int ord) {
		Waypoint.LabelType[] all = Waypoint.LabelType.values();
		if (ord < 0 || ord >= all.length) {
			return Waypoint.LabelType.INITIAL;
		}
		return all[ord];
	}

	private static Waypoint.IconLabelMode parseIconLabelMode(int ord) {
		Waypoint.IconLabelMode[] all = Waypoint.IconLabelMode.values();
		if (ord < 0 || ord >= all.length) {
			return Waypoint.IconLabelMode.BLOCK;
		}
		return all[ord];
	}

	private static int parseInt(String raw, int fallback) {
		try {
			return Integer.parseInt(raw);
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static int parseInt(String raw, int fallback, int radix) {
		try {
			return Integer.parseInt(raw, radix);
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static long parseLong(String raw, long fallback) {
		try {
			return Long.parseLong(raw);
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static String encodeString(String value) {
		String safe = value != null ? value : "";
		if (safe.isEmpty()) {
			return "_";
		}
		return Base64.getUrlEncoder().withoutPadding().encodeToString(safe.getBytes(StandardCharsets.UTF_8));
	}

	private static String decodeString(String encoded) {
		if (encoded == null || encoded.isBlank() || "_".equals(encoded)) {
			return "";
		}
		try {
			byte[] bytes = Base64.getUrlDecoder().decode(encoded);
			return new String(bytes, StandardCharsets.UTF_8);
		} catch (Exception ignored) {
			return "";
		}
	}

	private static String escape(String raw) {
		if (raw == null) {
			return "";
		}
		return raw.replace("%", "%25").replace("|", "%7C");
	}

	private static String unescape(String raw) {
		if (raw == null) {
			return "";
		}
		return raw.replace("%7C", "|").replace("%25", "%");
	}

	private static void notifyClientAlways(String msg) {
		notifyClientInternal(msg, true);
	}

	private static void notifyClient(String msg) {
		notifyClientInternal(msg, false);
	}

	private static void notifyClientInternal(String msg, boolean bypassHideSetting) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || msg == null || msg.isBlank()) {
			return;
		}
		WwConfig cfg = wWaypointsClient.getConfig();
		if (!bypassHideSetting && cfg != null && cfg.partyLinkHidePayloads) {
			return;
		}
		Component line = Component.literal("[Party Link] ").withStyle(style -> style.withColor(PARTY_LINK_CHAT_COLOR))
			.append(Component.literal(msg).withStyle(ChatFormatting.GRAY));
		displayClientMessage(line);
	}

	private static void displayClientMessage(Component line) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null || line == null) {
			return;
		}
		if (mc.getChatListener() != null) {
			mc.getChatListener().handleSystemMessage(line, false);
			return;
		}
		mc.player.sendSystemMessage(line);
	}

	private void logEvent(String text) {
		// Release build: Party Link diagnostics are disabled.
	}

	private void addDoctorEvent(String type, int lane, long seq, int actor, String op, String item, String reason) {
		// Release build: Party Link diagnostics are disabled.
	}

	private void recordSkip(String reason) {
		String safe = reason != null ? reason : "";
		if (!safe.equals(lastSkipReason)) {
			lastSkipReason = safe;
			if (!safe.isBlank()) {
				logEvent("skip=" + safe);
			}
		}
	}

	private boolean hasActiveSession() {
		return activeSessionId != null && !activeSessionId.isBlank();
	}

	public boolean isSessionActive() {
		return hasActiveSession();
	}

	public String getSessionModeLabel() {
		return isAutoMode() ? "AUTO" : "MANUAL";
	}

	private String sanitizeSessionId(String sessionId) {
		if (sessionId == null) {
			return "";
		}
		String raw = sessionId.trim().toUpperCase(Locale.ROOT);
		if (raw.isEmpty()) {
			return "";
		}
		StringBuilder out = new StringBuilder(raw.length());
		for (int i = 0; i < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c >= 'A' && c <= 'Z') {
				out.append(c);
			} else if (c >= '0' && c <= '9') {
				out.append(c);
			}
		}
		if (out.length() > 16) {
			return out.substring(0, 16);
		}
		return out.toString();
	}

	private boolean shouldNotifyReceiveChat() {
		return false;
	}

	private boolean shouldPlayReceiveSounds() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return false;
		}
		return cfg.partyLinkReceiveSoundNotifications;
	}

	private void playNotifyDing() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null) {
			return;
		}
		try {
			var refOpt = BuiltInRegistries.SOUND_EVENT.get(Identifier.fromNamespaceAndPath("minecraft", "block.note_block.pling"));
			if (refOpt != null && refOpt.isPresent()) {
				SoundEvent snd = refOpt.get().value();
				if (snd != null) {
					mc.player.playSound(snd, 0.7f, 1.25f);
				}
			}
		} catch (Throwable ignored) {
		}
	}

	private void playNotifyMinor() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null) {
			return;
		}
		try {
			var refOpt = BuiltInRegistries.SOUND_EVENT.get(Identifier.fromNamespaceAndPath("minecraft", "block.note_block.hat"));
			if (refOpt != null && refOpt.isPresent()) {
				SoundEvent snd = refOpt.get().value();
				if (snd != null) {
					mc.player.playSound(snd, 0.35f, 1.8f);
				}
			}
		} catch (Throwable ignored) {
		}
	}

	private void playNotifyMajor() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null) {
			return;
		}
		try {
			var refOpt = BuiltInRegistries.SOUND_EVENT.get(Identifier.fromNamespaceAndPath("minecraft", "entity.experience_orb.pickup"));
			if (refOpt != null && refOpt.isPresent()) {
				SoundEvent snd = refOpt.get().value();
				if (snd != null) {
					mc.player.playSound(snd, 0.85f, 1.0f);
				}
			}
		} catch (Throwable ignored) {
		}
	}

	private void playNotifyTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null) {
			return;
		}
		try {
			var refOpt = BuiltInRegistries.SOUND_EVENT.get(Identifier.fromNamespaceAndPath("minecraft", "block.note_block.hat"));
			if (refOpt != null && refOpt.isPresent()) {
				SoundEvent snd = refOpt.get().value();
				if (snd != null) {
					mc.player.playSound(snd, 0.35f, 1.6f);
				}
			}
		} catch (Throwable ignored) {
		}
	}

	private void playNotifyComplete() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.player == null) {
			return;
		}
		try {
			var refOpt = BuiltInRegistries.SOUND_EVENT.get(Identifier.fromNamespaceAndPath("minecraft", "entity.experience_orb.pickup"));
			if (refOpt != null && refOpt.isPresent()) {
				SoundEvent snd = refOpt.get().value();
				if (snd != null) {
					mc.player.playSound(snd, 0.75f, 1.1f);
				}
			}
		} catch (Throwable ignored) {
		}
	}

	private boolean isPartyLinkDimensionAllowed(Minecraft mc) {
		if (mc == null || mc.level == null) {
			recordSkip("no_world");
			return false;
		}
		String rawId = null;
		try {
			rawId = mc.level.dimension().identifier().toString();
		} catch (Throwable ignored) {
		}
		String canonical = canonicalizeDimensionId(rawId);
		if ("minecraft:overworld".equals(canonical) || mc.level.dimension().equals(Level.OVERWORLD)) {
			return true;
		}
		recordSkip("wrong_dimension:" + (rawId != null ? rawId : mc.level.dimension()));
		return false;
	}

	private static String canonicalizeDimensionId(String raw) {
		if (raw == null || raw.isBlank()) {
			return "minecraft:unknown";
		}
		String id = raw.trim().toLowerCase(Locale.ROOT);
		if ("minecraft:game_world".equals(id) || id.endsWith(":game_world") || "minecraft:overworld".equals(id)) {
			return "minecraft:overworld";
		}
		if ("minecraft:game_nether".equals(id) || id.endsWith(":game_nether") || "minecraft:nether".equals(id) || "minecraft:the_nether".equals(id)) {
			return "minecraft:the_nether";
		}
		if ("minecraft:game_end".equals(id) || id.endsWith(":game_end") || "minecraft:end".equals(id) || "minecraft:the_end".equals(id)) {
			return "minecraft:the_end";
		}
		// Unknown dimension ids must NOT be treated as overworld. Doing so can cause a dimension swap (e.g. Nether)
		// to look like "Party Link emptied", which then broadcasts mass deletes/clears to peers.
		return id;
	}

	private long requiredChatCooldownMs() {
		long now = System.currentTimeMillis();
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return CHAT_COOLDOWN_NON_MS;
		}
		WwConfig.PartyLinkCooldownMode mode = cfg.partyLinkCooldownMode != null
			? cfg.partyLinkCooldownMode
			: (cfg.partyLinkRankVip ? WwConfig.PartyLinkCooldownMode.VIP : WwConfig.PartyLinkCooldownMode.NON);
		boolean vipFastShortBurst = isVipFastShortBurstActive();
		boolean vipFastLargeQueue = isVipFastLargeQueueActive();
		long base = switch (mode) {
			case VIP -> CHAT_COOLDOWN_VIP_MS;
			case VIP_FAST -> vipFastLargeQueue
				? CHAT_COOLDOWN_VIP_FAST_LARGE_QUEUE_MS
				: (vipFastShortBurst ? CHAT_COOLDOWN_VIP_FAST_SHORT_MS : CHAT_COOLDOWN_VIP_FAST_MEDIUM_MS);
			case CUSTOM, NON -> CHAT_COOLDOWN_NON_MS + nonCooldownJitterMs;
		};
		if (mode == WwConfig.PartyLinkCooldownMode.VIP_FAST && now < vipFastSafetyPenaltyUntilMs) {
			base = Math.max(base, CHAT_COOLDOWN_VIP_FAST_PENALTY_MS);
		}
		// Adaptive safety: if the user just chatted, avoid colliding with server anti-spam checks.
		if (!vipFastShortBurst && lastUserChatAtMs > 0L && now - lastUserChatAtMs < CHAT_COOLDOWN_RECENT_USER_CHAT_MS) {
			base = Math.max(base, CHAT_COOLDOWN_NON_MS);
		}
		// Adaptive burst pacing for VIP fast when payloads are flowing back-to-back.
		if (mode == WwConfig.PartyLinkCooldownMode.VIP_FAST && !vipFastShortBurst && lastTxAtMs > 0L && now - lastTxAtMs < CHAT_COOLDOWN_BURST_SAFETY_MS) {
			base = Math.max(base, CHAT_COOLDOWN_BURST_SAFETY_MS);
		}
		return base;
	}

	private WwConfig.PartyLinkCooldownMode currentCooldownMode() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return WwConfig.PartyLinkCooldownMode.NON;
		}
		WwConfig.PartyLinkCooldownMode mode = cfg.partyLinkCooldownMode != null
			? cfg.partyLinkCooldownMode
			: (cfg.partyLinkRankVip ? WwConfig.PartyLinkCooldownMode.VIP : WwConfig.PartyLinkCooldownMode.NON);
		if (mode == WwConfig.PartyLinkCooldownMode.VIP_FAST && vipFastDisabledForSession) {
			return WwConfig.PartyLinkCooldownMode.VIP;
		}
		return mode;
	}

	private boolean isVipFastBurstGuardActive(long now) {
		if (currentCooldownMode() != WwConfig.PartyLinkCooldownMode.VIP_FAST) {
			return false;
		}
		return vipFastBurstGuardUntilMs > now;
	}

	private void recordVipFastSend(long now) {
		if (currentCooldownMode() != WwConfig.PartyLinkCooldownMode.VIP_FAST) {
			vipFastBurstWindowStartMs = 0L;
			vipFastBurstSentCount = 0;
			vipFastBurstGuardUntilMs = 0L;
			return;
		}
		if (isVipFastBurstActiveByQueueSize()) {
			if (vipFastBurstWindowStartMs <= 0L || now - vipFastBurstWindowStartMs > VIP_FAST_BURST_WINDOW_MS) {
				vipFastBurstWindowStartMs = now;
				vipFastBurstSentCount = 0;
			}
			vipFastBurstSentCount++;
			if (vipFastBurstSentCount >= VIP_FAST_INSTANT_BURST_CAP) {
				vipFastBurstGuardUntilMs = now + VIP_FAST_BURST_GUARD_MS;
				vipFastBurstWindowStartMs = 0L;
				vipFastBurstSentCount = 0;
				logEvent("VIP_FAST guard armed for " + VIP_FAST_BURST_GUARD_MS + "ms");
			}
		}
	}

	private long requiredChunkIntervalMs() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return CHUNK_INTERVAL_MS;
		}
		WwConfig.PartyLinkCooldownMode mode = cfg.partyLinkCooldownMode != null
			? cfg.partyLinkCooldownMode
			: (cfg.partyLinkRankVip ? WwConfig.PartyLinkCooldownMode.VIP : WwConfig.PartyLinkCooldownMode.NON);
		if (mode == WwConfig.PartyLinkCooldownMode.VIP_FAST && isVipFastShortBurstActive()) {
			return CHUNK_INTERVAL_VIP_FAST_SHORT_MS;
		}
		return CHUNK_INTERVAL_MS;
	}

	private boolean isVipFastShortBurstActive() {
		long now = System.currentTimeMillis();
		return currentCooldownMode() == WwConfig.PartyLinkCooldownMode.VIP_FAST
			&& !isVipFastBurstGuardActive(now)
			&& !isVipFastReconnectGuardActive(now)
			&& !isVipFastLargeQueueActive()
			&& totalInflightCount() <= 0
			&& nonConsecutiveRejects <= 0
			&& (lastRejectAtMs <= 0L || now - lastRejectAtMs > 10_000L)
			&& isVipFastBurstActiveByQueueSize();
	}

	private boolean isVipFastReconnectGuardActive(long now) {
		return vipFastReconnectGuardUntilMs > now;
	}

	private boolean isVipFastBurstActiveByQueueSize() {
		int pending = pendingPayloadCountForCooldown();
		return pending > 0 && pending <= VIP_FAST_BURST_ELIGIBLE_MAX_PENDING;
	}

	private boolean isVipFastLargeQueueActive() {
		if (outgoingIndex < outgoingChunks.size()) {
			return progressTotalChunks >= VIP_FAST_LARGE_QUEUE_MIN_CHUNKS;
		}
		if (progressActive && progressTotalChunks > 0) {
			return progressTotalChunks >= VIP_FAST_LARGE_QUEUE_MIN_CHUNKS;
		}
		return totalControlQueueSize() >= VIP_FAST_LARGE_QUEUE_MIN_CHUNKS;
	}

	private boolean canSendNow(long now) {
		return now >= nextSendGateMs(now);
	}

	private boolean canSendLaneNow(int lane, long now) {
		if (!isKnownLane(lane) || lane == COMPACT_LANE_FOREGROUND) {
			return true;
		}
		return now >= laneNextSendAtMs[lane];
	}

	private long requiredLaneCooldownMs(int lane, String payloadType, long now) {
		long base = requiredChatCooldownMs();
		if (!isKnownLane(lane) || lane == COMPACT_LANE_FOREGROUND) {
			return base;
		}
		WwConfig.PartyLinkCooldownMode mode = currentCooldownMode();
		long floor = mode == WwConfig.PartyLinkCooldownMode.NON
			? CHAT_COOLDOWN_NON_MS + nonCooldownJitterMs
			: CHAT_COOLDOWN_VIP_MS;
		long gap = Math.max(base, floor);
		boolean syncLike = TYPE_SYNC.equals(payloadType)
			|| TYPE_SYNC_DELTA.equals(payloadType)
			|| TYPE_OPS.equals(payloadType);
		if (mode == WwConfig.PartyLinkCooldownMode.VIP_FAST && lane != COMPACT_LANE_FOREGROUND) {
			// VIP-fast is still allowed to burst foreground edits, but repair/sync traffic must stay on safer pacing.
			gap = Math.max(gap, CHAT_COOLDOWN_VIP_MS);
		}
		if (syncLike) {
			gap = Math.max(gap, SYNC_LANE_MIN_GAP_MS);
		}
		if (syncLike && mode == WwConfig.PartyLinkCooldownMode.VIP_FAST) {
			gap = Math.max(gap, CHAT_COOLDOWN_VIP_FAST_PENALTY_MS);
		}
		if (syncLike && (isTransportUnstableRejectReason(lastRejectReason) || now < resendSuspendUntilMs || nonConsecutiveRejects > 0)) {
			gap = Math.max(gap, SYNC_LANE_REJECT_GAP_MS);
		}
		if (syncLike && ("kicked_spam".equals(lastRejectReason) || "too_fast".equals(lastRejectReason) || "chat_unavailable".equals(lastRejectReason))) {
			gap = Math.max(gap, 3_000L);
		}
		return gap;
	}

	private void noteLaneSend(int lane, String payloadType, long now) {
		if (!isKnownLane(lane) || lane == COMPACT_LANE_FOREGROUND) {
			return;
		}
		long gap = requiredLaneCooldownMs(lane, payloadType, now);
		laneNextSendAtMs[lane] = Math.max(laneNextSendAtMs[lane], now + gap);
	}

	private long nextSendGateMs(long now) {
		long gate = Math.max(nextSendAtMs, minAttemptGapGate(now));
		gate = Math.max(gate, pendingLaneGateMs());
		if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.NON) {
			gate = Math.max(gate, nonRetryBackoffUntilMs);
		}
		if (isVipFastBurstGuardActive(now)) {
			gate = Math.max(gate, vipFastBurstGuardUntilMs);
		}
		return gate;
	}

	private long pendingLaneGateMs() {
		if (outgoingIndex < outgoingChunks.size()) {
			return laneNextSendAtMs[COMPACT_LANE_BACKGROUND];
		}
		String nextPayload = peekNextControlPayload();
		if (nextPayload == null || nextPayload.isBlank()) {
			return 0L;
		}
		int lane = laneForPayload(nextPayload, false);
		if (!isKnownLane(lane) || lane == COMPACT_LANE_FOREGROUND) {
			return 0L;
		}
		return laneNextSendAtMs[lane];
	}

	private void maybeAcceptPendingSend(long now) {
		if (!pendingAcceptance || now < pendingAcceptanceUntilMs) {
			return;
		}
		if (lastRejectAtMs > 0L && now - lastRejectAtMs < Math.max(1_200L, requiredChatCooldownMs() / 2L)) {
			return;
		}
		pendingAcceptance = false;
		pendingAcceptanceUntilMs = 0L;
		pendingAcceptanceLane = -1;
		pendingAcceptanceSeq = -1L;
		lastAcceptedSendAtMs = Math.max(lastAcceptedSendAtMs, now);
		nextSendAtMs = Math.max(nextSendAtMs, now + requiredChatCooldownMs());
		if (currentCooldownMode() == WwConfig.PartyLinkCooldownMode.NON) {
			nonConsecutiveRejects = 0;
			nonRetryBackoffUntilMs = 0L;
		}
		pendingSessionStartValidation = false;
		pendingSessionStartAtMs = 0L;
		pendingSessionStartUntilMs = 0L;
		addDoctorEvent("TX_ACCEPT", -1, -1L, localActorCode, "", "", "heuristic");
	}

	private void clearRxLaneBuffersForReconnect() {
		for (Map<Integer, CompactLaneRxState> byActor : compactRxByLaneByActor.values()) {
			if (byActor == null || byActor.isEmpty()) {
				continue;
			}
			for (CompactLaneRxState lane : byActor.values()) {
				if (lane == null) {
					continue;
				}
				lane.buffered.clear();
				lane.ackDirty = true;
				lane.gapExpectedSeq = 0L;
				lane.gapSinceMs = 0L;
			}
		}
	}

	private void maybeFinalizePendingSessionStart(long now) {
		if (!pendingSessionStartValidation) {
			return;
		}
		if (!hasActiveSession()) {
			pendingSessionStartValidation = false;
			pendingSessionStartAtMs = 0L;
			pendingSessionStartUntilMs = 0L;
			return;
		}
		if (pendingSessionStartUntilMs > 0L && now >= pendingSessionStartUntilMs) {
			pendingSessionStartValidation = false;
			pendingSessionStartAtMs = 0L;
			pendingSessionStartUntilMs = 0L;
		}
	}

	private void abortStartSessionDueToUnavailableChat() {
		if (!pendingSessionStartValidation || !hasActiveSession()) {
			return;
		}
		pendingSessionStartValidation = false;
		pendingSessionStartAtMs = 0L;
		pendingSessionStartUntilMs = 0L;
		logEvent("Start cancelled: party chat unavailable.");
		resetSessionState(true, false);
		notifyClient("Party chat unavailable. Join/create a party first, then run /wparty start.");
	}

	private void pruneStaleInflightWithoutPeers(long now) {
		if (!hasActiveSession() || totalInflightCount() <= 0) {
			return;
		}
		// Preserve in-flight frames while any peer is recently active or while new work is queued.
		if (!activePeers(now).isEmpty() || hasControlQueueWork() || outgoingIndex < outgoingChunks.size()) {
			return;
		}
		long staleAfterMs = Math.max(15_000L, requiredChatCooldownMs() * 4L);
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			for (CompactTxFrameState state : laneMap.values()) {
				if (state == null || state.lastSentAtMs <= 0L || now - state.lastSentAtMs < staleAfterMs) {
					return;
				}
			}
		}
		int dropped = totalInflightCount();
			compactPendingTxByLane.clear();
			trackedRemoteIdsByCompactKey.clear();
		pendingAcceptance = false;
		pendingAcceptanceUntilMs = 0L;
		pendingAcceptanceLane = -1;
		pendingAcceptanceSeq = -1L;
		if (!hasControlQueueWork()) {
			clearControlProgress();
		}
		logEvent("Cleared stale in-flight frames (no active peers) dropped=" + dropped);
		addDoctorEvent("INFLIGHT_EXPIRE", -1, -1L, localActorCode, "", "", "no_active_peers");
	}

	private int totalPendingOutboundCount() {
		return totalControlQueueSize() + Math.max(0, outgoingChunks.size() - outgoingIndex);
	}

	private int totalInflightCount() {
		int total = 0;
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap != null) {
				total += laneMap.size();
			}
		}
		return total;
	}

	private int totalVisibleInflightCount() {
		long now = System.currentTimeMillis();
		int total = 0;
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			for (CompactTxFrameState state : laneMap.values()) {
				if (state == null || state.lastSentAtMs <= 0L || !hasUnackedVisiblePeers(state, now)) {
					continue;
				}
				total++;
			}
		}
		return total;
	}

	private void rememberDeletedRemoteIds(Set<String> remoteIds, long now) {
		rememberDeletedRemoteIds(toRemovedRemoteIdMap(remoteIds, now), now);
	}

	private void rememberDeletedRemoteIds(Map<String, Long> remoteIds, long now) {
		if (remoteIds == null || remoteIds.isEmpty()) {
			return;
		}
		boolean changed = false;
		for (Map.Entry<String, Long> entry : remoteIds.entrySet()) {
			String remoteId = entry.getKey();
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			long deletedAtMs = entry.getValue() != null && entry.getValue() > 0L ? entry.getValue() : now;
			Long existing = deletedRemoteTombstones.get(remoteId);
			if (existing == null || deletedAtMs >= existing.longValue()) {
				deletedRemoteTombstones.put(remoteId, deletedAtMs);
				changed = true;
			}
		}
		pruneDeletedRemoteTombstones(now);
		if (changed) {
			durableCatchupCacheDirty = true;
		}
	}

	private void clearDeletedRemoteIds(Set<String> remoteIds) {
		if (remoteIds == null || remoteIds.isEmpty() || deletedRemoteTombstones.isEmpty()) {
			return;
		}
		boolean changed = false;
		for (String remoteId : remoteIds) {
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			changed |= deletedRemoteTombstones.remove(remoteId) != null;
		}
		if (changed) {
			durableCatchupCacheDirty = true;
		}
	}

	private void pruneDeletedRemoteTombstones(long now) {
		if (deletedRemoteTombstones.isEmpty()) {
			return;
		}
		boolean changed = false;
		List<String> remove = new ArrayList<>();
		for (Map.Entry<String, Long> entry : deletedRemoteTombstones.entrySet()) {
			String remoteId = entry.getKey();
			Long at = entry.getValue();
			if (remoteId == null || remoteId.isBlank() || at == null || now - at.longValue() > DELETE_TOMBSTONE_TTL_MS) {
				remove.add(remoteId);
			}
		}
		for (String remoteId : remove) {
			deletedRemoteTombstones.remove(remoteId);
			changed = true;
		}
		while (deletedRemoteTombstones.size() > DELETE_TOMBSTONE_MAX) {
			String oldest = deletedRemoteTombstones.keySet().stream().findFirst().orElse(null);
			if (oldest == null) {
				break;
			}
			deletedRemoteTombstones.remove(oldest);
			changed = true;
		}
		if (changed) {
			durableCatchupCacheDirty = true;
		}
	}

	private Map<String, Long> collectDeletedRemoteIdsForSync(Map<String, LocalSyncState> currentStates, long sinceMs, int maxItems, long now) {
		pruneDeletedRemoteTombstones(now);
		Set<String> activeRemoteIds = currentStates != null ? currentStates.keySet() : Set.of();
		List<Map.Entry<String, Long>> candidates = new ArrayList<>();
		for (Map.Entry<String, Long> entry : deletedRemoteTombstones.entrySet()) {
			String remoteId = entry.getKey();
			Long at = entry.getValue();
			if (remoteId == null || remoteId.isBlank() || at == null) {
				continue;
			}
			if (activeRemoteIds.contains(remoteId)) {
				continue;
			}
			if (sinceMs > 0L && at.longValue() < sinceMs) {
				continue;
			}
			candidates.add(entry);
		}
		if (candidates.isEmpty()) {
			return Map.of();
		}
		candidates.sort((a, b) -> {
			int byTime = Long.compare(b.getValue(), a.getValue());
			if (byTime != 0) {
				return byTime;
			}
			return a.getKey().compareTo(b.getKey());
		});
		int limit = maxItems > 0 ? Math.min(maxItems, candidates.size()) : candidates.size();
		Map<String, Long> selected = new LinkedHashMap<>();
		for (int i = 0; i < limit; i++) {
			Map.Entry<String, Long> entry = candidates.get(i);
			selected.put(entry.getKey(), entry.getValue());
		}
		return selected;
	}

	private long minAttemptGapGate(long now) {
		long minGap = switch (currentCooldownMode()) {
			case NON, CUSTOM -> CHAT_COOLDOWN_NON_MS;
			case VIP -> 250L;
			case VIP_FAST -> {
				// VIP fast can burst, but when frames are already in-flight or the queue is large, we must
				// pace attempts to avoid server spam kicks. (Send acceptance can lag; attempt-gating matters.)
				if (isVipFastShortBurstActive()) {
					yield 0L;
				}
				if (now < vipFastSafetyPenaltyUntilMs) {
					yield CHAT_COOLDOWN_VIP_FAST_PENALTY_MS;
				}
				if (isVipFastLargeQueueActive()) {
					yield CHAT_COOLDOWN_VIP_FAST_LARGE_QUEUE_MS;
				}
				yield CHAT_COOLDOWN_VIP_FAST_MEDIUM_MS;
			}
		};
		if (pendingAcceptance && lastSendAttemptAtMs > 0L) {
			return lastSendAttemptAtMs + minGap;
		}
		long anchor = lastAcceptedSendAtMs > 0L ? lastAcceptedSendAtMs : lastSendAttemptAtMs;
		return anchor > 0L ? (anchor + minGap) : 0L;
	}

	private int pendingPayloadCountForCooldown() {
		if (outgoingIndex < outgoingChunks.size()) {
			return Math.max(0, outgoingChunks.size() - outgoingIndex);
		}
		if (progressActive && progressTotalChunks > 0) {
			return Math.max(0, progressTotalChunks - progressSentChunks);
		}
		if (hasControlQueueWork()) {
			return totalControlQueueSize();
		}
		// Nothing queued: treat as no-burst so VIP fast doesn't run 0ms cooldown during resend-only periods.
		return 0;
	}

	private boolean hidePayloadsEnabled() {
		WwConfig cfg = wWaypointsClient.getConfig();
		return cfg == null || cfg.partyLinkHidePayloads;
	}

	private boolean payloadProgressEnabled() {
		WwConfig cfg = wWaypointsClient.getConfig();
		return cfg != null && cfg.partyLinkPayloadProgress;
	}

	private boolean isBackgroundProgressContext(String context) {
		if (context == null || context.isBlank()) {
			return false;
		}
		String lower = context.toLowerCase(Locale.ROOT);
		return lower.contains("background")
			|| lower.contains("welcome sync")
			|| lower.contains("debug sync")
			|| lower.contains("periodic");
	}

	private boolean shouldSuppressBackgroundFeedback(String context, long now) {
		boolean background = isBackgroundProgressContext(context);
		if (!background) {
			return false;
		}
		// Keep explicit mismatch repair visible; hide routine catch-up/session sync noise.
		if (context != null && context.toLowerCase(Locale.ROOT).contains("repair")) {
			return false;
		}
		return true;
	}

	private boolean shouldOpenResyncRecoveryWindow(String reason, boolean notify) {
		if (notify) {
			return true;
		}
		if (reason == null || reason.isBlank()) {
			return false;
		}
		String lower = reason.toLowerCase(Locale.ROOT);
		return lower.startsWith("auto_")
			|| "manual".equals(lower)
			|| "rejoin".equals(lower)
			|| "already_active".equals(lower);
	}

	private boolean isResyncRecoveryActive(long now) {
		return expectResyncRepliesUntilMs > now;
	}

	private boolean isAutoMode() {
		return false;
	}

	private boolean configuredAutoMode() {
		return false;
	}

	private void applyConfiguredMode(boolean autoMode) {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg == null) {
			return;
		}
		if (cfg.partyLinkAutoMode != autoMode) {
			cfg.partyLinkAutoMode = autoMode;
			wWaypointsClient.saveConfig();
		}
	}

	private void applySessionMode(boolean autoMode, boolean fromRemote) {
		boolean manualOnly = false;
		boolean changed = sessionAutoMode != manualOnly;
		sessionAutoMode = manualOnly;
		applyConfiguredMode(manualOnly);
		if (changed && fromRemote) {
			notifyClient("Mode synchronized: MANUAL.");
		}
	}

	private static String encodeModeToken(boolean autoMode) {
		return autoMode ? MODE_AUTO : MODE_MANUAL;
	}

	private static Boolean parseModeToken(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String token = raw.trim().toUpperCase(Locale.ROOT);
		if (MODE_AUTO.equals(token) || "AUTO".equals(token) || "A".equals(token)) {
			return Boolean.TRUE;
		}
		if (MODE_MANUAL.equals(token) || "MANUAL".equals(token) || "M".equals(token)) {
			return Boolean.FALSE;
		}
		return null;
	}

	private int computeSafeSyncChunkChars(long seq, String syncType, boolean strictWire) {
		int payloadMax = MAX_PC_COMMAND_CHARS - 3; // "pc "
		String type = TYPE_SYNC_DELTA.equals(syncType) ? TYPE_SYNC_DELTA : TYPE_SYNC;
		String probePayload = buildOpPayload(type, Long.toString(seq), "9999", "9999", "");
		int remaining = payloadMax - probePayload.length() - WIRE_NONCE_OVERHEAD_CHARS;
		// Safe wire encoding is grouped hex: 2 chars per source byte + separator every N bytes.
		int maxRaw = Math.max(16, estimateMaxSafeWireRawChars(remaining, strictWire ? 1 : WIRE_SAFE_HEX_GROUP_BYTES));
		return Math.max(24, Math.min(CHUNK_MAX_CHARS, maxRaw));
	}

	private static int estimateMaxSafeWireRawChars(int wireBudget, int groupBytes) {
		if (wireBudget <= 2) {
			return 0;
		}
		int lo = 0;
		int hi = CHUNK_MAX_CHARS;
		while (lo < hi) {
			int mid = (lo + hi + 1) >>> 1;
			int wireLen = estimateSafeWireLength(mid, groupBytes);
			if (wireLen <= wireBudget) {
				lo = mid;
			} else {
				hi = mid - 1;
			}
		}
		return lo;
	}

	private static int estimateSafeWireLength(int rawChars, int groupBytes) {
		if (rawChars <= 0) {
			return 1; // prefix only
		}
		// Default "U" mode now uses compact unicode-base64 transport.
		if (groupBytes == WIRE_SAFE_HEX_GROUP_BYTES) {
			return 1 + estimateUnicodeWireLength(rawChars);
		}
		int effectiveGroup = Math.max(1, groupBytes);
		int separators = (rawChars - 1) / effectiveGroup;
		// Safe wire chunks are grouped uppercase hex:
		// prefix + 2 chars per byte + separators every group.
		return 1 + (rawChars * 2) + separators;
	}

	private void clearControlProgress() {
		controlProgressActive = false;
		controlProgressSentChunks = 0;
		controlProgressTotalChunks = 0;
		controlProgressContext = "Applying updates";
	}

	private String resolveControlProgressContext(String payload) {
		String type = payloadType(payload);
		if (TYPE_CREATE_DIRECT.equals(type)) {
			return "Creating item";
		}
		if (TYPE_DELETE_DIRECT.equals(type)) {
			return "Deleting item";
		}
		if (TYPE_CLUMP_PATCH_DIRECT.equals(type)) {
			return "Editing clump";
		}
		if (TYPE_MOVE_DIRECT.equals(type)) {
			return "Grouping";
		}
		if (TYPE_ITEM_PATCH_DIRECT.equals(type)) {
			return "Editing waypoint";
		}
		if (TYPE_OPS.equals(type)) {
			return "Applying changes";
		}
		if (TYPE_CLR_COMMIT.equals(type) || TYPE_CLR_REQ.equals(type) || TYPE_CLR_ACK.equals(type)) {
			return "Clearing Party Link";
		}
		if ("SYNC".equals(type)) {
			return "Sync";
		}
		if (TYPE_SYNC_REQ.equals(type)) {
			return "Requesting resync";
		}
		if (TYPE_HELLO.equals(type)) {
			return "Refreshing profile";
		}
		if (TYPE_PROFILE.equals(type)) {
			return "Sharing profile";
		}
		if ("ACT_REQ".equals(type)) {
			return "Resolving sender";
		}
		return "Applying updates";
	}

	private void showControlProgress(Minecraft mc, boolean done) {
		if (!payloadProgressEnabled() || mc == null || mc.player == null || controlProgressTotalChunks <= 0) {
			return;
		}
		long now = System.currentTimeMillis();
		if (shouldSuppressBackgroundFeedback(controlProgressContext, now)) {
			return;
		}
		int sent = Math.max(0, Math.min(controlProgressSentChunks, controlProgressTotalChunks));
		int remaining = Math.max(0, controlProgressTotalChunks - sent);
		long perPayloadMs = Math.max(CHUNK_INTERVAL_MS, requiredChatCooldownMs());
		long untilNextMs = Math.max(0L, nextSendGateMs(now) - now);
		long etaMs = remaining <= 0 ? 0L : (untilNextMs + Math.max(0, remaining - 1) * perPayloadMs);
		String etaText = formatProgressEta(etaMs);
		String ctx = controlProgressContext != null && !controlProgressContext.isBlank()
			? controlProgressContext
			: "Applying updates";
		boolean retrying = currentCooldownMode() == WwConfig.PartyLinkCooldownMode.NON && nonConsecutiveRejects > 0;
		String prefix = retrying ? ("Retry " + Math.min(nonConsecutiveRejects, RESEND_MAX_ATTEMPTS_NON) + "/" + RESEND_MAX_ATTEMPTS_NON + " ") : "";
		String text = done
			? (prefix + ctx + " complete (" + controlProgressTotalChunks + "/" + controlProgressTotalChunks + ")")
			: (prefix + ctx + " " + sent + "/" + controlProgressTotalChunks + " payloads (" + etaText + ")");
		displayClientMessage(
			Component.literal("[Party Link] ").withStyle(style -> style.withColor(PARTY_LINK_CHAT_COLOR))
				.append(Component.literal(text).withStyle(ChatFormatting.GRAY))
		);
	}

	private void showProgress(Minecraft mc, boolean done) {
		if (!payloadProgressEnabled() || mc == null || mc.player == null || progressTotalChunks <= 0) {
			return;
		}
		long now = System.currentTimeMillis();
		if (shouldSuppressBackgroundFeedback(progressContext, now)) {
			return;
		}
		int sent = Math.max(0, Math.min(progressSentChunks, progressTotalChunks));
		int remaining = Math.max(0, progressTotalChunks - sent);
		long perPayloadMs = Math.max(CHUNK_INTERVAL_MS, requiredChatCooldownMs());
		long untilNextMs = Math.max(0L, nextSendGateMs(now) - now);
		long etaMs = remaining <= 0 ? 0L : (untilNextMs + Math.max(0, remaining - 1) * perPayloadMs);
		String etaText = formatProgressEta(etaMs);
		String ctx = progressContext != null && !progressContext.isBlank() ? progressContext : "Syncing";
		boolean retrying = currentCooldownMode() == WwConfig.PartyLinkCooldownMode.NON && nonConsecutiveRejects > 0;
		String prefix = retrying ? ("Retry " + Math.min(nonConsecutiveRejects, RESEND_MAX_ATTEMPTS_NON) + "/" + RESEND_MAX_ATTEMPTS_NON + " ") : "";
		String text = done
			? (prefix + ctx + " complete (" + progressTotalChunks + "/" + progressTotalChunks + ")")
			: (prefix + ctx + " " + sent + "/" + progressTotalChunks + " payloads (" + etaText + ")");
		displayClientMessage(
			Component.literal("[Party Link] ").withStyle(style -> style.withColor(PARTY_LINK_CHAT_COLOR))
				.append(Component.literal(text).withStyle(ChatFormatting.GRAY))
		);
	}

	private void showInflightProgress(Minecraft mc) {
		if (!payloadProgressEnabled() || mc == null || mc.player == null) {
			return;
		}
		int inflight = totalVisibleInflightCount();
		if (inflight <= 0) {
			return;
		}
		long now = System.currentTimeMillis();
		long nextRetryAt = Long.MAX_VALUE;
		int attempts = 0;
		for (LinkedHashMap<Long, CompactTxFrameState> laneMap : compactPendingTxByLane.values()) {
			if (laneMap == null || laneMap.isEmpty()) {
				continue;
			}
			for (CompactTxFrameState state : laneMap.values()) {
				if (state == null || state.lastSentAtMs <= 0L) {
					continue;
				}
				CompactParsedFrame frame = tryParseCompactFrame(state.payload, 0, false);
				if (frame != null && (frame.typeToken == COMPACT_TYPE_ACTOR || frame.typeToken == COMPACT_TYPE_ACTOR_REQ || frame.typeToken == COMPACT_TYPE_ACK)) {
					continue;
				}
				nextRetryAt = Math.min(nextRetryAt, state.lastSentAtMs + compactResendDelayMs(state, now));
				attempts = Math.max(attempts, state.sendAttempts);
			}
		}
		String etaText = nextRetryAt == Long.MAX_VALUE ? "0s" : formatProgressEta(Math.max(0L, nextRetryAt - now));
		boolean retrying = nonConsecutiveRejects > 0 || attempts > 1;
		boolean rateLimited = now < nonRetryBackoffUntilMs || now < resendSuspendUntilMs;
		String text = retrying
			? "Retrying update " + inflight + "/" + inflight + " (" + etaText + ")"
			: "Awaiting reply " + inflight + "/" + inflight + " (" + etaText + ")";
		if (rateLimited) {
			text = "Rate-limited " + inflight + "/" + inflight + " (" + etaText + ")";
		}
		displayClientMessage(
			Component.literal("[Party Link] ").withStyle(style -> style.withColor(PARTY_LINK_CHAT_COLOR))
				.append(Component.literal(text).withStyle(ChatFormatting.GRAY))
		);
	}

	private void showReceiveProgress(Minecraft mc, String fromNode, int received, int total, boolean done, boolean backgroundSync) {
		if (!payloadProgressEnabled() || mc == null || mc.player == null || total <= 0) {
			return;
		}
		long now = System.currentTimeMillis();
		if (backgroundSync && shouldSuppressBackgroundFeedback("Background sync", now)) {
			return;
		}
		rxProgressSeenChunks = Math.max(0, Math.min(received, total));
		rxProgressTotalChunks = total;
		rxProgressContext = fromNode != null && !fromNode.isBlank() ? fromNode : "peer";
		rxProgressDone = done;
		rxProgressShownUntilMs = now + (done ? 1_400L : 2_400L);
		renderReceiveProgressHud(mc);
	}

	private void renderReceiveProgressHud(Minecraft mc) {
		if (!payloadProgressEnabled() || mc == null || mc.player == null || rxProgressTotalChunks <= 0) {
			return;
		}
		long now = System.currentTimeMillis();
		int seen = Math.max(0, Math.min(rxProgressSeenChunks, rxProgressTotalChunks));
		int remaining = Math.max(0, rxProgressTotalChunks - seen);
		long etaMs = remaining <= 0 ? 0L : (remaining * Math.max(CHUNK_INTERVAL_MS, requiredChatCooldownMs()));
		String etaText = formatProgressEta(etaMs);
		String text = rxProgressDone
			? ("Received " + rxProgressTotalChunks + "/" + rxProgressTotalChunks + " payloads from " + rxProgressContext)
			: ("Receiving " + seen + "/" + rxProgressTotalChunks + " payloads from " + rxProgressContext + " (" + etaText + ")");
		displayClientMessage(
			Component.literal("[Party Link] ").withStyle(style -> style.withColor(PARTY_LINK_CHAT_COLOR))
				.append(Component.literal(text).withStyle(ChatFormatting.GRAY))
		);
	}

	private String resolveOutboundProgressContext(
		boolean sendFull,
		boolean periodicFull,
		boolean fullSyncPendingNow,
		int createdCount,
		int updatedCount,
		int removedCount
	) {
		if (sendFull) {
			if (periodicFull) {
				return "Background sync";
			}
			if (fullSyncPendingNow) {
				return "Session catch-up";
			}
			return "Full sync";
		}
		if (createdCount > 0 && updatedCount == 0 && removedCount == 0) {
			return createdCount == 1 ? "Creating item" : "Creating items";
		}
		if (removedCount > 0 && createdCount == 0 && updatedCount == 0) {
			return removedCount == 1 ? "Deleting item" : "Deleting items";
		}
		if (updatedCount > 0 && createdCount == 0 && removedCount == 0) {
			return updatedCount == 1 ? "Editing item" : "Editing items";
		}
		if (createdCount > 0 || updatedCount > 0 || removedCount > 0) {
			return "Applying changes";
		}
		return "Sync";
	}

	private Waypoint findDuplicatePartyMember(WaypointManager mgr, String partyFolderId, Waypoint.Type type, int x, int y, int z) {
		if (mgr == null || partyFolderId == null || partyFolderId.isBlank() || type == null) {
			return null;
		}
		for (Waypoint member : mgr.getFolderMembers(partyFolderId)) {
			if (member == null || member.getType() != type) {
				continue;
			}
			if (member.getX() == x && member.getY() == y && member.getZ() == z) {
				return member;
			}
		}
		return null;
	}

	private void removeDuplicatePartyMembers(WaypointManager mgr, String partyFolderId) {
		if (mgr == null || partyFolderId == null || partyFolderId.isBlank()) {
			return;
		}
		Set<String> seen = new HashSet<>();
		List<Waypoint> dupes = new ArrayList<>();
		for (Waypoint member : mgr.getFolderMembers(partyFolderId)) {
			if (member == null) {
				continue;
			}
			String key = member.getType() + "|" + member.getX() + "|" + member.getY() + "|" + member.getZ();
			if (!seen.add(key)) {
				dupes.add(member);
			}
		}
		for (Waypoint dup : dupes) {
			mgr.removeWaypoint(dup);
		}
	}

	private void removeDuplicatePartyMembersByRemoteId(WaypointManager mgr, String partyFolderId) {
		if (mgr == null || partyFolderId == null || partyFolderId.isBlank()) {
			return;
		}
		Map<String, Waypoint> keeperByRemoteId = new HashMap<>();
		List<Waypoint> dupes = new ArrayList<>();
		for (Waypoint member : mgr.getFolderMembers(partyFolderId)) {
			if (member == null || member.getId() == null) {
				continue;
			}
			String remoteId = toSyncRemoteId(member.getId());
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			Waypoint existing = keeperByRemoteId.get(remoteId);
			if (existing == null) {
				keeperByRemoteId.put(remoteId, member);
				continue;
			}
			boolean memberManaged = isPartyLinkManaged(member);
			boolean existingManaged = isPartyLinkManaged(existing);
			if (existingManaged && !memberManaged) {
				dupes.add(existing);
				keeperByRemoteId.put(remoteId, member);
			} else {
				dupes.add(member);
			}
		}
		for (Waypoint dup : dupes) {
			mgr.removeWaypoint(dup);
		}
	}

	private void removeDuplicatePartyMembersAcrossScope(WaypointManager mgr, String partyFolderId) {
		if (mgr == null || partyFolderId == null || partyFolderId.isBlank()) {
			return;
		}
		Map<String, Waypoint> keeperByRemoteId = new HashMap<>();
		List<Waypoint> dupes = new ArrayList<>();
		for (Waypoint wp : mgr.getWaypoints()) {
			if (wp == null || wp.getId() == null || !isBaseShareableWaypoint(wp)) {
				continue;
			}
			if (!isInPartyFolderScope(wp, mgr, partyFolderId)) {
				continue;
			}
			String remoteId = toSyncRemoteId(wp.getId());
			if (remoteId == null || remoteId.isBlank()) {
				continue;
			}
			Waypoint current = keeperByRemoteId.get(remoteId);
			if (current == null) {
				keeperByRemoteId.put(remoteId, wp);
				continue;
			}
			Waypoint keep = choosePreferredPartyDuplicate(current, wp, mgr);
			Waypoint drop = keep == current ? wp : current;
			keeperByRemoteId.put(remoteId, keep);
			if (drop != keep) {
				dupes.add(drop);
			}
		}
		for (Waypoint dup : dupes) {
			mgr.removeWaypoint(dup);
		}
	}

	private Waypoint choosePreferredPartyDuplicate(Waypoint a, Waypoint b, WaypointManager mgr) {
		int scoreA = partyDuplicateScore(a, mgr);
		int scoreB = partyDuplicateScore(b, mgr);
		if (scoreB > scoreA) {
			return b;
		}
		if (scoreA > scoreB) {
			return a;
		}
		if (isPartyLinkManaged(b) && !isPartyLinkManaged(a)) {
			return b;
		}
		return a;
	}

	private int partyDuplicateScore(Waypoint wp, WaypointManager mgr) {
		if (wp == null || mgr == null) {
			return 0;
		}
		int score = 0;
		String groupId = mgr.getGroupIdForWaypoint(wp.getId());
		String folderId = mgr.getFolderIdForWaypoint(wp.getId());
		if (groupId != null && !groupId.isBlank()) {
			score += 4;
		}
		if (folderId != null && !folderId.isBlank()) {
			score += 1;
		}
		if (isPartyLinkManaged(wp)) {
			score += 2;
		}
		return score;
	}

		private boolean sendPartySignalLiteral(Minecraft mc, String signal) {
		if (mc == null || mc.player == null || mc.player.connection == null || signal == null || signal.isBlank()) {
			return false;
		}
		return sendPartyCommand(mc, signal);
	}

	private String findKnownPeerNodeByName(String senderName) {
		if (senderName == null || senderName.isBlank()) {
			return "";
		}
		for (Map.Entry<String, String> entry : peerNamesByNode.entrySet()) {
			if (senderName.equalsIgnoreCase(entry.getValue())) {
				return entry.getKey();
			}
		}
		for (Map.Entry<String, String> entry : peerDisplayHintsByNode.entrySet()) {
			if (senderName.equalsIgnoreCase(entry.getValue())) {
				return entry.getKey();
			}
		}
		for (SenderIdentity sender : compactActorByCode.values()) {
			if (sender != null && sender.nodeId != null && !sender.nodeId.isBlank() && senderName.equalsIgnoreCase(sender.name)) {
				return sender.nodeId;
			}
		}
		return "";
	}

private String displayNode(String node) {
		if (node == null || node.isBlank()) {
			return "peer";
		}
		String display = peerNamesByNode.get(node);
		if ((display == null || display.isBlank())) {
			String prefix = nodePrefix(node);
			if (!prefix.isBlank()) {
				display = peerNamesByNodePrefix.get(prefix);
			}
		}
		if (display != null && !display.isBlank()) {
			return display;
		}
		return shortNode(node);
	}

private String resolveLocalUuid(Minecraft mc) {
	if (mc == null) {
		return "";
	}
	// Prefer launcher account UUID to keep sender skin identity stable even on
	// servers that rewrite in-world profile ids for nick/disguise systems.
	if (mc.getUser() != null) {
		Object profileId = mc.getUser().getProfileId();
		String userUuid = normalizeUuidString(profileId != null ? profileId.toString() : "");
		if (!userUuid.isBlank()) {
			return userUuid;
		}
	}
	if (mc.player != null && mc.player.getGameProfile() != null && mc.player.getGameProfile().id() != null) {
		return mc.player.getGameProfile().id().toString();
	}
	if (mc.player != null) {
		UUID fallback = mc.player.getUUID();
		return fallback != null ? fallback.toString() : "";
	}
	return "";
}

	private String resolveLocalName(Minecraft mc) {
		if (mc == null) {
			return "";
		}
		if (mc.getUser() != null && mc.getUser().getName() != null && !mc.getUser().getName().isBlank()) {
			return mc.getUser().getName();
		}
		if (mc.player == null || mc.player.getGameProfile() == null || mc.player.getGameProfile().name() == null) {
			return "";
		}
		return mc.player.getGameProfile().name();
	}

	private String resolveNodeUuid(String node) {
		if (node == null || node.isBlank()) {
			return "";
		}
		String uuid = normalizeUuidString(peerUuidsByNode.get(node));
		if (!uuid.isBlank()) {
			return uuid;
		}
		String prefix = nodePrefix(node);
		if (!prefix.isBlank()) {
			return normalizeUuidString(peerUuidsByNodePrefix.get(prefix));
		}
		return "";
	}

	public String resolveKnownPeerUuid(String node) {
		String uuid = resolveNodeUuid(node);
		return (uuid != null && !uuid.isBlank()) ? uuid : "";
	}

	public String resolveKnownPeerName(String node) {
		if (node == null || node.isBlank()) {
			return "";
		}
		String name = peerNamesByNode.get(node);
		if ((name == null || name.isBlank())) {
			String prefix = nodePrefix(node);
			if (!prefix.isBlank()) {
				name = peerNamesByNodePrefix.get(prefix);
			}
		}
		return name != null ? name : "";
	}

	public String resolveKnownPeerSkinValue(String node, String uuid) {
		PeerProfile profile = resolvePeerProfile(node, uuid);
		return profile != null ? profile.texturesValue : "";
	}

	public String resolveKnownPeerSkinSignature(String node, String uuid) {
		PeerProfile profile = resolvePeerProfile(node, uuid);
		return profile != null ? profile.texturesSignature : "";
	}

	private PeerProfile resolvePeerProfile(String node, String uuid) {
		String normalizedUuid = normalizeUuidString(uuid);
		if (!normalizedUuid.isBlank()) {
			PeerProfile byUuid = peerProfileByUuid.get(normalizedUuid);
			if (byUuid != null) {
				return byUuid;
			}
		}
		if (node != null && !node.isBlank()) {
			PeerProfile byNode = peerProfileByNode.get(node);
			if (byNode != null) {
				return byNode;
			}
			String prefix = nodePrefix(node);
			if (!prefix.isBlank()) {
				for (Map.Entry<String, PeerProfile> entry : peerProfileByNode.entrySet()) {
					String key = entry.getKey();
					if (key != null && nodePrefix(key).equals(prefix)) {
						return entry.getValue();
					}
				}
			}
		}
		return null;
	}

	public String resolveKnownPeerDisplayHint(String node) {
		if (node == null || node.isBlank()) {
			return "";
		}
		String name = peerDisplayHintsByNode.get(node);
		if ((name == null || name.isBlank())) {
			String prefix = nodePrefix(node);
			if (!prefix.isBlank()) {
				name = peerDisplayHintsByNodePrefix.get(prefix);
			}
		}
		return name != null ? name : "";
	}

	public boolean isLikelyLocalNode(String node) {
		if (node == null || node.isBlank() || localNodeId == null || localNodeId.isBlank()) {
			return false;
		}
		if (node.equals(localNodeId)) {
			return true;
		}
		// Compact frames may stamp editor node as "actor:<code>".
		if (localActorCode > 0 && node.equals("actor:" + localActorCode)) {
			return true;
		}
		return false;
	}

	private static String normalizeUuidString(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		String trimmed = raw.trim();
		try {
			return UUID.fromString(trimmed).toString();
		} catch (Exception ignored) {
		}
		String undashed = trimmed.replace("-", "");
		if (undashed.length() == 32) {
			String dashed = undashed.replaceFirst(
				"([0-9a-fA-F]{8})([0-9a-fA-F]{4})([0-9a-fA-F]{4})([0-9a-fA-F]{4})([0-9a-fA-F]{12})",
				"$1-$2-$3-$4-$5"
			);
			try {
				return UUID.fromString(dashed).toString();
			} catch (Exception ignored) {
			}
		}
		return "";
	}

	private void markWaypointLastEditor(Waypoint waypoint, SenderIdentity sender, long atMs) {
		markWaypointLastEditor(waypoint, sender, atMs, null);
	}

	private WaypointEditorState captureWaypointEditorState(Waypoint waypoint) {
		if (waypoint == null) {
			return null;
		}
		return new WaypointEditorState(
			waypoint.getPartyLastEditorNode(),
			waypoint.getPartyLastEditorUuid(),
			waypoint.getPartyLastEditorName(),
			waypoint.getPartyLastEditAtMs(),
			waypoint.getPartyLastChangeSummary()
		);
	}

	private void restoreWaypointEditorState(Waypoint waypoint, WaypointEditorState state) {
		if (waypoint == null || state == null || !state.hasEditorIdentity()) {
			return;
		}
		waypoint.setPartyLastEditor(state.node, state.uuid, state.name, state.editedAtMs);
		waypoint.setPartyLastChangeSummary(state.changeSummary);
	}

	private EditorIdentity resolveEditorIdentity(String node, String uuid, String name) {
		String safeNode = node != null ? node : "";
		String safeUuid = normalizeUuidString(uuid);
		String safeName = name != null ? name : "";
		String canonicalKey = !safeUuid.isBlank() ? ("uuid:" + safeUuid) : canonicalPeerKey(safeNode);
		boolean concreteNode = !safeNode.isBlank() && !safeNode.startsWith("actor:");
		return new EditorIdentity(safeNode, safeUuid, safeName, canonicalKey, concreteNode);
	}

	private EditorIdentity resolveEditorIdentity(SenderIdentity sender) {
		if (sender == null) {
			return new EditorIdentity("", "", "", "", false);
		}
		return resolveEditorIdentity(sender.nodeId, sender.uuid, sender.name);
	}

	private boolean hasExplicitEditorMetadata(SyncItem item) {
		if (item == null) {
			return false;
		}
		return (item.editorNodeId != null && !item.editorNodeId.isBlank())
			|| (item.editorUuid != null && !normalizeUuidString(item.editorUuid).isBlank())
			|| (item.editorName != null && !item.editorName.isBlank());
	}

	private boolean shouldPreserveExistingEditorState(WaypointEditorState existingState, SyncItem incomingItem, long incomingEditedAtMs) {
		if (existingState == null || !existingState.hasEditorIdentity()) {
			return false;
		}
		long existingEditedAtMs = Math.max(0L, existingState.editedAtMs);
		if (incomingEditedAtMs <= existingEditedAtMs) {
			return true;
		}
		return !hasExplicitEditorMetadata(incomingItem);
	}

	private String canonicalEditorIdentityKey(String node, String uuid) {
		return resolveEditorIdentity(node, uuid, "").canonicalKey;
	}

	private boolean sameEditorIdentity(String leftNode, String leftUuid, String rightNode, String rightUuid) {
		EditorIdentity left = resolveEditorIdentity(leftNode, leftUuid, "");
		EditorIdentity right = resolveEditorIdentity(rightNode, rightUuid, "");
		return left.hasCanonicalIdentity() && left.canonicalKey.equals(right.canonicalKey);
	}

	private String chooseStableEditorNode(String existingNode, String existingUuid, String incomingNode, String incomingUuid) {
		EditorIdentity existing = resolveEditorIdentity(existingNode, existingUuid, "");
		EditorIdentity incoming = resolveEditorIdentity(incomingNode, incomingUuid, "");
		if (!existing.hasCanonicalIdentity() || !existing.canonicalKey.equals(incoming.canonicalKey)) {
			return incomingNode;
		}
		if (existing.concreteNode && !incoming.concreteNode) {
			return existingNode;
		}
		if (incoming.concreteNode) {
			return incomingNode;
		}
		return existingNode != null && !existingNode.isBlank() ? existingNode : incomingNode;
	}

	private void markWaypointLastEditor(Waypoint waypoint, SenderIdentity sender, long atMs, String changeSummary) {
		if (waypoint == null || sender == null || sender.nodeId == null || sender.nodeId.isBlank()) {
			return;
		}
		String node = sender.nodeId;
		Minecraft mc = Minecraft.getInstance();
		String uuid;
		String name;
		boolean local = isLikelyLocalNode(node);
		if (local) {
			uuid = resolveLocalUuid(mc);
		} else {
			// For remote senders, trust payload identity first.
			uuid = normalizeUuidString(sender.uuid);
			if (uuid == null || uuid.isBlank()) {
				uuid = resolveNodeUuid(node);
			}
		}
		if (local) {
			name = resolveLocalName(mc);
		} else {
			// Prefer payload name; chat hints are fallback only.
			name = sender.name;
			if (name == null || name.isBlank()) {
				name = resolveKnownPeerDisplayHint(node);
			}
			if (name == null || name.isBlank()) {
				name = resolveKnownPeerName(node);
			}
			if (name == null || name.isBlank()) {
				name = displayNode(node);
			}
		}
		// Keep prior UUID only when the same sender is still warming up. Do not reuse stale UUIDs across senders.
		if (uuid == null || uuid.isBlank()) {
			String existingNode = waypoint.getPartyLastEditorNode();
			if (existingNode != null && existingNode.equals(node)) {
				uuid = waypoint.getPartyLastEditorUuid();
			}
		}
		if (name == null || name.isBlank()) {
			name = waypoint.getPartyLastEditorName();
		}
		String existingNode = waypoint.getPartyLastEditorNode();
		String existingUuid = waypoint.getPartyLastEditorUuid();
		node = chooseStableEditorNode(existingNode, existingUuid, node, uuid);
		waypoint.setPartyLastEditor(node, uuid, name, atMs);
		if (changeSummary != null && !changeSummary.isBlank()) {
			waypoint.setPartyLastChangeSummary(changeSummary);
		}
	}

	private void markLocalChangedWaypoints(Set<String> changedRemoteIds, Map<String, LocalSyncState> previousStates, Map<String, LocalSyncState> currentStates, long atMs) {
		if (changedRemoteIds == null || changedRemoteIds.isEmpty()) {
			return;
		}
		WaypointManager mgr = wWaypointsClient.waypointManager;
		if (mgr == null) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		String localUuid = resolveLocalUuid(mc);
		String localName = resolveLocalName(mc);
		for (Waypoint waypoint : mgr.getWaypoints()) {
			if (!isBaseShareableWaypoint(waypoint)) {
				continue;
			}
			String remoteId = toSyncRemoteId(waypoint.getId());
			if (remoteId == null || remoteId.isBlank() || !changedRemoteIds.contains(remoteId)) {
				continue;
			}
			LocalSyncState current = currentStates != null ? currentStates.get(remoteId) : null;
			LocalSyncState previous = previousStates != null ? previousStates.get(remoteId) : null;
			if (current == null) {
				current = captureStateForWaypoint(waypoint);
			}
			ClumpDeltaPayload clumpDelta = null;
			if (current != null && previous != null && current.item != null && current.item.type == Waypoint.Type.CLUMP) {
				clumpDelta = buildClumpDeltaPayload(previous.clumpOffsets, current.clumpOffsets);
			}
			String changeSummary = buildChangeSummary(
				previous != null ? previous.item : null,
				current != null ? current.item : null,
				clumpDelta
			);
			// Outbound changes are authored by this client; stamp local editor immediately so the local UI
			// matches what peers will attribute after applying the mutation.
			waypoint.setPartyLastEditor(localNodeId, localUuid, localName, atMs);
			waypoint.setPartyLastChangeSummary(changeSummary);
		}
	}

	private boolean isLikelyLocalSenderEcho(Minecraft mc, String senderName, String payloadNodeId) {
		if (mc == null || mc.player == null || payloadNodeId == null || payloadNodeId.isBlank()) {
			return false;
		}
		String localNodePrefix = resolveLocalNodeId(mc);
		String lowerNode = payloadNodeId.toLowerCase(Locale.ROOT);
		if (!localNodePrefix.isBlank()) {
			String prefix = localNodePrefix.toLowerCase(Locale.ROOT);
			if (lowerNode.equals(prefix) || lowerNode.startsWith(prefix + "-")) {
				return true;
			}
		}
		if (!payloadNodeId.equalsIgnoreCase(localNodeId)) {
			return false;
		}
		if (senderName == null || senderName.isBlank()) {
			return true;
		}
		if (!isLocalPlayerName(mc, senderName)) {
			return false;
		}
		return true;
	}

	private boolean isLocalPlayerName(Minecraft mc, String name) {
		if (mc == null || mc.player == null || name == null || name.isBlank()) {
			return false;
		}
		if (mc.player.getGameProfile() == null || mc.player.getGameProfile().name() == null) {
			return false;
		}
		String localName = mc.player.getGameProfile().name();
		return localName != null && !localName.isBlank() && localName.equalsIgnoreCase(name);
	}

	private boolean hasPendingLocalOutboundWork() {
		return hasControlQueueWork()
			|| outgoingIndex < outgoingChunks.size()
			|| localHashChangedAtMs > 0L
			|| deferredFullSyncAfterSend
			|| progressActive
			|| controlProgressActive;
	}

	private boolean isRecentLocalEdit(Waypoint waypoint, long nowMs) {
		if (waypoint == null) {
			return false;
		}
		String editorNode = waypoint.getPartyLastEditorNode();
		if (editorNode == null || editorNode.isBlank() || !editorNode.equals(localNodeId)) {
			return false;
		}
		long editedAt = waypoint.getPartyLastEditAtMs();
		if (editedAt <= 0L) {
			return false;
		}
		return (nowMs - editedAt) <= LOCAL_MUTATION_GUARD_MS;
	}

	private static String extractPartySenderName(String plain, int payloadAt) {
		if (plain == null || plain.isBlank() || payloadAt <= 0 || payloadAt > plain.length()) {
			return null;
		}
		String prefix = plain.substring(0, payloadAt).replace('\u00A0', ' ').trim();
		int colon = prefix.lastIndexOf(':');
		if (colon < 0) {
			return null;
		}
		String left = prefix.substring(0, colon).trim();
		int arrow = Math.max(left.lastIndexOf('»'), left.lastIndexOf('>'));
		if (arrow >= 0 && arrow + 1 < left.length()) {
			left = left.substring(arrow + 1).trim();
		}
		if (left.contains(" ")) {
			left = left.substring(left.lastIndexOf(' ') + 1).trim();
		}
		if (left.isBlank()) {
			return null;
		}
		return left;
	}

	private void ensureLocalPartyFolderMembershipForOutbound(long now) {
		WaypointManager mgr = wWaypointsClient.waypointManager;
		Waypoint partyFolder = ensurePartyFolder(mgr);
		if (partyFolder == null) {
			return;
		}
		String partyFolderId = partyFolder.getId();
		int moved = 0;
		for (Waypoint wp : mgr.getWaypoints()) {
			if (!isBaseShareableWaypoint(wp)) {
				continue;
			}
			String folderId = mgr.getFolderIdForWaypoint(wp.getId());
			if (partyFolderId.equals(folderId)) {
				continue;
			}
			mgr.addMemberToFolder(partyFolder, wp);
			moved++;
		}
		if (moved > 0) {
			localHashChangedAtMs = now;
			wWaypointsClient.saveWaypoints();
			logEvent("Moved local shareable waypoints into Party Link folder: " + moved);
		}
	}

	private static ClumpDeltaPayload buildClumpDeltaPayload(String beforeOffsetsRaw, String afterOffsetsRaw) {
		Set<BlockPos> before = decodeOffsetSet(beforeOffsetsRaw);
		Set<BlockPos> after = decodeOffsetSet(afterOffsetsRaw);
		if (before.equals(after)) {
			return null;
		}
		List<BlockPos> add = new ArrayList<>();
		for (BlockPos pos : after) {
			if (!before.contains(pos)) {
				add.add(pos);
			}
		}
		List<BlockPos> remove = new ArrayList<>();
		for (BlockPos pos : before) {
			if (!after.contains(pos)) {
				remove.add(pos);
			}
		}
		String addEncoded = encodeOffsetList(add);
		String removeEncoded = encodeOffsetList(remove);
		String beforeCanonical = encodeOffsetList(new ArrayList<>(before));
		String afterCanonical = encodeOffsetList(new ArrayList<>(after));
		ClumpDeltaPayload payload = new ClumpDeltaPayload(
			addEncoded,
			removeEncoded,
			clumpOffsetsFingerprint(beforeCanonical),
			clumpOffsetsFingerprint(afterCanonical)
		);
		return payload.isEmpty() ? null : payload;
	}

	private static Set<BlockPos> decodeOffsetSet(String raw) {
		List<BlockPos> decoded = decodeClumpOffsets(raw);
		return new HashSet<>(decoded);
	}

private static String encodeOffsetList(List<BlockPos> offsets) {
	if (offsets == null || offsets.isEmpty()) {
		return SAFE_EMPTY;
	}
	List<BlockPos> sorted = new ArrayList<>(new HashSet<>(offsets));
	sorted.sort((a, b) -> {
		int cx = Integer.compare(a.getX(), b.getX());
		if (cx != 0) return cx;
		int cy = Integer.compare(a.getY(), b.getY());
		if (cy != 0) return cy;
		return Integer.compare(a.getZ(), b.getZ());
	});
	int anchorX = sorted.get(0).getX();
	int anchorY = sorted.get(0).getY();
	int anchorZ = sorted.get(0).getZ();
	for (BlockPos pos : sorted) {
		if (pos == null) {
			continue;
		}
		if (pos.getX() < anchorX) anchorX = pos.getX();
		if (pos.getY() < anchorY) anchorY = pos.getY();
		if (pos.getZ() < anchorZ) anchorZ = pos.getZ();
	}
	// Fast single-token paths for common compact shapes.
	String boxFillEncoded = tryEncodeBoxFillShape(sorted);
	if (boxFillEncoded != null) {
		return convertLegacyShapeTokenToCompact(boxFillEncoded);
	}
	String rectFillEncoded = tryEncodeRectFillShape(sorted);
	if (rectFillEncoded != null) {
		return convertLegacyShapeTokenToCompact(rectFillEncoded);
	}
	String rectOutlineEncoded = tryEncodeRectOutlineShape(sorted);
	if (rectOutlineEncoded != null) {
		return convertLegacyShapeTokenToCompact(rectOutlineEncoded);
	}
	String triangleEncoded = tryEncodeTriangleShape(sorted);
	if (triangleEncoded != null) {
		return convertLegacyShapeTokenToCompact(triangleEncoded);
	}
	Set<Long> remaining = new HashSet<>(sorted.size() * 2);
	for (BlockPos pos : sorted) {
		if (pos != null) {
			remaining.add(BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ()));
		}
	}
	List<String> tokenBodies = new ArrayList<>();
	List<Character> tokenTypes = new ArrayList<>();
	// Greedy longest-line extraction first; this gives strong compression for paths/outlines.
	while (true) {
		LineCandidate best = findBestLineCandidate(remaining);
		if (best == null || best.length < 3) {
			break;
		}
		StringBuilder body = new StringBuilder(24);
		appendCvSigned(body, best.startX - anchorX);
		appendCvSigned(body, best.startY - anchorY);
		appendCvSigned(body, best.startZ - anchorZ);
		appendCvUnsigned(body, best.axis);
		appendCvUnsigned(body, best.length);
		tokenTypes.add('L');
		tokenBodies.add(body.toString());
		for (int i = 0; i < best.length; i++) {
			int x = best.startX + (best.axis == 0 ? i : 0);
			int y = best.startY + (best.axis == 1 ? i : 0);
			int z = best.startZ + (best.axis == 2 ? i : 0);
			remaining.remove(BlockPos.asLong(x, y, z));
		}
	}
	if (!remaining.isEmpty()) {
		List<BlockPos> leftovers = new ArrayList<>(remaining.size());
		for (long packed : remaining) {
			leftovers.add(BlockPos.of(packed));
		}
		leftovers.sort((a, b) -> {
			int cx = Integer.compare(a.getX(), b.getX());
			if (cx != 0) return cx;
			int cy = Integer.compare(a.getY(), b.getY());
			if (cy != 0) return cy;
			return Integer.compare(a.getZ(), b.getZ());
		});
		StringBuilder body = new StringBuilder(24 + leftovers.size() * 8);
		appendCvUnsigned(body, leftovers.size());
		BlockPos first = leftovers.get(0);
		appendCvSigned(body, first.getX() - anchorX);
		appendCvSigned(body, first.getY() - anchorY);
		appendCvSigned(body, first.getZ() - anchorZ);
		int prevX = first.getX();
		int prevY = first.getY();
		int prevZ = first.getZ();
		for (int i = 1; i < leftovers.size(); i++) {
			BlockPos cur = leftovers.get(i);
			appendCvSigned(body, cur.getX() - prevX);
			appendCvSigned(body, cur.getY() - prevY);
			appendCvSigned(body, cur.getZ() - prevZ);
			prevX = cur.getX();
			prevY = cur.getY();
			prevZ = cur.getZ();
		}
		tokenTypes.add('P');
		tokenBodies.add(body.toString());
	}
	StringBuilder out = new StringBuilder(24 + tokenBodies.stream().mapToInt(String::length).sum());
	appendCvSigned(out, anchorX);
	appendCvSigned(out, anchorY);
	appendCvSigned(out, anchorZ);
	appendCvUnsigned(out, tokenBodies.size());
	for (int i = 0; i < tokenBodies.size(); i++) {
		String body = tokenBodies.get(i);
		out.append(tokenTypes.get(i));
		appendCvUnsigned(out, body.length());
		out.append(body);
	}
	return out.length() == 0 ? SAFE_EMPTY : out.toString();
}

private static String encodeOffsetListRaw(List<BlockPos> sorted) {
	if (sorted == null || sorted.isEmpty()) {
		return SAFE_EMPTY;
	}
	StringBuilder out = new StringBuilder();
	boolean first = true;
	for (BlockPos pos : sorted) {
		if (pos == null) {
			continue;
		}
		if (!first) {
			out.append(';');
		}
		out.append(encodeSigned(pos.getX())).append(',').append(encodeSigned(pos.getY())).append(',').append(encodeSigned(pos.getZ()));
		first = false;
	}
	return first ? SAFE_EMPTY : out.toString();
}

private static final class LineCandidate {
	private final int startX;
	private final int startY;
	private final int startZ;
	private final int axis;
	private final int length;

	private LineCandidate(int startX, int startY, int startZ, int axis, int length) {
		this.startX = startX;
		this.startY = startY;
		this.startZ = startZ;
		this.axis = axis;
		this.length = length;
	}
}

private static LineCandidate findBestLineCandidate(Set<Long> remaining) {
	if (remaining == null || remaining.isEmpty()) {
		return null;
	}
	LineCandidate best = null;
	for (long packed : remaining) {
		BlockPos pos = BlockPos.of(packed);
		int x = pos.getX();
		int y = pos.getY();
		int z = pos.getZ();
		for (int axis = 0; axis < 3; axis++) {
			int prevX = x - (axis == 0 ? 1 : 0);
			int prevY = y - (axis == 1 ? 1 : 0);
			int prevZ = z - (axis == 2 ? 1 : 0);
			if (remaining.contains(BlockPos.asLong(prevX, prevY, prevZ))) {
				continue;
			}
			int len = 0;
			int curX = x;
			int curY = y;
			int curZ = z;
			while (remaining.contains(BlockPos.asLong(curX, curY, curZ)) && len < 4096) {
				len++;
				curX += (axis == 0 ? 1 : 0);
				curY += (axis == 1 ? 1 : 0);
				curZ += (axis == 2 ? 1 : 0);
			}
			if (len < 2) {
				continue;
			}
			if (best == null || len > best.length) {
				best = new LineCandidate(x, y, z, axis, len);
			}
		}
	}
	return best;
}

private static String tryEncodeTriangleShape(List<BlockPos> sorted) {
	if (sorted == null || sorted.size() < 3) {
		return null;
	}
	int y = sorted.get(0).getY();
	for (BlockPos p : sorted) {
		if (p.getY() != y) {
			return null;
		}
	}
	int minX = Integer.MAX_VALUE;
	int maxX = Integer.MIN_VALUE;
	int minZ = Integer.MAX_VALUE;
	int maxZ = Integer.MIN_VALUE;
	Set<Long> set = new HashSet<>(sorted.size() * 2);
	for (BlockPos p : sorted) {
		minX = Math.min(minX, p.getX());
		maxX = Math.max(maxX, p.getX());
		minZ = Math.min(minZ, p.getZ());
		maxZ = Math.max(maxZ, p.getZ());
		set.add(BlockPos.asLong(p.getX(), p.getY(), p.getZ()));
	}
	int width = maxX - minX + 1;
	int depth = maxZ - minZ + 1;
	if (width != depth || width < 2) {
		return null;
	}
	int leg = width - 1;
	for (int xSign : new int[] { 1, -1 }) {
		for (int zSign : new int[] { 1, -1 }) {
			int baseX = xSign > 0 ? minX : maxX;
			int baseZ = zSign > 0 ? minZ : maxZ;
			Set<Long> fill = new HashSet<>();
			for (int i = 0; i <= leg; i++) {
				for (int j = 0; j <= i; j++) {
					int x = baseX + (xSign * j);
					int z = baseZ + (zSign * i);
					fill.add(BlockPos.asLong(x, y, z));
				}
			}
			if (fill.equals(set)) {
				int dirFlags = (xSign < 0 ? 1 : 0) | ((zSign < 0 ? 1 : 0) << 1);
				return "TRI," + encodeSigned(baseX) + "," + encodeSigned(y) + "," + encodeSigned(baseZ)
					+ "," + toBase36(dirFlags) + "," + toBase36(leg) + "," + toBase36(0);
			}
		}
	}
	return null;
}

private static String convertLegacyShapeTokenToCompact(String legacyToken) {
	if (legacyToken == null || legacyToken.isBlank()) {
		return SAFE_EMPTY;
	}
	String[] p = legacyToken.split(",");
	if (p.length <= 1) {
		return SAFE_EMPTY;
	}
	char type;
	StringBuilder body = new StringBuilder(24);
	int anchorX;
	int anchorY;
	int anchorZ;
	if ("LX".equalsIgnoreCase(p[0]) && p.length == 5) {
		type = 'L';
		anchorX = decodeSigned(p[1], 0);
		anchorY = decodeSigned(p[2], 0);
		anchorZ = decodeSigned(p[3], 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvUnsigned(body, 0);
		appendCvUnsigned(body, fromBase36(p[4], 0));
	} else if ("LY".equalsIgnoreCase(p[0]) && p.length == 5) {
		type = 'L';
		anchorX = decodeSigned(p[1], 0);
		anchorY = decodeSigned(p[2], 0);
		anchorZ = decodeSigned(p[3], 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvUnsigned(body, 1);
		appendCvUnsigned(body, fromBase36(p[4], 0));
	} else if ("LZ".equalsIgnoreCase(p[0]) && p.length == 5) {
		type = 'L';
		anchorX = decodeSigned(p[1], 0);
		anchorY = decodeSigned(p[2], 0);
		anchorZ = decodeSigned(p[3], 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvUnsigned(body, 2);
		appendCvUnsigned(body, fromBase36(p[4], 0));
	} else if ("RF".equalsIgnoreCase(p[0]) && p.length == 6) {
		type = 'R';
		anchorX = decodeSigned(p[1], 0);
		anchorY = decodeSigned(p[2], 0);
		anchorZ = decodeSigned(p[3], 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvUnsigned(body, fromBase36(p[4], 1));
		appendCvUnsigned(body, fromBase36(p[5], 1));
	} else if ("BF".equalsIgnoreCase(p[0]) && p.length == 7) {
		type = 'B';
		anchorX = decodeSigned(p[1], 0);
		anchorY = decodeSigned(p[2], 0);
		anchorZ = decodeSigned(p[3], 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvUnsigned(body, fromBase36(p[4], 1));
		appendCvUnsigned(body, fromBase36(p[5], 1));
		appendCvUnsigned(body, fromBase36(p[6], 1));
	} else if ("ROY".equalsIgnoreCase(p[0]) && p.length == 6) {
		type = 'O';
		anchorX = decodeSigned(p[1], 0);
		anchorY = decodeSigned(p[2], 0);
		anchorZ = decodeSigned(p[3], 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvUnsigned(body, fromBase36(p[4], 1));
		appendCvUnsigned(body, fromBase36(p[5], 1));
		appendCvUnsigned(body, 0);
	} else if ("TRI".equalsIgnoreCase(p[0]) && p.length >= 7) {
		type = 'T';
		anchorX = decodeSigned(p[1], 0);
		anchorY = decodeSigned(p[2], 0);
		anchorZ = decodeSigned(p[3], 0);
		appendCvSigned(body, 0);
		appendCvSigned(body, 0);
		appendCvUnsigned(body, fromBase36(p[4], 0));
		appendCvUnsigned(body, fromBase36(p[5], 0));
		appendCvUnsigned(body, fromBase36(p[6], 0));
		appendCvUnsigned(body, p.length >= 8 ? fromBase36(p[7], 0) : 0);
	} else {
		return legacyToken;
	}
	StringBuilder out = new StringBuilder(24 + body.length());
	appendCvSigned(out, anchorX);
	appendCvSigned(out, anchorY);
	appendCvSigned(out, anchorZ);
	appendCvUnsigned(out, 1);
	out.append(type);
	appendCvUnsigned(out, body.length());
	out.append(body);
	return out.toString();
}

private static String tryEncodeLineShape(List<BlockPos> sorted) {
	if (sorted == null || sorted.size() < 2) {
		return null;
	}
	boolean sameY = true;
	boolean sameZ = true;
	int y = sorted.get(0).getY();
	int z = sorted.get(0).getZ();
	int minX = Integer.MAX_VALUE;
	int maxX = Integer.MIN_VALUE;
	Set<Integer> seenX = new HashSet<>();
	for (BlockPos pos : sorted) {
		if (pos == null) {
			continue;
		}
		sameY &= pos.getY() == y;
		sameZ &= pos.getZ() == z;
		minX = Math.min(minX, pos.getX());
		maxX = Math.max(maxX, pos.getX());
		seenX.add(pos.getX());
	}
	if (sameY && sameZ && seenX.size() == sorted.size()) {
		int len = maxX - minX + 1;
		if (len == sorted.size()) {
			return "LX," + encodeSigned(minX) + "," + encodeSigned(y) + "," + encodeSigned(z) + "," + toBase36(len);
		}
	}
	boolean sameX = true;
	sameZ = true;
	int x = sorted.get(0).getX();
	minX = Integer.MAX_VALUE;
	maxX = Integer.MIN_VALUE;
	Set<Integer> seenY = new HashSet<>();
	for (BlockPos pos : sorted) {
		if (pos == null) {
			continue;
		}
		sameX &= pos.getX() == x;
		sameZ &= pos.getZ() == z;
		minX = Math.min(minX, pos.getY());
		maxX = Math.max(maxX, pos.getY());
		seenY.add(pos.getY());
	}
	if (sameX && sameZ && seenY.size() == sorted.size()) {
		int len = maxX - minX + 1;
		if (len == sorted.size()) {
			return "LY," + encodeSigned(x) + "," + encodeSigned(minX) + "," + encodeSigned(z) + "," + toBase36(len);
		}
	}
	sameX = true;
	sameY = true;
	x = sorted.get(0).getX();
	y = sorted.get(0).getY();
	minX = Integer.MAX_VALUE;
	maxX = Integer.MIN_VALUE;
	Set<Integer> seenZ = new HashSet<>();
	for (BlockPos pos : sorted) {
		if (pos == null) {
			continue;
		}
		sameX &= pos.getX() == x;
		sameY &= pos.getY() == y;
		minX = Math.min(minX, pos.getZ());
		maxX = Math.max(maxX, pos.getZ());
		seenZ.add(pos.getZ());
	}
	if (sameX && sameY && seenZ.size() == sorted.size()) {
		int len = maxX - minX + 1;
		if (len == sorted.size()) {
			return "LZ," + encodeSigned(x) + "," + encodeSigned(y) + "," + encodeSigned(minX) + "," + toBase36(len);
		}
	}
	return null;
}

private static String tryEncodeRectFillShape(List<BlockPos> sorted) {
	if (sorted == null || sorted.size() < 4) {
		return null;
	}
	int y = sorted.get(0).getY();
	int minX = Integer.MAX_VALUE;
	int maxX = Integer.MIN_VALUE;
	int minZ = Integer.MAX_VALUE;
	int maxZ = Integer.MIN_VALUE;
	Set<Long> seen = new HashSet<>();
	for (BlockPos pos : sorted) {
		if (pos == null || pos.getY() != y) {
			return null;
		}
		minX = Math.min(minX, pos.getX());
		maxX = Math.max(maxX, pos.getX());
		minZ = Math.min(minZ, pos.getZ());
		maxZ = Math.max(maxZ, pos.getZ());
		long key = (((long) pos.getX()) << 32) ^ (pos.getZ() & 0xFFFFFFFFL);
		if (!seen.add(key)) {
			return null;
		}
	}
	int width = maxX - minX + 1;
	int depth = maxZ - minZ + 1;
	if (width <= 0 || depth <= 0) {
		return null;
	}
	long expected = (long) width * (long) depth;
	if (expected != sorted.size()) {
		return null;
	}
	return "RF," + encodeSigned(minX) + "," + encodeSigned(y) + "," + encodeSigned(minZ) + "," + toBase36(width) + "," + toBase36(depth);
}

private static String tryEncodeRectOutlineShape(List<BlockPos> sorted) {
	if (sorted == null || sorted.size() < 8) {
		return null;
	}
	String yPlane = tryEncodeRectOutlineOnY(sorted);
	if (yPlane != null) {
		return yPlane;
	}
	String xPlane = tryEncodeRectOutlineOnX(sorted);
	if (xPlane != null) {
		return xPlane;
	}
	return tryEncodeRectOutlineOnZ(sorted);
}

private static String tryEncodeRectOutlineOnY(List<BlockPos> sorted) {
	int y = sorted.get(0).getY();
	int minX = Integer.MAX_VALUE;
	int maxX = Integer.MIN_VALUE;
	int minZ = Integer.MAX_VALUE;
	int maxZ = Integer.MIN_VALUE;
	Set<Long> seen = new HashSet<>();
	for (BlockPos pos : sorted) {
		if (pos == null || pos.getY() != y) {
			return null;
		}
		minX = Math.min(minX, pos.getX());
		maxX = Math.max(maxX, pos.getX());
		minZ = Math.min(minZ, pos.getZ());
		maxZ = Math.max(maxZ, pos.getZ());
		long key = (((long) pos.getX()) << 32) ^ (pos.getZ() & 0xFFFFFFFFL);
		if (!seen.add(key)) {
			return null;
		}
	}
	int width = maxX - minX + 1;
	int depth = maxZ - minZ + 1;
	if (width < 2 || depth < 2) {
		return null;
	}
	int expected = (2 * (width + depth)) - 4;
	if (expected != sorted.size()) {
		return null;
	}
	for (BlockPos pos : sorted) {
		boolean onBorder = pos.getX() == minX || pos.getX() == maxX || pos.getZ() == minZ || pos.getZ() == maxZ;
		if (!onBorder) {
			return null;
		}
	}
	return "ROY," + encodeSigned(minX) + "," + encodeSigned(y) + "," + encodeSigned(minZ) + "," + toBase36(width) + "," + toBase36(depth);
}

private static String tryEncodeRectOutlineOnX(List<BlockPos> sorted) {
	int x = sorted.get(0).getX();
	int minY = Integer.MAX_VALUE;
	int maxY = Integer.MIN_VALUE;
	int minZ = Integer.MAX_VALUE;
	int maxZ = Integer.MIN_VALUE;
	Set<Long> seen = new HashSet<>();
	for (BlockPos pos : sorted) {
		if (pos == null || pos.getX() != x) {
			return null;
		}
		minY = Math.min(minY, pos.getY());
		maxY = Math.max(maxY, pos.getY());
		minZ = Math.min(minZ, pos.getZ());
		maxZ = Math.max(maxZ, pos.getZ());
		long key = (((long) pos.getY()) << 32) ^ (pos.getZ() & 0xFFFFFFFFL);
		if (!seen.add(key)) {
			return null;
		}
	}
	int height = maxY - minY + 1;
	int depth = maxZ - minZ + 1;
	if (height < 2 || depth < 2) {
		return null;
	}
	int expected = (2 * (height + depth)) - 4;
	if (expected != sorted.size()) {
		return null;
	}
	for (BlockPos pos : sorted) {
		boolean onBorder = pos.getY() == minY || pos.getY() == maxY || pos.getZ() == minZ || pos.getZ() == maxZ;
		if (!onBorder) {
			return null;
		}
	}
	return "ROX," + encodeSigned(x) + "," + encodeSigned(minY) + "," + encodeSigned(minZ) + "," + toBase36(height) + "," + toBase36(depth);
}

private static String tryEncodeRectOutlineOnZ(List<BlockPos> sorted) {
	int z = sorted.get(0).getZ();
	int minX = Integer.MAX_VALUE;
	int maxX = Integer.MIN_VALUE;
	int minY = Integer.MAX_VALUE;
	int maxY = Integer.MIN_VALUE;
	Set<Long> seen = new HashSet<>();
	for (BlockPos pos : sorted) {
		if (pos == null || pos.getZ() != z) {
			return null;
		}
		minX = Math.min(minX, pos.getX());
		maxX = Math.max(maxX, pos.getX());
		minY = Math.min(minY, pos.getY());
		maxY = Math.max(maxY, pos.getY());
		long key = (((long) pos.getX()) << 32) ^ (pos.getY() & 0xFFFFFFFFL);
		if (!seen.add(key)) {
			return null;
		}
	}
	int width = maxX - minX + 1;
	int height = maxY - minY + 1;
	if (width < 2 || height < 2) {
		return null;
	}
	int expected = (2 * (width + height)) - 4;
	if (expected != sorted.size()) {
		return null;
	}
	for (BlockPos pos : sorted) {
		boolean onBorder = pos.getX() == minX || pos.getX() == maxX || pos.getY() == minY || pos.getY() == maxY;
		if (!onBorder) {
			return null;
		}
	}
	return "ROZ," + encodeSigned(minX) + "," + encodeSigned(minY) + "," + encodeSigned(z) + "," + toBase36(width) + "," + toBase36(height);
}

private static String tryEncodeGreedyLineTokens(List<BlockPos> sorted) {
	if (sorted == null || sorted.size() < 6) {
		return null;
	}
	Set<Long> remaining = new HashSet<>();
	for (BlockPos pos : sorted) {
		if (pos != null) {
			remaining.add(BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ()));
		}
	}
	if (remaining.isEmpty()) {
		return null;
	}
	List<String> tokens = new ArrayList<>();
	int encodedByLines = 0;
	for (BlockPos origin : sorted) {
		if (origin == null) {
			continue;
		}
		long key = BlockPos.asLong(origin.getX(), origin.getY(), origin.getZ());
		if (!remaining.contains(key)) {
			continue;
		}
		OffsetLineRun run = findBestLineRun(remaining, origin);
		if (run != null && run.length >= 3) {
			tokens.add(run.toToken());
			encodedByLines += run.length;
			for (int i = 0; i < run.length; i++) {
				int x = run.startX + (run.axis == 0 ? i : 0);
				int y = run.startY + (run.axis == 1 ? i : 0);
				int z = run.startZ + (run.axis == 2 ? i : 0);
				remaining.remove(BlockPos.asLong(x, y, z));
			}
			continue;
		}
	}
	if (encodedByLines <= 0 || tokens.isEmpty()) {
		return null;
	}
	List<BlockPos> leftovers = new ArrayList<>(remaining.size());
	for (long packed : remaining) {
		leftovers.add(BlockPos.of(packed));
	}
	leftovers.sort((a, b) -> {
		int cx = Integer.compare(a.getX(), b.getX());
		if (cx != 0) return cx;
		int cy = Integer.compare(a.getY(), b.getY());
		if (cy != 0) return cy;
		return Integer.compare(a.getZ(), b.getZ());
	});
	StringBuilder out = new StringBuilder();
	boolean first = true;
	for (String token : tokens) {
		if (token == null || token.isBlank()) {
			continue;
		}
		if (!first) {
			out.append(';');
		}
		out.append(token);
		first = false;
	}
	for (BlockPos pos : leftovers) {
		if (!first) {
			out.append(';');
		}
		out.append(encodeSigned(pos.getX())).append(',').append(encodeSigned(pos.getY())).append(',').append(encodeSigned(pos.getZ()));
		first = false;
	}
	return first ? SAFE_EMPTY : out.toString();
}

private static OffsetLineRun findBestLineRun(Set<Long> remaining, BlockPos origin) {
	if (remaining == null || remaining.isEmpty() || origin == null) {
		return null;
	}
	OffsetLineRun best = null;
	for (int axis = 0; axis < 3; axis++) {
		int stepX = axis == 0 ? 1 : 0;
		int stepY = axis == 1 ? 1 : 0;
		int stepZ = axis == 2 ? 1 : 0;
		int sx = origin.getX();
		int sy = origin.getY();
		int sz = origin.getZ();
		while (remaining.contains(BlockPos.asLong(sx - stepX, sy - stepY, sz - stepZ))) {
			sx -= stepX;
			sy -= stepY;
			sz -= stepZ;
		}
		int len = 0;
		while (remaining.contains(BlockPos.asLong(sx + (stepX * len), sy + (stepY * len), sz + (stepZ * len)))) {
			len++;
		}
		if (len <= 0) {
			continue;
		}
		OffsetLineRun candidate = new OffsetLineRun(axis, sx, sy, sz, len);
		if (best == null || candidate.length > best.length) {
			best = candidate;
		}
	}
	return best;
}

private static final class OffsetLineRun {
	private final int axis; // 0=X, 1=Y, 2=Z
	private final int startX;
	private final int startY;
	private final int startZ;
	private final int length;

	private OffsetLineRun(int axis, int startX, int startY, int startZ, int length) {
		this.axis = axis;
		this.startX = startX;
		this.startY = startY;
		this.startZ = startZ;
		this.length = length;
	}

	private String toToken() {
		String prefix = axis == 0 ? "LX" : (axis == 1 ? "LY" : "LZ");
		return prefix + "," + encodeSigned(startX) + "," + encodeSigned(startY) + "," + encodeSigned(startZ) + "," + toBase36(length);
	}
}

private static String tryEncodeBoxFillShape(List<BlockPos> sorted) {
	if (sorted == null || sorted.size() < 8) {
		return null;
	}
	int minX = Integer.MAX_VALUE;
	int maxX = Integer.MIN_VALUE;
	int minY = Integer.MAX_VALUE;
	int maxY = Integer.MIN_VALUE;
	int minZ = Integer.MAX_VALUE;
	int maxZ = Integer.MIN_VALUE;
	Set<Long> seen = new HashSet<>();
	for (BlockPos pos : sorted) {
		if (pos == null) {
			return null;
		}
		minX = Math.min(minX, pos.getX());
		maxX = Math.max(maxX, pos.getX());
		minY = Math.min(minY, pos.getY());
		maxY = Math.max(maxY, pos.getY());
		minZ = Math.min(minZ, pos.getZ());
		maxZ = Math.max(maxZ, pos.getZ());
		long key = BlockPos.asLong(pos.getX(), pos.getY(), pos.getZ());
		if (!seen.add(key)) {
			return null;
		}
	}
	int width = maxX - minX + 1;
	int height = maxY - minY + 1;
	int depth = maxZ - minZ + 1;
	if (width <= 0 || height <= 0 || depth <= 0) {
		return null;
	}
	long expected = (long) width * (long) height * (long) depth;
	if (expected != sorted.size()) {
		return null;
	}
	return "BF," + encodeSigned(minX) + "," + encodeSigned(minY) + "," + encodeSigned(minZ)
		+ "," + toBase36(width) + "," + toBase36(height) + "," + toBase36(depth);
}

	private static int estimateClumpMembersTokenLength(String remoteId, String clumpOffsets) {
		String rid = remoteId != null ? remoteId : "";
		String offsets = (clumpOffsets == null || clumpOffsets.isBlank()) ? SAFE_EMPTY : clumpOffsets;
		return TOKEN_CLUMP_MEMBERS.length() + 2 + encodeSafeString(rid).length() + offsets.length();
	}

	private static int estimateClumpPatchTokenLength(String remoteId, ClumpDeltaPayload payload) {
		String rid = remoteId != null ? remoteId : "";
		String add = payload != null ? payload.addOffsets : SAFE_EMPTY;
		String remove = payload != null ? payload.removeOffsets : SAFE_EMPTY;
		String before = payload != null ? payload.beforeSignature : SAFE_EMPTY;
		String after = payload != null ? payload.afterSignature : SAFE_EMPTY;
		return TOKEN_CLUMP_PATCH.length() + 2 + encodeSafeString(rid).length() + add.length() + 1 + remove.length() + 1 + before.length() + 1 + after.length();
	}

	private static String clumpOffsetsFingerprint(String rawOffsets) {
		if (rawOffsets == null || rawOffsets.isBlank() || SAFE_EMPTY.equals(rawOffsets)) {
			return SAFE_EMPTY;
		}
		int hash = rawOffsets.hashCode() & 0x7FFFFFFF;
		return toBase36(hash);
	}

	private static String encodeClumpOffsets(ClumpData clump, int baseX, int baseY, int baseZ) {
		if (clump == null || clump.getMembersByPos().isEmpty()) {
			return SAFE_EMPTY;
		}
		// Encode full clump state with the same shape-aware compressor used for deltas
		// so common fills/outlines/lines stay compact.
		List<BlockPos> relative = new ArrayList<>(clump.getMembersByPos().size());
		for (BlockPos pos : clump.getMembersByPos().keySet()) {
			if (pos == null) {
				continue;
			}
			relative.add(new BlockPos(pos.getX() - baseX, pos.getY() - baseY, pos.getZ() - baseZ));
		}
		return encodeOffsetList(relative);
	}

private static List<BlockPos> decodeClumpOffsets(String raw) {
	if (raw == null || raw.isBlank() || SAFE_EMPTY.equals(raw) || "-".equals(raw)) {
		return List.of();
		}
	List<BlockPos> compactDecoded = decodeCompactOffsetStream(raw);
	if (compactDecoded != null) {
		return compactDecoded;
	}
		String decoded = raw;
		boolean looksDirect = raw.indexOf(',') >= 0 && (raw.indexOf('P') >= 0 || raw.indexOf('p') >= 0 || raw.indexOf('N') >= 0 || raw.indexOf('n') >= 0);
		if (!looksDirect) {
			String safeDecoded = decodeSafeString(raw);
			if (safeDecoded != null && !safeDecoded.isBlank()) {
				decoded = safeDecoded;
			}
		}
	String[] parts = decoded.split(";");
	List<BlockPos> out = new ArrayList<>(parts.length);
	for (String part : parts) {
		if (part == null || part.isBlank()) {
			continue;
		}
		if (decodeCompressedOffsetToken(part, out)) {
			continue;
		}
		String[] xyz = part.split(",");
		if (xyz.length != 3) {
			continue;
			}
			int dx = decodeSigned(xyz[0], parseInt(xyz[0], 0));
			int dy = decodeSigned(xyz[1], parseInt(xyz[1], 0));
			int dz = decodeSigned(xyz[2], parseInt(xyz[2], 0));
		out.add(new BlockPos(dx, dy, dz));
	}
	return out;
}

private static List<BlockPos> decodeCompactOffsetStream(String raw) {
	if (raw == null || raw.isBlank()) {
		return null;
	}
	CharVarReader reader = new CharVarReader(raw, 0);
	long anchorX = readCvSigned(reader, Long.MIN_VALUE);
	long anchorY = readCvSigned(reader, Long.MIN_VALUE);
	long anchorZ = readCvSigned(reader, Long.MIN_VALUE);
	long tokenCount = readCvUnsigned(reader, -1L);
	if (anchorX == Long.MIN_VALUE || anchorY == Long.MIN_VALUE || anchorZ == Long.MIN_VALUE || tokenCount < 0 || tokenCount > 10_000L) {
		return null;
	}
	List<BlockPos> out = new ArrayList<>();
	for (int i = 0; i < tokenCount; i++) {
		if (!reader.hasRemaining()) {
			return null;
		}
		char type = reader.readChar();
		long lenLong = readCvUnsigned(reader, -1L);
		if (lenLong < 0 || lenLong > reader.remaining()) {
			return null;
		}
		String body = reader.readFixed((int) lenLong);
		if (!decodeCompactOffsetToken(type, body, (int) anchorX, (int) anchorY, (int) anchorZ, out)) {
			return null;
		}
	}
	if (reader.hasRemaining()) {
		return null;
	}
	return out;
}

private static boolean decodeCompactOffsetToken(char type, String body, int anchorX, int anchorY, int anchorZ, List<BlockPos> out) {
	if (body == null || out == null) {
		return false;
	}
	CharVarReader r = new CharVarReader(body, 0);
	if (type == 'B') {
		int x0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int y0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int z0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int dx = (int) readCvUnsigned(r, 0L);
		int dy = (int) readCvUnsigned(r, 0L);
		int dz = (int) readCvUnsigned(r, 0L);
		if (dx <= 0 || dy <= 0 || dz <= 0) return false;
		for (int x = 0; x < dx; x++) {
			for (int y = 0; y < dy; y++) {
				for (int z = 0; z < dz; z++) {
					out.add(new BlockPos(anchorX + x0 + x, anchorY + y0 + y, anchorZ + z0 + z));
				}
			}
		}
		return true;
	}
	if (type == 'R') {
		int x0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int y0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int z0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int dx = (int) readCvUnsigned(r, 0L);
		int dz = (int) readCvUnsigned(r, 0L);
		if (dx <= 0 || dz <= 0) return false;
		for (int x = 0; x < dx; x++) {
			for (int z = 0; z < dz; z++) {
				out.add(new BlockPos(anchorX + x0 + x, anchorY + y0, anchorZ + z0 + z));
			}
		}
		return true;
	}
	if (type == 'O') {
		int x0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int y0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int z0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int dx = (int) readCvUnsigned(r, 0L);
		int dz = (int) readCvUnsigned(r, 0L);
		if (dx < 2 || dz < 2) return false;
		for (int x = 0; x < dx; x++) {
			out.add(new BlockPos(anchorX + x0 + x, anchorY + y0, anchorZ + z0));
			out.add(new BlockPos(anchorX + x0 + x, anchorY + y0, anchorZ + z0 + dz - 1));
		}
		for (int z = 1; z < dz - 1; z++) {
			out.add(new BlockPos(anchorX + x0, anchorY + y0, anchorZ + z0 + z));
			out.add(new BlockPos(anchorX + x0 + dx - 1, anchorY + y0, anchorZ + z0 + z));
		}
		return true;
	}
	if (type == 'L') {
		int x0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int y0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int z0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int axis = (int) readCvUnsigned(r, -1L);
		int len = (int) readCvUnsigned(r, 0L);
		if (axis < 0 || axis > 2 || len <= 0) return false;
		for (int i = 0; i < len; i++) {
			out.add(new BlockPos(
				anchorX + x0 + (axis == 0 ? i : 0),
				anchorY + y0 + (axis == 1 ? i : 0),
				anchorZ + z0 + (axis == 2 ? i : 0)
			));
		}
		return true;
	}
	if (type == 'T') {
		int x0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int z0 = (int) readCvSigned(r, Long.MIN_VALUE);
		int dirFlags = (int) readCvUnsigned(r, 0L);
		int leg = (int) readCvUnsigned(r, 0L);
		int mode = (int) readCvUnsigned(r, 0L);
		int edges = (int) readCvUnsigned(r, 7L);
		if (leg < 1) return false;
		int xSign = ((dirFlags & 1) == 0) ? 1 : -1;
		int zSign = ((dirFlags & 2) == 0) ? 1 : -1;
		int baseX = anchorX + x0;
		int baseZ = anchorZ + z0;
		int y = anchorY;
		if (mode == 0) {
			for (int i = 0; i <= leg; i++) {
				for (int j = 0; j <= i; j++) {
					out.add(new BlockPos(baseX + xSign * j, y, baseZ + zSign * i));
				}
			}
		} else {
			if ((edges & 1) != 0) {
				for (int i = 0; i <= leg; i++) out.add(new BlockPos(baseX + xSign * i, y, baseZ));
			}
			if ((edges & 2) != 0) {
				for (int i = 0; i <= leg; i++) out.add(new BlockPos(baseX, y, baseZ + zSign * i));
			}
			if ((edges & 4) != 0) {
				for (int i = 0; i <= leg; i++) out.add(new BlockPos(baseX + xSign * i, y, baseZ + zSign * i));
			}
		}
		return true;
	}
	if (type == 'P') {
		int count = (int) readCvUnsigned(r, 0L);
		if (count <= 0) return false;
		int x = anchorX + (int) readCvSigned(r, Long.MIN_VALUE);
		int y = anchorY + (int) readCvSigned(r, Long.MIN_VALUE);
		int z = anchorZ + (int) readCvSigned(r, Long.MIN_VALUE);
		out.add(new BlockPos(x, y, z));
		for (int i = 1; i < count; i++) {
			x += (int) readCvSigned(r, Long.MIN_VALUE);
			y += (int) readCvSigned(r, Long.MIN_VALUE);
			z += (int) readCvSigned(r, Long.MIN_VALUE);
			out.add(new BlockPos(x, y, z));
		}
		return true;
	}
	return false;
}

private static boolean decodeCompressedOffsetToken(String token, List<BlockPos> out) {
	if (token == null || token.isBlank() || out == null) {
		return false;
	}
	String[] p = token.split(",");
	if (p.length == 5 && "LX".equalsIgnoreCase(p[0])) {
		int x = decodeSigned(p[1], 0);
		int y = decodeSigned(p[2], 0);
		int z = decodeSigned(p[3], 0);
		int len = fromBase36(p[4], 0);
		if (len <= 0 || len > 4096) {
			return false;
		}
		for (int i = 0; i < len; i++) {
			out.add(new BlockPos(x + i, y, z));
		}
		return true;
	}
	if (p.length == 5 && "LY".equalsIgnoreCase(p[0])) {
		int x = decodeSigned(p[1], 0);
		int y = decodeSigned(p[2], 0);
		int z = decodeSigned(p[3], 0);
		int len = fromBase36(p[4], 0);
		if (len <= 0 || len > 4096) {
			return false;
		}
		for (int i = 0; i < len; i++) {
			out.add(new BlockPos(x, y + i, z));
		}
		return true;
	}
	if (p.length == 5 && "LZ".equalsIgnoreCase(p[0])) {
		int x = decodeSigned(p[1], 0);
		int y = decodeSigned(p[2], 0);
		int z = decodeSigned(p[3], 0);
		int len = fromBase36(p[4], 0);
		if (len <= 0 || len > 4096) {
			return false;
		}
		for (int i = 0; i < len; i++) {
			out.add(new BlockPos(x, y, z + i));
		}
		return true;
	}
	if (p.length == 6 && "RF".equalsIgnoreCase(p[0])) {
		int minX = decodeSigned(p[1], 0);
		int y = decodeSigned(p[2], 0);
		int minZ = decodeSigned(p[3], 0);
		int width = fromBase36(p[4], 0);
		int depth = fromBase36(p[5], 0);
		if (width <= 0 || depth <= 0 || width > 256 || depth > 256) {
			return false;
		}
		for (int dx = 0; dx < width; dx++) {
			for (int dz = 0; dz < depth; dz++) {
				out.add(new BlockPos(minX + dx, y, minZ + dz));
			}
		}
		return true;
	}
	if (p.length == 7 && "BF".equalsIgnoreCase(p[0])) {
		int minX = decodeSigned(p[1], 0);
		int minY = decodeSigned(p[2], 0);
		int minZ = decodeSigned(p[3], 0);
		int width = fromBase36(p[4], 0);
		int height = fromBase36(p[5], 0);
		int depth = fromBase36(p[6], 0);
		if (width <= 0 || height <= 0 || depth <= 0 || width > 128 || height > 128 || depth > 128) {
			return false;
		}
		for (int dx = 0; dx < width; dx++) {
			for (int dy = 0; dy < height; dy++) {
				for (int dz = 0; dz < depth; dz++) {
					out.add(new BlockPos(minX + dx, minY + dy, minZ + dz));
				}
			}
		}
		return true;
	}
	if (p.length == 6 && "ROY".equalsIgnoreCase(p[0])) {
		int minX = decodeSigned(p[1], 0);
		int y = decodeSigned(p[2], 0);
		int minZ = decodeSigned(p[3], 0);
		int width = fromBase36(p[4], 0);
		int depth = fromBase36(p[5], 0);
		if (width < 2 || depth < 2 || width > 256 || depth > 256) {
			return false;
		}
		for (int dx = 0; dx < width; dx++) {
			out.add(new BlockPos(minX + dx, y, minZ));
			out.add(new BlockPos(minX + dx, y, minZ + depth - 1));
		}
		for (int dz = 1; dz < depth - 1; dz++) {
			out.add(new BlockPos(minX, y, minZ + dz));
			out.add(new BlockPos(minX + width - 1, y, minZ + dz));
		}
		return true;
	}
	if (p.length == 6 && "ROX".equalsIgnoreCase(p[0])) {
		int x = decodeSigned(p[1], 0);
		int minY = decodeSigned(p[2], 0);
		int minZ = decodeSigned(p[3], 0);
		int height = fromBase36(p[4], 0);
		int depth = fromBase36(p[5], 0);
		if (height < 2 || depth < 2 || height > 256 || depth > 256) {
			return false;
		}
		for (int dy = 0; dy < height; dy++) {
			out.add(new BlockPos(x, minY + dy, minZ));
			out.add(new BlockPos(x, minY + dy, minZ + depth - 1));
		}
		for (int dz = 1; dz < depth - 1; dz++) {
			out.add(new BlockPos(x, minY, minZ + dz));
			out.add(new BlockPos(x, minY + height - 1, minZ + dz));
		}
		return true;
	}
	if (p.length == 6 && "ROZ".equalsIgnoreCase(p[0])) {
		int minX = decodeSigned(p[1], 0);
		int minY = decodeSigned(p[2], 0);
		int z = decodeSigned(p[3], 0);
		int width = fromBase36(p[4], 0);
		int height = fromBase36(p[5], 0);
		if (width < 2 || height < 2 || width > 256 || height > 256) {
			return false;
		}
		for (int dx = 0; dx < width; dx++) {
			out.add(new BlockPos(minX + dx, minY, z));
			out.add(new BlockPos(minX + dx, minY + height - 1, z));
		}
		for (int dy = 1; dy < height - 1; dy++) {
			out.add(new BlockPos(minX, minY + dy, z));
			out.add(new BlockPos(minX + width - 1, minY + dy, z));
		}
		return true;
	}
	return false;
}

	private static String toBase36(int value) {
		return Integer.toString(value, 36).toUpperCase(Locale.ROOT);
	}

	private static String toBase36(long value) {
		return Long.toString(value, 36).toUpperCase(Locale.ROOT);
	}

	private static int fromBase36(String raw, int fallback) {
		try {
			return Integer.parseInt(raw, 36);
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static long fromBase36Long(String raw, long fallback) {
		try {
			return Long.parseLong(raw, 36);
		} catch (Exception ignored) {
			return fallback;
		}
	}

	private static String encodeSigned(int value) {
		return value < 0 ? ("N" + toBase36(-value)) : ("P" + toBase36(value));
	}

	private static int decodeSigned(String token, int fallback) {
		if (token == null || token.length() < 2) {
			return fallback;
		}
		char sign = token.charAt(0);
		int mag = fromBase36(token.substring(1), Math.abs(fallback));
		if (sign == 'N' || sign == 'n') {
			return -mag;
		}
		if (sign == 'P' || sign == 'p') {
			return mag;
		}
		return fallback;
	}

	private static String encodeSafeString(String value) {
		String safe = value != null ? value : "";
		if (safe.isEmpty()) {
			return SAFE_EMPTY;
		}
		byte[] data = safe.getBytes(StandardCharsets.UTF_8);
		StringBuilder out = new StringBuilder((data.length * 8 + 4) / 5);
		int buffer = 0;
		int bitsLeft = 0;
		for (byte b : data) {
			buffer = (buffer << 8) | (b & 0xFF);
			bitsLeft += 8;
			while (bitsLeft >= 5) {
				int idx = (buffer >> (bitsLeft - 5)) & 0x1F;
				out.append(BASE32_ALPHABET[idx]);
				bitsLeft -= 5;
			}
		}
		if (bitsLeft > 0) {
			int idx = (buffer << (5 - bitsLeft)) & 0x1F;
			out.append(BASE32_ALPHABET[idx]);
		}
		return out.toString();
	}

	private static String encodeEnvelopeUuidToken(String rawUuid) {
		String normalized = normalizeUuidString(rawUuid);
		if (normalized == null || normalized.isBlank()) {
			return SAFE_EMPTY;
		}
		try {
			UUID uuid = UUID.fromString(normalized);
			byte[] raw = ByteBuffer.allocate(16)
				.putLong(uuid.getMostSignificantBits())
				.putLong(uuid.getLeastSignificantBits())
				.array();
			return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
		} catch (Exception ignored) {
			return SAFE_EMPTY;
		}
	}

	private static String decodeEnvelopeUuidToken(String token) {
		if (token == null || token.isBlank() || SAFE_EMPTY.equals(token)) {
			return "";
		}
		if (token.length() >= 22) {
			try {
				byte[] raw = Base64.getUrlDecoder().decode(token);
				if (raw.length == 16) {
					ByteBuffer bb = ByteBuffer.wrap(raw);
					return new UUID(bb.getLong(), bb.getLong()).toString();
				}
			} catch (Exception ignored) {
			}
		}
		return decodeRemoteIdToken(token);
	}

	// Remote ids are usually UUIDs; compact them to base36 to reduce payload size.
	// Prefixes:
	// - U<base64url-uuid(22 chars)>
	// - S<base32-safe-string> (fallback for non-uuid ids)
	private static String encodeRemoteIdToken(String remoteId) {
		if (remoteId == null || remoteId.isBlank()) {
			return SAFE_EMPTY;
		}
		String normalized = normalizeUuidString(remoteId);
		if (normalized != null && !normalized.isBlank()) {
			try {
				UUID uuid = UUID.fromString(normalized);
				byte[] raw = ByteBuffer.allocate(16)
					.putLong(uuid.getMostSignificantBits())
					.putLong(uuid.getLeastSignificantBits())
					.array();
				return "U" + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
			} catch (Exception ignored) {
			}
		}
		return "S" + encodeSafeString(remoteId);
	}

	private static String decodeRemoteIdToken(String token) {
		if (token == null || token.isBlank() || SAFE_EMPTY.equals(token)) {
			return "";
		}
		char prefix = token.charAt(0);
		String body = token.length() > 1 ? token.substring(1) : "";
		if ((prefix == 'U' || prefix == 'u') && !body.isBlank()) {
			// New compact UUID token: base64url without padding.
			try {
				byte[] raw = Base64.getUrlDecoder().decode(body);
				if (raw.length == 16) {
					ByteBuffer bb = ByteBuffer.wrap(raw);
					return new UUID(bb.getLong(), bb.getLong()).toString();
				}
			} catch (Exception ignored) {
			}
			// Legacy fallback: base36 UUID token.
			try {
				BigInteger bi = new BigInteger(body, 36);
				byte[] src = bi.toByteArray();
				byte[] raw = new byte[16];
				int srcPos = Math.max(0, src.length - 16);
				int copyLen = Math.min(16, src.length);
				System.arraycopy(src, srcPos, raw, 16 - copyLen, copyLen);
				ByteBuffer bb = ByteBuffer.wrap(raw);
				UUID uuid = new UUID(bb.getLong(), bb.getLong());
				return uuid.toString();
			} catch (Exception ignored) {
			}
		}
		if (prefix == 'S' || prefix == 's') {
			return decodeSafeString(body);
		}
		// Backward-compatible fallback for pre-tokenized payload fields.
		return decodeSafeString(token);
	}

	private static String clumpMemberSignature(ClumpData clump) {
		if (clump == null || clump.getMembersByPos().isEmpty()) {
			return "";
		}
		List<BlockPos> positions = new ArrayList<>(clump.getMembersByPos().keySet());
		positions.sort((a, b) -> {
			int cx = Integer.compare(a.getX(), b.getX());
			if (cx != 0) return cx;
			int cy = Integer.compare(a.getY(), b.getY());
			if (cy != 0) return cy;
			return Integer.compare(a.getZ(), b.getZ());
		});
		StringBuilder out = new StringBuilder(positions.size() * 14);
		for (BlockPos pos : positions) {
			out.append(pos.getX()).append(',').append(pos.getY()).append(',').append(pos.getZ()).append(';');
		}
		return out.toString();
	}

	private static String decodeSafeString(String encoded) {
		if (encoded == null || encoded.isBlank() || SAFE_EMPTY.equals(encoded)) {
			return "";
		}
		ByteBuffer out = ByteBuffer.allocate((encoded.length() * 5 + 7) / 8);
		int buffer = 0;
		int bitsLeft = 0;
		for (int i = 0; i < encoded.length(); i++) {
			char c = Character.toUpperCase(encoded.charAt(i));
			int val = c < 128 ? BASE32_LOOKUP[c] : -1;
			if (val < 0) {
				return "";
			}
			buffer = (buffer << 5) | val;
			bitsLeft += 5;
			if (bitsLeft >= 8) {
				out.put((byte) ((buffer >> (bitsLeft - 8)) & 0xFF));
				bitsLeft -= 8;
			}
		}
		byte[] data = new byte[out.position()];
		out.flip();
		out.get(data);
		return new String(data, StandardCharsets.UTF_8);
	}

	private static int[] buildBase32Lookup() {
		int[] map = new int[128];
		for (int i = 0; i < map.length; i++) {
			map[i] = -1;
		}
		for (int i = 0; i < BASE32_ALPHABET.length; i++) {
			char c = BASE32_ALPHABET[i];
			if (c < map.length) {
				map[c] = i;
			}
		}
		return map;
	}

	private static int[] buildCharVarLookup() {
		int[] map = new int[128];
		for (int i = 0; i < map.length; i++) {
			map[i] = -1;
		}
		for (int i = 0; i < CHARVAR_ALPHABET.length; i++) {
			char c = CHARVAR_ALPHABET[i];
			if (c < map.length) {
				map[c] = i;
			}
		}
		return map;
	}

	private static int[] buildWireUnicodeLookup() {
		int[] map = new int[Character.MAX_VALUE + 1];
		Arrays.fill(map, -1);
		for (int i = 0; i < WIRE_UNICODE_SIZE; i++) {
			int code = WIRE_UNICODE_BASE + i;
			if (code >= 0 && code < map.length) {
				map[code] = i;
			}
		}
		return map;
	}

	private static String payloadType(String payload) {
		if (payload == null || payload.isBlank()) {
			return "";
		}
		if (payload.length() >= 2 && isCompactTypeToken(Character.toUpperCase(payload.charAt(1))) && Character.toUpperCase(payload.charAt(0)) == COMPACT_PREFIX) {
			char t = Character.toUpperCase(payload.charAt(1));
			return switch (t) {
				case COMPACT_TYPE_ACTOR -> TYPE_PROFILE;
				case COMPACT_TYPE_ACTOR_REQ -> "ACT_REQ";
				case COMPACT_TYPE_ACK -> "ACK";
				case COMPACT_TYPE_CREATE -> TYPE_CREATE_DIRECT;
				case COMPACT_TYPE_DELETE -> TYPE_DELETE_DIRECT;
				case COMPACT_TYPE_PATCH -> TYPE_ITEM_PATCH_DIRECT;
				case COMPACT_TYPE_CLUMP_PATCH -> TYPE_CLUMP_PATCH_DIRECT;
				case COMPACT_TYPE_MOVE -> TYPE_MOVE_DIRECT;
				case COMPACT_TYPE_CLEAR -> TYPE_CLR_COMMIT;
				case COMPACT_TYPE_SYNC -> "SYNC";
				default -> "";
			};
		}
		String[] p = payload.split("\\|", 3);
		if (p.length < 2 || !PROTOCOL_PREFIX.equals(p[0])) {
			return "";
		}
		return decodeTypeToken(p[1]);
	}

	private String extractPrimaryItemToken(String payload) {
		if (payload == null || payload.isBlank()) {
			return "";
		}
		CompactParsedFrame frame = tryParseCompactFrame(payload, 0, false);
		if (frame == null || frame.body == null || frame.body.isBlank()) {
			return "";
		}
		CharVarReader reader = new CharVarReader(frame.body, 0);
		try {
			return switch (frame.typeToken) {
				case COMPACT_TYPE_CREATE, COMPACT_TYPE_PATCH, COMPACT_TYPE_MOVE, COMPACT_TYPE_CLUMP_PATCH -> {
					String token = readCvBlob(reader);
					yield token != null ? decodeRemoteIdToken(token) : "";
				}
				case COMPACT_TYPE_DELETE -> {
					long count = readCvUnsigned(reader, 0L);
					if (count <= 0L) {
						yield "";
					}
					String token = readCvBlob(reader);
					yield token != null ? decodeRemoteIdToken(token) : "";
				}
				default -> "";
			};
		} catch (Exception ignored) {
			return "";
		}
	}

	private static String encodeTypeToken(String type) {
		if (type == null || type.isBlank()) {
			return "0";
		}
		return switch (type) {
			case TYPE_PING -> "1";
			case TYPE_SYNC -> "2";
			case TYPE_SYNC_DELTA -> "3";
			case TYPE_SYNC_REQ -> "4";
			case TYPE_CLR_REQ -> "5";
			case TYPE_CLR_ACK -> "6";
			case TYPE_CLR_COMMIT -> "7";
			case TYPE_SESS -> "8";
			case TYPE_JOIN -> "9";
			case TYPE_STOP -> "10";
			case TYPE_CREATE_DIRECT -> "11";
			case TYPE_DELETE_DIRECT -> "12";
			case TYPE_ITEM_PATCH_DIRECT -> "13";
			case TYPE_CLUMP_PATCH_DIRECT -> "14";
			case TYPE_MOVE_DIRECT -> "15";
			case TYPE_HELLO -> "16";
			case TYPE_OPS -> "17";
			case TYPE_PROFILE -> "18";
			default -> type.toUpperCase(Locale.ROOT);
		};
	}

	private static String decodeTypeToken(String token) {
		if (token == null || token.isBlank()) {
			return "";
		}
		return switch (token.trim().toUpperCase(Locale.ROOT)) {
			case "1" -> TYPE_PING;
			case "2" -> TYPE_SYNC;
			case "3" -> TYPE_SYNC_DELTA;
			case "4" -> TYPE_SYNC_REQ;
			case "5" -> TYPE_CLR_REQ;
			case "6" -> TYPE_CLR_ACK;
			case "7" -> TYPE_CLR_COMMIT;
			case "8" -> TYPE_SESS;
			case "9" -> TYPE_JOIN;
			case "10" -> TYPE_STOP;
			case "11" -> TYPE_CREATE_DIRECT;
			case "12" -> TYPE_DELETE_DIRECT;
			case "13" -> TYPE_ITEM_PATCH_DIRECT;
			case "14" -> TYPE_CLUMP_PATCH_DIRECT;
			case "15" -> TYPE_MOVE_DIRECT;
			case "16" -> TYPE_HELLO;
			case "17" -> TYPE_OPS;
			case "18" -> TYPE_PROFILE;
			default -> token.trim().toUpperCase(Locale.ROOT);
		};
	}

	private static String previewPayload(String payload) {
		if (payload == null) {
			return "";
		}
		String normalized = payload.replace('\n', ' ').trim();
		if (normalized.length() <= 120) {
			return normalized;
		}
		return normalized.substring(0, 120) + "...";
	}

	private boolean looksLikeCompactPayloadFragment(String plain, String upper) {
		if (plain == null || plain.isBlank()) {
			return false;
		}
		if (!isLikelyPartyTransportLine(upper)) {
			return false;
		}
		int len = plain.length();
		for (int i = 0; i < len - 6; i++) {
			if (Character.toUpperCase(plain.charAt(i)) != COMPACT_PREFIX) {
				continue;
			}
			char token = Character.toUpperCase(plain.charAt(i + 1));
			if (!isCompactTypeToken(token) && token != COMPACT_TYPE_NON_WRAPPED) {
				continue;
			}
			int j = i + 2;
			while (j < len && isCompactWireChar(plain.charAt(j))) {
				j++;
			}
			if (j - i >= 24) {
				return true;
			}
		}
		return false;
	}

	private boolean looksLikeSanitizedPayloadLine(String plain, String upper) {
		if (plain == null || plain.isBlank()) {
			return false;
		}
		if (!isLikelyPartyTransportLine(upper)) {
			return false;
		}
		String trimmed = plain.trim();
		int colon = trimmed.lastIndexOf(':');
		String tail = colon >= 0 && colon + 1 < trimmed.length() ? trimmed.substring(colon + 1).trim() : trimmed;
		if (tail.length() < 16) {
			return false;
		}
		for (int i = 0; i < tail.length(); i++) {
			char c = tail.charAt(i);
			if (c != '*' && !Character.isWhitespace(c)) {
				return false;
			}
		}
		return true;
	}

	private boolean isLikelyPartyTransportLine(String upper) {
		if (upper == null || upper.isBlank()) {
			return false;
		}
		return upper.contains("WWPL")
			|| upper.contains("WU")
			|| upper.contains(">W")
			|| upper.contains(":W")
			|| upper.contains(": W");
	}

	private boolean looksLikeLongWireBlob(String plain, String upper) {
		if (plain == null || plain.isBlank()) {
			return false;
		}
		String trimmed = plain.trim();
		int colon = trimmed.lastIndexOf(':');
		String tail = colon >= 0 && colon + 1 < trimmed.length() ? trimmed.substring(colon + 1).trim() : trimmed;
		if (tail.length() < 20) {
			return false;
		}
		int longest = 0;
		int run = 0;
		boolean dashy = false;
		for (int i = 0; i < tail.length(); i++) {
			char c = tail.charAt(i);
			if (isCompactWireChar(c) || c == COMPACT_REPEAT_SUFFIX_PREFIX) {
				run++;
				if (c == '_' || c == '-') {
					dashy = true;
				}
				if (run > longest) {
					longest = run;
				}
			} else {
				run = 0;
			}
		}
		char first = tail.isEmpty() ? 0 : tail.charAt(0);
		boolean startsWithWirePrefix = first == 'W' || first == 'w';
		if (!startsWithWirePrefix && !isLikelyPartyTransportLine(upper)) {
			return false;
		}
		return longest >= 24 && (dashy || startsWithWirePrefix);
	}

	private boolean looksLikePartyCipherBlob(String plain, String upper) {
		if (plain == null || plain.isBlank() || !isLikelyPartyTransportLine(upper)) {
			return false;
		}
		String trimmed = plain.trim();
		int colon = trimmed.lastIndexOf(':');
		String tail = colon >= 0 && colon + 1 < trimmed.length() ? trimmed.substring(colon + 1).trim() : trimmed;
		if (tail.length() < 18) {
			return false;
		}
		int safeChars = 0;
		int punct = 0;
		for (int i = 0; i < tail.length(); i++) {
			char c = tail.charAt(i);
			if (isCompactWireChar(c)) {
				safeChars++;
				if (c == '_' || c == '-') {
					punct++;
				}
				continue;
			}
			if (c == '\'' || c == ',' || c == ';' || c == ':' || c == '!' || c == '|' || c == '*') {
				punct++;
			}
		}
		double ratio = (double) safeChars / (double) tail.length();
		boolean startsWire = !tail.isEmpty() && (tail.charAt(0) == 'W' || tail.charAt(0) == 'w');
		return ratio >= 0.72 && (startsWire || punct >= 2);
	}

	private boolean showManualSyncProgress(Minecraft mc, long now) {
		if (!payloadProgressEnabled() || mc == null || mc.player == null) {
			return false;
		}
		if (lastManualSyncRequestId <= 0L || activeCompactSyncRequestId != lastManualSyncRequestId) {
			return false;
		}
		long requestId = lastManualSyncRequestId;
		IncomingSyncAssembly active = null;
		int actorCode = 0;
		for (Map.Entry<String, IncomingSyncAssembly> entry : incomingCompactSyncByKey.entrySet()) {
			String key = entry.getKey();
			IncomingSyncAssembly assembly = entry.getValue();
			if (key == null || assembly == null) {
				continue;
			}
			if (!key.startsWith("sync:" + requestId + ":") && !key.startsWith("syncr:" + requestId + ":")) {
				continue;
			}
			if (active == null || assembly.received > active.received || (assembly.received == active.received && assembly.total > active.total)) {
				active = assembly;
				actorCode = actorCodeFromSyncAssemblyKey(key, requestId);
			}
		}
		String text;
		if (active != null && active.total > 0) {
			int seen = Math.max(0, Math.min(active.received, active.total));
			int remaining = Math.max(0, active.total - seen);
			long perPayloadMs = Math.max(CHUNK_INTERVAL_MS, requiredChatCooldownMs());
			long etaMs = remaining <= 0 ? 0L : (remaining * perPayloadMs);
			String etaText = formatProgressEta(etaMs);
			SenderIdentity sender = compactActorByCode.get(actorCode);
			String from = sender != null && sender.name != null && !sender.name.isBlank()
				? sender.name
				: displayNode(sender != null ? sender.nodeId : "peer");
			String responderProgress = activeCompactSyncExpectedPeerCount > 0
				? (" " + Math.max(1, activeCompactSyncResponderActorCodes.size()) + "/" + activeCompactSyncExpectedPeerCount + " responders")
				: "";
			text = "Receiving sync " + seen + "/" + active.total + " (" + etaText + ") from " + from + responderProgress;
		} else {
			long replyEtaMs = Math.max(0L, nextSendGateMs(now) - now);
			String etaText = formatProgressEta(replyEtaMs);
			if (activeCompactSyncExpectedPeerCount > 0) {
				String names = activeCompactSyncExpectedPeerSummary != null ? activeCompactSyncExpectedPeerSummary : "";
				int responders = activeCompactSyncResponderActorCodes.size();
				text = responders > 0
					? ("Syncing... " + responders + "/" + activeCompactSyncExpectedPeerCount + " replied (" + etaText + ")"
						+ (names.isBlank() ? "" : (" [" + names + "]")))
					: ("Syncing... waiting for " + activeCompactSyncExpectedPeerCount + " linked member"
						+ (activeCompactSyncExpectedPeerCount == 1 ? "" : "s")
						+ " (" + etaText + ")"
						+ (names.isBlank() ? "" : (" [" + names + "]")));
			} else {
				text = "Syncing... waiting for linked members (" + etaText + ")";
			}
		}
		displayClientMessage(
			Component.literal("[Party Link] ").withStyle(style -> style.withColor(PARTY_LINK_CHAT_COLOR))
				.append(Component.literal(text).withStyle(ChatFormatting.GRAY))
		);
		return true;
	}

	private static int actorCodeFromSyncAssemblyKey(String key, long requestId) {
		if (key == null || requestId <= 0L) {
			return 0;
		}
		String marker = ":" + requestId + ":";
		int markerAt = key.indexOf(marker);
		if (markerAt < 0) {
			return 0;
		}
		int start = markerAt + marker.length();
		if (start >= key.length()) {
			return 0;
		}
		return parseInt(key.substring(start), 0);
	}

	private boolean looksLikeBareWireContinuation(String plain, String upper) {
		if (plain == null || plain.isBlank()) {
			return false;
		}
		String tail = plain.trim();
		if (tail.length() < 18) {
			return false;
		}
		int longest = 0;
		int run = 0;
		int wireish = 0;
		for (int i = 0; i < tail.length(); i++) {
			char c = tail.charAt(i);
			boolean wireChar = isCompactWireChar(c) || c == COMPACT_REPEAT_SUFFIX_PREFIX || c == '|' || c == ':' || c == ',' || c == '!' || c == '\'';
			if (wireChar) {
				wireish++;
			}
			if (isCompactWireChar(c) || c == COMPACT_REPEAT_SUFFIX_PREFIX) {
				run++;
				if (run > longest) {
					longest = run;
				}
			} else {
				run = 0;
			}
		}
		double ratio = tail.isEmpty() ? 0.0 : (double) wireish / (double) tail.length();
		boolean wwplish = upper != null && upper.contains("WWPL");
		boolean startsWire = tail.charAt(0) == 'W' || tail.charAt(0) == 'w';
		return ratio >= 0.85 && longest >= 14 && (wwplish || startsWire);
	}

	private static boolean isCompactWireChar(char c) {
		return (c >= '0' && c <= '9')
			|| (c >= 'A' && c <= 'Z')
			|| (c >= 'a' && c <= 'z')
			|| c == '_'
			|| c == '-'
			|| (c < WIRE_UNICODE_LOOKUP.length && WIRE_UNICODE_LOOKUP[c] >= 0);
	}

	private void addRawInboundLine(String line) {
		if (line == null || line.isBlank()) {
			return;
		}
		rawInboundLines.addLast(line);
		while (rawInboundLines.size() > 80) {
			rawInboundLines.removeFirst();
		}
	}

	private static String shortNode(String node) {
		if (node == null || node.isBlank()) {
			return "?";
		}
		return node.length() <= 12 ? node : node.substring(0, 12);
	}
}


