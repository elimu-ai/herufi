package ai.elimu.herufi.ui.assessment

import ai.elimu.herufi.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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

/** When the rocket hits the ground after its second attempt. */
private const val IMPACT_MS = 2200
private const val DURATION_MS = 3000

/** How long the rocket rests on the ground before [RocketStruggleScreen] is done. */
private const val REST_DURATION_MS = 600L

/** Height above the ground (in dp) over time (in ms): a small hop, a higher one, and a fall. */
private val Lift = listOf(
    500 to 0f, 850 to 50f, 1100 to 0f, 1350 to 0f, 1750 to 110f, 1900 to 100f,
    IMPACT_MS to 0f, 2350 to 14f, 2500 to 0f
)

/** Lean (in degrees) over time: the rocket tips over as it falls. */
private val Tilt = listOf(1750 to 0f, IMPACT_MS to 24f, 2500 to 18f)

/** Engine power from 0 to 1 over time: it cuts out before each fall. */
private val Power = listOf(
    100 to 0f, 500 to 0.6f, 850 to 1f, 950 to 0f, 1250 to 0f, 1500 to 1f, 1800 to 0.9f, 1900 to 0f
)

/**
 * Shown instead of [AssessmentCompletedScreen] when no question was answered correctly on the first
 * attempt: a rocket struggles to launch, falls back and lands tilted with a soft crash. Nothing is
 * written on the screen, so it can be understood without being able to read.
 *
 * @param onCrash Called when the rocket hits the ground.
 * @param onAnimationFinished Called once the animation has played, or if the learner presses back.
 */
@Composable
internal fun RocketStruggleScreen(onCrash: () -> Unit, onAnimationFinished: () -> Unit) {
    val description = stringResource(R.string.assessment_completed)
    val currentOnCrash by rememberUpdatedState(onCrash)
    val currentOnAnimationFinished by rememberUpdatedState(onAnimationFinished)
    val timeMs = remember { Animatable(0f) }

    // The assessment has been completed, so going back must not cancel its result
    BackHandler(onBack = onAnimationFinished)

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { timeMs.animateTo(DURATION_MS.toFloat(), tween(DURATION_MS, easing = LinearEasing)) }
            launch {
                delay(IMPACT_MS.toLong())
                currentOnCrash()
            }
        }
        delay(REST_DURATION_MS)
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

/** Puffs of smoke from the engine, and a cloud of dust when the rocket hits the ground. */
private fun DrawScope.drawSmoke(time: Float) {
    // (start time, sideways drift)
    val puffs = listOf(
        200 to -50f, 450 to 45f, 700 to -35f, 1300 to 55f, 1550 to -55f,
        IMPACT_MS to -80f, IMPACT_MS to 80f, IMPACT_MS to -45f, IMPACT_MS to 45f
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
