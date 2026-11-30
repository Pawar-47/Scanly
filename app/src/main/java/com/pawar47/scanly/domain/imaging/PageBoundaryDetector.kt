package com.pawar47.scanly.domain.imaging

import com.pawar47.scanly.core.imaging.GrayImage
import com.pawar47.scanly.domain.model.Quad

/**
 * A page-boundary detector, whichever engine answers.
 *
 * Two implementations exist: [DocumentDetector] (classical geometry, always available) and the
 * bundled DocAligner heatmap model. Keeping them behind one interface is what makes the hybrid real
 * rather than a chain of `if`s in the pipeline: the pipeline asks for corners, and
 * [BoundaryArbitration] decides which answer to trust when both have one.
 *
 * A detector answers `null` when it cannot see a page. It must never invent one, and it must never
 * throw: a model that fails to load, a frame that cannot be read and a frame with no page are all the
 * same answer, because the classical path is what makes the app work without any model at all.
 */
interface PageBoundaryDetector {

    /** Stable identifier, used in logs and in the model card. */
    val id: String

    /**
     * Corners of the page in normalised coordinates of [gray], ordered top-left, top-right,
     * bottom-right, bottom-left, or `null` when there is no usable page.
     */
    suspend fun detect(gray: GrayImage): Quad?
}
