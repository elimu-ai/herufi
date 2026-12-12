package ai.elimu.herufi.ui.assessment

import ai.elimu.herufi.R
import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

/**
 * Soft feedback sounds for the assessment: a rising two-note tune for a correct answer, and
 * its opposite, a falling "uh-oh", for an incorrect one. For completing the assessment there is a
 * ding for each star earned, followed by a short fanfare, or a soft crash if no star was earned.
 * Call [release] when done.
 */
class AssessmentSoundEffects(context: Context) {

    private val soundPool = SoundPool.Builder()
        .setMaxStreams(1)
        .setAudioAttributes(
            AudioAttributes.Builder()
                // Played on the media stream, so the volume follows the same volume buttons as
                // the spoken letter-sound (the "sonification" usage can be much quieter)
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    // Loaded asynchronously, but they are tiny and are long loaded by the time the learner answers
    private val successId = soundPool.load(context, R.raw.assessment_success, 1)
    private val failureId = soundPool.load(context, R.raw.assessment_failure, 1)
    private val completedId = soundPool.load(context, R.raw.assessment_completed, 1)

    private val starId = soundPool.load(context, R.raw.assessment_star, 1)
    private val crashId = soundPool.load(context, R.raw.assessment_crash, 1)

    fun play(correct: Boolean) {
        soundPool.play(if (correct) successId else failureId, 1f, 1f, 1, 0, 1f)
    }

    /** Each star sounds a little higher than the one before it ([index] starts at 0). */
    fun playStar(index: Int) {
        // SoundPool supports playback rates up to 2.0
        val rate = (1f + STAR_PITCH_STEP * index).coerceAtMost(2f)
        soundPool.play(starId, 1f, 1f, 1, 0, rate)
    }

    /** A soft thud, played at half volume so that it doesn't startle the learner. */
    fun playCrash() {
        soundPool.play(crashId, 0.5f, 0.5f, 1, 0, 1f)
    }

    fun playCompleted() {
        soundPool.play(completedId, 1f, 1f, 1, 0, 1f)
    }

    fun release() {
        soundPool.release()
    }

    private companion object {
        const val STAR_PITCH_STEP = 0.12f
    }
}
