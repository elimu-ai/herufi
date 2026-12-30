package ai.elimu.herufi.ui.assessment

import kotlin.random.Random

/**
 * A letter-sound correspondence reduced to what the assessment needs.
 */
data class LetterSoundCandidate(
    val id: String,
    val letters: String,
    val soundIpa: String,
    val usageCount: Int,
    /** Probability (0.0..1.0) that the student can still recall the letter-sound. */
    val recallProbability: Float = 0f
)

/**
 * One answer option shown to the learner.
 */
data class LetterSoundOption(
    val id: String,
    val letters: String
)

/**
 * "Which letter(s) make this sound?" with exactly two options: one correct and one incorrect.
 */
data class LetterSoundQuestion(
    val soundIpa: String,
    val correctOption: LetterSoundOption,
    val options: List<LetterSoundOption>
) {
    fun isCorrect(option: LetterSoundOption) = option.id == correctOption.id

    /** The mastery score reported to Analytics: `1.0` for the correct option, `0.0` otherwise. */
    fun masteryScoreFor(option: LetterSoundOption): Float = if (isCorrect(option)) 1f else 0f
}

object LetterSoundQuestionFactory {

    /** Letter-sounds with a recall probability at or above this value are considered memorized. */
    const val MEMORIZED_RECALL_PROBABILITY = 0.8f

    /**
     * The maximum number of letter-sounds that are not yet memorized that the student is
     * assessed on at a time. The remaining ones stay locked until enough of the unlocked ones
     * have been memorized.
     */
    const val MAX_UNLOCKED_LETTER_SOUNDS = 3

    /** IPA value of letters that have no sound of their own, e.g. the Hindi virama (्). */
    private const val SILENT_IPA = "∅"

    /**
     * Builds one question for each unlocked letter-sound correspondence, ordered from the most
     * to the least frequent.
     *
     * Letter-sounds are unlocked gradually: only the [maxUnlocked] most frequent letter-sounds
     * that have not been memorized yet get a question. When the student memorizes one of them
     * (see [MEMORIZED_RECALL_PROBABILITY]), the next most frequent letter-sound takes its place.
     *
     * The distractor of each question is picked at random among the letter-sounds that cannot
     * also be a valid answer: neither its sound nor its letters may match the correct answer,
     * and its letters may not be another spelling of the same sound. (For example, if the
     * correct answer is /k/ → "k", then "c" is not a fair distractor in any of its
     * letter-sounds, since it can also be pronounced /k/.)
     *
     * Letter-sounds without letters or sounds, or without any valid distractor, are skipped, and
     * so are letter-sounds that have already been memorized (see [MEMORIZED_RECALL_PROBABILITY]).
     * Silent letters (see [SILENT_IPA]) are never shown, not even as distractors.
     * Memorized letter-sounds, and letter-sounds that are still locked, can still be used as
     * distractors.
     */
    fun createAll(
        candidates: List<LetterSoundCandidate>,
        random: Random = Random.Default,
        maxUnlocked: Int = MAX_UNLOCKED_LETTER_SOUNDS
    ): List<LetterSoundQuestion> {
        val byFrequency = candidates
            .filter {
                it.letters.isNotBlank() &&
                    it.soundIpa.isNotBlank() &&
                    it.soundIpa != SILENT_IPA
            }
            .sortedByDescending { it.usageCount }

        // For each sound, all the letters that can represent it
        val spellingsBySound = byFrequency
            .groupBy({ it.soundIpa }, { it.letters.lowercase() })
            .mapValues { it.value.toSet() }

        // Lazy, so that no more distractors are picked once the unlocked letter-sounds are found
        return byFrequency.asSequence().mapNotNull { correct ->
            if (correct.recallProbability >= MEMORIZED_RECALL_PROBABILITY) return@mapNotNull null

            val spellings = spellingsBySound.getValue(correct.soundIpa)
            val distractor = byFrequency
                .filter { it.soundIpa != correct.soundIpa && it.letters.lowercase() !in spellings }
                .randomOrNull(random)
                ?: return@mapNotNull null

            val correctOption = LetterSoundOption(correct.id, correct.letters)
            val distractorOption = LetterSoundOption(distractor.id, distractor.letters)

            LetterSoundQuestion(
                soundIpa = correct.soundIpa,
                correctOption = correctOption,
                options = listOf(correctOption, distractorOption).shuffled(random)
            )
        }.take(maxUnlocked).toList()
    }
}
