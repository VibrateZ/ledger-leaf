package com.ledgerleaf.app

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerleaf.app.capture.PaymentListenerHealth
import com.ledgerleaf.app.capture.PaymentNotificationService
import com.ledgerleaf.app.data.LedgerStore
import com.ledgerleaf.app.ui.LedgerPrototype
import com.ledgerleaf.app.ui.LiveLedger
import com.ledgerleaf.app.ui.PermissionPage
import com.ledgerleaf.app.ui.theme.AppearanceMode
import com.ledgerleaf.app.ui.theme.LedgerPalette

class MainActivity : ComponentActivity() {
    private var notificationAccess by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val appearancePreferences = getSharedPreferences("ledger_appearance", MODE_PRIVATE)
        val store = LedgerStore.get(applicationContext)

        setContent {
            val ledger by store.state.collectAsStateWithLifecycle()
            val listenerStatus by PaymentListenerHealth.state.collectAsStateWithLifecycle()
            var palette by remember {
                val stored = appearancePreferences.getString("palette", null)
                mutableStateOf(LedgerPalette.entries.firstOrNull { it.name == stored } ?: LedgerPalette.CoastalBlue)
            }
            var appearance by remember {
                val stored = appearancePreferences.getString("appearance", null)
                mutableStateOf(AppearanceMode.entries.firstOrNull { it.name == stored } ?: AppearanceMode.System)
            }
            val dark = when (appearance) {
                AppearanceMode.System -> isSystemInDarkTheme()
                AppearanceMode.Light -> false
                AppearanceMode.Dark -> true
            }
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
            LedgerPrototype(
                palette = palette,
                appearance = appearance,
                onPaletteChange = {
                    palette = it
                    appearancePreferences.edit().putString("palette", it.name).apply()
                },
                onAppearanceChange = {
                    appearance = it
                    appearancePreferences.edit().putString("appearance", it.name).apply()
                },
                onOpenSystemSettings = { page ->
                    val action = when (page) {
                        PermissionPage.Notifications -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                        PermissionPage.AssistedIntake -> Settings.ACTION_ACCESSIBILITY_SETTINGS
                    }
                    startActivity(Intent(action))
                },
                live = LiveLedger(
                    snapshot = ledger,
                    notificationAccess = notificationAccess,
                    listenerStatus = listenerStatus,
                    saveManual = store::saveManual,
                    confirm = store::confirm,
                    discard = store::discard,
                    setMonthlyBudget = store::setMonthlyBudget,
                    importHistorical = store::importHistorical,
                    setLongTermAmortization = store::setLongTermAmortization,
                    setExcludeFromIncome = store::setExcludeFromIncome,
                ),
            )
        }
    }

    override fun onResume() {
        super.onResume()
        notificationAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val component = ComponentName(this, PaymentNotificationService::class.java)
            getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component)
        } else {
            packageName in NotificationManagerCompat.getEnabledListenerPackages(this)
        }
    }
}
