package com.dianet.networkprint.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dianet.networkprint.ui.common.rememberRuntime
import com.dianet.networkprint.ui.screens.*

object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val UM_ADD = "um_add"
    const val UM_MANAGE = "um_manage"
    const val UM_EXPIRED = "um_expired"
    const val UM_SALES = "um_sales"
    const val UM_PROFILES = "um_profiles"
    const val ARCHIVE = "archive"
    const val POS = "pos"
    const val MAINTENANCE = "maintenance"
    const val ACTIVE = "active"
    const val DEVICES = "devices"
    const val BLOCKED = "blocked"
    const val INFO = "info"
    const val HOTSPOT = "hotspot"
    const val BROADBAND = "broadband"
    const val BATCH = "batch/{id}"
    const val PRINT = "print/{id}"
    fun batch(id: Long) = "batch/$id"
    fun print(id: Long) = "print/$id"
}

/**
 * Back button always returns to the screen you came from (normal back stack),
 * so printing from "add cards" returns to "add cards", not to the home screen.
 */
@Composable
fun DiaNavGraph() {
    val nav = rememberNavController()
    val rt = rememberRuntime()
    val back: () -> Unit = { nav.popBackStack() }
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
    val idArg = listOf(navArgument("id") { type = NavType.LongType })

    NavHost(navController = nav, startDestination = Routes.LOGIN) {
        composable(Routes.LOGIN) {
            LoginScreen(rt, onDone = { nav.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } } })
        }
        composable(Routes.HOME) {
            HomeScreen(rt, onNavigate = go, onLogout = {
                rt.disconnect()
                nav.navigate(Routes.LOGIN) { popUpTo(Routes.HOME) { inclusive = true } }
            })
        }
        composable(Routes.UM_ADD) { UmAddUsersScreen(rt, back, onPrint = { go(Routes.print(it)) }, onOpenBatch = { go(Routes.batch(it)) }) }
        composable(Routes.UM_MANAGE) { UmManageCardsScreen(rt, back, onPrintAdhoc = { go(Routes.print(-1)) }) }
        composable(Routes.UM_EXPIRED) { UmExpiredScreen(rt, back) }
        composable(Routes.UM_SALES) { UmSalesScreen(rt, back) }
        composable(Routes.UM_PROFILES) { UmProfilesScreen(rt, back) }
        composable(Routes.ARCHIVE) { LocalArchiveScreen(rt, back, onOpenBatch = { go(Routes.batch(it)) }, onPrint = { go(Routes.print(it)) }) }
        composable(Routes.POS) { PosScreen(rt, back) }
        composable(Routes.MAINTENANCE) { MaintenanceScreen(rt, back, onLogout = {
            rt.disconnect(); nav.navigate(Routes.LOGIN) { popUpTo(Routes.HOME) { inclusive = true } }
        }) }
        composable(Routes.ACTIVE) { ActiveUsersScreen(rt, back) }
        composable(Routes.DEVICES) { DevicesScreen(rt, back) }
        composable(Routes.BLOCKED) { BlockedScreen(rt, back) }
        composable(Routes.INFO) { RouterInfoScreen(rt, back) }
        composable(Routes.HOTSPOT) { HotspotScreen(rt, back, onPrint = { go(Routes.print(it)) }, onOpenBatch = { go(Routes.batch(it)) }) }
        composable(Routes.BROADBAND) { BroadbandScreen(rt, back, onPrint = { go(Routes.print(it)) }) }
        composable(Routes.BATCH, arguments = idArg) { e ->
            BatchDetailScreen(rt, e.arguments?.getLong("id") ?: -1L, back, onPrint = { go(Routes.print(it)) })
        }
        composable(Routes.PRINT, arguments = idArg) { e ->
            PrintDesignerScreen(rt, e.arguments?.getLong("id") ?: -1L, back)
        }
    }
}
