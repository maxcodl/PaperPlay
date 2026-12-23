package io.max.paperplay.ui.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin

/** How deep the drift on a player bar grows by itself; falling flakes pile up higher. */
internal const val DRIFT_DP = 24f
/** The strip above the bar that takes the mouse and touches. */
private const val REACH_DP = 30f
/** The snowman's middle, from the right end of the bar. */
private const val MAN_FROM_END_DP = 72f
/** Its face, above the bar. */
private const val FACE_DP = 35f

/** Where the mouse or a finger is in the whole window, for the snowman to look at; null when there is none. */
internal var snowPointer by mutableStateOf<Offset?>(null)

/** Goes on the root of the window. It only watches: nothing is taken from what is pressed. */
internal fun Modifier.watchPointer(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.first()
            snowPointer = if (event.type == PointerEventType.Exit || (change.type == PointerType.Touch && !change.pressed)) null else change.position
        }
    }
}

/** The snowman: looks at the pointer wherever it is, blinks, and waves when it comes close. Stepped by hand, like [SnowLedge]. */
internal class Snowman {
    /** Where it looks, each -1..1: x to the right, y up. */
    var look = Offset.Zero
        private set
    var turning = false
        private set
    private var age = 0f
    private var waved = WAVE_S
    private var near = false
    val waving get() = waved < WAVE_S
    val blinking get() = age % 4.3f < 0.15f
    /** Lift of the waving arm, 0..1. */
    val lift get() = if (waving) 0.6f + 0.4f * sin(waved * 4f * PI.toFloat()) else 0f

    /** [to]: where the pointer is from its face, dp to the right and up; null when there is none. */
    fun advance(dt: Float, to: Offset?) {
        age += dt
        waved += dt
        val far = to?.getDistance() ?: 0f
        val aim = if (to == null || far < 1f) Offset.Zero else to / far * (far / 40f).coerceAtMost(1f)
        look += (aim - look) * (8f * dt.coerceAtMost(0.034f))
        turning = (aim - look).getDistance() > 0.03f
        val close = to != null && far < 60f
        if (close && !near) waved = 0f
        near = close
    }

    private companion object { const val WAVE_S = 1.6f }
}

/**
 * The deep snow and snowman on a player bar of [shape], in the Christmas theme. Put it in a Box around the bar, after the bar and outside
 * its clip. It takes the pointer in a strip above the bar: the mouse or a finger pushes the snow off, and it grows back ([SnowLedge]).
 */
@Composable
internal fun BoxScope.SnowDrift(shape: Shape, seed: Int) {
    val prefs = LocalUiPrefs.current ?: return
    if (!prefs.snowDriftOn) return
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val still = io.max.paperplay.ui.theme.LocalReduceMotion.current
    val running = !still && io.max.paperplay.ui.rememberAppForeground() && LocalSnowSeen.current()
    val sprites = rememberSnowSprites()
    val man = remember { Snowman() }
    var ledge by remember(shape, density, seed) { mutableStateOf<SnowLedge?>(null) }
    var frame by remember { mutableIntStateOf(0) }
    var pointer by remember { mutableStateOf<Offset?>(null) }
    val place = remember { floatArrayOf(0f, 0f) }
    val shown = ledge
    LaunchedEffect(shown, running) {
        if (shown == null || !running) return@LaunchedEffect
        var last = kotlin.time.TimeSource.Monotonic.markNow()
        while (isActive) {
            // Every frame only while something moves; otherwise ten steps a second, as the thin snow does.
            if (pointer == null && !man.waving && !man.turning && shown.falling.isEmpty() && shown.flakes.isEmpty()) delay(100) else snowFrame()
            val now = kotlin.time.TimeSource.Monotonic.markNow()
            val dt = ((now - last).inWholeMilliseconds / 1000f).coerceAtMost(0.1f)
            last = now
            shown.advance(dt)
            val face = Offset(place[0] + shown.width - MAN_FROM_END_DP * shown.density, place[1] + (REACH_DP - FACE_DP) * shown.density)
            man.advance(dt, snowPointer?.let { Offset(it.x - face.x, face.y - it.y) / shown.density })
            frame++
        }
    }
    LaunchedEffect(shown, running) {
        snapshotFlow { snowShakes.intValue }.drop(1).collect { shown?.shakeOff(seen = running); frame++ }
    }
    Box(Modifier.align(Alignment.TopStart).offset(y = -REACH_DP.dp).fillMaxWidth().height(REACH_DP.dp)
        .onSizeChanged { size ->
            if (size.width == 0) return@onSizeChanged
            val width = size.width.toFloat()
            val radius = (shape.createOutline(size.toSize().copy(height = width), direction, density) as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
            val old = ledge
            if (old != null && old.width == width && old.radius == radius) return@onSizeChanged
            ledge = old?.resized(width, radius, seed)
                ?: SnowLedge(width, radius, density.density, seed, DRIFT_DP, MAN_FROM_END_DP).apply { startDrift(if (still) 1f else 0.25f) }
        }
        .onGloballyPositioned { val at = it.positionInRoot(); place[0] = at.x; place[1] = at.y }
        .pointerInput(running) {
            if (!running) return@pointerInput
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.first()
                    val gone = event.type == PointerEventType.Exit || (change.type == PointerType.Touch && !change.pressed)
                    val to = change.position
                    if (!gone) ledge?.plough(pointer ?: to, to, size.height.toFloat())
                    pointer = if (gone) null else to
                    if (event.type != PointerEventType.Scroll) change.consume()
                }
            }
        },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val l = ledge
            // Reading the frame count here redraws on each step without recomposing.
            if (frame >= 0 && l != null) translate(0f, size.height) {
                drawSnowman(man, l.width - MAN_FROM_END_DP * l.density)
                drawSnowLedge(l, sprites)
            }
        }
    }
}

private val manWhite = Color(0xFFE9EEF5)
private val manShade = Color(0xFFCBD5E1)
private val manCoal = Color(0xFF2A2E35)
private val manWood = Color(0xFF6B4A35)
private val manGreen = Color(0xFF2E7D4F)
private val manCarrot = Color(0xFFF08A3C)

/** Drawn for PaperPlay: two balls of snow, a green scarf and hat band, standing on the edge at [x]. */
private fun DrawScope.drawSnowman(man: Snowman, x: Float) {
    val d = density
    fun at(dx: Float, up: Float) = Offset(x + dx * d, -up * d)
    val face = man.look.x * 3.5f
    val up = man.look.y * 2.5f
    drawLine(manWood, at(-11f, 18f), at(-21f, 23f), 1.6f * d, StrokeCap.Round)
    drawLine(manWood, at(11f, 18f), at(20f, 23f + 13f * man.lift), 1.6f * d, StrokeCap.Round)
    drawCircle(manShade, 14f * d, at(0f, 13f))
    drawCircle(manWhite, 13f * d, at(-0.8f, 13.6f))
    drawCircle(manShade, 9.5f * d, at(0f, 34f))
    drawCircle(manWhite, 8.8f * d, at(-0.5f, 34.5f))
    drawRoundRect(manGreen, at(-8.5f, 28f), Size(17f * d, 4f * d), androidx.compose.ui.geometry.CornerRadius(2f * d))
    drawRoundRect(manGreen, at(-6f, 26f), Size(4f * d, 10f * d), androidx.compose.ui.geometry.CornerRadius(1.5f * d))
    drawRoundRect(manCoal, at(-9f, 42.5f), Size(18f * d, 2f * d), androidx.compose.ui.geometry.CornerRadius(1f * d))
    drawRect(manCoal, at(-5.5f, 51f), Size(11f * d, 9f * d))
    drawRect(manGreen, at(-5.5f, 44.5f), Size(11f * d, 2f * d))
    for (side in listOf(-3f, 3f)) {
        if (man.blinking) drawLine(manCoal, at(face + side - 1.2f, 36.5f + up), at(face + side + 1.2f, 36.5f + up), 0.9f * d, StrokeCap.Round)
        else drawCircle(manCoal, 1.2f * d, at(face + side, 36.5f + up))
    }
    val nose = Path().apply {
        val tip = at(face + man.look.x * 6f, 33f + up + man.look.y * 2f); val top = at(face, 34.8f + up); val foot = at(face, 32f + up)
        moveTo(top.x, top.y); lineTo(tip.x, tip.y); lineTo(foot.x, foot.y); close()
    }
    drawCircle(manCarrot, 1.4f * d, at(face, 33.4f + up))
    drawPath(nose, manCarrot)
}
