package com.ledgerleaf.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.formatYuan
import com.ledgerleaf.app.ui.theme.LedgerMotion
import com.ledgerleaf.app.ui.theme.LocalVoxelPalette
import com.ledgerleaf.app.ui.theme.SquircleShape
import com.ledgerleaf.app.ui.theme.VoxelIconButton
import com.ledgerleaf.app.ui.theme.VoxelPrimaryButton
import com.ledgerleaf.app.ui.theme.VoxelShapes
import com.ledgerleaf.app.ui.theme.VoxelSurface
import com.ledgerleaf.app.ui.theme.VoxelTier
import com.ledgerleaf.app.ui.theme.emphasized

/**
 * Translucent Voxel top bar with Continuous-Squircle extruded menu button,
 * bold M3 title, and optional right-side squircle pill action.
 */
@Composable
internal fun LiquidGlassTopBar(
    title: String,
    subtitle: String? = null,
    pendingCount: Int = 0,
    onOpenMenu: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to voxel.fadeEnd,
                    0.76f to voxel.fadeMid,
                    1f to Color.Transparent,
                ),
            )
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box {
                VoxelIconButton(
                    onClick = onOpenMenu,
                    size = 44.dp,
                ) {
                    Icon(
                        imageVector = VoxelIcons.Menu,
                        contentDescription = "打开半透明菜单栏",
                        modifier = Modifier.size(21.dp),
                    )
                }
                if (pendingCount > 0) {
                    val dotShape = SquircleShape(4.dp, 0.70f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 0.dp, top = 0.dp)
                            .size(10.dp)
                            .clip(dotShape)
                            .background(voxel.warmAccent)
                            .drawWithContent {
                                drawContent()
                                drawOutline(
                                    outline = dotShape.createOutline(size, layoutDirection, this),
                                    color = voxel.outline,
                                    style = Stroke(1.4.dp.toPx()),
                                )
                            },
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailingAction != null) {
                trailingAction()
            }
        }
    }
}

/**
 * Floating translucent Continuous-Squircle Voxel bottom navigation dock:
 * - Soft bottom fade scrim so scrolling ledger blocks glide smoothly beneath.
 * - Bottom-left 3D extruded Squircle primary pill ("记一笔", mechanical keycap press).
 * - Bottom-right translucent frosted Squircle navigation capsule with tactile active block.
 */
@Composable
internal fun LiquidGlassBottomDock(
    tabs: List<LedgerTab>,
    selectedRoute: LedgerScreenRoute,
    onSelect: (LedgerScreenRoute) -> Unit,
    onQuickAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val voxel = LocalVoxelPalette.current
    val colors = MaterialTheme.colorScheme
    val tabShape = SquircleShape(14.dp, 0.72f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.36f to voxel.fadeMid,
                    1f to voxel.fadeEnd,
                ),
            )
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: 3D Extruded Squircle Primary CTA ("记一笔")
            VoxelPrimaryButton(
                onClick = onQuickAdd,
                modifier = Modifier.heightIn(min = 52.dp),
                shape = VoxelShapes.Pill,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
            ) {
                Icon(
                    imageVector = VoxelIcons.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                )
                Text(
                    text = "记一笔",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }

            Spacer(Modifier.width(12.dp))

            // Right: Translucent frosted Squircle Voxel navigation capsule
            VoxelSurface(
                shape = VoxelShapes.Pill,
                tier = VoxelTier.Dock,
                extrusion = 4.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val isSelected = tab.route == selectedRoute
                        val iconTint by animateColorAsState(
                            targetValue = if (isSelected) voxel.activeChipContent else colors.onSurfaceVariant,
                            animationSpec = LedgerMotion.fastEffectsSpec(),
                            label = "dock-icon-tint",
                        )
                        val horizontalPad by animateDpAsState(
                            targetValue = if (isSelected) 13.dp else 11.dp,
                            animationSpec = LedgerMotion.fastSpatialSpec(),
                            label = "dock-item-pad",
                        )
                        val interactionSource = remember { MutableInteractionSource() }

                        Box(
                            modifier = Modifier
                                .height(42.dp)
                                .clip(tabShape)
                                .then(
                                    if (isSelected) {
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
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(color = colors.primary),
                                    role = Role.Tab,
                                    onClick = { onSelect(tab.route) },
                                )
                                .semantics {
                                    selected = isSelected
                                    contentDescription = tab.label
                                }
                                .padding(horizontal = horizontalPad),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(20.dp),
                                )
                                if (isSelected) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = iconTint,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen translucent Voxel frosted menu overlay closely mirroring the reference screenshot:
 * - Translucent blurred-glass backdrop (paired with Modifier.blur on Android 12+) + subtle voxel dot matrix.
 * - Spacious icon + title primary navigation (active item pops out as a continuous-squircle voxel slab).
 * - Sectioned quick actions ("置顶", "账单周期", "快捷分类") gliding smoothly under the floating bottom dock.
 * - Floating bottom dual-pill bar matching the reference image:
 *   Left 3D Squircle primary pill ("记一笔") + Right translucent frosted Squircle capsule ([筛选 | 设置]).
 */
@Composable
internal fun TranslucentLiquidMenuOverlay(
    visible: Boolean,
    selectedRoute: LedgerScreenRoute,
    period: LedgerPeriod,
    appliedCategories: Set<Category>,
    monthlyBudgetFen: Long?,
    pendingCount: Int,
    onDismiss: () -> Unit,
    onSelectRoute: (LedgerScreenRoute) -> Unit,
    onOpenManual: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenBudget: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenPending: (() -> Unit)?,
    onSelectPeriod: (LedgerPeriod) -> Unit,
    onQuickCategory: (Category) -> Unit,
) {
    val voxel = LocalVoxelPalette.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(LedgerMotion.defaultEffectsSpec()) +
            slideInHorizontally(LedgerMotion.defaultSpatialSpec()) { -it / 6 },
        exit = fadeOut(LedgerMotion.fastEffectsSpec()) +
            slideOutHorizontally(LedgerMotion.fastSpatialSpec()) { -it / 6 },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(voxel.menuScrimTop, voxel.menuScrimBottom),
                    ),
                )
                .drawBehind {
                    // Subtle architectural voxel dot matrix over translucent frosted scrim
                    val step = 16.dp.toPx()
                    val radius = 1.dp.toPx()
                    var y = step
                    while (y < size.height) {
                        var x = step
                        while (x < size.width) {
                            drawCircle(
                                color = voxel.menuDot,
                                radius = radius,
                                center = Offset(x, y),
                            )
                            x += step
                        }
                        y += step
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .align(Alignment.TopCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding()
                        .padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 128.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "随手账 · 菜单",
                            style = type.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurfaceVariant,
                        )
                        VoxelIconButton(
                            onClick = onDismiss,
                            size = 40.dp,
                        ) {
                            Icon(
                                imageVector = VoxelIcons.Close,
                                contentDescription = "关闭菜单",
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    TranslucentMenuPrimaryRow(
                        icon = VoxelIcons.Home,
                        label = "账本主页",
                        selected = selectedRoute == LedgerScreenRoute.Ledger,
                        onClick = {
                            onSelectRoute(LedgerScreenRoute.Ledger)
                            onDismiss()
                        },
                    )
                    TranslucentMenuPrimaryRow(
                        icon = VoxelIcons.Review,
                        label = "支出回顾",
                        selected = selectedRoute == LedgerScreenRoute.Review,
                        onClick = {
                            onSelectRoute(LedgerScreenRoute.Review)
                            onDismiss()
                        },
                    )
                    TranslucentMenuPrimaryRow(
                        icon = VoxelIcons.Grid,
                        label = if (appliedCategories.isEmpty()) "分类筛选" else "分类筛选 · ${appliedCategories.size}",
                        selected = appliedCategories.isNotEmpty(),
                        onClick = {
                            onDismiss()
                            onOpenFilter()
                        },
                    )

                    Spacer(Modifier.height(20.dp))

                    MenuSectionHeader("置顶")
                    TranslucentMenuTextRow(
                        title = if (monthlyBudgetFen == null) "设置月度预算" else "月度预算 · ${formatYuan(monthlyBudgetFen)}",
                        leadingIcon = VoxelIcons.Wallet,
                        onClick = {
                            onDismiss()
                            onOpenBudget()
                        },
                    )
                    TranslucentMenuTextRow(
                        title = "历史账目导入（微信 / 支付宝）",
                        leadingIcon = VoxelIcons.Import,
                        onClick = {
                            onDismiss()
                            onOpenImport()
                        },
                    )
                    if (pendingCount > 0 && onOpenPending != null) {
                        TranslucentMenuTextRow(
                            title = "处理待确认账单（$pendingCount 笔）",
                            leadingIcon = VoxelIcons.BellActive,
                            accent = true,
                            onClick = {
                                onDismiss()
                                onOpenPending()
                            },
                        )
                    } else {
                        TranslucentMenuTextRow(
                            title = "管理支付通知与外观",
                            leadingIcon = VoxelIcons.Settings,
                            onClick = {
                                onSelectRoute(LedgerScreenRoute.Settings)
                                onDismiss()
                            },
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    MenuSectionHeader("账单周期")
                    LedgerPeriod.entries.forEach { option ->
                        val active = option == period
                        TranslucentMenuTextRow(
                            title = "${option.label}维度 · ${option.trendTitle}",
                            leadingIcon = VoxelIcons.Calendar,
                            accent = active,
                            trailingBadge = if (active) "当前" else null,
                            onClick = {
                                onSelectPeriod(option)
                                onSelectRoute(LedgerScreenRoute.Ledger)
                                onDismiss()
                            },
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    MenuSectionHeader("快捷分类")
                    listOf(
                        Category.Food,
                        Category.Transport,
                        Category.Shopping,
                        Category.Home,
                        Category.Bills,
                        Category.Leisure,
                        Category.Study,
                        Category.Health,
                    ).forEach { category ->
                        val active = category in appliedCategories
                        TranslucentMenuTextRow(
                            title = "${category.label}账单明细",
                            leadingIcon = category.icon,
                            accent = active,
                            trailingBadge = if (active) "已筛选" else null,
                            onClick = {
                                onQuickCategory(category)
                                onDismiss()
                            },
                        )
                    }
                }

                // Bottom floating translucent dual-pill bar (mirroring reference image)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.36f to voxel.fadeMid,
                                1f to voxel.fadeEnd,
                            ),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        VoxelPrimaryButton(
                            onClick = {
                                onDismiss()
                                onOpenManual()
                            },
                            modifier = Modifier.heightIn(min = 52.dp),
                            shape = VoxelShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                        ) {
                            Icon(
                                imageVector = VoxelIcons.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = "记一笔",
                                style = type.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        VoxelSurface(
                            shape = VoxelShapes.Pill,
                            tier = VoxelTier.Dock,
                            extrusion = 4.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                MenuDockIconButton(
                                    icon = if (appliedCategories.isEmpty()) VoxelIcons.Search else VoxelIcons.Filter,
                                    contentDescription = "分类筛选",
                                    highlighted = appliedCategories.isNotEmpty(),
                                    onClick = {
                                        onDismiss()
                                        onOpenFilter()
                                    },
                                )
                                MenuDockIconButton(
                                    icon = VoxelIcons.Settings,
                                    contentDescription = "设置",
                                    highlighted = selectedRoute == LedgerScreenRoute.Settings,
                                    onClick = {
                                        onSelectRoute(LedgerScreenRoute.Settings)
                                        onDismiss()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuSectionHeader(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
    )
}

@Composable
private fun TranslucentMenuPrimaryRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val voxel = LocalVoxelPalette.current
    val colors = MaterialTheme.colorScheme
    val rowShape = VoxelShapes.Row

    if (selected) {
        VoxelSurface(
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            shape = rowShape,
            tier = VoxelTier.Row,
            containerColor = voxel.activeChipFill,
            contentColor = voxel.activeChipContent,
            extrusion = 3.dp,
            onClick = onClick,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(25.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .clip(rowShape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(25.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                color = colors.onSurface.copy(alpha = 0.94f),
            )
        }
    }
}

@Composable
private fun TranslucentMenuTextRow(
    title: String,
    leadingIcon: ImageVector,
    accent: Boolean = false,
    trailingBadge: String? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = VoxelShapes.Control
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = if (accent) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (accent) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (accent) colors.primary else colors.onSurface.copy(alpha = 0.90f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailingBadge != null) {
            Text(
                text = trailingBadge,
                style = MaterialTheme.typography.labelSmall.emphasized,
                color = colors.primary,
            )
        }
    }
}

@Composable
private fun MenuDockIconButton(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    val btnShape = VoxelShapes.Badge
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(btnShape)
            .then(
                if (highlighted) {
                    Modifier.background(voxel.activeChipFill)
                } else {
                    Modifier
                },
            )
            .clickable(
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) voxel.activeChipContent else colors.onSurface,
            modifier = Modifier.size(21.dp),
        )
    }
}
