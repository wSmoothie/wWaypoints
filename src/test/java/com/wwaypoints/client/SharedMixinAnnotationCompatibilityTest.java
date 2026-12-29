package com.wwaypoints.client;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks compiled annotations, since identical Java source can encode incompatible Mixin ABIs. */
final class SharedMixinAnnotationCompatibilityTest {
    @Test
    void configuredRedirectsRetainScalarAnnotationsForSharedLoaderCompatibility() throws Exception {
        var loader = getClass().getClassLoader();
        try (var input = loader.getResourceAsStream("wwaypoints.client.mixins.json")) {
            assertNotNull(input);
            var config = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                .getAsJsonObject();
            String prefix = config.get("package").getAsString().replace('.', '/') + "/";
            int inspected = 0;
            for (String section : new String[] {"client", "mixins"}) {
                if (!config.has(section)) continue;
                for (var name : config.getAsJsonArray(section)) {
                    String resource = prefix + name.getAsString().replace('.', '/') + ".class";
                    try (var bytecode = loader.getResourceAsStream(resource)) {
                        assertNotNull(bytecode, resource);
                        var mixin = new ClassNode();
                        new ClassReader(bytecode).accept(mixin, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
                        inspected++;
                        for (var method : mixin.methods) {
                            if (method.visibleAnnotations == null) continue;
                            for (var annotation : method.visibleAnnotations) {
                                if (!annotation.desc.equals("Lorg/spongepowered/asm/mixin/injection/Redirect;")) continue;
                                String location = resource + "#" + method.name;
                                assertTrue(value(annotation, "at") instanceof AnnotationNode,
                                    location + ": Quilt MixinExtras requires scalar Redirect.at bytecode");
                                Object slice = value(annotation, "slice");
                                assertTrue(slice == null || slice instanceof AnnotationNode,
                                    location + ": Redirect.slice must retain the shared scalar ABI when present");
                            }
                        }
                    }
                }
            }
            assertTrue(inspected > 0, "The configured mixins must be inspected, not an empty class scan");
        }
    }

    private static Object value(AnnotationNode annotation, String key) {
        if (annotation.values == null) return null;
        for (int index = 0; index < annotation.values.size(); index += 2) {
            if (key.equals(annotation.values.get(index))) return annotation.values.get(index + 1);
        }
        return null;
    }
}
