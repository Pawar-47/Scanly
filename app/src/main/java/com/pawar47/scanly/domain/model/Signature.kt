package com.pawar47.scanly.domain.model

/**
 * A signature the user drew or imported, saved on this device.
 *
 * It is an image, not a certificate: placing it on a page is a visual mark, and the app never
 * claims cryptographic authenticity for it.
 */
data class Signature(
    val id: Long,
    val name: String,
    val imagePath: String,
    val createdAt: Long,
)
