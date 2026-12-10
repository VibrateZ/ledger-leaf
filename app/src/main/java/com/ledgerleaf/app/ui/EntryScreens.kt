package com.ledgerleaf.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.CategoryInference
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.LedgerEntry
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
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val entryFieldShape = SquircleShape(16.dp, 0.72f)
private val entryLongTermPresets = listOf(2, 3, 6, 12, 24, 36)
private val entryCompactMonth = DateTimeFormatter.ofPattern("yyyy年M月")

@Composable
internal fun ManualEntryScreen(
    onSave: (EntryDraft) -> Unit,
    onBack: () -> Unit,
    expenseCandidates: List<LedgerEntry> = emptyList(),
    saving: Boolean = false,
    saveError: String? = null,
) {
    var amountInput by rememberSaveable { mutableStateOf("") }
    var merchant by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(Category.Other) }
    var subCategory by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(EntryKind.Expense) }
    var dateDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var isLongTerm by rememberSaveable { mutableStateOf(false) }
    var longTermMonthsInput by rememberSaveable { mutableStateOf("12") }
    var excludeFromIncome by rememberSaveable { mutableStateOf(false) }
    var refundTargetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showTargetPicker by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.ofEpochDay(dateDay)
    val amountFen = remember(amountInput) { parsePositiveFen(amountInput) }
    val amountInvalid = amountInput.isNotBlank() && amountFen == null
    val parsedLongTermMonths = longTermMonthsInput.trim().toIntOrNull()?.takeIf { it in 2..120 }
    val longTermInvalid = kind == EntryKind.Expense && isLongTerm && parsedLongTermMonths == null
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
                        EntryCategoryField(
                            category = category,
                            onCategoryChange = { next ->
                                category = next
                                subCategory = CategoryInference.inferSubCategory(
                                    category = next,
                                    occurredAt = date.atTime(LocalTime.now()),
                                    merchant = merchant,
                                )
                            },
                        )
                        SubCategoryPillRow(
                            category = category,
                            selectedSubCategory = subCategory,
                            onSelectSubCategory = { subCategory = it },
                            editable = !saving,
                        )
                        EntryDateField(date = date, onClick = { showDatePicker = true })
                        if (kind == EntryKind.Expense) {
                            LongTermExpenseField(
                                enabled = isLongTerm,
                                onEnabledChange = { isLongTerm = it },
                                monthsInput = longTermMonthsInput,
                                onMonthsInputChange = { longTermMonthsInput = it },
                                amountFen = amountFen,
                                startDate = date,
                                editable = !saving,
                            )
                        } else if (kind == EntryKind.Income) {
                            ExcludeFromIncomeField(
                                excluded = excludeFromIncome,
                                onExcludedChange = { excludeFromIncome = it },
                                onConvertToRefund = {
                                    excludeFromIncome = false
                                    kind = EntryKind.Refund
                                    if (category == Category.Salary) {
                                        category = Category.Other
                                        subCategory = ""
                                    }
                                },
                                editable = !saving,
                            )
                        } else if (kind == EntryKind.Refund) {
                            RefundOffsetField(
                                refundAmountFen = amountFen,
                                targetEntry = expenseCandidates.firstOrNull { it.id == refundTargetId },
                                hasCandidates = expenseCandidates.isNotEmpty(),
                                onPickTarget = { showTargetPicker = true },
                                onClearTarget = { refundTargetId = null },
                                editable = !saving,
                            )
                        }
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
                        val months = if (kind == EntryKind.Expense && isLongTerm) parsedLongTermMonths ?: return@VoxelPrimaryButton else 0
                        onSave(
                            EntryDraft(
                                merchant = merchant.trim(),
                                amountFen = fen,
                                category = category,
                                subCategory = subCategory.takeIf { it in category.subCategories }.orEmpty(),
                                occurredAt = date.atTime(LocalTime.now()),
                                note = note.trim(),
                                kind = kind,
                                excludeFromIncome = kind == EntryKind.Income && excludeFromIncome,
                                amortizationMonths = months,
                                refundTargetEntryId = if (kind == EntryKind.Refund) refundTargetId else null,
                            ),
                        )
                    },
                    enabled = !saving && amountFen != null && merchant.isNotBlank() && !longTermInvalid,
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

    if (showTargetPicker) {
        ExpenseTargetPickerSheet(
            candidates = expenseCandidates,
            selectedTargetId = refundTargetId,
            onSelect = { target ->
                refundTargetId = target.id
                category = target.category
                subCategory = target.subCategory
                showTargetPicker = false
            },
            onDismiss = { showTargetPicker = false },
        )
    }
}

@Composable
internal fun EditEntryScreen(
    entry: LedgerEntry,
    onSave: (LedgerEntry) -> Unit,
    onDelete: (Long) -> Unit,
    onBack: () -> Unit,
    expenseCandidates: List<LedgerEntry> = emptyList(),
    saving: Boolean = false,
    saveError: String? = null,
) {
    val initialAmountText = remember(entry.id, entry.amountFen) {
        BigDecimal.valueOf(entry.amountFen, 2).stripTrailingZeros().let { bd ->
            if (bd.scale() < 0) bd.setScale(0).toPlainString() else bd.toPlainString()
        }
    }
    var amountInput by rememberSaveable(entry.id) { mutableStateOf(initialAmountText) }
    var merchant by rememberSaveable(entry.id) { mutableStateOf(entry.merchant) }
    var note by rememberSaveable(entry.id) { mutableStateOf(entry.note) }
    var category by rememberSaveable(entry.id) { mutableStateOf(entry.category) }
    var subCategory by rememberSaveable(entry.id) { mutableStateOf(entry.subCategory) }
    var kind by rememberSaveable(entry.id) { mutableStateOf(entry.kind) }
    var dateDay by rememberSaveable(entry.id) { mutableLongStateOf(entry.occurredAt.toLocalDate().toEpochDay()) }
    var showDatePicker by rememberSaveable(entry.id) { mutableStateOf(false) }
    var isLongTerm by rememberSaveable(entry.id) { mutableStateOf(entry.isLongTermExpense) }
    var longTermMonthsInput by rememberSaveable(entry.id) {
        mutableStateOf(if (entry.isLongTermExpense) entry.amortizationMonths.toString() else "12")
    }
    var excludeFromIncome by rememberSaveable(entry.id) { mutableStateOf(entry.excludeFromIncome) }
    var refundTargetId by rememberSaveable(entry.id) { mutableStateOf(entry.refundTargetEntryId) }
    var showTargetPicker by rememberSaveable(entry.id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(entry.id) { mutableStateOf(false) }
    val selectableExpenses = remember(expenseCandidates, entry.id) {
        expenseCandidates.filter { it.id != entry.id }
    }

    val date = LocalDate.ofEpochDay(dateDay)
    val amountFen = remember(amountInput) { parsePositiveFen(amountInput) }
    val amountInvalid = amountInput.isNotBlank() && amountFen == null
    val parsedLongTermMonths = longTermMonthsInput.trim().toIntOrNull()?.takeIf { it in 2..120 }
    val longTermInvalid = kind == EntryKind.Expense && isLongTerm && parsedLongTermMonths == null
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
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
                        bottom = bottomInset + 116.dp,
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
                            prefix = { Text("¥", style = type.headlineSmall.amount) },
                            textStyle = type.headlineSmall.amount,
                            supportingText = if (amountInvalid) {
                                { Text("请输入大于零且最多两位小数的有效金额") }
                            } else null,
                            isError = amountInvalid,
                            enabled = !saving,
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
                            placeholder = { Text("可填写或修改商户名称") },
                            enabled = !saving,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth(),
                            shape = entryFieldShape,
                            colors = entryTextFieldColors(),
                        )
                        EntryCategoryField(
                            category = category,
                            onCategoryChange = { next ->
                                category = next
                                subCategory = if (subCategory in next.subCategories) {
                                    subCategory
                                } else {
                                    CategoryInference.inferSubCategory(
                                        category = next,
                                        occurredAt = date.atTime(entry.occurredAt.toLocalTime()),
                                        merchant = merchant,
                                        item = note,
                                    )
                                }
                            },
                        )
                        SubCategoryPillRow(
                            category = category,
                            selectedSubCategory = subCategory,
                            onSelectSubCategory = { subCategory = it },
                            editable = !saving,
                        )
                        EntryDateField(date = date, onClick = { if (!saving) showDatePicker = true })
                        when (kind) {
                            EntryKind.Expense -> LongTermExpenseField(
                                enabled = isLongTerm,
                                onEnabledChange = { isLongTerm = it },
                                monthsInput = longTermMonthsInput,
                                onMonthsInputChange = { longTermMonthsInput = it },
                                amountFen = amountFen,
                                startDate = date,
                                editable = !saving,
                            )
                            EntryKind.Income -> ExcludeFromIncomeField(
                                excluded = excludeFromIncome,
                                onExcludedChange = { excludeFromIncome = it },
                                onConvertToRefund = {
                                    excludeFromIncome = false
                                    kind = EntryKind.Refund
                                    if (category == Category.Salary) {
                                        category = Category.Other
                                        subCategory = ""
                                    }
                                },
                                editable = !saving,
                            )
                            EntryKind.Refund -> RefundOffsetField(
                                refundAmountFen = amountFen,
                                targetEntry = selectableExpenses.firstOrNull { it.id == refundTargetId },
                                hasCandidates = selectableExpenses.isNotEmpty(),
                                onPickTarget = { showTargetPicker = true },
                                onClearTarget = { refundTargetId = null },
                                editable = !saving,
                            )
                        }
                        EntryNoteField(note = note, onNoteChange = { note = it })
                        if (entry.provider.isNotBlank() || entry.tradeRef.isNotBlank()) {
                            HorizontalDivider(color = voxel.outline.copy(alpha = 0.2f))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = buildString {
                                        append("来源：")
                                        if (entry.provider.isNotBlank()) append("${entry.provider} · ")
                                        append(entry.source.label)
                                    },
                                    style = type.labelSmall,
                                    color = colors.onSurfaceVariant,
                                )
                                if (entry.tradeRef.isNotBlank()) {
                                    Text(
                                        text = "单号：${entry.tradeRef}",
                                        style = type.labelSmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                VoxelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = VoxelShapes.Row,
                    tier = VoxelTier.Subtle,
                    extrusion = 2.dp,
                    onClick = if (!saving) {
                        { confirmDelete = true }
                    } else null,
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "删除这条账单",
                            style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.error,
                        )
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
                Text(
                    "编辑账单",
                    modifier = Modifier.weight(1f),
                    style = type.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
                VoxelPillButton(
                    onClick = { confirmDelete = true },
                    enabled = !saving,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        "删除",
                        style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.error,
                    )
                }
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
                    Text(saveError, style = type.bodySmall, color = colors.error)
                }
                VoxelPrimaryButton(
                    onClick = {
                        val fen = amountFen ?: return@VoxelPrimaryButton
                        val months = if (kind == EntryKind.Expense && isLongTerm) {
                            parsedLongTermMonths ?: return@VoxelPrimaryButton
                        } else 0
                        onSave(
                            entry.copy(
                                merchant = merchant.trim(),
                                amountFen = fen,
                                category = category,
                                subCategory = subCategory.takeIf { it in category.subCategories }.orEmpty(),
                                occurredAt = date.atTime(entry.occurredAt.toLocalTime()),
                                note = note.trim(),
                                kind = kind,
                                excludeFromIncome = kind == EntryKind.Income && excludeFromIncome,
                                amortizationMonths = months,
                                refundTargetEntryId = if (kind == EntryKind.Refund) refundTargetId else null,
                            ),
                        )
                    },
                    enabled = !saving && amountFen != null && !longTermInvalid,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("保存修改", style = type.titleSmall.copy(fontWeight = FontWeight.Bold))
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

    if (showTargetPicker) {
        ExpenseTargetPickerSheet(
            candidates = selectableExpenses,
            selectedTargetId = refundTargetId,
            onSelect = { target ->
                refundTargetId = target.id
                category = target.category
                subCategory = target.subCategory
                showTargetPicker = false
            },
            onDismiss = { showTargetPicker = false },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!saving) confirmDelete = false },
            shape = VoxelShapes.Card,
            containerColor = voxel.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurfaceVariant,
            title = { Text("删除这条账单？", style = type.titleLarge.copy(fontWeight = FontWeight.Bold)) },
            text = {
                Text(
                    "删除「${entry.merchant.ifBlank { entry.category.label }} · ${formatYuan(entry.amountFen)}」后将无法恢复，月度统计与预算结余会同步更新。",
                    style = type.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete(entry.id)
                    },
                    enabled = !saving,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                ) {
                    Text("确认删除", style = type.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDelete = false },
                    enabled = !saving,
                ) {
                    Text("取消", style = type.labelLarge)
                }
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
    expenseCandidates: List<LedgerEntry> = emptyList(),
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
            expenseCandidates = expenseCandidates,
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
    expenseCandidates: List<LedgerEntry> = emptyList(),
) {
    var effectiveKind by rememberSaveable(draft) { mutableStateOf(draft.kind) }
    var category by rememberSaveable(draft) { mutableStateOf(draft.category) }
    var subCategory by rememberSaveable(draft) { mutableStateOf(draft.subCategory) }
    var note by rememberSaveable(draft) { mutableStateOf(draft.note) }
    var merchant by rememberSaveable(draft) { mutableStateOf(draft.merchant) }
    var isLongTerm by rememberSaveable(draft) { mutableStateOf(draft.amortizationMonths > 1) }
    var longTermMonthsInput by rememberSaveable(draft) {
        mutableStateOf(if (draft.amortizationMonths > 1) draft.amortizationMonths.toString() else "12")
    }
    var excludeFromIncome by rememberSaveable(draft) { mutableStateOf(draft.excludeFromIncome) }
    var refundTargetId by rememberSaveable(draft) { mutableStateOf(draft.refundTargetEntryId) }
    var showTargetPicker by rememberSaveable(draft) { mutableStateOf(false) }
    val parsedLongTermMonths = longTermMonthsInput.trim().toIntOrNull()?.takeIf { it in 2..120 }
    val longTermInvalid = effectiveKind == EntryKind.Expense && isLongTerm && parsedLongTermMonths == null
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
        EntrySummary(draft.copy(kind = effectiveKind), demo = demo)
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
            onCategoryChange = { next ->
                category = next
                subCategory = if (subCategory in next.subCategories) {
                    subCategory
                } else {
                    CategoryInference.inferSubCategory(
                        category = next,
                        occurredAt = draft.occurredAt,
                        merchant = merchant,
                        item = note,
                    )
                }
            },
            suggestion = draft.category,
        )
        SubCategoryPillRow(
            category = category,
            selectedSubCategory = subCategory,
            onSelectSubCategory = { subCategory = it },
            editable = !saving,
        )
        when (effectiveKind) {
            EntryKind.Expense -> LongTermExpenseField(
                enabled = isLongTerm,
                onEnabledChange = { isLongTerm = it },
                monthsInput = longTermMonthsInput,
                onMonthsInputChange = { longTermMonthsInput = it },
                amountFen = draft.amountFen,
                startDate = draft.occurredAt.toLocalDate(),
                editable = !saving,
            )
            EntryKind.Income -> ExcludeFromIncomeField(
                excluded = excludeFromIncome,
                onExcludedChange = { excludeFromIncome = it },
                onConvertToRefund = {
                    excludeFromIncome = false
                    effectiveKind = EntryKind.Refund
                    if (category == Category.Salary) {
                        category = Category.Other
                        subCategory = ""
                    }
                },
                editable = !saving,
            )
            EntryKind.Refund -> RefundOffsetField(
                refundAmountFen = draft.amountFen,
                targetEntry = expenseCandidates.firstOrNull { it.id == refundTargetId },
                hasCandidates = expenseCandidates.isNotEmpty(),
                onPickTarget = { showTargetPicker = true },
                onClearTarget = { refundTargetId = null },
                onRevertToIncome = if (draft.kind == EntryKind.Income) {
                    {
                        refundTargetId = null
                        effectiveKind = EntryKind.Income
                    }
                } else null,
                editable = !saving,
            )
        }
        EntryNoteField(note = note, onNoteChange = { note = it }, maxLines = 3)
        if (saveError != null) {
            Text(saveError, style = MaterialTheme.typography.bodySmall, color = colors.error)
        }
        VoxelPrimaryButton(
            onClick = {
                val months = if (effectiveKind == EntryKind.Expense && isLongTerm) {
                    parsedLongTermMonths ?: return@VoxelPrimaryButton
                } else 0
                onConfirm(
                    draft.copy(
                        merchant = merchant.trim(),
                        category = category,
                        subCategory = subCategory.takeIf { it in category.subCategories }.orEmpty(),
                        note = note.trim(),
                        kind = effectiveKind,
                        amortizationMonths = months,
                        excludeFromIncome = effectiveKind == EntryKind.Income && excludeFromIncome,
                        refundTargetEntryId = if (effectiveKind == EntryKind.Refund) refundTargetId else null,
                    ),
                )
            },
            enabled = !saving && !longTermInvalid,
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

    if (showTargetPicker) {
        ExpenseTargetPickerSheet(
            candidates = expenseCandidates,
            selectedTargetId = refundTargetId,
            onSelect = { target ->
                refundTargetId = target.id
                category = target.category
                subCategory = target.subCategory
                showTargetPicker = false
            },
            onDismiss = { showTargetPicker = false },
        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LongTermExpenseField(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    monthsInput: String,
    onMonthsInputChange: (String) -> Unit,
    amountFen: Long?,
    startDate: LocalDate,
    editable: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    val parsedMonths = monthsInput.trim().toIntOrNull()?.takeIf { it in 2..120 }

    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoxelShapes.Control,
        tier = VoxelTier.Subtle,
        extrusion = 2.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("长期支出分摊", style = type.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        if (enabled && parsedMonths != null) "按 $parsedMonths 个月均摊计入每月支出与预算" else "大额消费按预计生效时长分摊成本",
                        style = type.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                VoxelPillButton(
                    selected = enabled,
                    enabled = editable,
                    onClick = { onEnabledChange(!enabled) },
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                ) {
                    Text(
                        if (enabled) "已开启" else "长期支出",
                        style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }

            AnimatedVisibility(visible = enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = voxel.outline.copy(alpha = 0.2f))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (preset in entryLongTermPresets) {
                            val selected = parsedMonths == preset
                            VoxelPillButton(
                                selected = selected,
                                enabled = editable,
                                onClick = { onMonthsInputChange(preset.toString()) },
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = when (preset) {
                                        12 -> "12个月(1年)"
                                        24 -> "24个月(2年)"
                                        36 -> "36个月(3年)"
                                        else -> "${preset}个月"
                                    },
                                    style = type.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = monthsInput,
                        onValueChange = { raw -> onMonthsInputChange(raw.filter(Char::isDigit).take(3)) },
                        label = { Text("分摊时长（2–120 个月）") },
                        suffix = { Text("个月") },
                        enabled = editable,
                        singleLine = true,
                        isError = monthsInput.isNotBlank() && parsedMonths == null,
                        supportingText = if (monthsInput.isNotBlank() && parsedMonths == null) {
                            { Text("请输入 2 到 120 之间的整数月数") }
                        } else null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next,
                        ),
                        shape = entryFieldShape,
                        colors = entryTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (parsedMonths != null) {
                        val startYm = YearMonth.from(startDate)
                        val endYm = startYm.plusMonths((parsedMonths - 1).toLong())
                        val previewText = if (amountFen != null && amountFen > 0L) {
                            val monthly = (amountFen + parsedMonths - 1) / parsedMonths
                            val days = ChronoUnit.DAYS.between(startDate, startDate.plusMonths(parsedMonths.toLong())).coerceAtLeast(1L)
                            val daily = (amountFen + days / 2L) / days
                            "周期 ${startYm.format(entryCompactMonth)}～${endYm.format(entryCompactMonth)} · 约 ${formatYuan(monthly)}/月（日均 ${formatYuan(daily)}）"
                        } else {
                            "生效周期：${startYm.format(entryCompactMonth)} ～ ${endYm.format(entryCompactMonth)}"
                        }
                        Text(
                            previewText,
                            style = type.labelSmall.amount,
                            color = colors.primary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubCategoryPillRow(
    category: Category,
    selectedSubCategory: String,
    onSelectSubCategory: (String) -> Unit,
    editable: Boolean,
) {
    val options = category.subCategories
    if (options.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (selectedSubCategory.isBlank()) "子分类（可选，单点切换）" else "子分类 · $selectedSubCategory（再点可取消）",
            style = type.labelSmall,
            color = colors.onSurfaceVariant,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            for (option in options) {
                val isSelected = selectedSubCategory == option
                VoxelPillButton(
                    selected = isSelected,
                    enabled = editable,
                    onClick = { onSelectSubCategory(if (isSelected) "" else option) },
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = option,
                        style = type.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExcludeFromIncomeField(
    excluded: Boolean,
    onExcludedChange: (Boolean) -> Unit,
    onConvertToRefund: (() -> Unit)? = null,
    editable: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoxelShapes.Control,
        tier = VoxelTier.Subtle,
        extrusion = 2.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("收入归属处理", style = type.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(
                    if (excluded) {
                        "已设为不计入收入；如为个人转账退款或 AA 回款，可转为冲减支出"
                    } else {
                        "可将工资/垫付回款设为「不计入收入」，或把个人转账退款转为「冲减支出」"
                    },
                    style = type.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VoxelPillButton(
                    selected = excluded,
                    enabled = editable,
                    onClick = { onExcludedChange(!excluded) },
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                ) {
                    Text(
                        if (excluded) "已不计入收入" else "不计入收入",
                        style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
                if (onConvertToRefund != null) {
                    VoxelPillButton(
                        selected = false,
                        enabled = editable,
                        onClick = onConvertToRefund,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                    ) {
                        Text(
                            "冲减支出（转为退款）",
                            style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.primary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RefundOffsetField(
    refundAmountFen: Long?,
    targetEntry: LedgerEntry?,
    hasCandidates: Boolean,
    onPickTarget: () -> Unit,
    onClearTarget: () -> Unit,
    onRevertToIncome: (() -> Unit)? = null,
    editable: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current

    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoxelShapes.Control,
        tier = VoxelTier.Subtle,
        extrusion = 2.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("支出冲减方式", style = type.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(
                    if (targetEntry == null) {
                        "默认冲减对应月份的「本月支出」与预算占用；也可指定精准抵扣某条历史/长期支出。"
                    } else {
                        "已精准抵扣：${targetEntry.merchant.ifBlank { targetEntry.category.label }}（${targetEntry.displayCategoryLabel}）"
                    },
                    style = type.labelSmall,
                    color = if (targetEntry != null) colors.primary else colors.onSurfaceVariant,
                )
            }

            if (targetEntry != null && refundAmountFen != null && refundAmountFen > 0L) {
                val netAfter = (targetEntry.amountFen - refundAmountFen).coerceAtLeast(0L)
                val preview = if (targetEntry.isLongTermExpense) {
                    val beforeMonthly = targetEntry.monthlyShareFen(targetEntry.startMonth, 0L)
                    val afterMonthly = targetEntry.monthlyShareFen(targetEntry.startMonth, refundAmountFen)
                    "原价 ${formatYuan(targetEntry.amountFen)} → 抵扣后 ${formatYuan(netAfter)}（${targetEntry.amortizationMonths}月均摊 ${formatYuan(beforeMonthly)} → ${formatYuan(afterMonthly)}/月）"
                } else {
                    "原支出 ${formatYuan(targetEntry.amountFen)} → 抵扣后 ${formatYuan(netAfter)}（归属 ${targetEntry.startMonth.format(entryCompactMonth)}）"
                }
                Text(
                    preview,
                    style = type.labelSmall.amount,
                    color = voxel.positiveAccent,
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VoxelPillButton(
                    selected = targetEntry != null,
                    enabled = editable && hasCandidates,
                    onClick = onPickTarget,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                ) {
                    Text(
                        when {
                            !hasCandidates -> "暂无可抵扣支出"
                            targetEntry != null -> "更换抵扣支出"
                            else -> "挑选抵扣某笔支出"
                        },
                        style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
                if (targetEntry != null) {
                    VoxelPillButton(
                        selected = false,
                        enabled = editable,
                        onClick = onClearTarget,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text("改为冲减当月", style = type.labelMedium)
                    }
                }
                if (onRevertToIncome != null) {
                    VoxelPillButton(
                        selected = false,
                        enabled = editable,
                        onClick = onRevertToIncome,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text("恢复为收入", style = type.labelMedium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseTargetPickerSheet(
    candidates: List<LedgerEntry>,
    selectedTargetId: Long?,
    onSelect: (LedgerEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    var longTermOnly by rememberSaveable { mutableStateOf(false) }

    val filtered = remember(candidates, query, longTermOnly) {
        val q = query.trim().lowercase()
        candidates.asSequence()
            .filter { !longTermOnly || it.isLongTermExpense }
            .filter { entry ->
                q.isEmpty() ||
                    entry.merchant.lowercase().contains(q) ||
                    entry.displayCategoryLabel.lowercase().contains(q) ||
                    entry.note.lowercase().contains(q)
            }
            .take(40)
            .toList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("选择要抵扣的支出", style = type.titleLarge.copy(fontWeight = FontWeight.Bold))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("搜索商户、分类或备注") },
                singleLine = true,
                shape = entryFieldShape,
                colors = entryTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoxelPillButton(
                    selected = !longTermOnly,
                    onClick = { longTermOnly = false },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("全部支出", style = type.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
                VoxelPillButton(
                    selected = longTermOnly,
                    onClick = { longTermOnly = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("仅看长期支出", style = type.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (filtered.isEmpty()) {
                    Text(
                        "没有找到匹配的支出条目。",
                        modifier = Modifier.padding(vertical = 18.dp),
                        style = type.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    filtered.forEach { entry ->
                        val isSelected = entry.id == selectedTargetId
                        VoxelSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = VoxelShapes.Row,
                            tier = if (isSelected) VoxelTier.Card else VoxelTier.Subtle,
                            containerColor = if (isSelected) voxel.activeChipFill else null,
                            extrusion = 2.dp,
                            onClick = { onSelect(entry) },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        entry.merchant.ifBlank { entry.displayCategoryLabel },
                                        style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        buildString {
                                            append("${entry.displayCategoryLabel} · ${entry.occurredAt.format(transactionDateTimeFormat)}")
                                            if (entry.isLongTermExpense) append(" · 长期${entry.amortizationMonths}月")
                                        },
                                        style = type.labelSmall,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    formatYuan(entry.amountFen),
                                    style = type.titleSmall.amount.copy(fontWeight = FontWeight.Bold),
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
