package com.ledgerleaf.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Hand-crafted Continuous-Squircle Voxel icon set for 随手账 (LedgerLeaf).
 * All glyphs share a 24x24 modular grid, 1.9dp rounded architectural strokes,
 * continuous-curvature corners, and delicate 18% duotone voxel face fills
 * that inherit Compose's Icon tint seamlessly in Light/Dark & all 5 palettes.
 */
internal object VoxelIcons {
    private val ink = SolidColor(Color.Black)

    private fun voxelIcon(
        name: String,
        autoMirror: Boolean = false,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = "Voxel.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        width: Float = 1.95f,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = null,
            stroke = ink,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    private fun ImageVector.Builder.tintFace(
        alpha: Float = 0.20f,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = ink,
            fillAlpha = alpha,
            stroke = null,
            pathFillType = PathFillType.NonZero,
            pathBuilder = block,
        )
    }

    private fun ImageVector.Builder.solidDot(
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = ink,
            stroke = null,
            pathBuilder = block,
        )
    }

    /** Appends a continuous-curvature squircle rectangle path from (l, t) to (r, b). */
    private fun PathBuilder.squircleRect(l: Float, t: Float, r: Float, b: Float, radius: Float) {
        val w = r - l
        val h = b - t
        val p = (radius * 1.24f).coerceAtMost(minOf(w, h) / 2f)
        val c = p * 0.22f
        moveTo(l + p, t)
        lineTo(r - p, t)
        curveTo(r - c, t, r, t + c, r, t + p)
        lineTo(r, b - p)
        curveTo(r, b - c, r - c, b, r - p, b)
        lineTo(l + p, b)
        curveTo(l + c, b, l, b - c, l, b - p)
        lineTo(l, t + p)
        curveTo(l, t + c, l + c, t, l + p, t)
        close()
    }

    // -------------------------------------------------------------------------
    // Core Navigation & Chrome Icons
    // -------------------------------------------------------------------------

    val Menu: ImageVector by lazy {
        voxelIcon("Menu") {
            tintFace(0.24f) { squircleRect(3.5f, 5.2f, 20.5f, 8.2f, 1.4f) }
            strokePath {
                moveTo(4f, 6.7f); lineTo(20f, 6.7f)
                moveTo(4f, 12f); lineTo(16.2f, 12f)
                moveTo(4f, 17.3f); lineTo(12.2f, 17.3f)
            }
            solidDot { squircleRect(16.6f, 15.8f, 20.2f, 18.8f, 1.2f) }
        }
    }

    val Close: ImageVector by lazy {
        voxelIcon("Close") {
            tintFace(0.16f) { squircleRect(4f, 4f, 20f, 20f, 5.5f) }
            strokePath(2.1f) {
                moveTo(7.5f, 7.5f); lineTo(16.5f, 16.5f)
                moveTo(16.5f, 7.5f); lineTo(7.5f, 16.5f)
            }
        }
    }

    val Back: ImageVector by lazy {
        voxelIcon("Back", autoMirror = true) {
            strokePath(2.05f) {
                moveTo(19f, 12f); lineTo(6f, 12f)
                moveTo(11.5f, 6.5f); lineTo(5.8f, 12f); lineTo(11.5f, 17.5f)
            }
        }
    }

    val Home: ImageVector by lazy {
        voxelIcon("Home") {
            tintFace {
                moveTo(4.5f, 10.6f)
                lineTo(12f, 4.4f)
                lineTo(19.5f, 10.6f)
                lineTo(19.5f, 19.2f)
                curveTo(19.5f, 20.1f, 18.8f, 20.6f, 17.8f, 20.6f)
                lineTo(6.2f, 20.6f)
                curveTo(5.2f, 20.6f, 4.5f, 20.1f, 4.5f, 19.2f)
                close()
            }
            strokePath {
                moveTo(3.6f, 10.8f)
                lineTo(11.2f, 4.3f)
                curveTo(11.7f, 3.9f, 12.3f, 3.9f, 12.8f, 4.3f)
                lineTo(20.4f, 10.8f)
                moveTo(5.4f, 9.6f)
                lineTo(5.4f, 18.6f)
                curveTo(5.4f, 19.7f, 6.2f, 20.4f, 7.3f, 20.4f)
                lineTo(16.7f, 20.4f)
                curveTo(17.8f, 20.4f, 18.6f, 19.7f, 18.6f, 18.6f)
                lineTo(18.6f, 9.6f)
            }
            strokePath(1.8f) {
                squircleRect(9.8f, 13.6f, 14.2f, 20.4f, 1.5f)
            }
        }
    }

    val Ledger: ImageVector by lazy {
        voxelIcon("Ledger") {
            tintFace { squircleRect(5.2f, 3.6f, 19.2f, 20.4f, 3.8f) }
            strokePath {
                squircleRect(5.2f, 3.6f, 19.2f, 20.4f, 3.8f)
                moveTo(8.8f, 3.8f); lineTo(8.8f, 20.2f)
                moveTo(11.8f, 9.2f); lineTo(16.2f, 9.2f)
                moveTo(11.8f, 13.2f); lineTo(15.2f, 13.2f)
                moveTo(3.6f, 8.2f); lineTo(5.2f, 8.2f)
                moveTo(3.6f, 12f); lineTo(5.2f, 12f)
                moveTo(3.6f, 15.8f); lineTo(5.2f, 15.8f)
            }
        }
    }

    val Review: ImageVector by lazy {
        voxelIcon("Review") {
            tintFace(0.26f) {
                squircleRect(4f, 12.6f, 8.4f, 20f, 1.6f)
                squircleRect(9.8f, 5.2f, 14.2f, 20f, 1.6f)
                squircleRect(15.6f, 9.4f, 20f, 20f, 1.6f)
            }
            strokePath {
                squircleRect(4f, 12.6f, 8.4f, 20f, 1.6f)
                squircleRect(9.8f, 5.2f, 14.2f, 20f, 1.6f)
                squircleRect(15.6f, 9.4f, 20f, 20f, 1.6f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        voxelIcon("Settings") {
            tintFace { squircleRect(5.2f, 5.2f, 18.8f, 18.8f, 5.2f) }
            strokePath {
                squircleRect(5.4f, 5.4f, 18.6f, 18.6f, 5.2f)
                squircleRect(9.4f, 9.4f, 14.6f, 14.6f, 2.2f)
                moveTo(12f, 2.8f); lineTo(12f, 5.2f)
                moveTo(12f, 18.8f); lineTo(12f, 21.2f)
                moveTo(2.8f, 12f); lineTo(5.2f, 12f)
                moveTo(18.8f, 12f); lineTo(21.2f, 12f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        voxelIcon("Edit") {
            tintFace(0.24f) {
                moveTo(14.8f, 4.6f)
                lineTo(19.4f, 9.2f)
                lineTo(10.2f, 18.4f)
                lineTo(5.2f, 19.2f)
                lineTo(6f, 14.2f)
                close()
            }
            strokePath {
                moveTo(14.6f, 4.6f)
                curveTo(15.3f, 3.9f, 16.4f, 3.9f, 17.1f, 4.6f)
                lineTo(19.4f, 6.9f)
                curveTo(20.1f, 7.6f, 20.1f, 8.7f, 19.4f, 9.4f)
                lineTo(10.2f, 18.6f)
                lineTo(4.8f, 19.5f)
                lineTo(5.7f, 14.1f)
                close()
                moveTo(12.6f, 6.8f); lineTo(17.2f, 11.4f)
                moveTo(13.8f, 19.8f); lineTo(20f, 19.8f)
            }
        }
    }

    val Filter: ImageVector by lazy {
        voxelIcon("Filter") {
            tintFace(0.22f) {
                squircleRect(3.6f, 5.2f, 20.4f, 8.2f, 1.4f)
                squircleRect(6.6f, 10.6f, 17.4f, 13.6f, 1.4f)
                squircleRect(9.8f, 16f, 14.2f, 19f, 1.4f)
            }
            strokePath {
                squircleRect(3.6f, 5.2f, 20.4f, 8.2f, 1.4f)
                squircleRect(6.6f, 10.6f, 17.4f, 13.6f, 1.4f)
                squircleRect(9.8f, 16f, 14.2f, 19f, 1.4f)
            }
        }
    }

    val Search: ImageVector by lazy {
        voxelIcon("Search") {
            tintFace { squircleRect(4f, 4f, 16.8f, 16.8f, 5.8f) }
            strokePath(2.05f) {
                squircleRect(4f, 4f, 16.8f, 16.8f, 5.8f)
                moveTo(15.6f, 15.6f); lineTo(20.2f, 20.2f)
            }
        }
    }

    val Grid: ImageVector by lazy {
        voxelIcon("Grid") {
            tintFace(0.28f) { squircleRect(13.4f, 4f, 20f, 10.6f, 2.2f) }
            strokePath {
                squircleRect(4f, 4f, 10.6f, 10.6f, 2.2f)
                squircleRect(13.4f, 4f, 20f, 10.6f, 2.2f)
                squircleRect(4f, 13.4f, 10.6f, 20f, 2.2f)
                squircleRect(13.4f, 13.4f, 20f, 20f, 2.2f)
            }
        }
    }

    val Wallet: ImageVector by lazy {
        voxelIcon("Wallet") {
            tintFace { squircleRect(3.6f, 6f, 19.6f, 19.2f, 4f) }
            strokePath {
                squircleRect(3.6f, 6f, 19.6f, 19.2f, 4f)
                moveTo(6.5f, 6f); lineTo(15.5f, 3.8f); lineTo(17.5f, 6f)
                squircleRect(13.8f, 10.4f, 20.6f, 14.8f, 1.8f)
            }
            solidDot { squircleRect(15.8f, 11.7f, 17.6f, 13.5f, 0.8f) }
        }
    }

    val Calendar: ImageVector by lazy {
        voxelIcon("Calendar") {
            tintFace { squircleRect(3.8f, 5.6f, 20.2f, 10f, 2.6f) }
            strokePath {
                squircleRect(3.8f, 5.6f, 20.2f, 20f, 3.8f)
                moveTo(3.8f, 10.2f); lineTo(20.2f, 10.2f)
                moveTo(8.2f, 3.4f); lineTo(8.2f, 7f)
                moveTo(15.8f, 3.4f); lineTo(15.8f, 7f)
            }
            solidDot { squircleRect(13.8f, 13.4f, 17.2f, 16.8f, 1.1f) }
        }
    }

    val Bell: ImageVector by lazy {
        voxelIcon("Bell") {
            tintFace {
                moveTo(6.4f, 10.6f)
                curveTo(6.4f, 6.8f, 8.6f, 4.6f, 12f, 4.6f)
                curveTo(15.4f, 4.6f, 17.6f, 6.8f, 17.6f, 10.6f)
                lineTo(18.6f, 16.8f)
                lineTo(5.4f, 16.8f)
                close()
            }
            strokePath {
                moveTo(6.4f, 10.6f)
                curveTo(6.4f, 6.8f, 8.6f, 4.6f, 12f, 4.6f)
                curveTo(15.4f, 4.6f, 17.6f, 6.8f, 17.6f, 10.6f)
                lineTo(18.8f, 16.8f)
                lineTo(5.2f, 16.8f)
                close()
                moveTo(12f, 3f); lineTo(12f, 4.6f)
                moveTo(9.8f, 19.8f); curveTo(10.6f, 20.8f, 13.4f, 20.8f, 14.2f, 19.8f)
            }
        }
    }

    val BellActive: ImageVector by lazy {
        voxelIcon("BellActive") {
            tintFace(0.24f) {
                moveTo(6.8f, 10.8f)
                curveTo(6.8f, 7.2f, 8.8f, 5.2f, 12f, 5.2f)
                curveTo(15.2f, 5.2f, 17.2f, 7.2f, 17.2f, 10.8f)
                lineTo(18.2f, 16.8f)
                lineTo(5.8f, 16.8f)
                close()
            }
            strokePath {
                moveTo(6.8f, 10.8f)
                curveTo(6.8f, 7.2f, 8.8f, 5.2f, 12f, 5.2f)
                curveTo(15.2f, 5.2f, 17.2f, 7.2f, 17.2f, 10.8f)
                lineTo(18.4f, 16.8f)
                lineTo(5.6f, 16.8f)
                close()
                moveTo(12f, 3.2f); lineTo(12f, 5.2f)
                moveTo(9.8f, 19.8f); curveTo(10.6f, 20.8f, 13.4f, 20.8f, 14.2f, 19.8f)
                moveTo(4.2f, 7.4f); curveTo(3.2f, 8.6f, 3f, 10.2f, 3.4f, 11.6f)
                moveTo(19.8f, 7.4f); curveTo(20.8f, 8.6f, 21f, 10.2f, 20.6f, 11.6f)
            }
        }
    }

    val Check: ImageVector by lazy {
        voxelIcon("Check") {
            strokePath(2.2f) {
                moveTo(5.2f, 12.6f)
                lineTo(9.8f, 17.2f)
                lineTo(19f, 7.4f)
            }
        }
    }

    val Assist: ImageVector by lazy {
        voxelIcon("Assist") {
            tintFace { squircleRect(9.8f, 3.4f, 14.2f, 7.8f, 1.8f) }
            strokePath {
                squircleRect(9.8f, 3.4f, 14.2f, 7.8f, 1.8f)
                moveTo(4.6f, 10.2f); lineTo(19.4f, 10.2f)
                moveTo(12f, 10.2f); lineTo(12f, 15.2f)
                moveTo(8.4f, 20.4f); lineTo(12f, 15.2f); lineTo(15.6f, 20.4f)
            }
        }
    }

    val Import: ImageVector by lazy {
        voxelIcon("Import") {
            tintFace(0.22f) { squircleRect(4f, 12.6f, 20f, 20f, 3.2f) }
            strokePath {
                moveTo(12f, 3.6f); lineTo(12f, 14.2f)
                moveTo(8.4f, 10.6f); lineTo(12f, 14.4f); lineTo(15.6f, 10.6f)
                moveTo(4.2f, 14.2f)
                lineTo(4.2f, 17.6f)
                curveTo(4.2f, 19.2f, 5.2f, 20f, 6.8f, 20f)
                lineTo(17.2f, 20f)
                curveTo(18.8f, 20f, 19.8f, 19.2f, 19.8f, 17.6f)
                lineTo(19.8f, 14.2f)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 10 Bespoke Category Voxel Icons
    // -------------------------------------------------------------------------

    val CatFood: ImageVector by lazy {
        voxelIcon("CatFood") {
            tintFace(0.24f) {
                moveTo(4.2f, 11.2f)
                lineTo(19.8f, 11.2f)
                lineTo(19.2f, 15.4f)
                curveTo(18.6f, 18.4f, 16f, 20f, 12f, 20f)
                curveTo(8f, 20f, 5.4f, 18.4f, 4.8f, 15.4f)
                close()
            }
            strokePath {
                moveTo(4.2f, 11.2f)
                lineTo(19.8f, 11.2f)
                lineTo(19.2f, 15.4f)
                curveTo(18.6f, 18.4f, 16f, 20f, 12f, 20f)
                curveTo(8f, 20f, 5.4f, 18.4f, 4.8f, 15.4f)
                close()
                moveTo(8.4f, 8.2f); lineTo(8.4f, 5.2f)
                moveTo(12f, 8.2f); lineTo(12f, 4.2f)
                moveTo(15.6f, 8.2f); lineTo(15.6f, 5.8f)
            }
        }
    }

    val CatShopping: ImageVector by lazy {
        voxelIcon("CatShopping") {
            tintFace(0.22f) { squircleRect(4.6f, 8.2f, 19.4f, 20.2f, 3.8f) }
            strokePath {
                squircleRect(4.6f, 8.2f, 19.4f, 20.2f, 3.8f)
                moveTo(8.8f, 8.2f)
                curveTo(8.8f, 5.2f, 10f, 4f, 12f, 4f)
                curveTo(14f, 4f, 15.2f, 5.2f, 15.2f, 8.2f)
                moveTo(9.4f, 12.8f); lineTo(14.6f, 12.8f)
            }
        }
    }

    val CatTransport: ImageVector by lazy {
        voxelIcon("CatTransport") {
            tintFace(0.24f) { squircleRect(5.6f, 4f, 18.4f, 11.8f, 3f) }
            strokePath {
                squircleRect(5.6f, 4f, 18.4f, 17.8f, 4f)
                moveTo(5.6f, 11.8f); lineTo(18.4f, 11.8f)
                moveTo(8.4f, 20.6f); lineTo(10.2f, 17.8f)
                moveTo(15.6f, 20.6f); lineTo(13.8f, 17.8f)
            }
            solidDot {
                squircleRect(8f, 13.8f, 10f, 15.8f, 0.8f)
                squircleRect(14f, 13.8f, 16f, 15.8f, 0.8f)
            }
        }
    }

    val CatHome: ImageVector by lazy {
        voxelIcon("CatHome") {
            tintFace(0.22f) { squircleRect(5.4f, 9.6f, 18.6f, 20.2f, 3.2f) }
            strokePath {
                moveTo(3.8f, 11f); lineTo(12f, 4.2f); lineTo(20.2f, 11f)
                moveTo(5.8f, 9.8f); lineTo(5.8f, 18.6f)
                curveTo(5.8f, 19.6f, 6.6f, 20.2f, 7.6f, 20.2f)
                lineTo(16.4f, 20.2f)
                curveTo(17.4f, 20.2f, 18.2f, 19.6f, 18.2f, 18.6f)
                lineTo(18.2f, 9.8f)
                squircleRect(9.8f, 12.2f, 14.2f, 16.4f, 1.3f)
            }
        }
    }

    val CatLeisure: ImageVector by lazy {
        voxelIcon("CatLeisure") {
            tintFace(0.22f) { squircleRect(3.4f, 6.8f, 20.6f, 17.6f, 4.4f) }
            strokePath {
                squircleRect(3.4f, 6.8f, 20.6f, 17.6f, 4.4f)
                moveTo(7.4f, 12.2f); lineTo(11f, 12.2f)
                moveTo(9.2f, 10.4f); lineTo(9.2f, 14f)
            }
            solidDot {
                squircleRect(14.4f, 10f, 16.4f, 12f, 0.8f)
                squircleRect(16.4f, 12.4f, 18.4f, 14.4f, 0.8f)
            }
        }
    }

    val CatHealth: ImageVector by lazy {
        voxelIcon("CatHealth") {
            tintFace(0.22f) { squircleRect(4f, 6.6f, 20f, 19.6f, 3.8f) }
            strokePath {
                squircleRect(4f, 6.6f, 20f, 19.6f, 3.8f)
                moveTo(9.2f, 6.6f); lineTo(9.2f, 4.4f); lineTo(14.8f, 4.4f); lineTo(14.8f, 6.6f)
                moveTo(12f, 10.2f); lineTo(12f, 16f)
                moveTo(9.1f, 13.1f); lineTo(14.9f, 13.1f)
            }
        }
    }

    val CatStudy: ImageVector by lazy {
        voxelIcon("CatStudy") {
            tintFace(0.20f) {
                squircleRect(3.8f, 5.2f, 12f, 18.8f, 2.2f)
                squircleRect(12f, 5.2f, 20.2f, 18.8f, 2.2f)
            }
            strokePath {
                moveTo(12f, 6.4f)
                curveTo(10.2f, 5f, 6.8f, 4.8f, 4f, 5.6f)
                lineTo(4f, 18.4f)
                curveTo(6.8f, 17.6f, 10.2f, 17.8f, 12f, 19.2f)
                curveTo(13.8f, 17.8f, 17.2f, 17.6f, 20f, 18.4f)
                lineTo(20f, 5.6f)
                curveTo(17.2f, 4.8f, 13.8f, 5f, 12f, 6.4f)
                close()
                moveTo(12f, 6.4f); lineTo(12f, 19.2f)
            }
        }
    }

    val CatBills: ImageVector by lazy {
        voxelIcon("CatBills") {
            tintFace(0.22f) { squircleRect(5.2f, 3.6f, 18.8f, 19.4f, 3.2f) }
            strokePath {
                moveTo(5.4f, 5.6f)
                curveTo(5.4f, 4.4f, 6.2f, 3.8f, 7.4f, 3.8f)
                lineTo(16.6f, 3.8f)
                curveTo(17.8f, 3.8f, 18.6f, 4.4f, 18.6f, 5.6f)
                lineTo(18.6f, 20.2f)
                lineTo(15.8f, 18.4f)
                lineTo(13.4f, 20.2f)
                lineTo(10.6f, 18.4f)
                lineTo(8.2f, 20.2f)
                lineTo(5.4f, 18.4f)
                close()
                moveTo(8.8f, 8.8f); lineTo(15.2f, 8.8f)
                moveTo(8.8f, 12.8f); lineTo(13.4f, 12.8f)
            }
        }
    }

    val CatSalary: ImageVector by lazy {
        voxelIcon("CatSalary") {
            tintFace(0.24f) { squircleRect(3.6f, 6f, 20.4f, 18f, 3.8f) }
            strokePath {
                squircleRect(3.6f, 6f, 20.4f, 18f, 3.8f)
                moveTo(9.8f, 9.2f); lineTo(12f, 11.8f); lineTo(14.2f, 9.2f)
                moveTo(9.4f, 12.4f); lineTo(14.6f, 12.4f)
                moveTo(12f, 11.8f); lineTo(12f, 15.6f)
            }
        }
    }

    val CatOther: ImageVector by lazy {
        voxelIcon("CatOther") {
            // Crisp isometric 3D voxel cube emblem
            tintFace(0.26f) {
                moveTo(12f, 3.4f)
                lineTo(19.6f, 7.6f)
                lineTo(12f, 11.8f)
                lineTo(4.4f, 7.6f)
                close()
            }
            strokePath {
                moveTo(12f, 3.4f)
                lineTo(19.6f, 7.6f)
                lineTo(19.6f, 16.4f)
                lineTo(12f, 20.6f)
                lineTo(4.4f, 16.4f)
                lineTo(4.4f, 7.6f)
                close()
                moveTo(4.4f, 7.6f); lineTo(12f, 11.8f); lineTo(19.6f, 7.6f)
                moveTo(12f, 11.8f); lineTo(12f, 20.6f)
            }
        }
    }
}
