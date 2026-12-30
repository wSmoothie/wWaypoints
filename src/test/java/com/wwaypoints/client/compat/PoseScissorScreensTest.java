//? if <1.21.4 {
/*package com.wwaypoints.client.compat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wwaypoints.client.screen.SettingsExtensions;
import com.wwaypoints.client.screen.SettingsScreen;
import java.net.URI;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.security.cert.Certificate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

final class PoseScissorScreensTest {
	@Test
	void onlyWWaypointsAndModsWithASettingsPageFollowThePose() throws Exception {
		assertTrue(PoseScissorScreens.followsPose(SettingsScreen.class));

		var companion = new ModJar("companion");
		var other = new ModJar("other");
		Class<?> companionMenu = companion.define("companion/Menu", "java/lang/Runnable", "run", "()V");
		Class<?> otherMenu = other.define("other/Menu", "java/lang/Runnable", "run", "()V");
		assertFalse(PoseScissorScreens.followsPose(companionMenu));

		Class<?> page = companion.define("companion/Page",
			"com/wwaypoints/client/screen/SettingsExtensions$PageBuilder", "build",
			"(Lcom/wwaypoints/client/screen/SettingsExtensions$PageContext;)V");
		var id = CompatId.of("companion", "page");
		SettingsExtensions.register(id, "Companion", null,
			(SettingsExtensions.PageBuilder)page.getConstructor().newInstance());
		try {
			assertTrue(PoseScissorScreens.followsPose(companionMenu));
			assertFalse(PoseScissorScreens.followsPose(otherMenu), "Other mods scale their own rectangles");
		} finally {
			var entries = SettingsExtensions.class.getDeclaredField("ENTRIES");
			entries.setAccessible(true);
			((Map<?, ?>)entries.get(null)).remove(id);
		}
	}

	// Defines classes the way a loader does for a mod in its own jar.
	private static final class ModJar extends ClassLoader {
		private final ProtectionDomain domain;

		ModJar(String name) throws Exception {
			super(PoseScissorScreensTest.class.getClassLoader());
			domain = new ProtectionDomain(
				new CodeSource(URI.create("file:/mods/" + name + ".jar").toURL(), (Certificate[])null), null);
		}

		Class<?> define(String type, String api, String method, String descriptor) {
			var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
			writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, type, null, "java/lang/Object", new String[] {api});
			var init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
			init.visitVarInsn(Opcodes.ALOAD, 0);
			init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
			init.visitInsn(Opcodes.RETURN);
			init.visitMaxs(0, 0);
			var body = writer.visitMethod(Opcodes.ACC_PUBLIC, method, descriptor, null, null);
			body.visitInsn(Opcodes.RETURN);
			body.visitMaxs(0, 0);
			byte[] bytes = writer.toByteArray();
			return defineClass(type.replace('/', '.'), bytes, 0, bytes.length, domain);
		}
	}
}
*///?}
