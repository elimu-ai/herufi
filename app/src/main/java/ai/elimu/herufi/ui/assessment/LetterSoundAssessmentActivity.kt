package ai.elimu.herufi.ui.assessment

import ai.elimu.common.utils.data.model.tts.QueueMode
import ai.elimu.common.utils.viewmodel.TextToSpeechViewModel
import ai.elimu.common.utils.viewmodel.TextToSpeechViewModelImpl
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import dagger.hilt.android.AndroidEntryPoint

/**
 * Assesses knowledge of sound-to-letter correspondences.
 *
 * Iterates through the unlocked letter-sounds, from the most to the least frequent. New
 * letter-sounds are unlocked gradually, as the learner memorizes the previous ones. For each one,
 * the learner plays its sound and presses one of two letter options (one correct, one incorrect),
 * then taps "Next" to continue. A question answered incorrectly is repeated after the others,
 * until the learner answers it correctly.
 *
 * After every question has been answered correctly, a success screen is shown. The activity then finishes by itself with
 * [RESULT_OK] and the extras [EXTRA_CORRECT_COUNT] and [EXTRA_QUESTION_COUNT], so
 * callers can use `registerForActivityResult(StartActivityForResult())`.
 */
@AndroidEntryPoint
class LetterSoundAssessmentActivity : ComponentActivity() {

    private val TAG = "LetterSoundAssessmentActivity"

    private val viewModel: LetterSoundAssessmentViewModel by viewModels()
    private lateinit var ttsViewModel: TextToSpeechViewModel
    private lateinit var soundEffects: AssessmentSoundEffects
    private lateinit var vibrator: AssessmentVibrator
    private var hasBeenPaused = false

    override fun onCreate(savedInstanceState: Bundle?) {
        Log.i(TAG, "onCreate")
        // Draw behind the status and navigation bars, so that the background colour that shows
        // the result covers the entire screen. The backgrounds are always light, so the bars
        // always get dark icons (also when the device is in dark mode).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        hideStatusBar()

        ttsViewModel = ViewModelProvider(this)[TextToSpeechViewModelImpl::class.java]
        soundEffects = AssessmentSoundEffects(this)
        vibrator = AssessmentVibrator(this)

        setContent {
            val uiState by viewModel.uiState.collectAsState()

            MaterialTheme(colorScheme = AssessmentColorScheme) {
                LetterSoundAssessmentScreen(
                    uiState = uiState,
                    onPlaySound = { question ->
                        // The sound is spoken by saying the correct letter(s), so the answer is
                        // never displayed as text before the learner has chosen.
                        ttsViewModel.speak(
                            question.correctOption.letters,
                            QueueMode.FLUSH,
                            "letter_sound_" + question.correctOption.id
                        )
                    },
                    onOptionSelected = ::onOptionSelected,
                    onNext = viewModel::onNext,
                    onStarShown = soundEffects::playStar,
                    onAllStarsShown = soundEffects::playCompleted,
                    onRocketEngineStart = vibrator::vibrateRocketEngine,
                    onRocketEngineStop = vibrator::cancel,
                    onRocketCrash = soundEffects::playCrash,
                    onFinish = { finishWithResult() }
                )
            }
        }
        viewModel.reload()
    }

    override fun onPause() {
        Log.i(TAG, "onPause")
        hasBeenPaused = true
        vibrator.cancel()
        super.onPause()
    }

    override fun onResume() {
        Log.i(TAG, "onResume")
        super.onResume()
        if (hasBeenPaused) {
            hasBeenPaused = false
            recreate()
        }
    }

    override fun onDestroy() {
        soundEffects.release()
        super.onDestroy()
    }

    /** Removes distractions from the screen. Swiping from the top shows the bar temporarily. */
    private fun hideStatusBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
    }

    private fun onOptionSelected(option: LetterSoundOption) {
        val state = viewModel.uiState.value
        // Only the first answer counts (and is reported), so only that one gets feedback
        if (state !is LetterSoundAssessmentUiState.Question || state.isAnswered) return

        viewModel.onOptionSelected(option)
        val correct = state.question.isCorrect(option)
        soundEffects.play(correct)
        if (!correct) vibrator.vibrateIncorrect()
    }

    private fun finishWithResult() {
        val state = viewModel.uiState.value
        if (state is LetterSoundAssessmentUiState.Completed) {
            setResult(
                RESULT_OK,
                Intent()
                    .putExtra(EXTRA_CORRECT_COUNT, viewModel.correctCount)
                    .putExtra(EXTRA_QUESTION_COUNT, viewModel.questionCount)
            )
        } else {
            setResult(RESULT_CANCELED)
        }
        finish()
    }

    companion object {
        /** Int: the number of questions the learner answered correctly on the first attempt. */
        const val EXTRA_CORRECT_COUNT = "ai.elimu.herufi.extra.CORRECT_COUNT"

        /** Int: the number of questions in the assessment. */
        const val EXTRA_QUESTION_COUNT = "ai.elimu.herufi.extra.QUESTION_COUNT"
    }
}
