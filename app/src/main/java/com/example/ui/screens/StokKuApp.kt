package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.signOutUser
import com.example.data.AppSettings
import com.example.data.GradientPreset
import com.example.data.MovementType
import com.example.data.StockItem
import com.example.data.ThemeMode
import com.example.data.UiState
import com.example.data.calculateRawTotalKg
import com.example.ui.CatalogFilter
import com.example.ui.InventoryViewModel
import com.example.ui.components.ItemDetailSheet
import com.example.ui.components.ItemFormSheet
import com.example.ui.components.StockAdjustDialog
import androidx.compose.material3.HorizontalDivider
import com.example.ui.theme.LocalFluentDesignEnabled
import com.example.ui.theme.ThemeBackdropBox
import com.example.ui.theme.fluentHairlineDividerColor
import com.google.firebase.auth.FirebaseUser

enum class AppTab(
    val labelRes: Int,
    @DrawableRes val iconRes: Int,
    val testTag: String,
) {
    DASHBOARD(R.string.nav_dashboard, R.drawable.ic_flat_dashboard, "tab_dashboard"),
    CATALOG(R.string.nav_catalog, R.drawable.ic_flat_catalog, "tab_catalog"),
    PRODUCTION(R.string.nav_production, R.drawable.ic_flat_production, "tab_production"),
    SALES(R.string.nav_sales, R.drawable.ic_flat_sales, "tab_sales"),
    HISTORY(R.string.nav_history, R.drawable.ic_flat_history, "tab_history"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StokKuApp(
    user: FirebaseUser?,
    isLocalOfflineMode: Boolean,
    viewModel: InventoryViewModel,
    settings: AppSettings,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetGradientPreset: (GradientPreset) -> Unit = {},
    onSaveCustomBackgroundImage: suspend (Uri) -> Boolean = { false },
    onClearCustomBackgroundImage: () -> Unit = {},
    onSetDynamicColor: (Boolean) -> Unit,
    onSetFluentDesign: (ThemeMode, Boolean) -> Unit = { _, _ -> },
    onSetDefaultMinStock: (Long) -> Unit,
    onSetShowLowStockAlerts: (Boolean) -> Unit,
    onSetConfirmBeforeDelete: (Boolean) -> Unit,
    onSetUseSackUnit: (Boolean) -> Unit,
    onSetSackWeightKg: (Int) -> Unit,
    onUpdateProfile: (
        ownerName: String,
        businessName: String,
        businessRole: String,
        phoneNumber: String,
        businessAddress: String,
    ) -> Unit,
    onSwitchToCloudSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val itemsState by viewModel.itemsState.collectAsStateWithLifecycle()
    val movementsState by viewModel.movementsState.collectAsStateWithLifecycle()
    val salesState by viewModel.salesState.collectAsStateWithLifecycle()
    val expensesState by viewModel.expensesState.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val filteredItems by viewModel.filteredItems.collectAsStateWithLifecycle()
    val filteredMovements by viewModel.filteredMovements.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val catalogFilter by viewModel.catalogFilter.collectAsStateWithLifecycle()
    val movementFilter by viewModel.movementFilter.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingWritesCount by viewModel.pendingWritesCount.collectAsStateWithLifecycle()
    val localPendingSyncCount by viewModel.localPendingSyncCount.collectAsStateWithLifecycle()
    val isSyncingLocal by viewModel.isSyncingLocal.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    var settingsSubMenu by rememberSaveable { mutableStateOf(SettingsSubMenu.MAIN) }
    var showCreateForm by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<StockItem?>(null) }
    var selectedItemId by remember { mutableStateOf<String?>(null) }
    var adjustTarget by remember { mutableStateOf<Pair<StockItem, MovementType>?>(null) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val currentDayKey = rememberCurrentDayKey()

    LaunchedEffect(currentDayKey) {
        viewModel.onActiveDayChanged(currentDayKey)
    }

    LaunchedEffect(settings.sackWeightKg) {
        viewModel.updateSackWeightKg(settings.sackWeightKg)
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = showProfile) {
        showProfile = false
    }

    BackHandler(enabled = !showProfile && !showSettings && showCalendar) {
        showCalendar = false
    }

    BackHandler(enabled = !showProfile && !showCalendar && showSettings && settingsSubMenu == SettingsSubMenu.MAIN) {
        showSettings = false
    }

    BackHandler(enabled = !showProfile && !showSettings && !showCalendar && currentTab != AppTab.DASHBOARD) {
        currentTab = AppTab.DASHBOARD
    }

    val allItems = (itemsState as? UiState.Success)?.data.orEmpty()
    val selectedItem = selectedItemId?.let { id -> allItems.firstOrNull { it.id == id } }
    val hasRichBackdrop = settings.themeMode == ThemeMode.GRADIENT || settings.themeMode == ThemeMode.IMAGE
    val isFluent = LocalFluentDesignEnabled.current
    val isFullCalendarOpen = !showProfile && !showSettings && showCalendar

    ThemeBackdropBox(settings = settings, modifier = modifier) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = if (hasRichBackdrop) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.background
                },
                contentColor = MaterialTheme.colorScheme.onBackground,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (!isFullCalendarOpen) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = if (hasRichBackdrop) {
                                    Color.Transparent
                                } else {
                                    MaterialTheme.colorScheme.background
                                },
                                titleContentColor = MaterialTheme.colorScheme.onBackground,
                                actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                            ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_flat_brand_box),
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp),
                                )
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                ConnectionPill(
                                    isLocalOfflineMode = isLocalOfflineMode,
                                    isOnline = isOnline,
                                    pendingWrites = pendingWritesCount,
                                )
                            }
                        },
                        actions = {
                            if (isLocalOfflineMode) {
                                TextButton(
                                    onClick = onSwitchToCloudSignIn,
                                    modifier = Modifier.testTag("switch_to_cloud_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudUpload,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cloud")
                                }
                            }

                            val photoUrl = if (!isLocalOfflineMode) user?.photoUrl?.toString() else null
                            val effectiveName = settings.ownerName.ifBlank {
                                user?.displayName ?: user?.email.orEmpty()
                            }
                            val initials = effectiveName
                                .trim()
                                .take(1)
                                .uppercase()

                            IconButton(
                                onClick = {
                                    showSettings = false
                                    showCalendar = false
                                    showProfile = !showProfile
                                },
                                modifier = Modifier.testTag("tab_profile"),
                            ) {
                            if (photoUrl != null) {
                                Surface(
                                    shape = CircleShape,
                                    border = if (showProfile) {
                                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    AsyncImage(
                                        model = photoUrl,
                                        contentDescription = stringResource(R.string.nav_profile),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape),
                                    )
                                }
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = if (showProfile) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (initials.isNotEmpty()) {
                                            Text(
                                                text = initials,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = if (showProfile) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                },
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.Person,
                                                contentDescription = stringResource(R.string.nav_profile),
                                                tint = if (showProfile) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                },
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                showProfile = false
                                showCalendar = false
                                if (showSettings) {
                                    showSettings = false
                                    settingsSubMenu = SettingsSubMenu.MAIN
                                } else {
                                    settingsSubMenu = SettingsSubMenu.MAIN
                                    showSettings = true
                                }
                            },
                            modifier = Modifier.testTag("tab_settings"),
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_flat_settings),
                                contentDescription = stringResource(R.string.nav_settings),
                                tint = Color.Unspecified,
                                modifier = Modifier
                                    .size(24.dp)
                                    .alpha(if (showSettings) 1f else 0.85f),
                            )
                        }
                    },
                    )
                    }
                },
            bottomBar = {
                if (!useRail && !isFullCalendarOpen) {
                    Column {
                        if (isFluent) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = fluentHairlineDividerColor(),
                            )
                        }
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = if (hasRichBackdrop) {
                                MaterialTheme.colorScheme.surfaceContainerLow.copy(
                                    alpha = if (isFluent) 0.86f else 0.95f
                                )
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                        ) {
                        val navBarColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AppTab.entries.forEach { tab ->
                            val selected = !showProfile && !showSettings && !showCalendar && currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    showProfile = false
                                    showSettings = false
                                    showCalendar = false
                                    currentTab = tab
                                },
                                colors = navBarColors,
                                icon = {
                                    Icon(
                                        painter = painterResource(id = tab.iconRes),
                                        contentDescription = stringResource(tab.labelRes),
                                        tint = Color.Unspecified,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .alpha(if (selected) 1f else 0.72f),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                    }
                }
            },
            floatingActionButton = {
                if (!showProfile && !showSettings && !showCalendar && (currentTab == AppTab.DASHBOARD || currentTab == AppTab.CATALOG)) {
                    ExtendedFloatingActionButton(
                        onClick = { showCreateForm = true },
                        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.add_item)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("add_item_fab"),
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && !isFullCalendarOpen) {
                    NavigationRail(
                        containerColor = if (hasRichBackdrop) {
                            MaterialTheme.colorScheme.surfaceContainerLow.copy(
                                alpha = if (isFluent) 0.86f else 0.95f
                            )
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        val navRailColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(0.15f))
                        AppTab.entries.forEach { tab ->
                            val selected = !showProfile && !showSettings && !showCalendar && currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    showProfile = false
                                    showSettings = false
                                    showCalendar = false
                                    currentTab = tab
                                },
                                colors = navRailColors,
                                icon = {
                                    Icon(
                                        painter = painterResource(id = tab.iconRes),
                                        contentDescription = stringResource(tab.labelRes),
                                        tint = Color.Unspecified,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .alpha(if (selected) 1f else 0.72f),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize(),
                    ) {
                        OfflineAndSyncBanner(
                            isLocalOfflineMode = isLocalOfflineMode,
                            isOnline = isOnline,
                            pendingWritesCount = pendingWritesCount,
                            localPendingSyncCount = localPendingSyncCount,
                            isSyncingLocal = isSyncingLocal,
                            onSyncLocalNow = viewModel::syncLocalOfflineToCloud,
                        )

                        Box(modifier = Modifier.weight(1f)) {
                            if (showProfile) {
                                ProfileScreen(
                                    user = user,
                                    isLocalOfflineMode = isLocalOfflineMode,
                                    isOnline = isOnline,
                                    pendingWritesCount = pendingWritesCount,
                                    localPendingSyncCount = localPendingSyncCount,
                                    isSyncingLocal = isSyncingLocal,
                                    settings = settings,
                                    summary = summary,
                                    salesState = salesState,
                                    onBack = { showProfile = false },
                                    onUpdateProfile = onUpdateProfile,
                                    onOpenSettings = {
                                        showProfile = false
                                        settingsSubMenu = SettingsSubMenu.MAIN
                                        showSettings = true
                                    },
                                    onSwitchToCloudSignIn = onSwitchToCloudSignIn,
                                    onSyncLocalToCloud = viewModel::syncLocalOfflineToCloud,
                                    onRequestSignOut = { showSignOutDialog = true },
                                    onNotify = viewModel::showMessage,
                                )
                            } else if (showSettings) {
                                SettingsScreen(
                                    activeSubMenu = settingsSubMenu,
                                    onNavigateSubMenu = { settingsSubMenu = it },
                                    user = user,
                                    isLocalOfflineMode = isLocalOfflineMode,
                                    isOnline = isOnline,
                                    pendingWritesCount = pendingWritesCount,
                                    localPendingSyncCount = localPendingSyncCount,
                                    isSyncingLocal = isSyncingLocal,
                                    items = allItems,
                                    movementsCount = (movementsState as? UiState.Success)?.data?.size ?: 0,
                                    settings = settings,
                                    onSetThemeMode = onSetThemeMode,
                                    onSetGradientPreset = onSetGradientPreset,
                                    onSaveCustomBackgroundImage = onSaveCustomBackgroundImage,
                                    onClearCustomBackgroundImage = onClearCustomBackgroundImage,
                                    onSetDynamicColor = onSetDynamicColor,
                                    onSetFluentDesign = onSetFluentDesign,
                                    onSetDefaultMinStock = onSetDefaultMinStock,
                                    onSetShowLowStockAlerts = onSetShowLowStockAlerts,
                                    onSetConfirmBeforeDelete = onSetConfirmBeforeDelete,
                                    onSetUseSackUnit = onSetUseSackUnit,
                                    onSetSackWeightKg = onSetSackWeightKg,
                                    onOpenProfile = {
                                        showSettings = false
                                        showProfile = true
                                    },
                                    onSwitchToCloud = onSwitchToCloudSignIn,
                                    onSyncLocalToCloud = viewModel::syncLocalOfflineToCloud,
                                    onRequestSignOut = { showSignOutDialog = true },
                                    onClearLocalOfflineData = viewModel::clearLocalOfflineData,
                                    onNotify = viewModel::showMessage,
                                )
                            } else if (showCalendar) {
                                CalendarScreen(
                                    movements = (movementsState as? UiState.Success)?.data.orEmpty(),
                                    sales = (salesState as? UiState.Success)?.data.orEmpty(),
                                    expenses = (expensesState as? UiState.Success)?.data.orEmpty(),
                                    useSackUnit = settings.useSackUnit,
                                    onBack = { showCalendar = false },
                                )
                            } else {
                                when (currentTab) {
                                    AppTab.DASHBOARD -> DashboardScreen(
                                        userName = settings.ownerName.ifBlank {
                                            if (isLocalOfflineMode) {
                                                "Pemilik Toko"
                                            } else {
                                                user?.displayName ?: user?.email.orEmpty()
                                            }
                                        },
                                        itemsState = itemsState,
                                        movementsState = movementsState,
                                        salesState = salesState,
                                        expensesState = expensesState,
                                        summary = summary,
                                        onAddNewItem = { showCreateForm = true },
                                        onOpenCatalogLowStock = {
                                            viewModel.selectCatalogFilter(CatalogFilter.LOW_STOCK)
                                            currentTab = AppTab.CATALOG
                                        },
                                        onOpenHistory = { currentTab = AppTab.HISTORY },
                                        onQuickRestock = { item ->
                                            adjustTarget = item to MovementType.IN
                                        },
                                        onOpenItemDetail = { item -> selectedItemId = item.id },
                                        showLowStockAlerts = settings.showLowStockAlerts,
                                        useSackUnit = settings.useSackUnit,
                                        sackWeightKg = settings.sackWeightKg,
                                        isSaving = isMutating,
                                        onUpdateRawRemainingStock = viewModel::updateRawRemainingStock,
                                        onResetRawRemainingStock = viewModel::resetRawRemainingStock,
                                        onOpenCalendar = { showCalendar = true },
                                    )
                                    AppTab.CATALOG -> CatalogScreen(
                                        itemsState = itemsState,
                                        filteredItems = filteredItems,
                                        searchQuery = searchQuery,
                                        catalogFilter = catalogFilter,
                                        onSearchChange = viewModel::updateSearchQuery,
                                        onSelectFilter = viewModel::selectCatalogFilter,
                                        onQuickDelta = { item, delta ->
                                            val type = if (delta > 0) MovementType.IN else MovementType.OUT
                                            val note = if (delta > 0) "Tambah cepat" else "Kurang cepat"
                                            viewModel.adjustStock(item, type, delta, note)
                                        },
                                        onOpenItemDetail = { item -> selectedItemId = item.id },
                                        onAddNewItem = { showCreateForm = true },
                                        onOpenProduction = {
                                            currentTab = AppTab.PRODUCTION
                                        },
                                        useSackUnit = settings.useSackUnit,
                                        sackWeightKg = settings.sackWeightKg,
                                        isSaving = isMutating,
                                        movementsState = movementsState,
                                        onUpdateRawRemainingStock = viewModel::updateRawRemainingStock,
                                        onResetRawRemainingStock = viewModel::resetRawRemainingStock,
                                        onOpenCalendar = { showCalendar = true },
                                    )
                                    AppTab.PRODUCTION -> ProductionScreen(
                                        itemsState = itemsState,
                                        isSaving = isMutating,
                                        sackWeightKg = settings.sackWeightKg,
                                        onSaveFinishedGood = { name, price, onComplete ->
                                            viewModel.createItem(
                                                name = name,
                                                sku = "",
                                                quantity = 0L,
                                                extraKg = 0.0,
                                                minStock = settings.defaultMinStock,
                                                price = price,
                                                notes = "Bahan jadi",
                                                onComplete = onComplete,
                                            )
                                        },
                                        onOpenItemDetail = { item -> selectedItemId = item.id },
                                    )
                                    AppTab.SALES -> SalesScreen(
                                        itemsState = itemsState,
                                        movementsState = movementsState,
                                        salesState = salesState,
                                        expensesState = expensesState,
                                        isSaving = isMutating,
                                        sackWeightKg = settings.sackWeightKg,
                                        onRecordQuickSales = { item, unitPrices, onComplete ->
                                            viewModel.recordQuickSales(
                                                item = item,
                                                unitPrices = unitPrices,
                                                onComplete = onComplete,
                                            )
                                        },
                                        onUpdateSale = { oldSale, newQtyKg, newUnitPrice, newTotalPrice, newManualNote, onComplete ->
                                            viewModel.updateSale(
                                                oldSale = oldSale,
                                                newQuantityKg = newQtyKg,
                                                newUnitPrice = newUnitPrice,
                                                newTotalPrice = newTotalPrice,
                                                newManualNote = newManualNote,
                                                onComplete = onComplete,
                                            )
                                        },
                                        onDeleteSale = viewModel::deleteSale,
                                        onAddExpense = { title, amount, note, onComplete ->
                                            viewModel.recordExpense(
                                                title = title,
                                                amount = amount,
                                                note = note,
                                                onComplete = onComplete,
                                            )
                                        },
                                        onUpdateExpense = { oldExpense, title, amount, note, onComplete ->
                                            viewModel.updateExpense(
                                                oldExpense = oldExpense,
                                                title = title,
                                                amount = amount,
                                                note = note,
                                                onComplete = onComplete,
                                            )
                                        },
                                        onDeleteExpense = viewModel::deleteExpense,
                                        onGoToProduction = { currentTab = AppTab.PRODUCTION },
                                    )
                                    AppTab.HISTORY -> HistoryScreen(
                                        movementsState = movementsState,
                                        filteredMovements = filteredMovements,
                                        selectedFilter = movementFilter,
                                        onSelectFilter = viewModel::selectMovementFilter,
                                        onDeleteMovement = viewModel::deleteMovement,
                                        useSackUnit = settings.useSackUnit,
                                        onOpenCalendar = { showCalendar = true },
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

    if (showCreateForm || editingItem != null) {
        val currentEdit = editingItem
        ItemFormSheet(
            existingItem = currentEdit,
            isSaving = isMutating,
            defaultMinStock = settings.defaultMinStock,
            useSackUnit = settings.useSackUnit,
            sackWeightKg = settings.sackWeightKg,
            onDismiss = {
                showCreateForm = false
                editingItem = null
            },
            onSave = { name, sku, qty, extraKg, minStock, price, notes ->
                if (currentEdit == null) {
                    viewModel.createItem(
                        name = name,
                        sku = sku,
                        quantity = qty,
                        extraKg = extraKg,
                        minStock = minStock,
                        price = price,
                        notes = notes,
                        onComplete = { showCreateForm = false },
                    )
                } else {
                    viewModel.updateItemDetails(
                        itemId = currentEdit.id,
                        name = name,
                        sku = sku,
                        minStock = minStock,
                        price = price,
                        notes = notes,
                        onComplete = { editingItem = null },
                    )
                }
            },
        )
    }

    if (selectedItem != null) {
        ItemDetailSheet(
            item = selectedItem,
            totalRawKg = calculateRawTotalKg(allItems, settings.sackWeightKg),
            confirmBeforeDelete = settings.confirmBeforeDelete,
            useSackUnit = settings.useSackUnit,
            sackWeightKg = settings.sackWeightKg,
            onDismiss = { selectedItemId = null },
            onAdjustStock = { type ->
                adjustTarget = selectedItem to type
            },
            onEditDetails = {
                editingItem = selectedItem
                selectedItemId = null
            },
            onDeleteItem = {
                viewModel.deleteItem(selectedItem) {
                    selectedItemId = null
                }
            },
        )
    }

    val currentAdjust = adjustTarget
    if (currentAdjust != null) {
        StockAdjustDialog(
            item = currentAdjust.first,
            initialType = currentAdjust.second,
            isSaving = isMutating,
            useSackUnit = settings.useSackUnit,
            sackWeightKg = settings.sackWeightKg,
            onDismiss = { adjustTarget = null },
            onConfirm = { type, delta, note ->
                viewModel.adjustStock(
                    item = currentAdjust.first,
                    type = type,
                    delta = delta,
                    note = note,
                    onComplete = { adjustTarget = null },
                )
            },
        )
    }

    if (showSignOutDialog && user != null) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Keluar dari StokKu?") },
            text = {
                Text("Anda masuk sebagai ${user.email ?: user.displayName ?: "Akun Google"}. Data stok tetap tersimpan aman di cloud.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        signOutUser(credentialManager, scope)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
private fun ConnectionPill(
    isLocalOfflineMode: Boolean,
    isOnline: Boolean,
    pendingWrites: Int,
) {
    val (label, iconRes, container, content) = when {
        isLocalOfflineMode -> Quad(
            "Lokal",
            R.drawable.ic_flat_cloud_off,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        !isOnline -> Quad(
            "Offline",
            R.drawable.ic_flat_cloud_off,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        pendingWrites > 0 -> Quad(
            "Sinkron",
            R.drawable.ic_flat_cloud_sync,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        else -> Quad(
            "Online",
            R.drawable.ic_flat_cloud_sync,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                tint = Color.Unspecified,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = content,
            )
        }
    }
}

@Composable
private fun OfflineAndSyncBanner(
    isLocalOfflineMode: Boolean,
    isOnline: Boolean,
    pendingWritesCount: Int,
    localPendingSyncCount: Int,
    isSyncingLocal: Boolean,
    onSyncLocalNow: () -> Unit,
) {
    AnimatedVisibility(visible = !isLocalOfflineMode && (!isOnline || pendingWritesCount > 0 || localPendingSyncCount > 0)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!isOnline) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_flat_cloud_off),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(20.dp),
                        )
                        val text = if (pendingWritesCount > 0) {
                            "Sedang Offline • $pendingWritesCount perubahan menunggu sinkronisasi otomatis"
                        } else {
                            "Sedang Offline • Data cache lokal aktif, perubahan akan tersinkron otomatis"
                        }
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            } else if (pendingWritesCount > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_flat_cloud_sync),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Menyinkronkan $pendingWritesCount perubahan ke cloud...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            if (!isLocalOfflineMode && localPendingSyncCount > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_flat_cloud_sync),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "$localPendingSyncCount barang dari Mode Offline siap disinkronkan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = onSyncLocalNow,
                            enabled = !isSyncingLocal && isOnline,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sync_local_button"),
                        ) {
                            if (isSyncingLocal) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text("Sinkron")
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
