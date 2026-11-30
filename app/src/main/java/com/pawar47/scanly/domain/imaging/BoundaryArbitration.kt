package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.domain.model.Quad
import kotlin.math.abs

/**
 * Decides which detector's corners to use when both have an opinion.
 *
 * Pure, and deliberately so: this is the rule that decides what a user's page gets cropped to, and
 * where the two engines disagree it is not obvious which is right. The policy below is a policy, not
 * a proof:
 *
 *  * only the model spoke → use it (the classical detector found nothing, which is exactly the case
 *    the model exists for: a stain, a finger, a curled receipt);
 *  * only the classical detector spoke → use it (the model declined, or is absent);
 *  * both agree within [AGREEMENT] → use the model's corners. They are refined against the same edges
 *    afterwards, so agreement means the model is not adding error, and it is the engine whose corner
 *    bias is systematic and correctable;
 *  * both speak and disagree → keep the classical answer only when it is *confident*. The model has a
 *    documented 5–10 px scaling error and its heatmap peaks are too small to threshold, so on a
 *    confident classical detection it is the less trustworthy of the two.
 *
 * Whatever is chosen goes through [CornerRefiner] and is re-validated afterwards, so this rule can
 * only choose between two candidates, never turn one into a page.
 */
object BoundaryArbitration {

    /** Corner distance, as a fraction of the frame, below which two quads are the same page. */
    const val AGREEMENT = 0.08f

    fun choose(
        classical: Quad?,
        classicalConfidence: Float,
        model: Quad?,
        agreement: Float = AGREEMENT,
    ): Quad? = when {
        model == null -> classical
        classical == null -> model
        maxCornerDelta(classical, model) <= agreement -> model
        classicalConfidence >= DocumentDetector.AUTO_CAPTURE_CONFIDENCE -> classical
        else -> model
    }

    /** Largest corner movement between two quads, as a fraction of the frame. */
    fun maxCornerDelta(first: Quad, second: Quad): Float {
        val a = first.points
        val b = second.points
        var delta = 0f
        for (index in 0 until 4) {
            delta = maxOf(
                delta,
                abs(a[index].x - b[index].x),
                abs(a[index].y - b[index].y),
            )
        }
        return delta
    }
}
