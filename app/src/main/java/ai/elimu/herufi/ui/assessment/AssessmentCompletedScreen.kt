package ai.elimu.herufi.ui.assessment

import ai.elimu.herufi.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BigStarColor = Color(0xFFFFC107)

private const val BURST_COUNT = 2
private const val BURST_DURATION_MS = 1400

/** How long the finished animation stays on screen before [AssessmentCompletedScreen] is done. */
private const val HOLD_DURATION_MS = 400L

/**
 * Celebrates that the assessment has been completed: a big star spins into view, while bursts of
 * small stars fly out from behind it. Nothing is written on the screen, so it can be understood
 * without being able to read.
 *
 * @param correctCount The number of questions answered correctly on the first attempt.
 * @param onAnimationFinished Called once the animation has played, or if the learner presses back.
 */
@Composable
internal fun AssessmentCompletedScreen(
    correctCount: Int,
    onAnimationFinished: () -> Unit
) {
    val description = stringResource(R.string.assessment_completed)
    val currentOnAnimationFinished by rememberUpdatedState(onAnimationFinished)
    val starScale = remember { Animatable(0f) }
    val starRotation = remember { Animatable(-180f) }
    val burst = remember { Animatable(0f) }

    // The assessment has been completed, so going back must not cancel its result
    BackHandler(onBack = onAnimationFinished)

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                starScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
            }
            launch { starRotation.animateTo(0f, tween(800, easing = LinearOutSlowInEasing)) }
            launch {
                repeat(BURST_COUNT) {
                    burst.snapTo(0f)
                    burst.animateTo(1f, tween(BURST_DURATION_MS, easing = LinearOutSlowInEasing))
                }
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
        drawStarBurst(burst.value)

        // UnitStar has a radius of 1 and is centred on (0, 0)
        val radius = 96.dp.toPx() * starScale.value
        translate(center.x, center.y) {
            rotate(starRotation.value, Offset.Zero) {
                scale(radius, Offset.Zero) {
                    drawPath(UnitStar, BigStarColor)
                    // A rounded outline softens the points of the star
                    drawPath(
                        UnitStar,
                        BigStarColor,
                        style = Stroke(width = 0.2f, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}
