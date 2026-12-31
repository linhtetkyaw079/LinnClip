package com.linn.linnclip.domain.model

/**
 * One admin-managed Home banner from GET banners. Title/subtitle are
 * shown exactly as the admin wrote them (one language, as-is).
 * No banners from the server = no slider on Home (never a fake ad).
 */
data class HomeBanner(
    val id: String,
    val title: String,
    val subtitle: String,
    /** Tap target; null = banner is not tappable. */
    val linkUrl: String?,
    val imageUrl: String,
)
