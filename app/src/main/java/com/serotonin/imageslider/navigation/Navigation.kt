package com.serotonin.imageslider.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.serotonin.imageslider.core.util.RequiredPermissions
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.serotonin.imageslider.domain.model.MediaType
import com.serotonin.imageslider.remote.SlideshowRemoteControl
import com.serotonin.imageslider.ui.*

private object Route {
    const val HOME = "home"
    const val PHOTO_FOLDERS = "photoFolders"
    const val MUSIC_FOLDERS = "musicFolders"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val MANUAL = "manual"
    const val SLIDESHOW = "slideshow"
    const val PERMISSION_SETUP = "permissionSetup"
}

/**
 * 권한 안내를 이번 실행에서 이미 띄웠는지.
 *
 * 화면 회전이나 화면 재구성마다 다시 튀어나오면 성가시므로 한 번만 띄운다.
 * 앱을 새로 켜면 다시 검사한다. 사용자가 건너뛰어도 홈 화면 경고 카드는 그대로 남는다.
 */
private var permissionSetupShown = false

@Composable
fun SerotoninApp(factory: AppViewModelFactory, startSlideshow: Boolean = false) {
    val nav = rememberNavController()
    val context = LocalContext.current
    // 홈으로 되돌리기와 권한 안내 띄우기를 **한 효과 안에서 순서대로** 처리한다.
    //
    // 예전에는 둘을 따로 두었는데, 권한 화면으로 이동하자마자 다른 효과가
    // "지금 홈이 아니네" 하고 홈으로 되돌려 버려 **안내 화면이 한 번도 뜨지 않았다.**
    // 새로 설치한 사람이 가장 먼저 봐야 할 화면이라 조용히 사라지면 안 된다.
    LaunchedEffect(startSlideshow) {
        // 예약으로 슬라이드쇼를 켜는 중이면 사진을 가리면 안 되므로 아무것도 하지 않는다.
        if (startSlideshow) return@LaunchedEffect
        if (nav.currentDestination?.route != Route.HOME) {
            nav.navigate(Route.HOME) { popUpTo(nav.graph.id) { inclusive = true } }
        }
        if (!permissionSetupShown && !RequiredPermissions.allGranted(context)) {
            permissionSetupShown = true
            nav.navigate(Route.PERMISSION_SETUP)
        }
    }
    // 시간표에 따른 정지는 앱을 닫지 않고 슬라이드쇼만 닫는다.
    // 앱이 살아 있어야 휴식이 끝났을 때 Android 의 백그라운드 실행 제한에 걸리지 않는다.
    LaunchedEffect(Unit) {
        SlideshowRemoteControl.commands.collect { command ->
            if (command == SlideshowRemoteControl.EXIT && nav.currentDestination?.route == Route.SLIDESHOW) {
                nav.navigate(Route.HOME) {
                    popUpTo(Route.SLIDESHOW) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }
    NavHost(navController = nav, startDestination = if (startSlideshow) Route.SLIDESHOW else Route.HOME) {
        composable(Route.HOME) {
            HomeScreen(
                viewModel = viewModel(factory = factory),
                onPhotoFolders = { nav.navigate(Route.PHOTO_FOLDERS) },
                onMusicFolders = { nav.navigate(Route.MUSIC_FOLDERS) },
                onSettings = { nav.navigate(Route.SETTINGS) },
                onAbout = { nav.navigate(Route.ABOUT) },
                onManual = { nav.navigate(Route.MANUAL) },
                onSlideshow = { nav.navigate(Route.SLIDESHOW) },
                onPermissionSetup = { nav.navigate(Route.PERMISSION_SETUP) },
            )
        }
        composable(Route.PERMISSION_SETUP) {
            PermissionSetupScreen(onDone = { nav.popBackStack(Route.HOME, inclusive = false) })
        }
        composable(Route.PHOTO_FOLDERS) {
            FolderScreen(MediaType.PHOTO, viewModel(factory = factory.folder(MediaType.PHOTO)), nav::popBackStack)
        }
        composable(Route.MUSIC_FOLDERS) {
            FolderScreen(MediaType.MUSIC, viewModel(factory = factory.folder(MediaType.MUSIC)), nav::popBackStack)
        }
        composable(Route.SETTINGS) {
            SettingsScreen(viewModel(factory = factory), nav::popBackStack)
        }
        composable(Route.ABOUT) { AboutScreen(nav::popBackStack) }
        composable(Route.MANUAL) { ManualScreen(nav::popBackStack) }
        composable(Route.SLIDESHOW) {
            SlideshowScreen(viewModel(factory = factory)) {
                nav.navigate(Route.HOME) {
                    popUpTo(Route.SLIDESHOW) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }
}
