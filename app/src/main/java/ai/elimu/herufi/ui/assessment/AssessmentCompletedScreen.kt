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
import androidx.compose.ui.graphics.drawscope.DrawScope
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

/** The time between one star appearing and the next one, long enough to count them. */
private const val STAR_INTERVAL_MS = 500L

/** How long the finished animation stays on screen before [AssessmentCompletedScreen] is done. */
private const val HOLD_DURATION_MS = 400L

/**
 * Celebrates that the assessment has been completed: one star spins into view for each question
 * answered correctly on the first attempt, each with its own sound. Bursts of small stars then
 * fly out from behind them. Nothing is written on the screen, so it can be understood without
 * being able to read.
 *
 * @param correctCount The number of questions answered correctly on the first attempt; at least 1.
 * See [RocketStruggleScreen] for when there are none.
 * @param onStarShown Called with the index of each star as it starts to appear.
 * @param onAllStarsShown Called when the last star has appeared and the bursts begin.
 * @param onAnimationFinished Called once the animation has played, or if the learner presses back.
 */
@Composable
internal fun AssessmentCompletedScreen(
    correctCount: Int,
    onStarShown: (Int) -> Unit,
    onAllStarsShown: () -> Unit,
    onAnimationFinished: () -> Unit
) {
    val description = stringResource(R.string.assessment_completed)
    val currentOnStarShown by rememberUpdatedState(onStarShown)
    val currentOnAllStarsShown by rememberUpdatedState(onAllStarsShown)
    val currentOnAnimationFinished by rememberUpdatedState(onAnimationFinished)
    // How far each star has appeared, from 0 (hidden) to 1 (fully shown)
    val stars = remember(correctCount) { List(correctCount) { Animatable(0f) } }
    val burst = remember { Animatable(0f) }

    // The assessment has been completed, so going back must not cancel its result
    BackHandler(onBack = onAnimationFinished)

    LaunchedEffect(stars) {
        coroutineScope {
            // Gives the sounds time to load if the activity was just recreated (e.g. rotated)
            delay(STAR_INTERVAL_MS / 2)
            stars.forEachIndexed { index, star ->
                currentOnStarShown(index)
                launch {
                    star.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        )
                    )
                }
                delay(STAR_INTERVAL_MS)
            }
            currentOnAllStarsShown()
            repeat(BURST_COUNT) {
                burst.snapTo(0f)
                burst.animateTo(1f, tween(BURST_DURATION_MS, easing = LinearOutSlowInEasing))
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

        // Shrink the stars if needed, so that the whole row fits on the screen
        val maxRadius = minOf(96.dp.toPx(), size.width / (correctCount * 2.3f))
        val spacing = maxRadius * 2.1f
        stars.forEachIndexed { index, star ->
            // Position relative to the middle of the row: -1, 0, 1 for three stars
            val position = index - (correctCount - 1) / 2f
            drawEarnedStar(
                centre = Offset(
                    x = center.x + position * spacing,
                    // A gentle arch, with the outer stars lower than the middle one
                    y = center.y + position * position * maxRadius * 0.3f
                ),
                radius = maxRadius * star.value,
                rotationDegrees = -180f * (1f - star.value)
            )
        }
    }
}

private fun DrawScope.drawEarnedStar(centre: Offset, radius: Float, rotationDegrees: Float) {
    if (radius <= 0f) return
    // UnitStar has a radius of 1 and is centred on (0, 0)
    translate(centre.x, centre.y) {
        rotate(rotationDegrees, Offset.Zero) {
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
