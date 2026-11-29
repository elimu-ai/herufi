package ai.elimu.herufi.ui.assessment

import kotlin.random.Random

/**
 * A letter-sound correspondence reduced to what the assessment needs.
 */
data class LetterSoundCandidate(
    val id: String,
    val letters: String,
    val soundIpa: String,
    val usageCount: Int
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

    /**
     * Builds one question for each letter-sound correspondence, ordered from the most to the
     * least frequent.
     *
     * The distractor of each question is picked at random among the letter-sounds that cannot
     * also be a valid answer: neither its sound nor its letters may match the correct answer,
     * and its letters may not be another spelling of the same sound. (For example, if the
     * correct answer is /k/ → "k", then "c" is not a fair distractor in any of its
     * letter-sounds, since it can also be pronounced /k/.)
     *
     * Letter-sounds without letters or sounds, or without any valid distractor, are skipped.
     */
    fun createAll(
        candidates: List<LetterSoundCandidate>,
        random: Random = Random.Default
    ): List<LetterSoundQuestion> {
        val byFrequency = candidates
            .filter { it.letters.isNotBlank() && it.soundIpa.isNotBlank() }
            .sortedByDescending { it.usageCount }

        // For each sound, all the letters that can represent it
        val spellingsBySound = byFrequency
            .groupBy({ it.soundIpa }, { it.letters.lowercase() })
            .mapValues { it.value.toSet() }

        return byFrequency.mapNotNull { correct ->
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
        }
    }
}
