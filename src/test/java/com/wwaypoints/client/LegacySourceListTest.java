package com.wwaypoints.client;

//? if ornithe {
/*import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

// A new shared class must be listed as built or left out on 1.8.9, so a feature can't go missing there unnoticed.
class LegacySourceListTest {
	@Test
	void everySharedSourceIsDecidedFor189() throws IOException {
		Set<String> undecided = new TreeSet<>();
		for (String root : List.of("src/client/java", "src/main/java")) {
			Path base = Path.of(root);
			try (Stream<Path> files = Files.walk(base)) {
				files.filter(file -> file.toString().endsWith(".java"))
					.map(file -> base.relativize(file).toString().replace('\\', '/'))
					.filter(name -> !name.startsWith("com/wwaypoints/forge/") && !name.startsWith("com/wwaypoints/neoforge/"))
					.forEach(undecided::add);
			}
		}
		undecided.removeAll(names("legacy/included-sources.txt"));
		undecided.removeAll(names("legacy/excluded-sources.txt"));
		assertEquals(Set.of(), undecided, "Add these to legacy/included-sources.txt, or to excluded-sources.txt with the reason");
	}

	private static Set<String> names(String list) throws IOException {
		return Files.readAllLines(Path.of(list)).stream().map(String::trim)
			.filter(line -> !line.isEmpty() && !line.startsWith("#")).collect(Collectors.toSet());
	}
}
*///?}
