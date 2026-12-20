package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.i18n.LocalAppStrings
import com.example.core.i18n.stringsFor
import com.example.ui.components.CountryPickerSheet
import com.example.ui.components.TransactionDetailSheet
import com.example.ui.screens.AuthEntryScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.OtpVerificationScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VerifiedSuccessScreen
import com.example.ui.state.AuthStage
import com.example.ui.state.MainTab
import com.example.ui.state.VeriGlobeViewModel
import com.example.ui.theme.VeriGlobeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as VeriGlobeApp
        setContent {
            val viewModel: VeriGlobeViewModel = viewModel(
                factory = VeriGlobeViewModel.Factory(app.repository, app.preferences)
            )
            VeriGlobeRoot(viewModel = viewModel)
        }
    }
}

private data class NavDestination(
    val tab: MainTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun VeriGlobeRoot(viewModel: VeriGlobeViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val metrics by viewModel.dashboardMetrics.collectAsStateWithLifecycle()

    val localizedStrings = stringsFor(uiState.language)
    val layoutDirection = if (uiState.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val destinations = listOf(
        NavDestination(
            tab = MainTab.VERIFY,
            label = localizedStrings.navVerify,
            selectedIcon = Icons.Filled.VerifiedUser,
            unselectedIcon = Icons.Outlined.VerifiedUser,
            testTag = "nav_tab_verify"
        ),
        NavDestination(
            tab = MainTab.DASHBOARD,
            label = localizedStrings.navDashboard,
            selectedIcon = Icons.Filled.Dashboard,
            unselectedIcon = Icons.Outlined.Dashboard,
            testTag = "nav_tab_dashboard"
        ),
        NavDestination(
            tab = MainTab.HISTORY,
            label = localizedStrings.navHistory,
            selectedIcon = Icons.Filled.History,
            unselectedIcon = Icons.Outlined.History,
            testTag = "nav_tab_history"
        ),
        NavDestination(
            tab = MainTab.SETTINGS,
            label = localizedStrings.navSettings,
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_tab_settings"
        )
    )

    CompositionLocalProvider(
        LocalAppStrings provides localizedStrings,
        LocalLayoutDirection provides layoutDirection
    ) {
        VeriGlobeTheme {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                if (useRail) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        NavigationRail(modifier = Modifier.fillMaxHeight()) {
                            destinations.forEach { dest ->
                                val selected = uiState.currentTab == dest.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }

                        VeriGlobeTabContent(
                            uiState = uiState,
                            transactions = transactions,
                            metrics = metrics,
                            viewModel = viewModel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            NavigationBar {
                                destinations.forEach { dest ->
                                    val selected = uiState.currentTab == dest.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(dest.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = { Text(dest.label) },
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        VeriGlobeTabContent(
                            uiState = uiState,
                            transactions = transactions,
                            metrics = metrics,
                            viewModel = viewModel,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        )
                    }
                }
            }

            if (uiState.showCountryPicker) {
                CountryPickerSheet(
                    selectedCountry = uiState.selectedCountry,
                    onSelect = viewModel::selectCountry,
                    onDismiss = { viewModel.openCountryPicker(false) }
                )
            }

            uiState.selectedTransaction?.let { tx ->
                TransactionDetailSheet(
                    tx = tx,
                    onDismiss = { viewModel.selectTransaction(null) }
                )
            }
        }
    }
}

@Composable
private fun VeriGlobeTabContent(
    uiState: com.example.ui.state.VeriGlobeUiState,
    transactions: List<com.example.data.local.VerificationTransactionEntity>,
    metrics: com.example.ui.state.DashboardMetrics,
    viewModel: VeriGlobeViewModel,
    modifier: Modifier = Modifier
) {
    when (uiState.currentTab) {
        MainTab.VERIFY -> {
            when (uiState.authStage) {
                AuthStage.ENTRY -> AuthEntryScreen(
                    uiState = uiState,
                    onSelectChannel = viewModel::selectChannel,
                    onOpenCountryPicker = { viewModel.openCountryPicker(true) },
                    onPhoneChanged = viewModel::onPhoneChanged,
                    onEmailChanged = viewModel::onEmailChanged,
                    onConsentChanged = viewModel::onConsentChanged,
                    onSendOtp = viewModel::sendOtp,
                    onSelectLanguage = viewModel::selectLanguage,
                    onOpenSettings = { viewModel.selectTab(MainTab.SETTINGS) },
                    onEnableDemoMode = { viewModel.setDemoMode(true) },
                    modifier = modifier
                )

                AuthStage.OTP_INPUT -> OtpVerificationScreen(
                    uiState = uiState,
                    onOtpChanged = viewModel::onOtpInputChanged,
                    onVerify = viewModel::verifyOtp,
                    onResend = viewModel::sendOtp,
                    onAutofillDemo = viewModel::autofillDemoCode,
                    onBack = viewModel::backToEntry,
                    modifier = modifier
                )

                AuthStage.VERIFIED -> VerifiedSuccessScreen(
                    uiState = uiState,
                    onGoToDashboard = { viewModel.selectTab(MainTab.DASHBOARD) },
                    onVerifyAnother = viewModel::startNewVerification,
                    modifier = modifier
                )
            }
        }

        MainTab.DASHBOARD -> DashboardScreen(
            uiState = uiState,
            metrics = metrics,
            recentTransactions = transactions,
            onStartVerification = viewModel::startNewVerification,
            onClearSession = viewModel::clearSession,
            onViewAllHistory = { viewModel.selectTab(MainTab.HISTORY) },
            onOpenSettings = { viewModel.selectTab(MainTab.SETTINGS) },
            onTransactionClick = viewModel::selectTransaction,
            modifier = modifier
        )

        MainTab.HISTORY -> HistoryScreen(
            uiState = uiState,
            transactions = transactions,
            onFilterSelected = viewModel::setHistoryFilter,
            onQueryChanged = viewModel::onHistoryQueryChanged,
            onTransactionClick = viewModel::selectTransaction,
            onRequestClearHistory = { viewModel.setClearHistoryDialogVisible(true) },
            onDismissClearDialog = { viewModel.setClearHistoryDialogVisible(false) },
            onConfirmClearHistory = viewModel::clearHistory,
            modifier = modifier
        )

        MainTab.SETTINGS -> SettingsScreen(
            uiState = uiState,
            onSelectLanguage = viewModel::selectLanguage,
            onToggleDemoMode = viewModel::setDemoMode,
            modifier = modifier
        )
    }
}
