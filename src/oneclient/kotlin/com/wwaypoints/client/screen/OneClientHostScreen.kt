package com.wwaypoints.client.screen

import com.wwaypoints.client.compat.GuiCompat
import com.wwaypoints.client.compat.InputCompat
import com.wwaypoints.client.compat.LegacyDoubleClickTracker
import com.wwaypoints.client.compat.PoseScissorScreen
import com.wwaypoints.client.compat.WidgetVisibility
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.polyfrost.oneconfig.api.ui.v1.platform.OneConfigComposeScreen
//? if <1.21.6 {
/*import com.wwaypoints.client.compat.LegacyLateGui
import org.polyfrost.compose.minecraft.render.gl.GlHost
*///?}

// The drawing object wWaypoints' own renderers take, and the one Minecraft hands to a screen.
//? if >=26.1 {
/*internal typealias GameGraphics = com.wwaypoints.client.compat.GuiGraphics26
internal typealias HostGraphics = net.minecraft.client.gui.GuiGraphicsExtractor

private fun HostGraphics.toGame() = GameGraphics(this)
*///?} else {
internal typealias GameGraphics = net.minecraft.client.gui.GuiGraphics
internal typealias HostGraphics = net.minecraft.client.gui.GuiGraphics

private fun HostGraphics.toGame(): GameGraphics = this
//?}

/** Draws another OneClient window as the backdrop of the one being rendered. */
internal fun drawBackdropWindow(draw: () -> Unit) {
    //? if <1.21.6 {
    /*// Older PolyCompose keeps one cached frame for both windows, so neither may reuse the other's.
    cachedFrameDirty?.setBoolean(null, true)
    try {
        draw()
    } finally {
        cachedFrameDirty?.setBoolean(null, true)
    }
    *///?} else {
    draw()
    //?}
}

//? if <1.21.6 {
/*private val cachedFrameDirty by lazy {
    runCatching { GlHost::class.java.getDeclaredField("glScreenDirty").apply { isAccessible = true } }.getOrNull()
}
*///?}

/** Whether the classic widget is visible; Minecraft hid the field behind a getter in 26.4. */
internal val AbstractWidget.shown: Boolean get() = WidgetVisibility.get(this)

/**
 * Base of every wWaypoints OneClient window. It gives all Minecraft versions the same `render`
 * and event-object input methods, so the windows themselves contain no version differences.
 */
internal abstract class OneClientHostScreen(title: String, parent: Screen?) :
    OneConfigComposeScreen(Component.literal(title), parent, RenderMode.OnDemand), PoseScissorScreen {

    /** Draws game content over this window's Compose content; call after `super.render`. */
    protected fun drawOver(graphics: GameGraphics, draw: (GameGraphics) -> Unit) {
        //? if <1.21.6 {
        /*// Compose has only painted already when this window is the backdrop of another one.
        if (!GlHost.drawingCover) return LegacyLateGui.queue { draw(it) }
        *///?}
        GuiCompat.nextStratum(graphics)
        draw(graphics)
    }

    /** Drawn behind the Compose content, or null for nothing. */
    protected open fun gameUnderlay(): ((GameGraphics) -> Unit)? = null

    final override val underlay: ((HostGraphics) -> Unit)?
        get() = gameUnderlay()?.let { draw -> { host: HostGraphics -> draw(host.toGame()) } }

    //? if >=26.4 {
    /*final override fun extractRenderState(extractor: HostGraphics) =
        render(extractor.toGame(), extractor.mouseX(), extractor.mouseY(), extractor.partialTicks())

    open fun render(guiGraphics: GameGraphics, mouseX: Int, mouseY: Int, delta: Float) =
        super.extractRenderState(guiGraphics.extractor())
    *///?} else if >=26.1 {
    /*final override fun extractRenderState(extractor: HostGraphics, mouseX: Int, mouseY: Int, delta: Float) =
        render(extractor.toGame(), mouseX, mouseY, delta)

    open fun render(guiGraphics: GameGraphics, mouseX: Int, mouseY: Int, delta: Float) =
        super.extractRenderState(guiGraphics.extractor(), mouseX, mouseY, delta)
    *///?}

    //? if <1.21.9 {
    /*private val doubleClicks = LegacyDoubleClickTracker()

    final override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        val now = System.currentTimeMillis()
        val handled = mouseClicked(InputCompat.mouseEvent(x, y, button, 0), doubleClicks.isDoubleClick(now, button, this))
        if (handled) doubleClicks.recordHandledClick(now, button, this)
        return handled
    }

    final override fun mouseReleased(x: Double, y: Double, button: Int): Boolean =
        mouseReleased(InputCompat.mouseEvent(x, y, button, 0))

    final override fun mouseDragged(x: Double, y: Double, button: Int, dragX: Double, dragY: Double): Boolean =
        mouseDragged(InputCompat.mouseEvent(x, y, button, 0), dragX, dragY)

    final override fun keyPressed(key: Int, scancode: Int, modifiers: Int): Boolean =
        keyPressed(KeyEvent(key, scancode, modifiers))

    final override fun keyReleased(key: Int, scancode: Int, modifiers: Int): Boolean =
        keyReleased(KeyEvent(key, scancode, modifiers))

    open fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean =
        super.mouseClicked(event.x(), event.y(), event.button())

    open fun mouseReleased(event: MouseButtonEvent): Boolean =
        super.mouseReleased(event.x(), event.y(), event.button())

    open fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean =
        super.mouseDragged(event.x(), event.y(), event.button(), dragX, dragY)

    open fun keyPressed(event: KeyEvent): Boolean =
        super.keyPressed(event.key(), event.scancode(), event.modifiers())

    open fun keyReleased(event: KeyEvent): Boolean =
        super.keyReleased(event.key(), event.scancode(), event.modifiers())
    *///?}
}
