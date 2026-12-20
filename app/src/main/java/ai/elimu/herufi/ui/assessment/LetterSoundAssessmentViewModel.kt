package ai.elimu.herufi.ui.assessment

import ai.elimu.analytics.utils.AssessmentEventUtil
import ai.elimu.analytics.utils.EventProviderUtil
import ai.elimu.content_provider.utils.ContentProviderUtil.getAllLetterSoundGsons
import ai.elimu.herufi.BuildConfig
import ai.elimu.model.v2.enums.analytics.ContentType
import ai.elimu.model.v2.enums.content.LiteracySkill
import ai.elimu.model.v2.gson.content.LetterSoundGson
import ai.elimu.model.v2.srs.SpacedRepetitionHelper
import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

sealed interface LetterSoundAssessmentUiState {
    data object Loading : LetterSoundAssessmentUiState

    /** The content-provider could not be read, or it has too few letter-sounds to build a question. */
    data object Unavailable : LetterSoundAssessmentUiState

    /**
     * Every question has been answered correctly, and the learner has moved on from it.
     *
     * @param correctCount The number of questions answered correctly on the first attempt.
     */
    data class Completed(val correctCount: Int) : LetterSoundAssessmentUiState

    /**
     * @param selectedOption `null` until the learner has pressed one of the options.
     * @param presentationNumber Differs each time a question is presented, also when the same
     * question is repeated.
     */
    data class Question(
        val question: LetterSoundQuestion,
        val selectedOption: LetterSoundOption? = null,
        val presentationNumber: Int = 0
    ) : LetterSoundAssessmentUiState {
        val isAnswered get() = selectedOption != null
        val isCorrect get() = selectedOption?.let { question.isCorrect(it) }
    }
}

class LetterSoundAssessmentViewModel(application: Application) : AndroidViewModel(application) {

    private val TAG = "LetterSoundAssessmentViewModel"

    private val _uiState = MutableStateFlow<LetterSoundAssessmentUiState>(
        LetterSoundAssessmentUiState.Loading
    )
    val uiState: StateFlow<LetterSoundAssessmentUiState> = _uiState.asStateFlow()

    /** One question per unlocked letter-sound. */
    private var questions = emptyList<LetterSoundQuestion>()

    /** The questions that have not been answered correctly yet. */
    private var queue = AssessmentQueue(questions)

    /** The letter-sounds by option ID. Needed when reporting the results. */
    private var letterSoundGsonsById = emptyMap<String, LetterSoundGson>()

    private var presentationCount = 0

    /** IDs of the letter-sounds that have been answered at least once. */
    private val answeredIds = mutableSetOf<String>()

    /** When the current question became visible; used to calculate `timeSpentMs`. */
    private var questionShownAtMs = 0L

    /** The number of questions in this assessment; `0` until they have been loaded. */
    val questionCount get() = questions.size

    /** The number of questions answered correctly on the first attempt so far. */
    var correctCount = 0
        private set

    private var reloadGeneration = 0

    private class LoadedQuestions(
        val questions: List<LetterSoundQuestion>,
        val letterSoundGsonsById: Map<String, LetterSoundGson>
    )

    /**
     * Reloads the assessment from scratch.
     *
     * This resets progress and the timer state, so the same activity instance never retains
     * assessment progress after it has been backgrounded.
     */
    fun reload() {
        questions = emptyList()
        queue = AssessmentQueue(questions)
        letterSoundGsonsById = emptyMap()
        presentationCount = 0
        answeredIds.clear()
        questionShownAtMs = 0L
        correctCount = 0
        _uiState.value = LetterSoundAssessmentUiState.Loading
        loadQuestions(++reloadGeneration)
    }

    private fun loadQuestions(generation: Int) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    val letterSoundGsons = getAllLetterSoundGsons(
                        getApplication(), BuildConfig.CONTENT_PROVIDER_APPLICATION_ID
                    )
                    Log.i(TAG, "letterSoundGsons.size: " + letterSoundGsons.size)

                    // `id` and `usageCount` are nullable on the Java model, so fall back to
                    // values that cannot make two different letter-sounds look identical.
                    val gsonByCandidateId = letterSoundGsons.withIndex().associate { (index, gson) ->
                        (gson.id?.toString() ?: "index_$index") to gson
                    }
                    val candidates = gsonByCandidateId.map { (candidateId, gson) ->
                        LetterSoundCandidate(
                            id = candidateId,
                            letters = gson.letters.joinToString("") { it.text },
                            soundIpa = gson.sounds.joinToString("") { it.valueIpa },
                            usageCount = gson.usageCount ?: 0,
                            recallProbability = recallProbabilityFor(gson, getApplication())
                        )
                    }
                    val questions = LetterSoundQuestionFactory.createAll(candidates)
                    Log.i(TAG, "questions.size: " + questions.size)
                    LoadedQuestions(questions, gsonByCandidateId)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to load letter-sounds", e)
                    null
                }
            }
            if (generation != reloadGeneration) return@launch
            if (loaded != null && loaded.questions.isNotEmpty()) {
                questions = loaded.questions
                letterSoundGsonsById = loaded.letterSoundGsonsById
                queue = AssessmentQueue(questions)
                showCurrentQuestion()
            } else {
                _uiState.value = LetterSoundAssessmentUiState.Unavailable
            }
        }
    }

    /**
     * Probability (0.0..1.0) that the student can recall a letter-sound, based on the assessment
     * events stored in the Analytics application. Falls back to `0.0` (i.e. not memorized) if the
     * events cannot be read, so that the letter-sound is still assessed.
     */
    private fun recallProbabilityFor(letterSoundGson: LetterSoundGson, context: Context): Float {
        val letterSoundId = letterSoundGson.id ?: return 0f
        return try {
            // The events are returned with the most recent ones first, which is what
            // `SpacedRepetitionHelper` expects
            val assessmentEventGsons = EventProviderUtil.getLiteracyAssessmentEventGsons(
                literacySkill = LiteracySkill.LETTER_IDENTIFICATION,
                contentIds = listOf(letterSoundId),
                contentType = ContentType.LETTER_SOUND,
                context = context,
                analyticsApplicationId = BuildConfig.ANALYTICS_APPLICATION_ID
            )
            val recallProbability = SpacedRepetitionHelper.getRecallProbability(assessmentEventGsons, Calendar.getInstance())
            Log.i(
                TAG,
                "letterSoundId: ${letterSoundGson.id}, events: ${assessmentEventGsons.size}, recallProbability: $recallProbability"
            )
            recallProbability
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get recall probability for letter-sound ${letterSoundGson.id}", e)
            0f
        }
    }

    private fun showCurrentQuestion() {
        val question = queue.current
        if (question == null) {
            _uiState.value = LetterSoundAssessmentUiState.Completed(correctCount)
            return
        }
        questionShownAtMs = SystemClock.elapsedRealtime()
        _uiState.value = LetterSoundAssessmentUiState.Question(
            question = question,
            presentationNumber = ++presentationCount
        )
    }

    /**
     * Moves on to the next question in the queue, or to [LetterSoundAssessmentUiState.Completed]
     * when all of them have been answered correctly. A question that was answered incorrectly is
     * presented again later. Ignored if the current question has not been answered.
     */
    fun onNext() {
        val state = _uiState.value
        if (state !is LetterSoundAssessmentUiState.Question) return
        val answeredCorrectly = state.isCorrect ?: return

        queue.advance(answeredCorrectly)
        showCurrentQuestion()
    }

    /**
     * Only the first answer each time a question is presented counts and is reported; further
     * presses are ignored.
     * Called from the main thread, so the check-then-set below cannot race.
     */
    fun onOptionSelected(option: LetterSoundOption) {
        val state = _uiState.value
        if (state !is LetterSoundAssessmentUiState.Question || state.isAnswered) return

        _uiState.value = state.copy(selectedOption = option)
        // Repeats don't count, so that the result shows what the student knew beforehand
        val isFirstAttempt = answeredIds.add(state.question.correctOption.id)
        if (isFirstAttempt && state.question.isCorrect(option)) correctCount++
        reportAssessmentEvent(state.question, option)
    }

    /**
     * Reports the result to the Analytics application (https://github.com/elimu-ai/analytics)
     */
    private fun reportAssessmentEvent(question: LetterSoundQuestion, selectedOption: LetterSoundOption) {
        val letterSoundGson = letterSoundGsonsById[question.correctOption.id] ?: return
        val timeSpentMs = SystemClock.elapsedRealtime() - questionShownAtMs

        val additionalData = JSONObject()
            .put("letter_sound_id", "${letterSoundGson.id}")
            .put("selected_letters", selectedOption.letters)
            .put("offered_letters", JSONArray(question.options.map { it.letters }))

        AssessmentEventUtil.reportLiteracyAssessmentEvent(
            literacySkill = LiteracySkill.LETTER_IDENTIFICATION,
            masteryScore = question.masteryScoreFor(selectedOption),
            timeSpentMs = timeSpentMs,
            additionalData = additionalData,
            context = getApplication(),
            analyticsApplicationId = BuildConfig.ANALYTICS_APPLICATION_ID
        )
    }
}
