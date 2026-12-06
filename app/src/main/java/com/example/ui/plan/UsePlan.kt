package com.example.ui.plan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import com.example.data.firestore.PlanSnapshot
import com.example.data.model.PlanTier

@Immutable
data class PlanAccess(
    val plan: PlanTier,
    val isPro: Boolean,
    val trialDaysLeft: Int,
    val hasUsedTrial: Boolean,
    val trialEnded: Boolean,
    val isFirebaseReady: Boolean
)

/**
 * Single hook returning `{ plan, isPro, trialDaysLeft }` (plus trial/setup metadata)
 * derived strictly from the server-authoritative Firestore `users/{uid}` snapshot.
 * Every Pro feature in RoadPulse gates access through this hook.
 */
@Composable
fun usePlan(snapshot: PlanSnapshot): PlanAccess {
    return remember(snapshot) {
        PlanAccess(
            plan = snapshot.plan,
            isPro = snapshot.isPro,
            trialDaysLeft = snapshot.trialDaysLeft,
            hasUsedTrial = snapshot.hasUsedTrial,
            trialEnded = snapshot.trialEnded,
            isFirebaseReady = snapshot.isFirebaseReady
        )
    }
}
