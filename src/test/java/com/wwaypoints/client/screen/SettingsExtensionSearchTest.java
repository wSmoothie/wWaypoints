package com.wwaypoints.client.screen;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class SettingsExtensionSearchTest {
    private static SettingsExtensions.Entry page(String id, String label) {
        return new SettingsExtensions.Entry(com.wwaypoints.client.compat.CompatId.of("example", id), label, null, context -> { });
    }

    @Test void addOnRowsMatchByTheirOwnPageNameAndStaySeparateFromBuiltInPages() {
        List<SettingsSearchEntry> entries = new ArrayList<>();
        SettingsSearchIndex.recordEntry(entries, SettingsScreen.Page.GENERAL, "Sneaking", "Toggle Sneak Keybind", "Changes the key.");
        SettingsSearchEntry builtIn = entries.get(0);
        var first = page("first", "wTrapping");
        entries.add(builtIn.withExtension(first));
        entries.add(builtIn.withExtension(page("second", "Other")));
        var results = SettingsSearchIndex.presentationResults(SettingsSearchIndex.results(entries, "toggle sneak"));
        assertEquals(3, results.size(), "Same label on different pages must not be merged");
        var match = SettingsSearchIndex.results(entries, "wtrapping toggle").get(0).entry();
        assertSame(first, match.extension());
        assertEquals("wTrapping", match.ownerLabel());
        assertEquals("General", builtIn.ownerLabel());
    }

    @Test void onlyPagesThatAskAreIndexed() {
        var id = com.wwaypoints.client.compat.CompatId.of("example", "searchable");
        SettingsExtensions.register(id, "Searchable", null, context -> { });
        assertTrue(SettingsExtensions.searchableEntries().stream().noneMatch(entry -> entry.id().equals(id)));
        SettingsExtensions.makeSearchable(id);
        assertTrue(SettingsExtensions.searchableEntries().stream().anyMatch(entry -> entry.id().equals(id)));
    }
}
