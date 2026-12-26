package com.wwaypoints.client.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import com.wwaypoints.WaypointsMod
import com.wwaypoints.client.compat.ClientScreenCompat
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import org.polyfrost.oneconfig.api.config.v1.Property
import org.polyfrost.oneconfig.api.ui.v1.OneConfigUI
import org.polyfrost.oneconfig.api.ui.v1.SettingRowDecorator
import org.polyfrost.oneconfig.api.ui.v1.SettingRowDecorators
import org.polyfrost.oneconfig.api.ui.v1.page.OneConfigDestination
import org.polyfrost.oneconfig.api.ui.v1.page.OneConfigPages

/**
 * wWaypoints content shown inside its own mod page in OneClient (Mods > Waypoints), built
 * from OneConfig's UI kit. Each section is one marker setting in a tab of that page, whose
 * row is replaced by native content. Loaded only by [OneConfigSettingsEntry] when OneConfig is installed.
 */
object OneClientPages {
    const val WAYPOINTS = "wwaypoints:waypoints"
    const val GENERAL = "wwaypoints:general"
    const val NOTIFICATIONS = "wwaypoints:notifications"
    const val KEYBINDS = "wwaypoints:keybinds"
    const val SHARING = "wwaypoints:sharing"
    const val PRESETS = "wwaypoints:presets"
    const val TEMPLATES = "wwaypoints:templates"
    const val HOPLITE = "wwaypoints:hoplite"
    const val DATA = "wwaypoints:data"

    /** Metadata key on the marker settings the decorator replaces. */
    const val CONTENT_KEY = "wwaypoints_content"
    private const val MOD_ID = "wwaypoints"

    /** One page; each section becomes a marker row under its own OneClient subcategory. */
    private class Content(val id: String, val tab: String, val sections: List<String>, val body: @Composable () -> Unit)

    private val contents = listOf(
        Content(GENERAL, "General", listOf("Waypoint behavior", "Interface")) { OneClientGeneralPage() },
        Content(KEYBINDS, "Keybinds", listOf("Create wWaypoint", "Menus & Utility", "Hide Waypoints")) { OneClientKeybindsPage() },
        Content(NOTIFICATIONS, "Notifications", listOf("Duration", "Show notifications")) { OneClientNotificationsPage() },
        Content(SHARING, "Sharing", listOf("Account", "Receiving", "Shared folders")) { OneClientSharingPage() },
        Content(HOPLITE, "Hoplite", listOf("Hoplite", "Party")) { OneClientHoplitePage() },
        Content(PRESETS, "Waypoint Presets", listOf("My presets")) { OneClientPresetsPage() },
        Content(TEMPLATES, "Templates", listOf("Templates")) { OneClientTemplatesPage() },
        Content(DATA, "Data", listOf("Complete backup", "Import waypoints", "Reset")) { OneClientDataPage() },
    )
    private val byId = contents.associateBy { it.id }
    private var registered = false

    /** Bumped after every change made outside Compose so pages re-read plain Java state. */
    internal val revision = mutableIntStateOf(0)

    internal fun changed() {
        revision.intValue++
        // Writes from game code happen outside Compose; tell open windows to recompose.
        Snapshot.sendApplyNotifications()
    }

    /**
     * Marker settings for the mod tree in display order, as {key, marker, tab, subcategory}.
     */
    @JvmStatic
    fun layout(): List<Array<String>> = contents.flatMap { page ->
        page.sections.mapIndexed { index, section ->
            val key = page.id.substringAfter(':') + "_$index"
            arrayOf(key, "${page.id}|$section", page.tab, section)
        }
    }

    @JvmStatic
    fun register() {
        if (registered) return
        registered = true
        OneClientRoutes.install()
        OneClientIcons.register()
        OneClientNotifications.register()
        SettingRowDecorators.register(object : SettingRowDecorator() {
            @Composable
            override fun Decorate(property: Property<*>, content: @Composable () -> Unit) {
                val marker = property.getMetadata<String>(CONTENT_KEY)
                val page = marker?.substringBefore('|')?.let(byId::get)
                if (page == null) {
                    content()
                    return
                }
                val section = marker.substringAfter('|')
                CompositionLocalProvider(LocalSection provides section) { page.body() }
            }
        })
    }

    @JvmStatic
    fun available(): Boolean = registered

    /** Opens OneClient on the wWaypoints mod page tab holding [id], or navigates in place. */
    @JvmStatic
    fun open(id: String) {
        if (id == WAYPOINTS) return openWaypoint(null)
        val tab = byId[id]?.tab
        val client = Minecraft.getInstance()
        client.execute {
            try {
                OneConfigUI.open(OneConfigDestination.ModConfig(OneConfigPages.modConfig(MOD_ID, tab)))
            } catch (e: RuntimeException) {
                WaypointsMod.LOGGER.warn("Could not open the OneClient page {}", id, e)
            } catch (e: LinkageError) {
                WaypointsMod.LOGGER.warn("Could not open the OneClient page {}", id, e)
            }
        }
    }

    /** Opens the OneClient-styled Waypoints window with [waypointId] selected, when given. */
    @JvmStatic
    fun openWaypoint(waypointId: String?) {
        if (waypointId != null) selectWaypoint(waypointId)
        openClassic { OneClientWaypointScreen(it) }
    }
}

/** Opens a wWaypoints editor over the OneClient window; closing it returns there. */
internal fun openClassic(factory: (Screen?) -> Screen) {
    val client = Minecraft.getInstance()
    client.execute { ClientScreenCompat.show(client, factory(ClientScreenCompat.screen(client))) }
}

/** Opens a wWaypoints dialog drawn over the OneClient window. */
internal fun openPopup(factory: (Screen?) -> Screen) {
    val client = Minecraft.getInstance()
    client.execute {
        val parent = ClientScreenCompat.screen(client)
        ScreenPopupHost.open(parent, factory(parent))
    }
}

/** Opens a page of the classic settings window for flows that are still drawn there. */
internal fun openClassicSettings(page: SettingsScreen.Page) = openClassic { parent ->
    SettingsScreen(parent, false).also { it.page = page }
}
