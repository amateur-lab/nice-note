package com.nicenote.presentation.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nicenote.domain.model.DebtDirection
import com.nicenote.presentation.account.AccountDetailRoute
import com.nicenote.presentation.account.AccountListRoute
import com.nicenote.presentation.category.CategoryManagementRoute
import com.nicenote.presentation.dashboard.DashboardRoute
import com.nicenote.presentation.debt.DebtListRoute
import com.nicenote.presentation.export.ExportRoute

private enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    RECORDS("records", "记账", Icons.Filled.Edit),
    OVERVIEW("overview", "账户透视", Icons.Filled.Search),
    EXPORT("export", "导出备份", Icons.Filled.Share),
}

private const val ACCOUNT_DETAIL_ROUTE = "account/{accountId}"
private const val CATEGORY_MANAGEMENT_ROUTE = "categories"
private const val DEBT_LIST_ROUTE = "debts?direction={direction}"

private fun accountDetailRoute(accountId: String): String = "account/$accountId"

/** 债务明细默认落在对应方向 Tab：应收款 → LEND，应还款 → BORROW。 */
private fun debtListRoute(direction: DebtDirection): String =
    "debts?direction=${direction.name}"

/** 底部 Tab 切换：统一保存/恢复状态，避免重复入栈。 */
private fun NavHostController.navigateToTab(tab: MainTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun NiceNoteApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // 详情/分类管理等子页面隐藏底部导航，避免与返回层级混淆。
    val showBottomBar = currentRoute == null ||
        MainTab.entries.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { navController.navigateToTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(text = tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MainTab.RECORDS.route,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable(MainTab.RECORDS.route) {
                AccountListRoute(
                    // 净资产卡片与“账户管理”菜单均直达“账户透视”Tab。
                    onNetAssetsClick = { navController.navigateToTab(MainTab.OVERVIEW) },
                    onManageAccountsClick = { navController.navigateToTab(MainTab.OVERVIEW) },
                    onManageCategoriesClick = {
                        navController.navigate(CATEGORY_MANAGEMENT_ROUTE)
                    },
                )
            }
            composable(MainTab.OVERVIEW.route) {
                DashboardRoute(
                    onAccountClick = { accountId ->
                        navController.navigate(accountDetailRoute(accountId))
                    },
                    onDebtSummaryClick = { direction ->
                        navController.navigate(debtListRoute(direction))
                    },
                )
            }
            composable(MainTab.EXPORT.route) {
                ExportRoute()
            }
            composable(
                route = ACCOUNT_DETAIL_ROUTE,
                arguments = listOf(
                    navArgument("accountId") { type = NavType.StringType },
                ),
            ) {
                AccountDetailRoute(onBack = { navController.popBackStack() })
            }
            composable(CATEGORY_MANAGEMENT_ROUTE) {
                CategoryManagementRoute(onBack = { navController.popBackStack() })
            }
            composable(
                route = DEBT_LIST_ROUTE,
                arguments = listOf(
                    navArgument("direction") {
                        type = NavType.StringType
                        defaultValue = DebtDirection.LEND.name
                    },
                ),
            ) { entry ->
                val initialDirection = entry.arguments
                    ?.getString("direction")
                    ?.let { name ->
                        runCatching { DebtDirection.valueOf(name) }.getOrNull()
                    }
                DebtListRoute(
                    initialDirection = initialDirection,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
