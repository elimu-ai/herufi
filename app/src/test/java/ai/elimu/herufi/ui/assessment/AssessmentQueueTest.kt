package ai.elimu.herufi.ui.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssessmentQueueTest {

    @Test
    fun presentsEachItemOnce_whenEveryAnswerIsCorrect() {
        val queue = AssessmentQueue(listOf("a", "s", "m"))

        val presented = generateSequence {
            queue.current?.also { queue.advance(answeredCorrectly = true) }
        }.toList()

        assertEquals(listOf("a", "s", "m"), presented)
    }

    @Test
    fun repeatsAnIncorrectItemAfterTheOthers() {
        val queue = AssessmentQueue(listOf("a", "s", "m"))

        queue.advance(answeredCorrectly = false)
        assertEquals("s", queue.current)
        queue.advance(answeredCorrectly = true)
        assertEquals("m", queue.current)
        queue.advance(answeredCorrectly = true)
        assertEquals("a", queue.current)
        queue.advance(answeredCorrectly = true)
        assertNull(queue.current)
    }

    @Test
    fun keepsRepeatingAnItemUntilItIsAnsweredCorrectly() {
        val queue = AssessmentQueue(listOf("a"))

        repeat(3) {
            queue.advance(answeredCorrectly = false)
            assertEquals("a", queue.current)
        }
        queue.advance(answeredCorrectly = true)

        assertNull(queue.current)
    }

    @Test
    fun hasNoCurrentItemWhenEmpty() {
        val queue = AssessmentQueue(emptyList<String>())

        queue.advance(answeredCorrectly = false)

        assertNull(queue.current)
    }
}
