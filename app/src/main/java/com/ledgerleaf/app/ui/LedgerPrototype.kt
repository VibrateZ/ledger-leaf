package com.ledgerleaf.app.ui

import android.database.sqlite.SQLiteException
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ledgerleaf.app.capture.PaymentListenerStatus
import com.ledgerleaf.app.data.LedgerSnapshot
import com.ledgerleaf.app.data.PendingReceipt
import com.ledgerleaf.app.importbill.BillDeduplicator
import com.ledgerleaf.app.importbill.ImportCommitResult
import com.ledgerleaf.app.intake.IntakeSource
import com.ledgerleaf.app.intake.PaymentIntakePayload
import com.ledgerleaf.app.intake.toDraft
import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.DemoLedgerData
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.EntrySource
import com.ledgerleaf.app.model.LedgerEntry
import com.ledgerleaf.app.ui.theme.AppearanceMode
import com.ledgerleaf.app.ui.theme.LedgerMotion
import com.ledgerleaf.app.ui.theme.LedgerPalette
import com.ledgerleaf.app.ui.theme.LedgerTheme
import com.ledgerleaf.app.ui.theme.VoxelPillButton
import com.ledgerleaf.app.ui.theme.VoxelShapes
import com.ledgerleaf.app.ui.theme.VoxelStudioBackdrop
import com.ledgerleaf.app.ui.theme.VoxelSurface
import com.ledgerleaf.app.ui.theme.VoxelTier
import java.time.Instant
import java.time.LocalDateTime
import kotlinx.coroutines.launch

internal enum class LedgerScreenRoute {
    Ledger, Review, Settings, Manual, Edit, Filter, Import,
}

internal data class LedgerTab(
    val route: LedgerScreenRoute,
    val label: String,
    val title: String,
    val icon: ImageVector,
)

private val navigationTabs = listOf(
    LedgerTab(LedgerScreenRoute.Ledger, "账本", "随手账", VoxelIcons.Ledger),
    LedgerTab(LedgerScreenRoute.Review, "回顾", "支出回顾", VoxelIcons.Review),
    LedgerTab(LedgerScreenRoute.Settings, "设置", "设置", VoxelIcons.Settings),
)

internal enum class PermissionPage {
    Notifications, AssistedIntake,
}

internal data class LiveLedger(
    val snapshot: LedgerSnapshot,
    val notificationAccess: Boolean,
    val listenerStatus: PaymentListenerStatus,
    val saveManual: suspend (EntryDraft) -> Long,
    val confirm: suspend (String, EntryDraft) -> Boolean,
    val discard: suspend (String) -> Boolean,
    val setMonthlyBudget: suspend (Long) -> Unit,
    val importHistorical: suspend (List<EntryDraft>) -> ImportCommitResult,
    val updateEntry: suspend (LedgerEntry) -> Boolean,
    val deleteEntry: suspend (Long) -> Boolean,
)

private data class IntakeConfirmation(val draft: EntryDraft, val receiptKey: String? = null)

private fun assistedIntakePreview(): IntakeConfirmation {
    val json = PaymentIntakePayload(
        source = IntakeSource.Accessibility,
        sourcePackage = "com.jingdong.app.mall",
        sourceLabel = "京东订单",
        kind = EntryKind.Expense,
        amountFen = 12900,
        occurredAtMs = Instant.now().toEpochMilli(),
        eventId = "preview-order",
        merchant = "京东 · 日用百货订单",
        category = Category.Shopping,
    ).toJson()
    return IntakeConfirmation(PaymentIntakePayload.fromJson(json).toDraft())
}

@Composable
internal fun LedgerPrototype(
    palette: LedgerPalette,
    appearance: AppearanceMode,
    onPaletteChange: (LedgerPalette) -> Unit,
    onAppearanceChange: (AppearanceMode) -> Unit,
    onOpenSystemSettings: (PermissionPage) -> Unit,
    previewNotification: Boolean = false,
    previewMenuOpen: Boolean = false,
    live: LiveLedger? = null,
) {
    LedgerTheme(palette, appearance) {
        var tab by rememberSaveable { mutableStateOf(LedgerScreenRoute.Ledger) }
        var panel by rememberSaveable { mutableStateOf<LedgerScreenRoute?>(null) }
        var menuOpen by rememberSaveable { mutableStateOf(previewMenuOpen) }
        var demoLedger by remember { mutableStateOf(if (live == null) DemoLedgerData.entries(LocalDateTime.now()) else emptyList()) }
        var demoPending by remember {
            mutableStateOf(if (live == null && previewNotification) DemoLedgerData.notification(LocalDateTime.now()) else null)
        }
        var confirmation by remember { mutableStateOf<IntakeConfirmation?>(null) }
        var categories by remember { mutableStateOf(emptySet<Category>()) }
        var ledgerPeriod by rememberSaveable { mutableStateOf(LedgerPeriod.Day) }
        var editingEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
        var lastOpenedReceipt by rememberSaveable { mutableStateOf<String?>(null) }
        var editingBudget by rememberSaveable { mutableStateOf(false) }
        var demoBudgetFen by rememberSaveable { mutableStateOf<Long?>(null) }
        var writing by remember { mutableStateOf(false) }
        var writeError by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        val visible = panel ?: tab
        val ledger = live?.snapshot?.entries ?: demoLedger
        val expenseCandidates = remember(ledger) {
            ledger.filter { it.kind == EntryKind.Expense }.sortedByDescending { it.occurredAt }
        }
        val monthlyBudgetFen = if (live == null) demoBudgetFen else live.snapshot.monthlyBudgetFen
        val firstReceipt = live?.snapshot?.pending?.firstOrNull()
        val pending = firstReceipt?.draft ?: demoPending
        val pendingCount = live?.snapshot?.pending?.size ?: if (pending != null) 1 else 0

        fun recordDemo(draft: EntryDraft) {
            val id = (demoLedger.maxOfOrNull { it.id } ?: 0L) + 1L
            demoLedger = listOf(draft.toEntry(id)) + demoLedger
        }

        fun openReceipt(receipt: PendingReceipt) {
            writeError = null
            lastOpenedReceipt = receipt.key
            confirmation = IntakeConfirmation(receipt.draft, receipt.key)
        }

        fun openBudget() {
            writeError = null
            editingBudget = true
        }

        fun openManual() {
            writeError = null
            panel = LedgerScreenRoute.Manual
        }

        fun openEdit(entry: LedgerEntry) {
            writeError = null
            editingEntryId = entry.id
            panel = LedgerScreenRoute.Edit
        }

        fun openImport() {
            writeError = null
            panel = LedgerScreenRoute.Import
        }

        fun openConfirm() {
            if (firstReceipt != null) openReceipt(firstReceipt)
            else demoPending?.let { confirmation = IntakeConfirmation(it) }
        }

        fun persist(operation: suspend () -> Boolean, onSuccess: () -> Unit) {
            if (writing) return
            writing = true
            writeError = null
            scope.launch {
                try {
                    if (operation()) onSuccess() else writeError = "这笔待确认账单已处理。"
                } catch (_: SQLiteException) {
                    writeError = "保存失败，请检查设备存储后重试。"
                } finally {
                    writing = false
                }
            }
        }

        LaunchedEffect(visible, firstReceipt?.key, confirmation == null, editingBudget, menuOpen) {
            if (
                visible == LedgerScreenRoute.Ledger && !menuOpen && confirmation == null && !editingBudget &&
                firstReceipt != null && firstReceipt.key != lastOpenedReceipt
            ) {
                openReceipt(firstReceipt)
            }
        }

        BackHandler(menuOpen || panel != null || tab != LedgerScreenRoute.Ledger) {
            if (menuOpen) {
                menuOpen = false
            } else if (!writing) {
                writeError = null
                if (panel != null) {
                    if (panel == LedgerScreenRoute.Edit) editingEntryId = null
                    panel = null
                } else {
                    tab = LedgerScreenRoute.Ledger
                }
            }
        }

        val contentBlur by animateDpAsState(
            targetValue = if (menuOpen) 18.dp else 0.dp,
            animationSpec = LedgerMotion.defaultEffectsSpec(),
            label = "menu-backdrop-blur",
        )

        VoxelStudioBackdrop {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && contentBlur > 0.dp) {
                            Modifier.blur(contentBlur, BlurredEdgeTreatment.Rectangle)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                AnimatedContent(
                    targetState = visible,
                    transitionSpec = {
                        fadeIn(LedgerMotion.defaultEffectsSpec()) togetherWith fadeOut(LedgerMotion.defaultEffectsSpec())
                    },
                    label = "账本页面",
                ) { screen ->
                    when (screen) {
                        LedgerScreenRoute.Manual -> ManualEntryScreen(
                            onSave = {
                                if (panel == LedgerScreenRoute.Manual) {
                                    if (live == null) {
                                        panel = null
                                        recordDemo(it)
                                    } else {
                                        val draft = it
                                        persist({ live.saveManual(draft) > 0L }) { panel = null }
                                    }
                                }
                            },
                            onBack = {
                                if (!writing) {
                                    writeError = null
                                    panel = null
                                }
                            },
                            expenseCandidates = expenseCandidates,
                            saving = writing,
                            saveError = writeError,
                        )
                        LedgerScreenRoute.Edit -> {
                            val target = ledger.firstOrNull { it.id == editingEntryId }
                            if (target == null) {
                                LaunchedEffect(Unit) {
                                    editingEntryId = null
                                    panel = null
                                }
                            } else {
                                EditEntryScreen(
                                    entry = target,
                                    onSave = { updated ->
                                        if (panel == LedgerScreenRoute.Edit) {
                                            if (live == null) {
                                                demoLedger = demoLedger.map { if (it.id == updated.id) updated else it }
                                                    .sortedByDescending { it.occurredAt }
                                                editingEntryId = null
                                                panel = null
                                            } else {
                                                persist({ live.updateEntry(updated) }) {
                                                    editingEntryId = null
                                                    panel = null
                                                }
                                            }
                                        }
                                    },
                                    onDelete = { id ->
                                        if (panel == LedgerScreenRoute.Edit) {
                                            if (live == null) {
                                                demoLedger = demoLedger.filterNot { it.id == id }
                                                    .map { entry ->
                                                        if (entry.refundTargetEntryId == id) entry.copy(refundTargetEntryId = null) else entry
                                                    }
                                                editingEntryId = null
                                                panel = null
                                            } else {
                                                persist({ live.deleteEntry(id) }) {
                                                    editingEntryId = null
                                                    panel = null
                                                }
                                            }
                                        }
                                    },
                                    onBack = {
                                        if (!writing) {
                                            writeError = null
                                            editingEntryId = null
                                            panel = null
                                        }
                                    },
                                    expenseCandidates = expenseCandidates,
                                    saving = writing,
                                    saveError = writeError,
                                )
                            }
                        }
                        LedgerScreenRoute.Filter -> CategoryFilterScreen(
                            selected = categories,
                            onApply = {
                                categories = it
                                panel = null
                            },
                            onBack = { panel = null },
                        )
                        LedgerScreenRoute.Import -> ImportHistoryScreen(
                            existingEntries = ledger,
                            pendingReceipts = live?.snapshot?.pending ?: listOfNotNull(
                                demoPending?.let { PendingReceipt("demo-pending", it) },
                            ),
                            onCommitImport = { drafts, onDone ->
                                if (live == null) {
                                    val plan = BillDeduplicator.plan(drafts, demoLedger)
                                    val backfillsById = plan.backfills.mapNotNull { bf ->
                                        bf.entryId?.let { it to bf }
                                    }.toMap()
                                    val enrichedLedger = demoLedger.map { entry ->
                                        val bf = backfillsById[entry.id] ?: return@map entry
                                        entry.copy(
                                            merchant = bf.newMerchant ?: entry.merchant,
                                            tradeRef = bf.newTradeRef ?: entry.tradeRef,
                                            category = bf.newCategory ?: entry.category,
                                            subCategory = bf.newSubCategory ?: entry.subCategory,
                                            note = bf.newNote ?: entry.note,
                                            provider = bf.newProvider ?: entry.provider,
                                        )
                                    }
                                    var nextId = (enrichedLedger.maxOfOrNull { it.id } ?: 0L) + 1L
                                    val inserted = plan.toImport.map { it.toEntry(nextId++) }
                                    demoLedger = (inserted + enrichedLedger).sortedByDescending { it.occurredAt }
                                    onDone(ImportCommitResult(inserted.size, plan.duplicates.size, backfillsById.size))
                                } else if (!writing) {
                                    writing = true
                                    writeError = null
                                    scope.launch {
                                        try {
                                            val result = live.importHistorical(drafts)
                                            onDone(result)
                                        } catch (_: SQLiteException) {
                                            writeError = "导入保存失败，请检查设备存储后重试。"
                                        } finally {
                                            writing = false
                                        }
                                    }
                                }
                            },
                            onBack = {
                                if (!writing) {
                                    writeError = null
                                    panel = null
                                }
                            },
                            saving = writing,
                            saveError = writeError,
                        )
                        else -> VoxelLedgerScaffold(
                            selected = screen,
                            pendingCount = pendingCount,
                            appliedCategoriesCount = categories.size,
                            onSelect = { tab = it },
                            onOpenMenu = { menuOpen = true },
                            onQuickAdd = ::openManual,
                            onFilter = { panel = LedgerScreenRoute.Filter },
                            onSetBudget = ::openBudget,
                        ) {
                            when (screen) {
                                LedgerScreenRoute.Ledger -> LedgerScreen(
                                    entries = ledger,
                                    pending = pending,
                                    period = ledgerPeriod,
                                    onPeriodChange = { ledgerPeriod = it },
                                    monthlyBudgetFen = monthlyBudgetFen,
                                    onSetBudget = ::openBudget,
                                    appliedCategories = categories,
                                    onFilter = { panel = LedgerScreenRoute.Filter },
                                    onConfirm = ::openConfirm,
                                    onManual = ::openManual,
                                    onSimulate = if (live == null) {
                                        {
                                            val draft = demoPending ?: DemoLedgerData.notification(LocalDateTime.now())
                                            demoPending = draft
                                            confirmation = IntakeConfirmation(draft)
                                        }
                                    } else null,
                                    onAssist = if (live == null) {
                                        { confirmation = assistedIntakePreview() }
                                    } else null,
                                    pendingCount = pendingCount,
                                    onEnableNotifications = if (live?.notificationAccess == false) {
                                        { tab = LedgerScreenRoute.Settings }
                                    } else null,
                                    onEditEntry = ::openEdit,
                                )
                                LedgerScreenRoute.Review -> ReviewScreen(ledger)
                                LedgerScreenRoute.Settings -> LedgerSettingsScreen(
                                    palette, appearance, onPaletteChange, onAppearanceChange, onOpenSystemSettings,
                                    monthlyBudgetFen = monthlyBudgetFen,
                                    onSetBudget = ::openBudget,
                                    onImportHistory = ::openImport,
                                    notificationAccess = live?.notificationAccess,
                                    listenerStatus = live?.listenerStatus,
                                )
                                else -> Unit
                            }
                        }
                    }
                }
            }

            TranslucentLiquidMenuOverlay(
                visible = menuOpen,
                selectedRoute = tab,
                period = ledgerPeriod,
                appliedCategories = categories,
                monthlyBudgetFen = monthlyBudgetFen,
                pendingCount = pendingCount,
                onDismiss = { menuOpen = false },
                onSelectRoute = { route ->
                    panel = null
                    tab = route
                },
                onOpenManual = ::openManual,
                onOpenFilter = { panel = LedgerScreenRoute.Filter },
                onOpenBudget = ::openBudget,
                onOpenImport = ::openImport,
                onOpenPending = if (pending != null) ::openConfirm else null,
                onSelectPeriod = { ledgerPeriod = it },
                onQuickCategory = { category ->
                    categories = if (categories == setOf(category)) emptySet() else setOf(category)
                    panel = null
                    tab = LedgerScreenRoute.Ledger
                },
            )
        }

        if (editingBudget) {
            BudgetDialog(
                currentBudgetFen = monthlyBudgetFen,
                onSave = { amountFen ->
                    if (live == null) {
                        demoBudgetFen = amountFen
                        editingBudget = false
                    } else {
                        persist({
                            live.setMonthlyBudget(amountFen)
                            true
                        }) { editingBudget = false }
                    }
                },
                onDismiss = {
                    writeError = null
                    editingBudget = false
                },
                saving = writing,
                saveError = writeError,
            )
        }

        confirmation?.let { item ->
            val receiptKey = item.receiptKey
            ConfirmEntrySheet(
                draft = item.draft,
                onConfirm = { confirmed ->
                    if (live != null && receiptKey != null) {
                        persist({ live.confirm(receiptKey, confirmed) }) { confirmation = null }
                    } else if (confirmation === item) {
                        confirmation = null
                        if (item.draft.source == EntrySource.Notification) demoPending = null
                        recordDemo(confirmed)
                    }
                },
                onLater = {
                    writeError = null
                    confirmation = null
                },
                onDiscard = {
                    if (live != null && receiptKey != null) {
                        persist({ live.discard(receiptKey) }) { confirmation = null }
                    } else {
                        if (item.draft.source == EntrySource.Notification) demoPending = null
                        confirmation = null
                    }
                },
                demo = receiptKey == null,
                saving = writing,
                saveError = writeError,
                expenseCandidates = expenseCandidates,
            )
        }
    }
}

@Composable
private fun VoxelLedgerScaffold(
    selected: LedgerScreenRoute,
    pendingCount: Int,
    appliedCategoriesCount: Int,
    onSelect: (LedgerScreenRoute) -> Unit,
    onOpenMenu: () -> Unit,
    onQuickAdd: () -> Unit,
    onFilter: () -> Unit,
    onSetBudget: () -> Unit,
    content: @Composable () -> Unit,
) {
    val active = navigationTabs.first { it.route == selected }
    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                content()
            }
        }

        LiquidGlassTopBar(
            title = active.title,
            pendingCount = pendingCount,
            onOpenMenu = onOpenMenu,
            trailingAction = {
                when (selected) {
                    LedgerScreenRoute.Ledger -> {
                        VoxelPillButton(
                            onClick = onFilter,
                            selected = appliedCategoriesCount > 0,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = VoxelIcons.Filter,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (appliedCategoriesCount == 0) "筛选" else "筛选 · $appliedCategoriesCount",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    LedgerScreenRoute.Review -> {
                        VoxelPillButton(
                            onClick = onSetBudget,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = VoxelIcons.Wallet,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text("预算", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    else -> Unit
                }
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        LiquidGlassBottomDock(
            tabs = navigationTabs,
            selectedRoute = selected,
            onSelect = onSelect,
            onQuickAdd = onQuickAdd,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Preview(name = "海岸蓝 · 连续曲线体素浅色", widthDp = 393, heightDp = 852, locale = "zh-rCN")
@Composable
internal fun CoastalLightPreview() {
    LedgerPrototype(LedgerPalette.CoastalBlue, AppearanceMode.Light, {}, {}, {})
}

@Preview(name = "海岸蓝 · 连续曲线体素深色", widthDp = 393, heightDp = 852, locale = "zh-rCN")
@Composable
internal fun CoastalDarkPreview() {
    LedgerPrototype(LedgerPalette.CoastalBlue, AppearanceMode.Dark, {}, {}, {}, previewNotification = true)
}

@Preview(name = "海岸蓝 · 体素半透明菜单栏", widthDp = 393, heightDp = 852, locale = "zh-rCN")
@Composable
internal fun CoastalDarkMenuPreview() {
    LedgerPrototype(
        LedgerPalette.CoastalBlue,
        AppearanceMode.Dark,
        {},
        {},
        {},
        previewNotification = true,
        previewMenuOpen = true,
    )
}

@Preview(name = "海岸蓝 · 入账确认单", widthDp = 393, locale = "zh-rCN")
@Composable
internal fun CoastalConfirmationPreview() {
    LedgerTheme(LedgerPalette.CoastalBlue, AppearanceMode.Light) {
        VoxelStudioBackdrop {
            VoxelSurface(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = VoxelShapes.Hero,
                tier = VoxelTier.Hero,
            ) {
                ConfirmEntryContent(
                    draft = DemoLedgerData.notification(LocalDateTime.now()),
                    onConfirm = {},
                    onLater = {},
                    onDiscard = {},
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
    }
}
