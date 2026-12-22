package ai.elimu.herufi.ui.assessment

import ai.elimu.herufi.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BodyColor = Color(0xFFCFD8DC)
private val TrimColor = Color(0xFFE53935)
private val WindowColor = Color(0xFF1565C0)
private val FlameColor = Color(0xFFFFA726)
private val FlameCoreColor = Color(0xFFFFEB3B)
private val SmokeColor = Color(0xFF9E9E9E)
private val GroundColor = Color(0xFF8D6E63)
private val SkyColor = Color(0xFF1A237E)
private val SkyStarColor = Color(0xFFFFF9C4)

/** When the rocket hits the ground after its second attempt. */
private const val IMPACT_MS = 2200

/** When the rocket leaves the ground on its third attempt. */
private const val LIFT_OFF_MS = 3300
private const val DURATION_MS = 5000

/** How long the rocket stays in the sky before [RocketStruggleScreen] is done. */
private const val HOLD_DURATION_MS = 600L

/** Height above the ground (in dp) over time (in ms): two hops that fall back, then lift-off. */
private val Lift = listOf(
    500 to 0f, 850 to 40f, 1100 to 0f, 1350 to 0f, 1750 to 70f, 1900 to 65f,
    IMPACT_MS to 0f, 2350 to 10f, 2500 to 0f,
    LIFT_OFF_MS to 0f, 3700 to 25f, 4100 to 70f, 4500 to 100f, DURATION_MS to 110f
)

/** Lean (in degrees) over time: the rocket tips as it falls, then straightens up again. */
private val Tilt = listOf(1750 to 0f, IMPACT_MS to 14f, 2500 to 10f, 3000 to 0f)

/** Engine power from 0 to 1 over time: it cuts out before each fall, but not the third time. */
private val Power = listOf(
    100 to 0f, 500 to 0.6f, 850 to 1f, 950 to 0f, 1250 to 0f, 1500 to 1f, 1800 to 0.9f, 1900 to 0f,
    2800 to 0f, LIFT_OFF_MS to 1f
)

/** The engine power (0 to 1) at the start of each [stepMs] of the animation. */
internal fun rocketEnginePower(stepMs: Int): List<Float> =
    (0 until DURATION_MS step stepMs).map { valueAt(Power, it.toFloat()) }

/** How visible the starry sky is (0 to 1) over time: it appears as the rocket lifts off. */
private val Sky = listOf(LIFT_OFF_MS to 0f, 4300 to 1f)

/** Positions (in dp, relative to the middle of the screen) and radius of each star in the sky. */
private val SkyStars = listOf(
    Triple(-120f, -150f, 7f), Triple(-60f, -200f, 5f), Triple(15f, -175f, 4f),
    Triple(85f, -205f, 8f), Triple(125f, -120f, 5f), Triple(-135f, -55f, 4f),
    Triple(-80f, -100f, 9f), Triple(75f, -65f, 6f), Triple(140f, 5f, 4f),
    Triple(-115f, 40f, 6f), Triple(100f, 60f, 7f), Triple(50f, -125f, 4f)
)

/**
 * Shown instead of [AssessmentCompletedScreen] when no question was answered correctly on the first
 * attempt: a rocket struggles to launch, falls back with a soft crash, and then lifts off a little
 * into a sky of stars, to encourage the learner to keep trying. Nothing is written on the screen,
 * so it can be understood without being able to read.
 *
 * @param onEngineStart Called when the animation starts, i.e. the timeline of the engine.
 * @param onEngineStop Called when the screen is left, which can be before the engine has stopped.
 * @param onCrash Called when the rocket hits the ground.
 * @param onAnimationFinished Called once the animation has played, or if the learner presses back.
 */
@Composable
internal fun RocketStruggleScreen(
    onEngineStart: () -> Unit,
    onEngineStop: () -> Unit,
    onCrash: () -> Unit,
    onAnimationFinished: () -> Unit
) {
    val description = stringResource(R.string.assessment_completed)
    val currentOnEngineStart by rememberUpdatedState(onEngineStart)
    val currentOnEngineStop by rememberUpdatedState(onEngineStop)
    val currentOnCrash by rememberUpdatedState(onCrash)
    val currentOnAnimationFinished by rememberUpdatedState(onAnimationFinished)
    val timeMs = remember { Animatable(0f) }

    // The assessment has been completed, so going back must not cancel its result
    BackHandler(onBack = onAnimationFinished)

    DisposableEffect(Unit) {
        currentOnEngineStart()
        onDispose { currentOnEngineStop() }
    }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { timeMs.animateTo(DURATION_MS.toFloat(), tween(DURATION_MS, easing = LinearEasing)) }
            launch {
                delay(IMPACT_MS.toLong())
                currentOnCrash()
            }
        }
        delay(HOLD_DURATION_MS)
        currentOnAnimationFinished()
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .semantics { contentDescription = description }
    ) {
        val time = timeMs.value
        val power = valueAt(Power, time)
        val unit = 1.dp.toPx()
        val ground = Offset(center.x, center.y + 100.dp.toPx())

        drawSky(visibility = valueAt(Sky, time), time = time)

        drawLine(
            color = GroundColor,
            start = ground.copy(x = ground.x - 110 * unit),
            end = ground.copy(x = ground.x + 110 * unit),
            strokeWidth = 8 * unit,
            cap = StrokeCap.Round
        )

        // Everything below is drawn in dp, with (0, 0) on the ground below the rocket
        translate(ground.x, ground.y) {
            scale(unit, Offset.Zero) {
                drawSmoke(time)
                // Trembles while the engine is running
                val tremble = 4f * power * sin(time / 18f)
                translate(tremble, -valueAt(Lift, time)) {
                    rotate(valueAt(Tilt, time), Offset.Zero) {
                        // Flickers, as the engine sputters
                        drawFlame(power * (0.75f + 0.25f * sin(time / 25f)))
                        drawRocket()
                    }
                }
            }
        }
    }
}

/** Linear interpolation between (time, value) points; constant before the first and after the last. */
private fun valueAt(points: List<Pair<Int, Float>>, time: Float): Float {
    val next = points.indexOfFirst { it.first > time }
    if (next == 0) return points.first().second
    if (next < 0) return points.last().second
    val (startTime, start) = points[next - 1]
    val (endTime, end) = points[next]
    return start + (end - start) * (time - startTime) / (endTime - startTime)
}

/** A patch of night sky that fades into the background, with small twinkling stars. */
private fun DrawScope.drawSky(visibility: Float, time: Float) {
    if (visibility <= 0f) return
    val skyRadius = 260.dp.toPx()
    val skyCentre = Offset(center.x, center.y - 40.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            0.7f to SkyColor,
            1f to SkyColor.copy(alpha = 0f),
            center = skyCentre,
            radius = skyRadius
        ),
        radius = skyRadius,
        center = skyCentre,
        alpha = visibility
    )
    SkyStars.forEachIndexed { index, (x, y, radius) ->
        // Each star twinkles at its own moment
        val twinkle = 0.75f + 0.25f * sin(time / 150f + index * 2f)
        translate(center.x + x.dp.toPx(), center.y + y.dp.toPx()) {
            scale(radius.dp.toPx() * twinkle, Offset.Zero) {
                drawPath(UnitStar, SkyStarColor, alpha = visibility)
            }
        }
    }
}

/** Puffs of smoke from the engine, and a cloud of dust when the rocket hits the ground. */
private fun DrawScope.drawSmoke(time: Float) {
    // (start time, sideways drift)
    val puffs = listOf(
        200 to -50f, 450 to 45f, 700 to -35f, 1300 to 55f, 1550 to -55f,
        IMPACT_MS to -80f, IMPACT_MS to 80f, IMPACT_MS to -45f, IMPACT_MS to 45f,
        LIFT_OFF_MS to -70f, LIFT_OFF_MS to 70f, LIFT_OFF_MS to -35f, LIFT_OFF_MS to 35f
    )
    puffs.forEach { (start, drift) ->
        val progress = (time - start) / 700f
        if (progress <= 0f || progress >= 1f) return@forEach
        drawCircle(
            color = SmokeColor,
            radius = 8f + 18f * progress,
            center = Offset(drift * progress, -10f - 20f * sin(progress * PI.toFloat() / 2)),
            alpha = 0.6f * (1f - progress)
        )
    }
}

private fun DrawScope.drawFlame(length: Float) {
    if (length <= 0f) return
    drawPath(flamePath(halfWidth = 16f, length = 48f * length), FlameColor)
    drawPath(flamePath(halfWidth = 8f, length = 26f * length), FlameCoreColor)
}

private fun flamePath(halfWidth: Float, length: Float) = Path().apply {
    moveTo(-halfWidth, -14f)
    lineTo(0f, -14f + length)
    lineTo(halfWidth, -14f)
    close()
}

/** A rocket standing on its fins, with the bottom of the fins at (0, 0). */
private fun DrawScope.drawRocket() {
    // Fins
    drawPath(
        Path().apply {
            moveTo(-24f, -56f)
            lineTo(-46f, 0f)
            lineTo(-18f, -14f)
            close()
            moveTo(24f, -56f)
            lineTo(46f, 0f)
            lineTo(18f, -14f)
            close()
        },
        TrimColor
    )
    // Body
    drawRoundRect(BodyColor, Offset(-26f, -116f), Size(52f, 102f), CornerRadius(10f))
    // Nose cone
    drawPath(
        Path().apply {
            moveTo(-26f, -108f)
            quadraticTo(-20f, -148f, 0f, -160f)
            quadraticTo(20f, -148f, 26f, -108f)
            close()
        },
        TrimColor
    )
    // Window
    drawCircle(Color.White, radius = 16f, center = Offset(0f, -76f))
    drawCircle(WindowColor, radius = 11f, center = Offset(0f, -76f))
}
