//? if fabric {
package com.wwaypoints.fabric;

import com.wwaypoints.client.addon.WTrappingInstaller;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixins;

/**
 * Runs wTrapping in the same startup that installs it, so updating wWaypoints does not need a second restart. The
 * loader has already fixed its mod list here, but Minecraft's classes are not loaded yet and still accept mixins.
 * From the next start the loader handles wTrapping like any other mod.
 */
public final class WTrappingEarlyLoader implements PreLaunchEntrypoint {
	private static final Logger LOGGER = LoggerFactory.getLogger("wwaypoints");
	private static Path jar;
	private static boolean queued;

	@Override
	public void onPreLaunch() {
		FabricLoader loader = FabricLoader.getInstance();
		// Release jars do not match the names used in a development client.
		if (loader.isModLoaded("wtrapping") || loader.isDevelopmentEnvironment()) return;
		boolean quilt = loader.isModLoaded("quilt_loader");
		String minecraft = loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
		jar = WTrappingInstaller.install(loader.getGameDir(), quilt ? "quilt" : "fabric", minecraft);
		if (jar == null) return;
		try {
			addToClassPath(jar, quilt);
			Mixins.addConfiguration("wtrapping.client.mixins.json");
			queued = true;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
			LOGGER.warn("wTrapping is installed but needs a restart to load", failure);
		}
	}

	/** Called while wWaypoints initializes, before Minecraft reads its options and resource packs. */
	public static void start() {
		if (!queued) return;
		queued = false;
		if (Mixins.getUnvisitedCount() > 0) {
			LOGGER.warn("wTrapping is installed but Minecraft loaded too early to add it. It loads on the next start");
			return;
		}
		try {
			registerResources();
			Class.forName("com.wtrapping.client.WTrapping").getMethod("init").invoke(null);
			LOGGER.info("Loaded wTrapping without a restart");
		} catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError failure) {
			LOGGER.error("Could not start wTrapping. It loads on the next start", failure);
		}
	}

	private static void addToClassPath(Path jar, boolean quilt) throws ReflectiveOperationException {
		String prefix = quilt ? "org.quiltmc.loader.impl.launch.common.Quilt" : "net.fabricmc.loader.impl.launch.Fabric";
		Object launcher = Class.forName(prefix + "LauncherBase").getMethod("getLauncher").invoke(null);
		Class.forName(prefix + "Launcher").getMethod("addToClassPath", Path.class, String[].class)
			.invoke(launcher, jar, new String[0]);
	}

	/**
	 * Resource packs come from the fixed mod list. wTrapping's jar carries a second copy of its text and icons as a
	 * built-in pack, and this points Fabric at that jar.
	 */
	private static void registerResources() throws IOException {
		ModContainer owner = FabricLoader.getInstance().getModContainer("wwaypoints").orElseThrow();
		// Stays open for the session: Minecraft reads the pack on every resource reload.
		List<Path> roots = List.of(FileSystems.newFileSystem(jar, (ClassLoader) null).getPath("/"));
		ModContainer source = (ModContainer) Proxy.newProxyInstance(ModContainer.class.getClassLoader(),
			new Class<?>[] {ModContainer.class},
			(proxy, method, arguments) -> method.getName().equals("getRootPaths") ? roots : method.invoke(owner, arguments));
		net.fabricmc.fabric.api.resource.ResourceManagerHelper.registerBuiltinResourcePack(
			com.wwaypoints.client.compat.CompatId.of("wwaypoints", "wtrapping"), source,
			net.fabricmc.fabric.api.resource.ResourcePackActivationType.ALWAYS_ENABLED);
	}
}
//?}
