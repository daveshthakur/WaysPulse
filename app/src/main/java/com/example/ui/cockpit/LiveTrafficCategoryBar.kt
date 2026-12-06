package com.example.ui.cockpit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Traffic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.config.TrafficCategory
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitSurfaceOutline
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.PulseCyan
import com.example.ui.theme.TabularLabelStyle
import com.example.ui.theme.TrafficHeavy

/**
 * Floating Dark Cockpit horizontal Live Traffic Category chip bar (Free, Moderate, Heavy, Standstill).
 * Fully free for all users (never gated behind Pro).
 */
@Composable
fun LiveTrafficCategoryBar(
    counts: Map<TrafficCategory, Int>,
    selectedCategory: TrafficCategory?,
    errorMessage: String?,
    onCategoryTapped: (TrafficCategory) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_traffic_category_bar"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(TrafficCategory.entries, key = { it.name }) { category ->
                val count = counts[category] ?: 0
                val isSelected = selectedCategory == category
                TrafficCategoryChip(
                    category = category,
                    count = count,
                    isSelected = isSelected,
                    isDimmed = selectedCategory != null && !isSelected,
                    onClick = { onCategoryTapped(category) }
                )
            }
        }

        // Clear inline error state with Retry button if live traffic fetch fails
        AnimatedVisibility(
            visible = errorMessage != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150))
        ) {
            Surface(
                color = CockpitSurface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TrafficHeavy.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .testTag("traffic_categories_error_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = TrafficHeavy,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PulseCyan,
                            contentColor = CockpitVoid
                        ),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("traffic_categories_retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrafficCategoryChip(
    category: TrafficCategory,
    count: Int,
    isSelected: Boolean,
    isDimmed: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = when {
            isSelected -> category.color.copy(alpha = 0.24f)
            else -> CockpitSurface.copy(alpha = 0.93f)
        },
        animationSpec = spring(stiffness = 420f),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> category.color
            count > 0 -> category.color.copy(alpha = 0.45f)
            else -> CockpitSurfaceOutline
        },
        animationSpec = spring(stiffness = 420f),
        label = "chip_border"
    )

    val pulseAlpha = if (category.isPulsing && count > 0) {
        val transition = rememberInfiniteTransition(label = "standstill_chip_pulse")
        val anim by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
            label = "standstill_alpha"
        )
        anim
    } else {
        1f
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(999.dp),
        shadowElevation = if (isSelected) 8.dp else 4.dp,
        modifier = Modifier
            .height(44.dp)
            .alpha(if (isDimmed) 0.56f else 1f)
            .border(
                width = if (isSelected) 1.75.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(999.dp)
            )
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag("traffic_category_chip_${category.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(category.color)
            )
            Icon(
                imageVector = categoryIconFor(category),
                contentDescription = category.label,
                tint = category.color,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = category.label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
            )
            Surface(
                color = if (isSelected) category.color else CockpitSurfaceElevated,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = "$count",
                    style = TabularLabelStyle,
                    color = if (isSelected) CockpitVoid else category.color,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }
}

fun categoryIconFor(category: TrafficCategory): ImageVector = when (category) {
    TrafficCategory.FREE -> Icons.Rounded.CheckCircle
    TrafficCategory.MODERATE -> Icons.Rounded.Schedule
    TrafficCategory.HEAVY -> Icons.Rounded.Traffic
    TrafficCategory.STANDSTILL -> Icons.Rounded.Block
}
