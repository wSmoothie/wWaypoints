package com.wwaypoints.client.addon;

import com.wwaypoints.client.BackupKeybindings;
import com.wwaypoints.client.ModPaths;
import com.wwaypoints.client.compat.ClientScreenCompat;
import com.wwaypoints.client.compat.LoaderPlatform;
import com.wwaypoints.client.screen.UiToast;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Covers a session where the player used Extras but wTrapping is not running: installs it, or explains the move. */
public final class ExtrasMove {
	private static final Logger LOGGER = LoggerFactory.getLogger("wwaypoints");
	private static final long NOTICE_MS = 10_000L;
	private static boolean finished;
	private static ExtrasHandoff.Data waiting;
	private static CompletableFuture<?> download;
	private static boolean sneakKeyChecked;

	private ExtrasMove() {
	}

	public static void tick(Minecraft client) {
		if (finished || client == null || client.options == null || client.options.keyMappings == null) return;
		if (LoaderPlatform.isModLoaded(AddonHooks.WTRAPPING) && !AddonHooks.isRegistered(AddonHooks.WTRAPPING)) {
			// It is installed but switched itself off, because WTrappingVersions does not accept it.
			lendSneakKey(client);
			if (client.level == null || ClientScreenCompat.screen(client) != null) return;
			finished = true;
			UiToast.postFor(NOTICE_MS, "extras-moved", "wTrapping is off",
				"This version doesn't work with your wWaypoints. Update both mods.",
				UiToast.Level.WARN, UiToast.Icon.INFO, System.currentTimeMillis());
			return;
		}
		if (download == null) {
			if (AddonHooks.isRegistered(AddonHooks.WTRAPPING)) finished = true;
			else download = startDownload();
			return;
		}
		if (!download.isDone()) return;
		try {
			if (waiting == null && !prepare(client)) {
				finished = true;
				return;
			}
			// Wait until the loading screen is gone, so the player sees it.
			if (client.level == null || ClientScreenCompat.screen(client) != null) return;
			finished = true;
			boolean installed = WTrappingInstaller.installedThisSession();
			UiToast.postFor(NOTICE_MS, "extras-moved", installed ? "wTrapping is installed" : "Extras moved to wTrapping",
				installed ? "Restart Minecraft once to get Toggle Sneak and your other Extras back."
					: "wTrapping could not be downloaded. Your settings are saved, and it is tried again on the next start.",
				UiToast.Level.WARN, UiToast.Icon.INFO, System.currentTimeMillis());
			waiting.moveNoticeShown = true;
			ExtrasHandoff.write(waiting);
		} catch (IOException | RuntimeException failure) {
			finished = true;
			LOGGER.error("Could not finish moving Extras to wTrapping", failure);
		}
	}

	/** Loaders that cannot add a mod during startup get it for the next one. Fabric also retries here. */
	private static CompletableFuture<?> startDownload() {
		var gameDir = ModPaths.gameDir();
		//? if >=1.21.6
		String minecraft = SharedConstants.getCurrentVersion().name();
		//? if <1.21.6
		//String minecraft = SharedConstants.getCurrentVersion().getName();
		String loader = LoaderPlatform.loaderName();
		return CompletableFuture.runAsync(() -> WTrappingInstaller.install(gameDir, loader, minecraft), task -> {
			Thread thread = new Thread(task, "wTrapping download");
			thread.setDaemon(true);
			thread.start();
		});
	}

	/** Once per session. A failure must not repeat every tick. */
	private static void lendSneakKey(Minecraft client) {
		if (sneakKeyChecked) return;
		sneakKeyChecked = true;
		try {
			ExtrasHandoff.Data data = ExtrasHandoff.read();
			if (data != null) lendSneakKey(client, data);
		} catch (IOException | RuntimeException failure) {
			LOGGER.error("Could not restore the normal sneak key while wTrapping is off", failure);
		}
	}

	/** Returns true when a notice still has to be shown. */
	private static boolean prepare(Minecraft client) throws IOException {
		ExtrasHandoff.Data data = ExtrasHandoff.read();
		if (data == null) return false;
		lendSneakKey(client, data);
		// A later retry that worked still asks for the restart. A player who removed or switched off wTrapping knows already.
		if (!WTrappingInstaller.installedThisSession() && (data.moveNoticeShown || data.installed || data.imported)) return false;
		waiting = data;
		return true;
	}

	/** Nobody may be left unable to sneak while wTrapping is not running. wTrapping takes the key back when it runs again. */
	private static void lendSneakKey(Minecraft client, ExtrasHandoff.Data data) throws IOException {
		if (!data.sneakKeyRestored) {
			String restored = ExtrasHandoff.sneakKeyToRestore(client.options.keyShift.saveString(), data.toggleSneakKey);
			if (restored != null) {
				BackupKeybindings.applyBindings(client, Map.of(client.options.keyShift.getName(), restored),
					ModPaths.gameDir().resolve("wwaypoints-backups/options-before-extras-moved-" + UUID.randomUUID() + ".txt"));
				data.sneakKeyReplaced = true;
			}
			data.sneakKeyRestored = true;
			ExtrasHandoff.write(data);
		}
	}
}
