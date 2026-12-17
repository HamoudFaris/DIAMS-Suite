package com.dianet.networkprint.ui.navigation

import androidx.compose.runtime.*
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dianet.core.db.CoreRepository
import com.dianet.core.mikrotik.*
import com.dianet.networkprint.pdf.PrintableVoucher
import com.dianet.networkprint.ui.screens.*

class SharedSessionViewModel {
    var currentCustomer by mutableStateOf("admin")
    var routerInfo by mutableStateOf<RouterInfoModel?>(null)
    var umUsers by mutableStateOf<List<UmUserModel>>(emptyList())
    var umProfiles by mutableStateOf<List<UmProfileModel>>(emptyList())
    var pendingPrintVouchers by mutableStateOf<List<PrintableVoucher>>(emptyList())
    var pendingPrintProfile by mutableStateOf("200")
    var pendingPrintPrefix by mutableStateOf("")
    var pendingPrintHasPos by mutableStateOf(false)
    var preselectedAddProfile by mutableStateOf<String?>(null)
}

object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val UM_ADD = "um_add"
    const val UM_EXPIRED = "um_expired"
    const val UM_MANAGE = "um_manage"
    const val UM_SALES = "um_sales"
    const val UM_PROFILES = "um_profiles"
    const val LOCAL_ARCHIVE = "local_archive"
    const val PRINT_DESIGNER = "print_designer"
    const val POS = "pos"
    const val SLIDE_ACTIVE = "slide_active"
    const val SLIDE_DEVICES = "slide_devices"
    const val SLIDE_BINDING = "slide_binding"
    const val SLIDE_INFO = "slide_info"
    const val HOTSPOT_MENU = "hotspot_menu"
    const val BROADBAND_MENU = "broadband_menu"
}

@Composable
fun DiaNavGraph(
    sessionService: MikroTikV6SessionService,
    routerRepo: RouterOsV6Repository,
    coreRepo: CoreRepository
) {
    val nav = rememberNavController()
    val vm = remember { SharedSessionViewModel() }
    val goBackStepByStep: () -> Unit = { nav.popBackStack() }

    NavHost(navController = nav, startDestination = Routes.LOGIN) {
        composable(Routes.LOGIN) {
            LoginScreen(sessionService, routerRepo, coreRepo, vm) {
                nav.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } }
            }
        }
        composable(Routes.HOME) {
            HomeScreen(routerRepo, vm, onNavigate = { nav.navigate(it) }, onLogout = {
                sessionService.client.close()
                nav.navigate(Routes.LOGIN) { popUpTo(Routes.HOME) { inclusive = true } }
            })
        }
        composable(Routes.UM_ADD) {
            UmAddUsersScreen(sessionService, routerRepo, coreRepo, vm, onBack = goBackStepByStep) {
                nav.navigate(Routes.PRINT_DESIGNER)
            }
        }
        composable(Routes.UM_EXPIRED) {
            UmExpiredScreen(sessionService, routerRepo, coreRepo, vm, onBack = goBackStepByStep)
        }
        composable(Routes.UM_MANAGE) {
            UmManageCardsScreen(sessionService, routerRepo, coreRepo, vm, onBack = goBackStepByStep,
                onGoPrint = { nav.navigate(Routes.PRINT_DESIGNER) },
                onGoAdd = { nav.navigate(Routes.UM_ADD) }
            )
        }
        composable(Routes.UM_SALES) { UmSalesScreen(routerRepo, coreRepo, vm, onBack = goBackStepByStep) }
        composable(Routes.UM_PROFILES) { UmProfilesScreen(routerRepo, vm, onBack = goBackStepByStep) }
        composable(Routes.LOCAL_ARCHIVE) {
            LocalArchiveScreen(sessionService, routerRepo, coreRepo, vm, onBack = goBackStepByStep) {
                nav.navigate(Routes.PRINT_DESIGNER)
            }
        }
        composable(Routes.PRINT_DESIGNER) { PrintDesignerScreen(coreRepo, vm, onBack = goBackStepByStep) }
        composable(Routes.POS) { PosScreen(coreRepo, vm, onBack = goBackStepByStep) }
        composable(Routes.SLIDE_ACTIVE) { SlideActiveScreen(routerRepo, onBack = goBackStepByStep) }
        composable(Routes.SLIDE_DEVICES) { SlideDevicesScreen(routerRepo, onBack = goBackStepByStep) }
        composable(Routes.SLIDE_BINDING) { SlideBindingScreen(routerRepo, onBack = goBackStepByStep) }
        composable(Routes.SLIDE_INFO) { SlideInfoScreen(routerRepo, vm, onBack = goBackStepByStep) }
        composable(Routes.HOTSPOT_MENU) { HotspotScreen(routerRepo, onBack = goBackStepByStep) }
        composable(Routes.BROADBAND_MENU) { BroadbandScreen(routerRepo, coreRepo, vm, onBack = goBackStepByStep) }
    }
}