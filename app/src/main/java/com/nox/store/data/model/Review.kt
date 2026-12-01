package com.nox.store.data.model

data class Review(
    val id: String,
    val packageName: String,
    val userName: String,
    val rating: Int,            // 1..5
    val comment: String,
    val createdAt: Long,        // epoch millis
    val deviceId: String = "",
    val appVersion: String = ""
)

data class ReviewSummary(
    val average: Float = 0f,
    val count: Int = 0,
    /** Index 0 = 1 star ... index 4 = 5 stars */
    val distribution: List<Int> = listOf(0, 0, 0, 0, 0)
) {
    companion object {
        fun from(reviews: List<Review>): ReviewSummary {
            if (reviews.isEmpty()) return ReviewSummary()
            val dist = MutableList(5) { 0 }
            reviews.forEach { r -> dist[(r.rating.coerceIn(1, 5)) - 1]++ }
            return ReviewSummary(
                average = reviews.map { it.rating.coerceIn(1, 5) }.average().toFloat(),
                count = reviews.size,
                distribution = dist
            )
        }
    }
}

data class ReviewsState(
    val isLoading: Boolean = false,
    val reviews: List<Review> = emptyList(),
    val summary: ReviewSummary = ReviewSummary(),
    val myReview: Review? = null,
    val error: String? = null,
    val isSubmitting: Boolean = false
)
