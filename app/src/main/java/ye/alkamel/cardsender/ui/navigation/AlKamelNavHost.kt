package ye.alkamel.cardsender.ui.navigation

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import ye.alkamel.cardsender.BackgroundHelper
import ye.alkamel.cardsender.R
import ye.alkamel.cardsender.SmsArchiveActivity
import ye.alkamel.cardsender.ui.components.PremiumScreenBackground
import ye.alkamel.cardsender.ui.screens.AddCardsScreen
import ye.alkamel.cardsender.ui.screens.AlternateNumbersScreen
import ye.alkamel.cardsender.ui.screens.AutoWalletsScreen
import ye.alkamel.cardsender.ui.screens.BackupScreen
import ye.alkamel.cardsender.ui.screens.CategoriesScreen
import ye.alkamel.cardsender.ui.screens.CategoryPrefixesScreen
import ye.alkamel.cardsender.ui.screens.CollectAndWinScreen
import ye.alkamel.cardsender.ui.screens.CustomWalletFormatsScreen
import ye.alkamel.cardsender.ui.screens.DashboardScreen
import ye.alkamel.cardsender.ui.screens.DesignSystemPreviewScreen
import ye.alkamel.cardsender.ui.screens.InventoryScreen
import ye.alkamel.cardsender.ui.screens.LoansScreen
import ye.alkamel.cardsender.ui.screens.MessageSettingsScreen
import ye.alkamel.cardsender.ui.screens.MoveCardsScreen
import ye.alkamel.cardsender.ui.screens.OperationsScreen
import ye.alkamel.cardsender.ui.screens.SalesReportScreen
import ye.alkamel.cardsender.ui.screens.SalesScreen
import ye.alkamel.cardsender.ui.screens.ServicesHubScreen
import ye.alkamel.cardsender.ui.screens.SmsReviewScreen
import ye.alkamel.cardsender.ui.screens.StockAlertsScreen
import ye.alkamel.cardsender.ui.screens.UnavailableCardsScreen
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelMotion
import ye.alkamel.cardsender.ui.theme.AlKamelTheme
import ye.alkamel.cardsender.ui.theme.AlkamelColors
import ye.alkamel.cardsender.ui.theme.AlkamelDimens
import ye.alkamel.cardsender.ui.viewmodel.DashboardViewModel

private data class PrimaryNavTab(
    val route: AppRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val primaryTabs = listOf(
    PrimaryNavTab(
        AppRoute.Dashboard,
        R.string.nav_dashboard,
        AlKamelIcons.NavDashboardActive,
        AlKamelIcons.NavDashboardInactive,
        "nav_tab_dashboard"
    ),
    PrimaryNavTab(
        AppRoute.Inventory,
        R.string.nav_inventory,
        AlKamelIcons.NavInventoryActive,
        AlKamelIcons.NavInventoryInactive,
        "nav_tab_inventory"
    ),
    PrimaryNavTab(
        AppRoute.Sales,
        R.string.nav_sales,
        AlKamelIcons.NavSalesActive,
        AlKamelIcons.NavSalesInactive,
        "nav_tab_sales"
    ),
    PrimaryNavTab(
        AppRoute.Operations,
        R.string.nav_operations,
        AlKamelIcons.NavOperationsActive,
        AlKamelIcons.NavOperationsInactive,
        "nav_tab_operations"
    ),
    PrimaryNavTab(
        AppRoute.Services,
        R.string.nav_services,
        AlKamelIcons.NavServicesActive,
        AlKamelIcons.NavServicesInactive,
        "nav_tab_services"
    )
)

@Composable
fun AlKamelNavHost(
    dashboardViewModel: DashboardViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val dashboardListState = rememberLazyListState()

    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isPrimaryTab = primaryTabs.any { tab -> currentDestination?.hasRoute(tab.route::class) == true }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        dashboardViewModel.refreshOnResume()
    }

    BackHandler(enabled = drawerState.isOpen) {
        coroutineScope.launch { drawerState.close() }
    }

    fun openDrawer() {
        coroutineScope.launch { drawerState.open() }
    }

    fun closeDrawer() {
        if (drawerState.isOpen) {
            coroutineScope.launch { drawerState.close() }
        }
    }

    fun switchToTab(route: AppRoute) {
        closeDrawer()
        if (currentDestination?.hasRoute(route::class) == true) return
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateSubRoute(route: AppRoute) {
        closeDrawer()
        if (currentDestination?.hasRoute(route::class) == true) return
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    fun openSmsArchive() {
        closeDrawer()
        context.startActivity(Intent(context, SmsArchiveActivity::class.java))
    }

    fun openBatterySettings() {
        closeDrawer()
        BackgroundHelper.openBatteryOptimizationSettings(context)
    }

    fun notifyDashboardDataChanged() {
        dashboardViewModel.refresh(force = true)
    }

    fun badgeCountFor(route: AppRoute): Int = when (route) {
        AppRoute.Inventory -> dashboardState.lowStockAlerts.size
        AppRoute.Operations -> dashboardState.pendingQueueCount
        else -> 0
    }

    val ext = AlKamelTheme.colors

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = isPrimaryTab,
        drawerContent = {
            AlKamelNavigationDrawerContent(
                dashboardState = dashboardState,
                isRouteSelected = { route -> currentDestination?.hasRoute(route::class) == true },
                onSelectPrimaryTab = ::switchToTab,
                onNavigateSubRoute = ::navigateSubRoute,
                onOpenSmsArchive = ::openSmsArchive,
                onOpenBatterySettings = ::openBatterySettings
            )
        }
    ) {
        PremiumScreenBackground {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    bottomBar = {
                        if (isPrimaryTab && !useNavigationRail) {
                            FloatingPillBottomNavBar(
                                tabs = primaryTabs,
                                isSelected = { tab -> currentDestination?.hasRoute(tab.route::class) == true },
                                badgeCountFor = ::badgeCountFor,
                                onSelectTab = ::switchToTab
                            )
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (isPrimaryTab && useNavigationRail) {
                            NavigationRail(
                                containerColor = ext.dockSurface,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                primaryTabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    val badgeCount = badgeCountFor(tab.route)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { switchToTab(tab.route) },
                                        modifier = Modifier.testTag("${tab.tag}_rail"),
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = Color.White,
                                            selectedTextColor = ext.brandOrange,
                                            indicatorColor = AlkamelColors.BrandOrangeBright,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        icon = {
                                            TabIconWithBadge(
                                                icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                                badgeCount = badgeCount
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(tab.labelRes),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            NavHost(
                                navController = navController,
                                startDestination = AppRoute.Dashboard,
                                enterTransition = { AlKamelMotion.tabEnter() },
                                exitTransition = { AlKamelMotion.tabExit() },
                                popEnterTransition = { AlKamelMotion.tabEnter() },
                                popExitTransition = { AlKamelMotion.tabExit() }
                            ) {
                                // Group 1: 5 Primary Operational Tabs
                                composable<AppRoute.Dashboard> {
                                    DashboardScreen(
                                        state = dashboardState,
                                        listState = dashboardListState,
                                        onOpenDrawer = ::openDrawer,
                                        onRefresh = { dashboardViewModel.refresh(force = true) },
                                        onSelectSim = dashboardViewModel::selectSim,
                                        onToggleServices = dashboardViewModel::setServicesEnabled,
                                        onOpenTab = ::switchToTab,
                                        onNavigateSubRoute = ::navigateSubRoute,
                                        onOpenSmsArchive = ::openSmsArchive,
                                        onOpenBatterySettings = ::openBatterySettings
                                    )
                                }
                                composable<AppRoute.Inventory> {
                                    InventoryScreen(
                                        onOpenDrawer = ::openDrawer,
                                        onNavigateSubRoute = ::navigateSubRoute,
                                        onDataChanged = ::notifyDashboardDataChanged,
                                        dataVersion = dashboardState.dataVersion
                                    )
                                }
                                composable<AppRoute.Sales> {
                                    SalesScreen(
                                        onOpenDrawer = ::openDrawer,
                                        onNavigateSubRoute = ::navigateSubRoute,
                                        dataVersion = dashboardState.dataVersion
                                    )
                                }
                                composable<AppRoute.Operations> {
                                    OperationsScreen(
                                        onOpenDrawer = ::openDrawer,
                                        onNavigateSubRoute = ::navigateSubRoute,
                                        onDataChanged = ::notifyDashboardDataChanged,
                                        dataVersion = dashboardState.dataVersion
                                    )
                                }
                                composable<AppRoute.Services> {
                                    ServicesHubScreen(
                                        onOpenDrawer = ::openDrawer,
                                        onNavigateSubRoute = ::navigateSubRoute,
                                        dataVersion = dashboardState.dataVersion
                                    )
                                }

                                // Group 3: Inventory Forms (Add, Move, Categories)
                                composable<AppRoute.AddCards>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    AddCardsScreen(
                                        onBack = { navController.popBackStack() },
                                        onOpenCategories = { navigateSubRoute(AppRoute.Categories) },
                                        onOpenMoveCards = { navigateSubRoute(AppRoute.MoveCards) },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                composable<AppRoute.MoveCards>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    MoveCardsScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                composable<AppRoute.Categories>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    CategoriesScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                // Group 5: Settings & Backup
                                composable<AppRoute.CategoryPrefixes>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) { CategoryPrefixesScreen(onBack = { navController.popBackStack() }) }

                                composable<AppRoute.StockAlerts>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    StockAlertsScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                // Group 4: Reports & Searchable Lists
                                composable<AppRoute.SalesReport>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) { SalesReportScreen(onBack = { navController.popBackStack() }) }

                                // Group 2: Customer Services & SMS Review
                                composable<AppRoute.SmsReview>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    SmsReviewScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                composable<AppRoute.AutoWallets>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    AutoWalletsScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                composable<AppRoute.Loans>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    LoansScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                composable<AppRoute.CollectAndWin>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    CollectAndWinScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                composable<AppRoute.UnavailableCards>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    UnavailableCardsScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                composable<AppRoute.AlternateNumbers>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    AlternateNumbersScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                composable<AppRoute.MessageSettings>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) { MessageSettingsScreen(onBack = { navController.popBackStack() }) }

                                composable<AppRoute.CustomWalletFormats>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) { CustomWalletFormatsScreen(onBack = { navController.popBackStack() }) }

                                composable<AppRoute.Backup>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) {
                                    BackupScreen(
                                        onBack = { navController.popBackStack() },
                                        onDataChanged = ::notifyDashboardDataChanged
                                    )
                                }

                                composable<AppRoute.DesignSystemPreview>(
                                    enterTransition = { AlKamelMotion.pageEnter() },
                                    exitTransition = { AlKamelMotion.pageExit() },
                                    popEnterTransition = { AlKamelMotion.pagePopEnter() },
                                    popExitTransition = { AlKamelMotion.pagePopExit() }
                                ) { DesignSystemPreviewScreen(onBack = { navController.popBackStack() }) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating Pill Bottom Navigation Bar (50.dp pill dock) with Vibrant Orange-to-Red active pill
 * that expands to show icon + Arabic label, while inactive tabs remain clean icons with badges.
 */
@Composable
private fun FloatingPillBottomNavBar(
    tabs: List<PrimaryNavTab>,
    isSelected: (PrimaryNavTab) -> Boolean,
    badgeCountFor: (AppRoute) -> Int,
    onSelectTab: (AppRoute) -> Unit
) {
    val ext = AlKamelTheme.colors
    val activePillBrush = remember {
        Brush.horizontalGradient(
            listOf(AlkamelColors.BrandOrangeBright, AlkamelColors.BrandRed)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("floating_pill_nav_bar"),
            shape = RoundedCornerShape(AlkamelDimens.PillCorner),
            color = ext.dockSurface,
            border = BorderStroke(1.dp, ext.cardBorder),
            shadowElevation = if (ext.isDark) 8.dp else 10.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = isSelected(tab)
                    val badgeCount = badgeCountFor(tab.route)
                    val label = stringResource(tab.labelRes)
                    val interactionSource = remember { MutableInteractionSource() }
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "navIconTint"
                    )

                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(AlkamelDimens.PillCorner))
                            .then(
                                if (selected) Modifier.background(activePillBrush)
                                else Modifier
                            )
                            .semantics { this.selected = selected }
                            .testTag(tab.tag)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(color = if (selected) Color.White else ext.brandOrange),
                                role = Role.Tab,
                                onClick = { onSelectTab(tab.route) }
                            )
                            .padding(
                                horizontal = if (selected) 16.dp else 12.dp,
                                vertical = 10.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            TabIconWithBadge(
                                icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = label,
                                badgeCount = badgeCount,
                                tint = iconTint
                            )
                            AnimatedVisibility(visible = selected) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@Composable
private fun TabIconWithBadge(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = AlkamelColors.BrandRed,
                    contentColor = Color.White
                ) {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}
