package io.max.paperplay.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Snow that builds up on a bar's top edge and falls off, the way a heightmap snow fall does it: one depth per column,
// a few flakes fall in front of the page and each adds its snow where it lands, snow slides to a lower neighbour where the slope is steeper than it can hold, and what
// runs onto the rounded ends or grows too deep falls away. Written for this app from that technique.

/** Columns are 1 dp wide. */
private const val COLUMN_DP = 1f
/** Flakes per second for each 100 dp of edge, and the most for one edge, so a wide PC bar does not fill the page with snow. */
private const val FLAKES_PER_100DP = 0.25f
private const val FLAKES_MOST = 1.5f
/** How far above the edge a flake appears, and how fast it falls, dp and dp per second. */
internal const val FLAKE_FROM_DP = 460f
private const val FLAKE_SPEED_DP = 65f
/** The snow itself moves on this often; flakes and falling pieces move every frame. */
private const val SETTLE_EVERY_S = 0.1f
/** Steepest slope the snow holds, as rise per column: about 27 degrees, so drifts stay soft. */
private const val REPOSE = 0.5f
/** A deep drift holds steeper sides, so a ploughed track stays open for a while. */
private const val DRIFT_REPOSE = 1.4f
/** Seconds a drift takes to rise to its full height from nothing. */
private const val RISE_S = 60f
/** How fast the surface settles smooth, per second. */
private const val SETTLE = 1.5f
/** Downward pull on falling snow, dp per second squared. */
private const val GRAVITY_DP = 900f
/** Seconds a falling lump stays visible; powder goes sooner. */
private const val LUMP_LIFE_S = 1.1f
private const val POWDER_LIFE_S = 0.7f

/** One falling piece: a lump made of three blobs, or a single speck of powder. */
internal class FallingSnow(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    val radius: Float, val powder: Boolean, private val spin: Float,
) {
    var age = 0f
    val life get() = if (powder) POWDER_LIFE_S else LUMP_LIFE_S
    val alpha get() = (1f - age / life).coerceIn(0f, 1f).let { if (powder) it * it * 0.8f else it }

    /** How far this piece's outline is from its middle in the direction [angle]: the farthest edge of its [blobs]. */
    fun reach(angle: Float): Float {
        if (powder) return radius
        var far = 0f
        for (b in 0 until 3) {
            val off = angle - (spin + b * 2f * PI.toFloat() / 3f)
            val r = radius * (0.6f + 0.15f * b)
            val side = radius * 0.6f * sin(off)
            far = maxOf(far, radius * 0.6f * cos(off) + sqrt((r * r - side * side).coerceAtLeast(0f)))
        }
        return far
    }

    /** The blobs of this piece; a lump's three overlap so they read as one uneven shape. */
    fun blobs(into: Path) {
        if (powder) { into.addOval(Rect(Offset(x, y), radius)); return }
        for (b in 0 until 3) {
            val a = spin + b * 2f * PI.toFloat() / 3f
            into.addOval(Rect(Offset(x + radius * 0.6f * cos(a), y + radius * 0.6f * sin(a)), radius * (0.6f + 0.15f * b)))
        }
    }
}

/** One flake in front of the page, on its way to the edge; it leaves [snow] px of depth in the middle of where it lands. */
internal class LandingFlake(val x: Float, var y: Float, val speed: Float, val sizePx: Float, val snow: Float, val shape: Int, val turn: Float) {
    var age = 0f
}

/**
 * The snow on one top edge [width] px wide with [radius] px corners. [advance] moves it on; it holds no clock, so tests
 * step it by hand. Same [seed], same snow.
 */
internal class SnowLedge(
    val width: Float, val radius: Float, val density: Float, seed: Int,
    /** How deep the snow rises by itself, dp; 0: only from flakes, thin. */
    private val driftDp: Float = 0f,
    /** Lower snow around the snowman, this far from the right end, dp. */
    private val manFromEndDp: Float = 0f,
) {
    val step = COLUMN_DP * density
    val columns = (width / step).toInt().coerceAtLeast(2) + 1
    val depth = FloatArray(columns)
    /** 1 where the edge is flat, falling to 0 where a rounded end is too steep to hold snow. */
    val holds = FloatArray(columns) { flatness(x(it), width, radius) }
    val falling = ArrayList<FallingSnow>()
    val flakes = ArrayList<LandingFlake>()
    /** How far above the edge flakes appear, dp. 0 when something above catches them: then none come and the snow lies still. */
    var fallDp = FLAKE_FROM_DP
    val resting get() = driftDp <= 0f && fallDp <= 0f && !growing && flakes.isEmpty() && falling.isEmpty()
    /** Shaken off under another bar, where no flake lands: the snow comes back by itself up to [grownAt]. */
    private var growing = false
    private var grownAt = 0f
    private val random = kotlin.random.Random(seed)
    private var due = 0f
    private var sinceSettled = 0f
    private var bandOld = true
    private var leftFirst = false
    private var breakAt = nextBreak()

    fun x(column: Int) = (column * step).coerceAtMost(width)

    /**
     * The same snow on an edge that changed size: each column takes the depth at the same share of the old width, so a
     * panel whose width animates keeps its snow instead of starting over; ends that became steeper shed it as usual.
     * Falling pieces are dropped.
     */
    fun resized(width: Float, radius: Float, seed: Int): SnowLedge = SnowLedge(width, radius, density, seed, driftDp, manFromEndDp).also { n ->
        for (i in 0 until n.columns) {
            val at = i.toFloat() / (n.columns - 1) * (columns - 1)
            val lo = at.toInt().coerceAtMost(columns - 1)
            val hi = (lo + 1).coerceAtMost(columns - 1)
            n.depth[i] = depth[lo] + (depth[hi] - depth[lo]) * (at - lo)
        }
    }

    /** The deepest the snow gets before a piece of it breaks off: 7 to 10 dp, new each time; a drift holds 3 to 7 dp above its own height. */
    private fun nextBreak() = (if (driftDp > 0f) driftDp + 3f + 4f * random.nextFloat() else 7f + 3f * random.nextFloat()) * density

    /** The height the drift rises to at column [i], px: uneven, lower around the snowman. */
    fun goal(i: Int): Float {
        val at = i * step / density
        val uneven = 0.84f + 0.1f * sin(at / 31f) + 0.06f * sin(at / 13f + 1f)
        val man = ((abs(x(i) - (width - manFromEndDp * density)) / density - 14f) / 22f).coerceIn(0f, 1f)
        return driftDp * density * uneven * (if (manFromEndDp > 0f) 0.3f + 0.7f * man else 1f) * holds[i]
    }

    fun startDrift(share: Float) { for (i in 0 until columns) depth[i] = goal(i) * share; bandOld = true }

    private fun rise(dt: Float) {
        for (i in 0 until columns) { val g = goal(i); if (depth[i] < g) depth[i] = minOf(g, depth[i] + g * dt / RISE_S) }
    }

    /** The pointer moved [from] one place [to] another, in px of a strip whose bottom, at [edge], is the bar's top: it pushes the snow there off. */
    fun plough(from: Offset, to: Offset, edge: Float) {
        val half = 13f * density
        val a = ((minOf(from.x, to.x) - half) / step).toInt().coerceIn(0, columns - 1)
        val b = ((maxOf(from.x, to.x) + half) / step).toInt().coerceIn(0, columns - 1)
        var taken = 0f
        val before = if (driftDp <= 0f && fallDp <= 0f && !growing) depth.sum() else -1f
        for (i in a..b) {
            if (edge - to.y > depth[i] + 5f * density) continue // the pointer is above the snow
            val past = maxOf(minOf(from.x, to.x) - x(i), x(i) - maxOf(from.x, to.x), 0f) / half
            val left = (if (driftDp > 0f) 2f else 0.4f) * density + depth[i] * past * past
            if (depth[i] > left) { taken += (depth[i] - left) * step; depth[i] = left }
        }
        if (taken <= 0f) return
        // Where no flake lands it grows back by itself, as after a shake.
        if (before >= 0f) { grownAt = before; growing = true }
        bandOld = true
        loose += taken
        val lump = 30f * density * density
        val way = if (to.x < from.x) -1f else 1f
        while (loose >= lump) {
            loose -= lump
            if (falling.size >= 40) continue
            val r = (1.2f + 2.2f * random.nextFloat()) * density
            falling += FallingSnow(to.x + (random.nextFloat() - 0.3f) * way * half, to.y - edge, way * random.nextFloat() * 90f * density,
                -(40f + 110f * random.nextFloat()) * density, r, powder = random.nextInt(3) == 0, spin = random.nextFloat() * 2f * PI.toFloat())
        }
    }
    private var loose = 0f
    private var lastAt: Offset? = null

    /** Lets the pointer, [at] from this edge's left top corner, push the snow off; true while it is at the snow. */
    fun follow(at: Offset?): Boolean {
        val here = at?.takeIf { it.x in -13f * density..width + 13f * density && it.y in -20f * density..6f * density }
        if (here != null) plough(lastAt ?: here, here, 0f)
        lastAt = here
        return here != null
    }

    fun advance(dt: Float) {
        fallFlakes(dt)
        fall(dt)
        sinceSettled += dt
        if (sinceSettled < SETTLE_EVERY_S - 0.001f || (driftDp <= 0f && fallDp <= 0f && !growing)) return
        if (growing && (fallDp > 0f || depth.sum() >= grownAt)) growing = false
        restSnow(sinceSettled)
        sinceSettled = 0f
    }

    private fun restSnow(dt: Float) {
        if (driftDp > 0f) rise(dt)
        settle(dt)
        slide()
        shed()
        breakOff()
        bandOld = true
    }

    /** Snow that lay here before the edge was first seen: deep enough to read as snow, with pieces already gone, none of it falling. */
    fun lieDown() {
        val each = (width / (100f * density)).coerceAtLeast(1f)
        repeat(360) {
            repeat(each.roundToInt()) { land(random.nextInt(columns), (0.35f + 0.2f * random.nextFloat()) * density) }
            restSnow(0.5f)
            falling.clear()
        }
    }

    /** All the snow comes off at once: as lumps and powder when [seen], otherwise it is just gone. It builds up again as at first. */
    fun shakeOff(seen: Boolean) {
        if (fallDp <= 0f && !growing) { grownAt = depth.sum(); growing = true }
        val every = (10f * density / step).toInt()
        if (seen) for (c in 0 until columns step every) {
            var taken = 0f
            for (i in c until minOf(c + every, columns)) taken += depth[i] * step
            if (taken < density * density) continue
            val r = sqrt(taken / PI.toFloat()).coerceIn(1f * density, 4.5f * density)
            val y0 = edgeY(x(c), width, radius) - r
            falling += FallingSnow(x(c), y0, (random.nextFloat() - 0.5f) * 120f * density, -random.nextFloat() * 120f * density,
                r, powder = false, spin = random.nextFloat() * 2f * PI.toFloat())
            falling += FallingSnow(x(c), y0, (random.nextFloat() - 0.5f) * 160f * density, -random.nextFloat() * 160f * density,
                (0.5f + 0.5f * random.nextFloat()) * density, powder = true, spin = 0f)
        }
        depth.fill(0f)
        bandOld = true
    }

    private fun fallFlakes(dt: Float) {
        if (fallDp > 0f || growing) due += (FLAKES_PER_100DP * width / (100f * density)).coerceAtMost(FLAKES_MOST) * dt
        while (due >= 1f) {
            due -= 1f
            // Only where snow can lie: a flake that vanished on a steep end would leave nothing.
            val c = random.nextInt(columns)
            if (holds[c] < 0.5f) continue
            val near = random.nextFloat()
            if (fallDp <= 0f) { land(c, (1.2f + 0.8f * near) * density); continue }
            flakes += LandingFlake(x(c), -fallDp * density, FLAKE_SPEED_DP * (0.75f + 0.5f * near) * density, (11f + 8f * near) * density,
                (1.2f + 0.8f * near) * density, random.nextInt(1000), random.nextFloat() * 360f)
        }
        val it = flakes.iterator()
        while (it.hasNext()) {
            val f = it.next()
            f.age += dt
            f.y += f.speed * dt
            val c = (f.x / step).toInt().coerceAtMost(columns - 1)
            if (f.y < edgeY(f.x, width, radius) - depth[c]) continue
            land(c, f.snow)
            it.remove()
        }
    }

    /** Leaves a soft round bump about 15 dp wide and [size] px deep around column [c]. */
    private fun land(c: Int, size: Float) {
        for (k in -7..7) {
            val i = c + k
            if (i in 0 until columns) depth[i] += size * (0.5f + 0.5f * cos(k * PI.toFloat() / 8f)) * holds[i]
        }
        bandOld = true
    }

    /** Each column moves a little toward the mean of its neighbours, so the surface rounds off as snow settles. */
    private fun settle(dt: Float) {
        val k = (SETTLE * dt).coerceAtMost(0.25f)
        var prev = depth[0]
        for (i in 1 until columns - 1) {
            val here = depth[i]
            if (holds[i] >= 0.5f) depth[i] = here + k * (prev + depth[i + 1] - 2 * here)
            prev = here
        }
    }

    /** Snow steeper than it can hold slides half the excess to the lower neighbour; the sweep turns each time. */
    private fun slide() {
        val most = (if (driftDp > 0f) DRIFT_REPOSE else REPOSE) * step
        leftFirst = !leftFirst
        val range = if (leftFirst) 1 until columns else (columns - 2) downTo 0
        val dir = if (leftFirst) -1 else 1
        for (i in range) {
            val j = i + dir
            val excess = depth[i] - depth[j] - most
            if (excess > 0f) {
                depth[i] -= excess / 2
                depth[j] += excess / 2
            }
        }
    }

    /** Snow that slid onto a rounded end gathers there and slides off as a small lump once about 2.5 dp has gathered. */
    private fun shed() {
        for (i in 0 until columns) {
            if (holds[i] >= 0.5f || depth[i] < 2.5f * density) continue
            val out = if (x(i) < width / 2) -1f else 1f
            falling += FallingSnow(x(i), edgeY(x(i), width, radius) - depth[i] / 2, out * 25f * density, 0f,
                (1f + 0.5f * random.nextFloat()) * density, powder = false, spin = random.nextFloat() * 2f * PI.toFloat())
            depth[i] = 0f
        }
    }

    /** Where the snow grew too deep, a piece 20 to 50 dp wide breaks off and falls as lumps and powder. */
    private fun breakOff() {
        var top = 0
        for (i in 1 until columns) if (depth[i] > depth[top]) top = i
        if (depth[top] < breakAt) return
        breakAt = nextBreak()
        val half = ((10f + 15f * random.nextFloat()) * density / step).toInt()
        var c = top - half
        while (c <= top + half) {
            // One lump every 5 dp across the piece, sized by the snow it takes; more is taken in the middle.
            var taken = 0f
            for (i in c until c + (5f * density / step).toInt()) {
                if (i !in 0 until columns) continue
                val u = (i - top).toFloat() / half
                val take = depth[i] * 0.85f * (1f - u * u).coerceAtLeast(0f)
                depth[i] -= take
                taken += take * step
            }
            if (taken > 0f) {
                val cx = x((c + 2).coerceIn(0, columns - 1))
                val r = sqrt(taken / PI.toFloat()).coerceIn(1f * density, 4.5f * density)
                val y0 = edgeY(cx, width, radius) - r
                falling += FallingSnow(cx, y0, (random.nextFloat() - 0.5f) * 30f * density, random.nextFloat() * 60f * density,
                    r, powder = false, spin = random.nextFloat() * 2f * PI.toFloat())
                repeat(3) {
                    falling += FallingSnow(cx + (random.nextFloat() - 0.5f) * 2f * r, y0, (random.nextFloat() - 0.5f) * 50f * density,
                        -random.nextFloat() * 25f * density, (0.4f + 0.4f * random.nextFloat()) * density, powder = true, spin = 0f)
                }
            }
            c += (5f * density / step).toInt()
        }
    }

    private fun fall(dt: Float) {
        val it = falling.iterator()
        while (it.hasNext()) {
            val f = it.next()
            f.age += dt
            f.vy += GRAVITY_DP * density * dt
            f.x += f.vx * dt
            f.y += f.vy * dt
            if (f.age >= f.life) it.remove()
        }
    }

    private val band = Band()

    /** The lying snow as one shape: its top line over the edge and its foot just under it. */
    fun snowBand(): Band {
        if (!bandOld) return band
        bandOld = false
        band.clear()
        for (i in 0 until columns) {
            val edge = edgeY(x(i), width, radius)
            band.add(x(i), edge - depth[i], edge + minOf(depth[i], 1.2f * density) * 0.6f)
        }
        return band
    }
}

private val snowWhite = Color(0xFFF7FAFF)

/** Draws the lying snow, then each falling piece as one solid shape. */
internal fun DrawScope.drawSnowLedge(ledge: SnowLedge, sprites: SnowSprites? = null) {
    drawBand(ledge.snowBand(), snowWhite)
    drawFallingSnow(ledge.falling, snowWhite)
    if (sprites != null) for (f in ledge.flakes) {
        val px = f.sizePx.toInt().coerceAtLeast(1)
        // Sways on the way down and comes straight to its place at the end; fades in where it appears.
        val left = (-f.y / (FLAKE_FROM_DP * density)).coerceIn(0f, 1f)
        val x = f.x + sin(f.age * 1.3f + f.turn) * 10f * density * left
        withTransform({ translate(x, f.y); rotate(f.turn + f.age * 25f, Offset.Zero) }) { // between pixels too, see drawSnowflakes
            drawImage(sprites.flakes[f.shape % sprites.flakes.size], dstOffset = IntOffset(-px / 2, -px / 2),
                dstSize = IntSize(px, px), alpha = (f.age / 0.8f).coerceAtMost(1f) * 0.9f, filterQuality = FilterQuality.Low)
        }
    }
}

/** Counts up each time the phone is shaken. */
internal val snowShakes = mutableIntStateOf(0)

/** False while something covers the bars (the full player), so their snow stops too. */
internal val LocalSnowSeen = androidx.compose.runtime.staticCompositionLocalOf<() -> Boolean> { { true } }

/**
 * Snow lying on the top edge of [shape] while [on] ([SnowLedge]): it builds up from the few flakes that fall in front of the page and
 * land on it, and falls off where it grows too deep or reaches a rounded end. Drawn over the content and above the edge, so it goes before any clip in the
 * chain; [seed] keeps two bars different. Flakes move every frame, the lying snow ten times a second;
 * only the drawing repeats, nothing recomposes. Still with Reduce motion on; stopped while the app is in the background or covered.
 */
@Composable
internal fun Modifier.snowCap(on: Boolean, shape: Shape, seed: Int, fallDp: Float = FLAKE_FROM_DP, seen: () -> Boolean = LocalSnowSeen.current): Modifier {
    if (!on) return this
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val still = io.max.paperplay.ui.theme.LocalReduceMotion.current
    val running = !still && io.max.paperplay.ui.rememberAppForeground() && seen()
    val sprites = rememberSnowSprites()
    var ledge by remember(shape, density, seed) { mutableStateOf<SnowLedge?>(null) }
    var frame by remember { mutableIntStateOf(0) }
    val place = remember { floatArrayOf(0f, 0f) }
    val shown = ledge
    shown?.fallDp = fallDp
    LaunchedEffect(shown, running) {
        if (shown == null || !running) return@LaunchedEffect
        var last = kotlin.time.TimeSource.Monotonic.markNow()
        var touched = false
        while (currentCoroutineContext().isActive) {
            if (!touched && shown.falling.isEmpty() && shown.flakes.isEmpty()) delay(100) else snowFrame()
            touched = shown.follow(snowPointer?.let { Offset(it.x - place[0], it.y - place[1]) })
            if (shown.resting) { last = kotlin.time.TimeSource.Monotonic.markNow(); continue }
            val now = kotlin.time.TimeSource.Monotonic.markNow()
            shown.advance(((now - last).inWholeMilliseconds / 1000f).coerceAtMost(0.1f))
            last = now
            frame++
        }
    }
    LaunchedEffect(shown, running) {
        snapshotFlow { snowShakes.intValue }.drop(1).collect { shown?.shakeOff(seen = running); frame++ }
    }
    // Two layers of its own: a step draws the snow again, not the bar under it and not what the bar lies on.
    return graphicsLayer().onGloballyPositioned { val at = it.positionInRoot(); place[0] = at.x; place[1] = at.y }.onSizeChanged { size ->
        if (size.width == 0) return@onSizeChanged
        val radius = when (val o = shape.createOutline(size.toSize(), layoutDirection, density)) {
            is Outline.Rounded -> o.roundRect.topLeftCornerRadius.x
            else -> 0f
        }
        val old = ledge
        // A new modifier can report the same size again; keeping the ledge keeps what is falling.
        if (old != null && old.width == size.width.toFloat() && old.radius == radius) return@onSizeChanged
        ledge = if (old != null) old.resized(size.width.toFloat(), radius, seed)
        else SnowLedge(size.width.toFloat(), radius, density.density, seed).apply { lieDown() }
    }.drawWithContent {
        drawContent()
        // Reading the frame count here redraws on each step without recomposing.
        val l = ledge
        if (frame >= 0 && l != null) drawSnowLedge(l, sprites)
    }.graphicsLayer()
}

/** Snow in the full player, falling only while the player is all the way open, so opening and closing it costs nothing extra. */
@Composable
internal fun Modifier.playerSnowCap(shape: Shape, seed: Int, fallDp: Float = FLAKE_FROM_DP): Modifier {
    val player = LocalPlayerTransition.current
    return snowCap(LocalUiPrefs.current?.christmasOn == true, shape, seed, fallDp, seen = { !io.max.paperplay.ui.isPhone || player.isCovered })
}

/** Top of a rounded top edge [radius] wide at [x] across [width]: 0 on the flat part, falling to [radius] at the sides. */
internal fun edgeY(x: Float, width: Float, radius: Float): Float {
    val r = radius.coerceAtMost(width / 2)
    val d = when {
        x < r -> r - x
        x > width - r -> x - (width - r)
        else -> return 0f
    }
    return r - sqrt((r * r - d * d).coerceAtLeast(0f))
}

/** 1 on a flat edge, falling to 0 where the rounded end is steeper than about 40 degrees. */
private fun flatness(x: Float, width: Float, radius: Float): Float {
    val slope = abs(edgeY((x + 0.5f).coerceAtMost(width), width, radius) - edgeY((x - 0.5f).coerceAtLeast(0f), width, radius))
    return (1f - slope / 0.85f).coerceIn(0f, 1f)
}
