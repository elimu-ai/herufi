package ai.elimu.herufi.ui.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LetterSoundQuestionFactoryTest {

    private fun candidate(
        id: String,
        letters: String,
        ipa: String,
        usage: Int,
        recall: Float = 0f
    ) = LetterSoundCandidate(id, letters, ipa, usage, recall)

    private val threeCandidates = listOf(
        candidate("1", "m", "m", 10),
        candidate("2", "a", "æ", 99),
        candidate("3", "s", "s", 50)
    )

    private fun distractorOf(question: LetterSoundQuestion) =
        question.options.first { !question.isCorrect(it) }

    @Test
    fun createsOneQuestionPerLetterSound_mostFrequentFirst() {
        val questions = LetterSoundQuestionFactory.createAll(threeCandidates)

        assertEquals(listOf("a", "s", "m"), questions.map { it.correctOption.letters })
        assertEquals(listOf("æ", "s", "m"), questions.map { it.soundIpa })
    }

    @Test
    fun offersExactlyTwoOptions_oneCorrectOneIncorrect() {
        LetterSoundQuestionFactory.createAll(threeCandidates).forEach { question ->
            assertEquals(2, question.options.size)
            assertEquals(1, question.options.count { question.isCorrect(it) })
            assertEquals(1, question.options.count { !question.isCorrect(it) })
        }
    }

    @Test
    fun distractorVaries() {
        val distractors = (0 until 50).map { seed ->
            distractorOf(LetterSoundQuestionFactory.createAll(threeCandidates, Random(seed)).first())
                .letters
        }.toSet()

        assertEquals(setOf("s", "m"), distractors)
    }

    @Test
    fun distractorCannotBeAnotherValidAnswer() {
        val candidates = listOf(
            candidate("1", "k", "k", 99),
            candidate("2", "c", "k", 90), // also /k/ → not a fair distractor
            candidate("3", "C", "s", 85), // "c" can be /k/ → not fair either
            candidate("4", "K", "g", 80), // same letter, different case → not fair either
            candidate("5", "m", "m", 10)
        )

        (0 until 50).forEach { seed ->
            val question = LetterSoundQuestionFactory.createAll(candidates, Random(seed)).first()
            assertEquals("m", distractorOf(question).letters)
        }
    }

    @Test
    fun skipsEntriesWithoutLettersOrSounds() {
        val questions = LetterSoundQuestionFactory.createAll(
            listOf(
                candidate("1", "", "x", 999),
                candidate("2", "x", " ", 998),
                candidate("3", "a", "æ", 5),
                candidate("4", "m", "m", 1)
            )
        )

        assertEquals(listOf("3", "4"), questions.map { it.correctOption.id })
        questions.forEach { question ->
            assertTrue(question.options.all { it.id == "3" || it.id == "4" })
        }
    }

    @Test
    fun skipsSilentLetters_alsoAsDistractors() {
        val questions = LetterSoundQuestionFactory.createAll(
            listOf(
                candidate("1", "्", "∅", 999),
                candidate("2", "क", "k", 5),
                candidate("3", "म", "m", 1)
            )
        )

        assertEquals(listOf("2", "3"), questions.map { it.correctOption.id })
        questions.forEach { question ->
            assertTrue(question.options.none { it.id == "1" })
        }
    }

    @Test
    fun skipsOnlyTheLetterSoundsWithoutAValidDistractor() {
        // For /k/, the only other letter-sound is spelled "c", which can also be /k/
        val questions = LetterSoundQuestionFactory.createAll(
            listOf(
                candidate("1", "k", "k", 30),
                candidate("2", "c", "k", 20),
                candidate("3", "c", "s", 10)
            )
        )

        assertEquals(listOf("3"), questions.map { it.correctOption.id })
    }

    @Test
    fun returnsNoQuestionsWhenThereIsNoValidDistractor() {
        assertTrue(LetterSoundQuestionFactory.createAll(emptyList()).isEmpty())
        assertTrue(LetterSoundQuestionFactory.createAll(listOf(candidate("1", "a", "æ", 1))).isEmpty())
        assertTrue(
            LetterSoundQuestionFactory.createAll(
                listOf(candidate("1", "a", "æ", 1), candidate("2", "A", "æ", 1))
            ).isEmpty()
        )
    }

    @Test
    fun skipsMemorizedLetterSounds() {
        val questions = LetterSoundQuestionFactory.createAll(
            listOf(
                candidate("1", "a", "æ", 99, recall = 0.8f), // exactly at the threshold
                candidate("2", "s", "s", 50, recall = 0.95f),
                candidate("3", "m", "m", 10, recall = 0.79f)
            )
        )

        assertEquals(listOf("3"), questions.map { it.correctOption.id })
    }

    @Test
    fun memorizedLetterSoundsCanStillBeDistractors() {
        val questions = LetterSoundQuestionFactory.createAll(
            listOf(
                candidate("1", "a", "æ", 99, recall = 0.9f),
                candidate("2", "m", "m", 10, recall = 0.1f)
            )
        )

        assertEquals(listOf("2"), questions.map { it.correctOption.id })
        assertEquals("1", distractorOf(questions.single()).id)
    }

    @Test
    fun returnsNoQuestionsWhenEveryLetterSoundIsMemorized() {
        assertTrue(
            LetterSoundQuestionFactory.createAll(
                listOf(
                    candidate("1", "a", "æ", 99, recall = 1f),
                    candidate("2", "s", "s", 50, recall = 0.85f)
                )
            ).isEmpty()
        )
    }

    private val sevenCandidates = listOf(
        candidate("1", "a", "æ", 70),
        candidate("2", "s", "s", 60),
        candidate("3", "m", "m", 50),
        candidate("4", "t", "t", 40),
        candidate("5", "i", "ɪ", 30),
        candidate("6", "n", "n", 20),
        candidate("7", "p", "p", 10)
    )

    @Test
    fun unlocksOnlyTheMostFrequentUnmemorizedLetterSounds() {
        val questions = LetterSoundQuestionFactory.createAll(sevenCandidates)

        assertEquals(LetterSoundQuestionFactory.MAX_UNLOCKED_LETTER_SOUNDS, questions.size)
        assertEquals(listOf("1", "2", "3"), questions.map { it.correctOption.id })
    }

    @Test
    fun memorizingALetterSoundUnlocksTheNextOne() {
        val beforeMastery = LetterSoundQuestionFactory.createAll(sevenCandidates, maxUnlocked = 2)
        assertEquals(listOf("1", "2"), beforeMastery.map { it.correctOption.id })

        val afterMastery = LetterSoundQuestionFactory.createAll(
            sevenCandidates.map { if (it.id == "1") it.copy(recallProbability = 0.9f) else it },
            maxUnlocked = 2
        )
        assertEquals(listOf("2", "3"), afterMastery.map { it.correctOption.id })
    }

    @Test
    fun memorizedLetterSoundsDoNotUseUpUnlockSlots() {
        val questions = LetterSoundQuestionFactory.createAll(
            sevenCandidates.map {
                if (it.id in setOf("1", "2", "3")) it.copy(recallProbability = 1f) else it
            },
            maxUnlocked = 2
        )

        assertEquals(listOf("4", "5"), questions.map { it.correctOption.id })
    }

    @Test
    fun unlocksEveryUnmemorizedLetterSoundWhenThereAreFewerThanTheLimit() {
        val questions = LetterSoundQuestionFactory.createAll(sevenCandidates, maxUnlocked = 10)

        assertEquals(7, questions.size)
    }

    @Test
    fun lockedLetterSoundsCanStillBeDistractors() {
        val questions = LetterSoundQuestionFactory.createAll(
            listOf(candidate("1", "a", "æ", 99), candidate("2", "s", "s", 50)),
            maxUnlocked = 1
        )

        assertEquals(listOf("1"), questions.map { it.correctOption.id })
        assertEquals("2", distractorOf(questions.single()).id)
    }

    @Test
    fun optionOrderIsRandomised() {
        val candidates = listOf(candidate("1", "a", "æ", 99), candidate("2", "s", "s", 50))
        val firstOptionIds = (0 until 50).map { seed ->
            LetterSoundQuestionFactory.createAll(candidates, Random(seed)).first().options.first().id
        }.toSet()

        assertTrue("correct option should not always be first", firstOptionIds.size == 2)
    }

    @Test
    fun masteryScoreIsOneForCorrectAndZeroForIncorrect() {
        val question = LetterSoundQuestionFactory.createAll(
            listOf(candidate("1", "a", "æ", 99), candidate("2", "s", "s", 50))
        ).first()

        assertEquals(1f, question.masteryScoreFor(question.correctOption), 0f)
        val incorrect = question.options.first { !question.isCorrect(it) }
        assertEquals(0f, question.masteryScoreFor(incorrect), 0f)
    }

    @Test
    fun onlyTheCorrectOptionIsCorrect() {
        val question = LetterSoundQuestionFactory.createAll(
            listOf(candidate("1", "a", "æ", 99), candidate("2", "s", "s", 50))
        ).first()
        assertTrue(question.isCorrect(LetterSoundOption("1", "a")))
        assertFalse(question.isCorrect(LetterSoundOption("2", "s")))
    }
}
