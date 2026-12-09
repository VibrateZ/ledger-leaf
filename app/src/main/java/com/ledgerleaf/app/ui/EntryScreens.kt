package com.ledgerleaf.app.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.getSelectedDate
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.formatYuan
import com.ledgerleaf.app.ui.theme.LocalVoxelPalette
import com.ledgerleaf.app.ui.theme.SquircleShape
import com.ledgerleaf.app.ui.theme.VoxelIconButton
import com.ledgerleaf.app.ui.theme.VoxelPillButton
import com.ledgerleaf.app.ui.theme.VoxelPrimaryButton
import com.ledgerleaf.app.ui.theme.VoxelShapes
import com.ledgerleaf.app.ui.theme.VoxelSurface
import com.ledgerleaf.app.ui.theme.VoxelTier
import com.ledgerleaf.app.ui.theme.amount
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val entryFieldShape = SquircleShape(16.dp, 0.72f)

@Composable
internal fun ManualEntryScreen(
    onSave: (EntryDraft) -> Unit,
    onBack: () -> Unit,
    saving: Boolean = false,
    saveError: String? = null,
) {
    var amountInput by rememberSaveable { mutableStateOf("") }
    var merchant by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(Category.Other) }
    var kind by rememberSaveable { mutableStateOf(EntryKind.Expense) }
    var dateDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.ofEpochDay(dateDay)
    val amountFen = remember(amountInput) { parsePositiveFen(amountInput) }
    val amountInvalid = amountInput.isNotBlank() && amountFen == null
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().imePadding()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 540.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 18.dp,
                        end = 18.dp,
                        top = topInset + 76.dp,
                        bottom = bottomInset + 112.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                VoxelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = VoxelShapes.Card,
                    tier = VoxelTier.Card,
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        EntryKindSelector(kind = kind, onKindChange = { kind = it })
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it },
                            label = { Text("金额") },
                            prefix = { Text("¥", style = MaterialTheme.typography.headlineSmall.amount) },
                            textStyle = MaterialTheme.typography.headlineSmall.amount,
                            supportingText = if (amountInvalid) {
                                { Text("请输入大于零且最多两位小数的有效金额") }
                            } else {
                                null
                            },
                            isError = amountInvalid,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            shape = entryFieldShape,
                            colors = entryTextFieldColors(),
                        )
                        OutlinedTextField(
                            value = merchant,
                            onValueChange = { merchant = it },
                            label = { Text("商户") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth(),
                            shape = entryFieldShape,
                            colors = entryTextFieldColors(),
                        )
                        EntryCategoryField(category = category, onCategoryChange = { category = it })
                        EntryDateField(date = date, onClick = { showDatePicker = true })
                        EntryNoteField(note = note, onNoteChange = { note = it })
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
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
                modifier = Modifier.widthIn(max = 540.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VoxelIconButton(onClick = onBack, size = 44.dp) {
                    Icon(
                        imageVector = VoxelIcons.Back,
                        contentDescription = "返回账本",
                        modifier = Modifier.size(21.dp),
                    )
                }
                Text("记一笔", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.38f to voxel.fadeMid,
                        1f to voxel.fadeEnd,
                    ),
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (saveError != null) {
                    Text(saveError, style = MaterialTheme.typography.bodySmall, color = colors.error)
                }
                VoxelPrimaryButton(
                    onClick = {
                        val fen = amountFen ?: return@VoxelPrimaryButton
                        onSave(
                            EntryDraft(
                                merchant = merchant.trim(),
                                amountFen = fen,
                                category = category,
                                occurredAt = date.atTime(LocalTime.now()),
                                note = note.trim(),
                                kind = kind,
                            ),
                        )
                    },
                    enabled = !saving && amountFen != null && merchant.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("保存账单", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }

    if (showDatePicker) {
        EntryDatePicker(
            date = date,
            onDismiss = { showDatePicker = false },
            onSelect = {
                dateDay = it.toEpochDay()
                showDatePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConfirmEntrySheet(
    draft: EntryDraft,
    onConfirm: (EntryDraft) -> Unit,
    onLater: () -> Unit,
    onDiscard: () -> Unit,
    demo: Boolean,
    saving: Boolean,
    saveError: String?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    ModalBottomSheet(
        onDismissRequest = { if (!saving) onLater() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = voxel.cardSurface,
        contentColor = colors.onSurface,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 40.dp, height = 5.dp)
                    .clip(VoxelShapes.Brick)
                    .background(voxel.outline.copy(alpha = 0.35f)),
            )
        },
    ) {
        ConfirmEntryContent(
            draft = draft,
            onConfirm = onConfirm,
            onLater = onLater,
            onDiscard = onDiscard,
            modifier = Modifier.verticalScroll(rememberScrollState()),
            demo = demo,
            saving = saving,
            saveError = saveError,
        )
    }
}

@Composable
internal fun ConfirmEntryContent(
    draft: EntryDraft,
    onConfirm: (EntryDraft) -> Unit,
    onLater: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
    demo: Boolean = true,
    saving: Boolean = false,
    saveError: String? = null,
) {
    var category by rememberSaveable(draft) { mutableStateOf(draft.category) }
    var note by rememberSaveable(draft) { mutableStateOf(draft.note) }
    var merchant by rememberSaveable(draft) { mutableStateOf(draft.merchant) }
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("确认入账", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            if (demo) {
                Text(
                    "演示确认单 · 使用示例数据",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        EntrySummary(draft, demo = demo)
        if (!demo) {
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("商户（可选）") },
                placeholder = { Text("可在这里补填商户") },
                supportingText = if (draft.merchant.isBlank() && merchant.isBlank()) {
                    { Text("通知未提供可识别的商户名。") }
                } else null,
                enabled = !saving,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
                shape = entryFieldShape,
                colors = entryTextFieldColors(),
            )
        }
        EntryCategoryField(
            category = category,
            onCategoryChange = { category = it },
            suggestion = draft.category,
        )
        EntryNoteField(note = note, onNoteChange = { note = it }, maxLines = 3)
        if (saveError != null) {
            Text(saveError, style = MaterialTheme.typography.bodySmall, color = colors.error)
        }
        VoxelPrimaryButton(
            onClick = { onConfirm(draft.copy(merchant = merchant.trim(), category = category, note = note.trim())) },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("确认入账", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(
                onClick = onDiscard,
                enabled = !saving,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
            ) {
                Text("丢弃")
            }
            TextButton(
                onClick = onLater,
                enabled = !saving,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.secondary),
            ) {
                Text("稍后")
            }
        }
    }
}

@Composable
private fun EntrySummary(draft: EntryDraft, demo: Boolean) {
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    val source = draft.source.label
    val sourceDetails = if (draft.provider.isBlank()) source else "${draft.provider} · $source"

    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoxelShapes.Card,
        tier = VoxelTier.Subtle,
        extrusion = 3.dp,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (demo) Text(draft.merchant, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            val amountPrefix = when (draft.kind) {
                EntryKind.Expense -> "−"
                EntryKind.Income, EntryKind.Refund -> "+"
            }
            val amountColor = when (draft.kind) {
                EntryKind.Expense -> colors.onSurface
                EntryKind.Income, EntryKind.Refund -> voxel.positiveAccent
            }
            Text(
                amountPrefix + formatYuan(draft.amountFen),
                style = MaterialTheme.typography.headlineLarge.amount.copy(fontWeight = FontWeight.ExtraBold),
                color = amountColor,
            )
            HorizontalDivider(color = voxel.outline.copy(alpha = 0.25f))
            EntryDetail(
                label = "类型",
                detail = when (draft.kind) {
                    EntryKind.Expense -> "支出"
                    EntryKind.Income -> "收入"
                    EntryKind.Refund -> "退款（冲减当月支出与预算）"
                },
            )
            EntryDetail(label = "来源", detail = sourceDetails)
            EntryDetail(label = if (demo) "时间" else "通知时间", detail = draft.occurredAt.format(transactionDateTimeFormat))
        }
    }
}

@Composable
private fun EntryDetail(label: String, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 32.dp),
        )
        Text(detail, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun EntryKindSelector(
    kind: EntryKind,
    onKindChange: (EntryKind) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        EntryKind.entries.forEach { option ->
            VoxelPillButton(
                selected = kind == option,
                onClick = { onKindChange(option) },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    option.label,
                    style = if (kind == option) {
                        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.labelLarge
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryCategoryField(
    category: Category,
    onCategoryChange: (Category) -> Unit,
    suggestion: Category? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = category.label,
            onValueChange = {},
            readOnly = true,
            label = { Text("分类") },
            leadingIcon = {
                Icon(
                    imageVector = category.icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
                )
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            supportingText = if (suggestion != null) {
                { Text("建议分类：${suggestion.label}", color = colors.tertiary) }
            } else {
                null
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            shape = entryFieldShape,
            colors = entryTextFieldColors(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = VoxelShapes.Control,
            containerColor = voxel.cardSurface,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.6.dp, voxel.outline),
        ) {
            Category.entries.forEach { option ->
                val isCurrent = option == category
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            imageVector = option.icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    text = { Text(option.label) },
                    onClick = {
                        onCategoryChange(option)
                        expanded = false
                    },
                    modifier = Modifier
                        .background(if (isCurrent) voxel.activeChipFill else Color.Transparent)
                        .semantics { selected = isCurrent },
                    colors = MenuDefaults.itemColors(
                        textColor = if (isCurrent) voxel.activeChipContent else colors.onSurface,
                        leadingIconColor = if (isCurrent) voxel.activeChipContent else colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

@Composable
private fun EntryNoteField(
    note: String,
    onNoteChange: (String) -> Unit,
    maxLines: Int = 4,
) {
    OutlinedTextField(
        value = note,
        onValueChange = onNoteChange,
        label = { Text("备注（选填）") },
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        maxLines = maxLines,
        shape = entryFieldShape,
        colors = entryTextFieldColors(),
    )
}

@Composable
private fun EntryDateField(
    date: LocalDate,
    onClick: () -> Unit,
) {
    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = entryFieldShape,
        tier = VoxelTier.Subtle,
        extrusion = 2.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = VoxelIcons.Calendar,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text("日期", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
            Text(
                date.format(entryDateFormat),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryDatePicker(
    date: LocalDate,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val state = rememberDatePickerState(initialSelectedDate = date)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.getSelectedDate()?.let(onSelect) },
                enabled = state.getSelectedDate() != null,
            ) {
                Text("确定")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        shape = VoxelShapes.Hero,
        tonalElevation = 0.dp,
    ) {
        DatePicker(state = state)
    }
}

@Composable
internal fun BudgetDialog(
    currentBudgetFen: Long?,
    onSave: (Long) -> Unit,
    onDismiss: () -> Unit,
    saving: Boolean,
    saveError: String?,
) {
    var input by rememberSaveable(currentBudgetFen) {
        mutableStateOf(currentBudgetFen?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty())
    }
    val amountFen = remember(input) { parsePositiveFen(input) }
    val invalid = input.isNotBlank() && amountFen == null
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        shape = VoxelShapes.Hero,
        containerColor = voxel.cardSurface,
        tonalElevation = 0.dp,
        title = { Text("设置月度预算", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "每月使用此额度，按自然月统计支出。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !saving,
                    label = { Text("预算金额（元）") },
                    prefix = { Text("¥") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = invalid,
                    supportingText = if (invalid) { { Text("请输入大于 0 的金额，最多两位小数。") } } else null,
                    shape = entryFieldShape,
                    colors = entryTextFieldColors(),
                )
                if (saveError != null) Text(saveError, color = colors.error)
            }
        },
        confirmButton = {
            VoxelPrimaryButton(
                onClick = { amountFen?.let(onSave) },
                enabled = !saving && amountFen != null,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text("保存预算", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("取消") }
        },
    )
}

@Composable
private fun entryTextFieldColors(): androidx.compose.material3.TextFieldColors {
    val voxel = LocalVoxelPalette.current
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = voxel.cardAltSurface,
        unfocusedContainerColor = voxel.cardAltSurface,
        errorContainerColor = voxel.cardAltSurface,
        unfocusedBorderColor = voxel.outline.copy(alpha = 0.65f),
    )
}

private val currencyInput = Regex("""(?:[0-9]+(?:\.[0-9]{0,2})?|\.[0-9]{1,2})""")
private val entryDateFormat = DateTimeFormatter.ofPattern("yyyy年M月d日")
private val transactionDateTimeFormat = DateTimeFormatter.ofPattern("M月d日 HH:mm")

private fun parsePositiveFen(input: String): Long? {
    val text = input.trim()
    if (!currencyInput.matches(text)) return null
    val amount = text.toBigDecimalOrNull() ?: return null
    return runCatching { amount.movePointRight(2).longValueExact() }.getOrNull()?.takeIf { it > 0L }
}
