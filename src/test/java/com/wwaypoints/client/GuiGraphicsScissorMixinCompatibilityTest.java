package com.wwaypoints.client;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

final class GuiGraphicsScissorMixinCompatibilityTest {
	//? if fabric {
	@Test
	void legacyScissorArtifactDoesNotAdvertisePoseAware1214() throws Exception {
		try (var input = getClass().getClassLoader().getResourceAsStream("wwaypoints.client.mixins.json")) {
			assertNotNull(input);
			var configured = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
				.getAsJsonObject().getAsJsonArray("client").asList().stream()
				.map(element -> element.getAsString()).toList();
			assumeTrue(configured.contains("GuiGraphicsScissorMixin"), "Only legacy clipping needs a restricted artifact range");
		}
		var descriptors = getClass().getClassLoader().getResources("fabric.mod.json");
		while (descriptors.hasMoreElements()) {
			try (var input = descriptors.nextElement().openStream()) {
				var metadata = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
				if (!"wwaypoints".equals(metadata.get("id").getAsString())) continue;
				assertFalse(metadata.getAsJsonObject("depends").get("minecraft").getAsString().contains("1.21.4"),
					"1.21.4 transforms clipping natively and must use a separate artifact without the backport");
				return;
			}
		}
		throw new AssertionError("Missing processed wWaypoints metadata");
	}
	//?}

	@Test
	void legacyConstructorRedirectMatchesNativeScissorAllocation() throws Exception {
		ClassNode hook = read("com/wwaypoints/client/mixin/GuiGraphicsScissorRedirectMixin");
		assumeTrue(hook != null, "Synthetic-free scissor redirect is specific to affected legacy loaders");

		String nativeMethodName = null;
		String allocatedType = null;
		for (var method : hook.methods) {
			if (method.visibleAnnotations == null) continue;
			for (AnnotationNode annotation : method.visibleAnnotations) {
				if (!annotation.desc.endsWith("/Redirect;")) continue;
				nativeMethodName = ((List<String>)value(annotation, "method")).get(0);
				AnnotationNode at = (AnnotationNode)value(annotation, "at");
				String target = (String)value(at, "target");
				allocatedType = target.substring(1, target.length() - 1);
			}
		}

		assertNotNull(nativeMethodName, "Affected legacy loaders must avoid Mixin's unloadable synthetic Args class");
		assertFalse(hook.methods.stream().anyMatch(method -> method.desc.contains("injection/invoke/arg/Args")));
		try (InputStream input = getClass().getClassLoader().getResourceAsStream("wwaypoints.client.mixins.json")) {
			assertNotNull(input);
			var configured = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
				.getAsJsonObject().getAsJsonArray("client").asList().stream()
				.map(element -> element.getAsString()).toList();
			assertTrue(configured.contains("GuiGraphicsScissorRedirectMixin"));
			assertFalse(configured.contains("GuiGraphicsScissorMixin"));
		}
		ClassNode graphics = read("net/minecraft/client/gui/GuiGraphics");
		assertNotNull(graphics);
		boolean newMatched = false;
		boolean constructorMatched = false;
		for (var method : graphics.methods) {
			if (!method.name.equals(nativeMethodName)) continue;
			for (var instruction : method.instructions) {
				if (instruction instanceof TypeInsnNode type && type.getOpcode() == Opcodes.NEW) {
					newMatched |= type.desc.equals(allocatedType);
				}
				if (instruction instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL) {
					constructorMatched |= call.owner.equals(allocatedType)
						&& call.name.equals("<init>") && call.desc.equals("(IIII)V");
				}
			}
		}
		assertTrue(newMatched && constructorMatched, "Scissor redirect must match the native rectangle constructor");
	}

	@Test
	void poseAwareScissorIsLimitedToWWaypointsWindows() throws Exception {
		ClassNode hook = read("com/wwaypoints/client/mixin/GuiGraphicsScissorRedirectMixin");
		if (hook == null) hook = read("com/wwaypoints/client/mixin/GuiGraphicsScissorMixin");
		assumeTrue(hook != null, "Minecraft transforms clipping natively from 1.21.4");
		String marker = "com/wwaypoints/client/compat/PoseScissorScreen";
		var transform = hook.methods.stream()
			.filter(method -> method.name.endsWith("transformScissorByPose")).findFirst().orElseThrow();
		MethodInsnNode firstCall = null;
		for (var instruction : transform.instructions) {
			if (instruction instanceof MethodInsnNode call) {
				firstCall = call;
				break;
			}
		}
		assertNotNull(firstCall);
		assertTrue(firstCall.owner.equals(marker) && firstCall.name.equals("active"),
			"Other mods' menus must keep Minecraft's own clipping");
		assertTrue(read("com/wwaypoints/client/compat/CompatScreen").interfaces.contains(marker),
			"wWaypoints screens rely on pose-aware clipping");
	}

	private static Object value(AnnotationNode annotation, String name) {
		return annotation.values.get(annotation.values.indexOf(name) + 1);
	}

	private ClassNode read(String name) throws Exception {
		try (InputStream input = getClass().getClassLoader().getResourceAsStream(name + ".class")) {
			if (input == null) return null;
			ClassNode node = new ClassNode(Opcodes.ASM9);
			new ClassReader(input).accept(node, 0);
			return node;
		}
	}
}
