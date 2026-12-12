package ai.elimu.herufi.ui.assessment

/**
 * The order in which the items of an assessment are presented. An item that is answered
 * incorrectly moves to the back of the queue, so that it is presented again once the others have
 * been, until it has been answered correctly.
 */
class AssessmentQueue<T>(items: List<T>) {

    private val pending = ArrayDeque(items)

    /** The item to present now, or `null` when every item has been answered correctly. */
    val current: T? get() = pending.firstOrNull()

    /** Removes the [current] item from the front of the queue, once it has been answered. */
    fun advance(answeredCorrectly: Boolean) {
        val item = pending.removeFirstOrNull() ?: return
        if (!answeredCorrectly) pending.addLast(item)
    }
}
