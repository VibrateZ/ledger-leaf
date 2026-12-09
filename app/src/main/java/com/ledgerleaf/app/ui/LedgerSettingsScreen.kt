package com.ledgerleaf.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgerleaf.app.capture.PaymentListenerStatus
import com.ledgerleaf.app.model.formatYuan
import com.ledgerleaf.app.ui.theme.AppearanceMode
import com.ledgerleaf.app.ui.theme.LedgerMotion
import com.ledgerleaf.app.ui.theme.LedgerPalette
import com.ledgerleaf.app.ui.theme.LocalVoxelPalette
import com.ledgerleaf.app.ui.theme.SquircleShape
import com.ledgerleaf.app.ui.theme.VoxelBadge
import com.ledgerleaf.app.ui.theme.VoxelBottomBarClearance
import com.ledgerleaf.app.ui.theme.VoxelIsometricCube
import com.ledgerleaf.app.ui.theme.VoxelPillButton
import com.ledgerleaf.app.ui.theme.VoxelShapes
import com.ledgerleaf.app.ui.theme.VoxelSurface
import com.ledgerleaf.app.ui.theme.VoxelTier
import com.ledgerleaf.app.ui.theme.amount
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val noticeTimeFormat = DateTimeFormatter.ofPattern("M月d日 HH:mm")

@Composable
internal fun LedgerSettingsScreen(
    palette: LedgerPalette,
    appearance: AppearanceMode,
    onPaletteChange: (LedgerPalette) -> Unit,
    onAppearanceChange: (AppearanceMode) -> Unit,
    onOpenSystemSettings: (PermissionPage) -> Unit,
    monthlyBudgetFen: Long?,
    onSetBudget: () -> Unit,
    onImportHistory: () -> Unit,
    notificationAccess: Boolean? = null,
    listenerStatus: PaymentListenerStatus? = null,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabShape = SquircleShape(13.dp, 0.72f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 18.dp,
                end = 18.dp,
                top = topInset + 72.dp,
                bottom = bottomInset + VoxelBottomBarClearance,
            ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        VoxelSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = VoxelShapes.Card,
            tier = VoxelTier.Card,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VoxelBadge(
                    size = 42.dp,
                    tint = colors.primary,
                    contentColor = colors.primary,
                ) {
                    Icon(
                        imageVector = VoxelIcons.Wallet,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("月度预算", style = type.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = monthlyBudgetFen?.let { formatYuan(it) } ?: "未设置预算额度",
                        style = if (monthlyBudgetFen != null) type.bodyMedium.amount else type.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                VoxelPillButton(
                    onClick = onSetBudget,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text("设置预算", style = type.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }

        VoxelSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = VoxelShapes.Card,
            tier = VoxelTier.Card,
            onClick = onImportHistory,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VoxelBadge(
                    size = 42.dp,
                    tint = colors.tertiary,
                    contentColor = colors.tertiary,
                ) {
                    Icon(
                        imageVector = VoxelIcons.Import,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("历史账目导入", style = type.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = "微信 / 支付宝 CSV、XLSX 账单，自动查重",
                        style = type.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                VoxelPillButton(
                    onClick = onImportHistory,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp),
                ) {
                    Text("导入账单", style = type.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }

        Text(
            "外观与体素主题",
            modifier = Modifier.padding(start = 6.dp, top = 4.dp),
            style = type.titleMedium.copy(fontWeight = FontWeight.Bold),
        )

        VoxelSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = VoxelShapes.Control,
            tier = VoxelTier.Card,
            extrusion = 3.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup().padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                AppearanceMode.entries.forEach { mode ->
                    val selected = appearance == mode
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) voxel.activeChipContent else colors.onSurfaceVariant,
                        animationSpec = LedgerMotion.fastEffectsSpec(),
                        label = "appearance-label",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(tabShape)
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(voxel.activeChipFill)
                                        .drawWithContent {
                                            drawContent()
                                            drawOutline(
                                                outline = tabShape.createOutline(size, layoutDirection, this),
                                                color = voxel.outline,
                                                style = Stroke(1.5.dp.toPx()),
                                            )
                                        }
                                } else {
                                    Modifier
                                },
                            )
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                onClick = { onAppearanceChange(mode) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            style = if (selected) type.labelMedium.copy(fontWeight = FontWeight.Bold) else type.labelMedium,
                            color = labelColor,
                        )
                    }
                }
            }
        }

        VoxelSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = VoxelShapes.Card,
            tier = VoxelTier.Card,
        ) {
            Column(Modifier.selectableGroup().padding(vertical = 4.dp)) {
                LedgerPalette.entries.forEachIndexed { index, option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .selectable(
                                selected = palette == option,
                                role = Role.RadioButton,
                                onClick = { onPaletteChange(option) },
                            )
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        VoxelIsometricCube(baseColor = option.seedColor, size = 26.dp)
                        Text(option.label, Modifier.weight(1f), style = type.bodyLarge.copy(fontWeight = FontWeight.Medium))
                        RadioButton(selected = palette == option, onClick = null)
                    }
                    if (index != LedgerPalette.entries.lastIndex) {
                        HorizontalDivider(
                            Modifier.padding(horizontal = 18.dp),
                            color = voxel.outline.copy(alpha = 0.22f),
                        )
                    }
                }
            }
        }

        Text(
            "入账权限",
            modifier = Modifier.padding(start = 6.dp, top = 6.dp),
            style = type.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        PermissionCard(
            icon = VoxelIcons.BellActive,
            title = "支付通知",
            description = "用于从微信、支付宝的系统支付通知预填金额和商户。待确认信息保存在本机，点确认后才会入账。",
            status = when (notificationAccess) {
                true -> if (listenerStatus?.connected == true) "已授权 · 监听已连接" else "已授权 · 监听未连接"
                false -> "未授权"
                null -> "预览"
            },
            healthy = notificationAccess == true && listenerStatus?.connected == true,
            detail = if (listenerStatus?.connected == true) {
                listenerStatus.latest?.let { notice ->
                    val time = Instant.ofEpochMilli(notice.postedAt).atZone(ZoneId.systemDefault()).format(noticeTimeFormat)
                    "最近通知：${notice.provider} · $time · ${notice.result.label}"
                } ?: "本次连接尚未收到微信或支付宝的单条系统通知。"
            } else null,
            onOpen = { onOpenSystemSettings(PermissionPage.Notifications) },
        )
        PermissionCard(
            icon = VoxelIcons.Assist,
            title = "无障碍辅助入账",
            description = "默认关闭。仅在缺少支付通知、且你主动打开订单或支付页时辅助填单。正式接入后可随时在系统设置关闭。",
            status = "原型阶段 · 权限未接入",
            healthy = false,
            onOpen = { onOpenSystemSettings(PermissionPage.AssistedIntake) },
        )
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    status: String,
    healthy: Boolean,
    detail: String? = null,
    onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    val badgeTint = if (healthy) voxel.positiveAccent else colors.onSurfaceVariant
    val tagShape = VoxelShapes.Brick

    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoxelShapes.Card,
        tier = VoxelTier.Card,
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VoxelBadge(
                    size = 38.dp,
                    tint = if (healthy) voxel.positiveAccent else colors.secondary,
                    contentColor = if (healthy) voxel.positiveAccent else colors.secondary,
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = type.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Box(
                        modifier = Modifier
                            .clip(tagShape)
                            .background(badgeTint.copy(alpha = if (voxel.isDark) 0.20f else 0.14f))
                            .padding(horizontal = 9.dp, vertical = 2.dp),
                    ) {
                        Text(status, style = type.labelSmall.copy(fontWeight = FontWeight.Bold), color = badgeTint)
                    }
                }
            }
            Text(description, style = type.bodyMedium, color = colors.onSurfaceVariant)
            if (detail != null) {
                Text(detail, style = type.bodySmall, color = colors.onSurfaceVariant)
            }
            VoxelPillButton(
                onClick = onOpen,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text("查看系统设置", style = type.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}
