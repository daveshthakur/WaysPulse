package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PlaceCategory(val firestoreValue: String, val displayLabel: String) {
    HOME("HOME", "Home"),
    WORK("WORK", "Work"),
    FAVORITE("FAVORITE", "Favorite");

    companion object {
        fun fromFirestore(raw: String?): PlaceCategory =
            entries.firstOrNull { it.firestoreValue == raw } ?: FAVORITE
    }
}

enum class PlanTier(val firestoreValue: String, val displayLabel: String) {
    FREE("free", "Free"),
    TRIAL("trial", "Trial"),
    PRO("pro", "Pro");

    companion object {
        fun fromFirestore(raw: String?): PlanTier =
            entries.firstOrNull { it.firestoreValue.equals(raw, ignoreCase = true) } ?: FREE
    }
}

@Keep
@IgnoreExtraProperties
data class UserPlanDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val plan: String = PlanTier.FREE.firestoreValue,
    @ServerTimestamp val trialStart: Timestamp? = null,
    val trialEnds: Timestamp? = null,
    val proUntil: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun planTier(): PlanTier = PlanTier.fromFirestore(plan)
}

@Keep
@IgnoreExtraProperties
data class ProWaitlistEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val selectedTier: String = "yearly",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedPlace(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val address: String = "",
    val category: String = PlaceCategory.FAVORITE.firestoreValue,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): PlaceCategory = PlaceCategory.fromFirestore(category)
}

@Keep
@IgnoreExtraProperties
data class RecentSearch(
    @DocumentId val id: String = "",
    val userId: String = "",
    val queryText: String = "",
    val placeName: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
