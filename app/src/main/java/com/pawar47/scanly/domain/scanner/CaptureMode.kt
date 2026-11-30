package com.pawar47.scanly.domain.scanner

import com.pawar47.scanly.domain.model.FilterPreset

/**
 * What the user is scanning.
 *
 * A mode changes three things only: the guide drawn on screen, the enhancement the page starts
 * from, and the document title. The capture, detection and correction pipeline is identical, so
 * a specialised mode can never produce a page the rest of the app cannot edit.
 *
 * None of these verifies anything. The ID card guide frames a card so it can be cropped straight;
 * Scanly makes no claim to authenticate an identity document.
 */
enum class CaptureMode(
    val titlePrefix: String,
    val defaultPreset: FilterPreset,
    val guideAspect: Float,
) {
    Document(titlePrefix = "Scan", defaultPreset = FilterPreset.Auto, guideAspect = 1f / 1.4142f),
    IdCard(titlePrefix = "ID card", defaultPreset = FilterPreset.Auto, guideAspect = 85.6f / 53.98f),
    Passport(titlePrefix = "Passport", defaultPreset = FilterPreset.Auto, guideAspect = 125f / 88f),
    BusinessCard(titlePrefix = "Business card", defaultPreset = FilterPreset.Auto, guideAspect = 3.5f / 2f),
    Receipt(titlePrefix = "Receipt", defaultPreset = FilterPreset.ShadowFree, guideAspect = 1f / 3.2f),
    Invoice(titlePrefix = "Invoice", defaultPreset = FilterPreset.Auto, guideAspect = 1f / 1.4142f),
    Whiteboard(titlePrefix = "Whiteboard", defaultPreset = FilterPreset.MagicColor, guideAspect = 4f / 3f),

    /**
     * Two pages opened across the camera: an open book, a fold-out, two sheets side by side.
     *
     * The guide is twice as wide as a page, and each capture is split at the gutter it finds. When
     * no gutter is found the capture stays one page, because guessing a split on an ordinary page is
     * worse than not splitting it.
     */
    Spread(titlePrefix = "Spread", defaultPreset = FilterPreset.Auto, guideAspect = 2f * 0.7071f),
}

/**
 * Guide geometry for a capture mode, in normalised coordinates of the camera frame.
 *
 * Kept free of Android types so the rule that decides where the outline lands is unit-tested.
 */
object CaptureGuide {

    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    /**
     * Centres the mode's shape inside a frame of [frameAspect] (width / height), using at most
     * [coverage] of the tighter dimension so the guide never touches the frame edge.
     */
    fun box(mode: CaptureMode, frameAspect: Float, coverage: Float = 0.82f): Box {
        if (frameAspect <= 0f || coverage <= 0f) return Box(0f, 0f, 1f, 1f)

        val guideAspect = mode.guideAspect
        val width: Float
        val height: Float
        if (guideAspect > frameAspect) {
            width = frameAspect * coverage
            height = width / guideAspect
        } else {
            height = coverage
            width = height * guideAspect
        }

        val leftFraction = ((frameAspect - width) / 2f) / frameAspect
        val topFraction = (1f - height) / 2f
        return Box(
            left = leftFraction.coerceIn(0f, 1f),
            top = topFraction.coerceIn(0f, 1f),
            right = (1f - leftFraction).coerceIn(0f, 1f),
            bottom = (1f - topFraction).coerceIn(0f, 1f),
        )
    }
}
