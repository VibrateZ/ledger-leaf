package com.ledgerleaf.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.ledgerleaf.app.model.Category

internal val Category.icon: ImageVector
    get() = when (this) {
        Category.Food -> VoxelIcons.CatFood
        Category.Shopping -> VoxelIcons.CatShopping
        Category.Transport -> VoxelIcons.CatTransport
        Category.Home -> VoxelIcons.CatHome
        Category.Leisure -> VoxelIcons.CatLeisure
        Category.Health -> VoxelIcons.CatHealth
        Category.Study -> VoxelIcons.CatStudy
        Category.Bills -> VoxelIcons.CatBills
        Category.Salary -> VoxelIcons.CatSalary
        Category.Other -> VoxelIcons.CatOther
    }

@Composable
internal fun Category.glassTint(): Color {
    val colors = MaterialTheme.colorScheme
    return when (this) {
        Category.Food, Category.Salary -> colors.primary
        Category.Shopping, Category.Leisure, Category.Study -> colors.tertiary
        Category.Transport, Category.Home, Category.Bills, Category.Other -> colors.secondary
        Category.Health -> colors.error
    }
}
