package com.ledgerleaf.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgerleaf.app.model.formatYuan
import com.ledgerleaf.app.ui.theme.LocalVoxelPalette
import com.ledgerleaf.app.ui.theme.VoxelShapes
import com.ledgerleaf.app.ui.theme.VoxelSurface
import com.ledgerleaf.app.ui.theme.VoxelTier
import com.ledgerleaf.app.ui.theme.amount
import java.time.LocalDate
import kotlin.math.roundToInt

private const val maxBrickStack = 5
private val brickHeight = 14.dp
private val brickGap = 4.dp
private val plotHeight = 96.dp

@Composable
internal fun SpendingTrendChart(
    period: LedgerPeriod,
    today: LocalDate,
    buckets: List<SpendingBucket>,
    modifier: Modifier = Modifier,
) {
    val current = buckets.last()
    var selectedDay by rememberSaveable(period, current.start) {
        mutableLongStateOf(current.start.toEpochDay())
    }
    val selected = buckets.firstOrNull { it.start.toEpochDay() == selectedDay } ?: current
    val peak = buckets.maxOf { it.amountFen }.coerceAtLeast(1L)
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    val brickShape = VoxelShapes.Brick

    VoxelSurface(
        modifier = modifier.fillMaxWidth(),
        shape = VoxelShapes.Card,
        tier = VoxelTier.Card,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        period.trendTitle,
                        style = type.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        period.detailLabel(selected.start, today),
                        style = type.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                VoxelSurface(
                    shape = VoxelShapes.Badge,
                    tier = VoxelTier.Subtle,
                    containerColor = voxel.activeChipFill,
                    contentColor = voxel.activeChipContent,
                    extrusion = 2.dp,
                ) {
                    Text(
                        text = formatYuan(selected.amountFen),
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        style = type.titleSmall.amount,
                    )
                }
            }

            Box(Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    Modifier.padding(top = plotHeight),
                    thickness = 1.5.dp,
                    color = voxel.outline.copy(alpha = 0.24f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (bucket in buckets) {
                        val isSelected = bucket == selected
                        val label = period.detailLabel(bucket.start, today)
                        val description = "$label，支出 ${formatYuan(bucket.amountFen)}"
                        val brickCount = if (bucket.amountFen <= 0L) {
                            0
                        } else {
                            ((bucket.amountFen.toDouble() / peak) * maxBrickStack).roundToInt()
                                .coerceIn(1, maxBrickStack)
                        }
                        val fillColor = if (isSelected) {
                            voxel.primaryFill
                        } else {
                            voxel.positiveAccent.copy(alpha = if (voxel.isDark) 0.72f else 0.78f)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.Tab,
                                    onClick = { selectedDay = bucket.start.toEpochDay() },
                                )
                                .semantics { contentDescription = description },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().height(plotHeight).padding(bottom = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(brickGap, Alignment.Bottom),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                repeat(brickCount) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.74f)
                                            .height(brickHeight)
                                            .clip(brickShape)
                                            .background(fillColor)
                                            .drawWithContent {
                                                drawContent()
                                                drawOutline(
                                                    outline = brickShape.createOutline(size, layoutDirection, this),
                                                    color = voxel.outline,
                                                    style = Stroke(1.4.dp.toPx()),
                                                )
                                            },
                                    )
                                }
                            }
                            Text(
                                period.axisLabel(bucket.start),
                                modifier = Modifier.padding(top = 7.dp).clearAndSetSemantics {},
                                style = if (isSelected) {
                                    type.labelMedium.copy(fontWeight = FontWeight.Bold)
                                } else {
                                    type.bodySmall
                                },
                                color = if (isSelected) colors.primary else colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
