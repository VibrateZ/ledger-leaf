package com.ledgerleaf.app.ui.theme

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * True continuous-curvature superellipse (Squircle) shape.
 * Eliminates the harsh straight-to-arc curvature jump of circular corners,
 * pairing cleanly with thick architectural voxel outlines and 3D extruded bases.
 */
@Immutable
data class SquircleShape(
    val cornerRadius: Dp,
    val smoothing: Float = 0.72f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return Outline.Generic(Path())

        val rPx = with(density) { cornerRadius.toPx() }.coerceAtLeast(0f)
        val halfMin = minOf(w, h) / 2f
        val s = smoothing.coerceIn(0f, 1f)
        // Extended continuous shoulder + tight superellipse control offset
        val p = (rPx * (1f + 0.34f * s)).coerceAtMost(halfMin)
        val c = p * (0.44f - 0.27f * s)

        val path = Path().apply {
            moveTo(p, 0f)
            // Top edge -> Top-right continuous corner
            lineTo(w - p, 0f)
            cubicTo(w - c, 0f, w, c, w, p)
            // Right edge -> Bottom-right continuous corner
            lineTo(w, h - p)
            cubicTo(w, h - c, w - c, h, w - p, h)
            // Bottom edge -> Bottom-left continuous corner
            lineTo(p, h)
            cubicTo(c, h, 0f, h - c, 0f, h - p)
            // Left edge -> Top-left continuous corner
            lineTo(0f, p)
            cubicTo(0f, c, c, 0f, p, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}

object VoxelShapes {
    val Hero = SquircleShape(26.dp, 0.76f)
    val Card = SquircleShape(22.dp, 0.74f)
    val Row = SquircleShape(19.dp, 0.72f)
    val Control = SquircleShape(15.dp, 0.70f)
    val Pill = SquircleShape(24.dp, 0.78f)
    val Badge = SquircleShape(12.dp, 0.72f)
    val Brick = SquircleShape(6.dp, 0.68f)
}

@Immutable
data class VoxelPalette(
    val isDark: Boolean,
    val studioBg: Color,
    val gridLine: Color,
    val cardSurface: Color,
    val cardAltSurface: Color,
    val heroSurface: Color,
    val outline: Color,
    val extrusionShadow: Color,
    val dockSurface: Color,
    val activeChipFill: Color,
    val activeChipContent: Color,
    val primaryFill: Color,
    val primaryExtrusion: Color,
    val primaryContent: Color,
    val positiveAccent: Color,
    val positiveSoft: Color,
    val warmAccent: Color,
    val warmSoft: Color,
    val menuScrimTop: Color,
    val menuScrimBottom: Color,
    val menuDot: Color,
    val fadeMid: Color,
    val fadeEnd: Color,
)

val LocalVoxelPalette = staticCompositionLocalOf<VoxelPalette> {
    error("LocalVoxelPalette must be provided inside LedgerTheme")
}

@Composable
internal fun rememberVoxelPalette(dark: Boolean): VoxelPalette {
    val colors = MaterialTheme.colorScheme
    return remember(colors, dark) {
        if (dark) {
            // Pure Material 3 palette-native dark matte surfaces (zero foreign gray-blue pollution, zero oily sheen)
            val bg = colors.surfaceContainerLowest
            val recessed = colors.surfaceContainerLow
            val card = colors.surfaceContainer
            val hero = colors.surfaceContainerHigh
            val deepShadow = lerp(colors.surfaceContainerLowest, Color.Black, 0.72f)
            VoxelPalette(
                isDark = true,
                studioBg = bg,
                gridLine = colors.onSurface.copy(alpha = 0.045f),
                cardSurface = card,
                cardAltSurface = recessed,
                heroSurface = hero,
                outline = colors.outlineVariant,
                extrusionShadow = deepShadow,
                dockSurface = hero.copy(alpha = 0.90f),
                activeChipFill = colors.primaryContainer,
                activeChipContent = colors.onPrimaryContainer,
                primaryFill = colors.primary,
                primaryExtrusion = lerp(colors.primaryContainer, Color.Black, 0.42f),
                primaryContent = colors.onPrimary,
                positiveAccent = Color(0xFF34D399),
                positiveSoft = Color(0xFF34D399).copy(alpha = 0.14f),
                warmAccent = Color(0xFFFB923C),
                warmSoft = Color(0xFFFB923C).copy(alpha = 0.14f),
                menuScrimTop = bg.copy(alpha = 0.86f),
                menuScrimBottom = lerp(bg, Color.Black, 0.30f).copy(alpha = 0.95f),
                menuDot = colors.onSurface.copy(alpha = 0.06f),
                fadeMid = bg.copy(alpha = 0.78f),
                fadeEnd = bg.copy(alpha = 0.97f),
            )
        } else {
            val bg = lerp(colors.surface, Color(0xFFF3EFE7), 0.55f)
            val card = lerp(colors.surfaceContainerLowest, Color(0xFFFFFDF8), 0.65f)
            val cardAlt = lerp(colors.surfaceContainerLow, Color(0xFFF8F4EC), 0.55f)
            val inkLine = lerp(colors.onSurface, Color(0xFF1F2633), 0.65f)
            VoxelPalette(
                isDark = false,
                studioBg = bg,
                gridLine = inkLine.copy(alpha = 0.06f),
                cardSurface = card,
                cardAltSurface = cardAlt,
                heroSurface = card,
                outline = inkLine,
                extrusionShadow = inkLine,
                dockSurface = card.copy(alpha = 0.88f),
                activeChipFill = colors.primaryContainer,
                activeChipContent = colors.onPrimaryContainer,
                primaryFill = colors.primary,
                primaryExtrusion = lerp(colors.primary, Color(0xFF0F172A), 0.50f),
                primaryContent = colors.onPrimary,
                positiveAccent = Color(0xFF059669),
                positiveSoft = Color(0xFFD1FAE5),
                warmAccent = Color(0xFFEA580C),
                warmSoft = Color(0xFFFFEDD5),
                menuScrimTop = bg.copy(alpha = 0.86f),
                menuScrimBottom = lerp(bg, colors.surfaceContainer, 0.40f).copy(alpha = 0.95f),
                menuDot = inkLine.copy(alpha = 0.07f),
                fadeMid = bg.copy(alpha = 0.78f),
                fadeEnd = bg.copy(alpha = 0.97f),
            )
        }
    }
}

/**
 * Architectural studio orthographic grid backdrop for Voxel Aesthetic.
 */
@Composable
fun VoxelStudioBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val voxel = LocalVoxelPalette.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(voxel.studioBg)
            .drawBehind {
                val step = 18.dp.toPx()
                var x = step
                while (x < size.width) {
                    drawLine(
                        color = voxel.gridLine,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                    x += step
                }
                var y = step
                while (y < size.height) {
                    drawLine(
                        color = voxel.gridLine,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                    y += step
                }
            },
    ) {
        CompositionLocalProvider(LocalContentColor provides onSurface) {
            content()
        }
    }
}

enum class VoxelTier {
    Hero,
    Card,
    Row,
    Subtle,
    Dock,
}

/**
 * Core 3D extruded Continuous-Squircle Voxel surface.
 * Renders an exact matching Squircle extruded base beneath the slab,
 * crisp architectural outline, top specular face bevel, and mechanical press depression.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoxelSurface(
    modifier: Modifier = Modifier,
    shape: Shape = VoxelShapes.Card,
    tier: VoxelTier = VoxelTier.Card,
    containerColor: Color? = null,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    extrusion: Dp = when (tier) {
        VoxelTier.Hero -> 5.dp
        VoxelTier.Dock -> 4.dp
        VoxelTier.Card -> 4.dp
        VoxelTier.Row -> 3.dp
        VoxelTier.Subtle -> 2.dp
    },
    strokeWidth: Dp = when (tier) {
        VoxelTier.Subtle -> 1.5.dp
        else -> 1.8.dp
    },
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val voxel = LocalVoxelPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val interactive = onClick != null || onLongClick != null
    val pressOffset by animateDpAsState(
        targetValue = if (interactive && pressed) extrusion * 0.72f else 0.dp,
        animationSpec = LedgerMotion.fastSpatialSpec(),
        label = "voxel-press-offset",
    )

    val fill = containerColor ?: when (tier) {
        VoxelTier.Hero -> voxel.heroSurface
        VoxelTier.Card -> voxel.cardSurface
        VoxelTier.Row -> voxel.cardSurface
        VoxelTier.Subtle -> voxel.cardAltSurface
        VoxelTier.Dock -> voxel.dockSurface
    }

    val clickableMod = when {
        onLongClick != null -> Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = ripple(color = MaterialTheme.colorScheme.primary),
            onClick = { onClick?.invoke() },
            onLongClick = onLongClick,
        )
        onClick != null -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(color = MaterialTheme.colorScheme.primary),
            role = Role.Button,
            onClick = onClick,
        )
        else -> Modifier
    }

    Box(
        modifier = modifier
            .padding(bottom = extrusion)
            .drawBehind {
                val baseOutline = shape.createOutline(size, layoutDirection, this)
                val extPx = extrusion.toPx()
                if (extPx > 0f) {
                    translate(top = extPx) {
                        drawOutline(outline = baseOutline, color = voxel.extrusionShadow)
                    }
                }
            }
            .graphicsLayer {
                translationY = pressOffset.toPx()
            }
            .clip(shape)
            .background(fill)
            .drawWithContent {
                drawContent()
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(
                    outline = outline,
                    color = voxel.outline,
                    style = Stroke(width = strokeWidth.toPx()),
                )
            }
            .then(clickableMod),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/**
 * Tactile 3D extruded Continuous-Squircle primary CTA button (mechanical voxel press).
 */
@Composable
fun VoxelPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = VoxelShapes.Pill,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val voxel = LocalVoxelPalette.current
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val extrusion = if (enabled) 4.dp else 1.dp
    val pressOffset by animateDpAsState(
        targetValue = if (enabled && pressed) 3.dp else 0.dp,
        animationSpec = LedgerMotion.fastSpatialSpec(),
        label = "voxel-primary-press",
    )

    val fill = if (enabled) voxel.primaryFill else colors.onSurface.copy(alpha = 0.14f)
    val baseShadow = if (enabled) voxel.primaryExtrusion else colors.onSurface.copy(alpha = 0.22f)
    val stroke = if (enabled) voxel.outline else colors.outlineVariant
    val labelColor = if (enabled) voxel.primaryContent else colors.onSurface.copy(alpha = 0.38f)

    Box(
        modifier = modifier
            .padding(bottom = extrusion)
            .heightIn(min = 48.dp)
            .drawBehind {
                val baseOutline = shape.createOutline(size, layoutDirection, this)
                translate(top = extrusion.toPx()) {
                    drawOutline(outline = baseOutline, color = baseShadow)
                }
            }
            .graphicsLayer {
                translationY = pressOffset.toPx()
            }
            .clip(shape)
            .background(fill)
            .drawWithContent {
                drawContent()
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(
                    outline = outline,
                    color = stroke,
                    style = Stroke(width = 1.8.dp.toPx()),
                )
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides labelColor) {
            Row(
                modifier = Modifier.padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/**
 * Tactile 3D extruded Continuous-Squircle secondary / filter button.
 */
@Composable
fun VoxelPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    shape: Shape = VoxelShapes.Control,
    contentPadding: PaddingValues = PaddingValues(horizontal = 13.dp, vertical = 9.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val voxel = LocalVoxelPalette.current
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val extrusion = if (enabled) 3.dp else 1.dp
    val pressOffset by animateDpAsState(
        targetValue = if (enabled && pressed) 2.5.dp else 0.dp,
        animationSpec = LedgerMotion.fastSpatialSpec(),
        label = "voxel-pill-press",
    )

    val fill = when {
        !enabled -> colors.onSurface.copy(alpha = 0.06f)
        selected -> voxel.activeChipFill
        else -> voxel.cardSurface
    }
    val labelColor = when {
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        selected -> voxel.activeChipContent
        else -> colors.onSurface
    }

    Box(
        modifier = modifier
            .padding(bottom = extrusion)
            .heightIn(min = 38.dp)
            .drawBehind {
                val baseOutline = shape.createOutline(size, layoutDirection, this)
                translate(top = extrusion.toPx()) {
                    drawOutline(
                        outline = baseOutline,
                        color = if (enabled) voxel.extrusionShadow else colors.outlineVariant.copy(alpha = 0.4f),
                    )
                }
            }
            .graphicsLayer {
                translationY = pressOffset.toPx()
            }
            .clip(shape)
            .background(fill)
            .drawWithContent {
                drawContent()
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(
                    outline = outline,
                    color = if (enabled) voxel.outline else colors.outlineVariant,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides labelColor) {
            Row(
                modifier = Modifier.padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/**
 * Tactile 3D extruded Continuous-Squircle square icon button (e.g. Menu, Back, Close).
 */
@Composable
fun VoxelIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    shape: Shape = VoxelShapes.Control,
    content: @Composable BoxScope.() -> Unit,
) {
    val voxel = LocalVoxelPalette.current
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressOffset by animateDpAsState(
        targetValue = if (pressed) 2.5.dp else 0.dp,
        animationSpec = LedgerMotion.fastSpatialSpec(),
        label = "voxel-icon-press",
    )

    Box(
        modifier = modifier
            .padding(bottom = 3.dp)
            .size(size)
            .drawBehind {
                val baseOutline = shape.createOutline(this.size, layoutDirection, this)
                translate(top = 3.dp.toPx()) {
                    drawOutline(outline = baseOutline, color = voxel.extrusionShadow)
                }
            }
            .graphicsLayer {
                translationY = pressOffset.toPx()
            }
            .clip(shape)
            .background(voxel.dockSurface)
            .drawWithContent {
                drawContent()
                val outline = shape.createOutline(this.size, layoutDirection, this)
                drawOutline(
                    outline = outline,
                    color = voxel.outline,
                    style = Stroke(width = 1.7.dp.toPx()),
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            content()
        }
    }
}

/**
 * Continuous-Squircle Voxel icon badge container for category & status emblems.
 */
@Composable
fun VoxelBadge(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = tint,
    content: @Composable BoxScope.() -> Unit,
) {
    val voxel = LocalVoxelPalette.current
    val shape = VoxelShapes.Badge
    Box(
        modifier = modifier
            .padding(bottom = 2.dp)
            .size(size)
            .drawBehind {
                val baseOutline = shape.createOutline(this.size, layoutDirection, this)
                translate(top = 2.dp.toPx()) {
                    drawOutline(outline = baseOutline, color = voxel.extrusionShadow)
                }
            }
            .clip(shape)
            .background(tint.copy(alpha = if (voxel.isDark) 0.16f else 0.14f))
            .drawWithContent {
                drawContent()
                val outline = shape.createOutline(this.size, layoutDirection, this)
                drawOutline(
                    outline = outline,
                    color = voxel.outline,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/**
 * Crisp 3-face isometric 3D voxel cube drawn cleanly on Canvas.
 */
@Composable
fun VoxelIsometricCube(
    baseColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
) {
    val voxel = LocalVoxelPalette.current
    val topFace = lerp(baseColor, Color.White, if (voxel.isDark) 0.18f else 0.30f)
    val leftFace = baseColor
    val rightFace = lerp(baseColor, Color.Black, 0.24f)

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val topY = h * 0.10f
        val midTopY = h * 0.30f
        val midBotY = h * 0.70f
        val botY = h * 0.90f
        val leftX = w * 0.14f
        val rightX = w * 0.86f
        val stroke = Stroke(width = 1.4.dp.toPx())

        val topPath = Path().apply {
            moveTo(cx, topY)
            lineTo(rightX, midTopY)
            lineTo(cx, cy)
            lineTo(leftX, midTopY)
            close()
        }
        val leftPath = Path().apply {
            moveTo(leftX, midTopY)
            lineTo(cx, cy)
            lineTo(cx, botY)
            lineTo(leftX, midBotY)
            close()
        }
        val rightPath = Path().apply {
            moveTo(rightX, midTopY)
            lineTo(cx, cy)
            lineTo(cx, botY)
            lineTo(rightX, midBotY)
            close()
        }

        drawPath(topPath, topFace)
        drawPath(leftPath, leftFace)
        drawPath(rightPath, rightFace)
        drawPath(topPath, voxel.outline, style = stroke)
        drawPath(leftPath, voxel.outline, style = stroke)
        drawPath(rightPath, voxel.outline, style = stroke)
    }
}

val VoxelBottomBarClearance = 108.dp
