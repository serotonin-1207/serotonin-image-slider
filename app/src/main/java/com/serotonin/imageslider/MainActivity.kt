package com.serotonin.imageslider

import android.os.Bundle
import android.content.*
import android.os.Build
import android.Manifest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.serotonin.imageslider.navigation.SerotoninApp
import com.serotonin.imageslider.ui.AppViewModelFactory
import com.serotonin.imageslider.ui.theme.SerotoninTheme
import kotlinx.coroutines.launch
import com.serotonin.imageslider.scheduler.PlaybackScheduler
import kotlinx.coroutines.flow.first
import android.app.KeyguardManager
import android.view.WindowManager
import com.serotonin.imageslider.control.AppStatusNotifier
import com.serotonin.imageslider.control.AppOperations
import com.serotonin.imageslider.service.RemoteControlService
import com.serotonin.imageslider.control.SlideshowLauncher
import com.serotonin.imageslider.control.PlaybackModeController
import com.serotonin.imageslider.remote.SlideshowRemoteControl
import android.util.Log
import com.serotonin.imageslider.update.UpdateChecker
import com.serotonin.imageslider.update.UpdateCheckResult
import com.serotonin.imageslider.update.UpdateNotifier

class MainActivity : ComponentActivity() {
    private val stopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_STOP_SLIDESHOW) return
            // 앱을 완전히 닫는 것은 「모든 기능 종료」뿐이다.
            //
            // 시간표에 따른 정지(휴식 시작·종료 시각)에서 앱까지 닫으면, 휴식이 끝나
            // 다시 켜야 할 때 Android 가 백그라운드 화면 실행을 막는다(BAL_BLOCK).
            // 앱이 살아 있으면 "있던 것을 앞으로 가져오기"라서 권한 없이도 복귀한다.
            if (intent.getBooleanExtra(EXTRA_CLOSE_APP, false)) finish()
            else SlideshowRemoteControl.command(SlideshowRemoteControl.EXIT)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        // This is a kiosk-style app: restoring a stale nested navigation screen after
        // an update or process restart can hide the server/start controls. Settings and
        // playback state live in their repositories, so always rebuild navigation at home.
        super.onCreate(null)
        val container = (application as SerotoninApplication).container
        PlaybackModeController.sync(this)
        lifecycleScope.launch { container.folderRepository.verifyPersistedPermissions() }
        lifecycleScope.launch {
            container.settingsRepository.settings.collect {
                AppOperations.syncStatus(it.operationsEnabled)
                applyOrientation(it.landscapeOrientation)
                // 절전 방지는 이 서비스가 wake lock 으로 유지한다.
                // 무선 서버를 쓰지 않는 사람도 있으므로 설정이 켜져 있으면 여기서 확실히 띄운다.
                if (it.preventDeepSleep) runCatching {
                    ContextCompat.startForegroundService(
                        this@MainActivity,
                        Intent(this@MainActivity, RemoteControlService::class.java).setAction(RemoteControlService.ACTION_START),
                    )
                }
                RemoteControlService.refreshNotification(this@MainActivity)
                PlaybackScheduler(this@MainActivity).schedule(it)
                if (it.operationsEnabled) AppStatusNotifier.show(this@MainActivity, it) else AppStatusNotifier.cancel(this@MainActivity)
            }
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                lifecycleScope.launch { AppStatusNotifier.show(this@MainActivity, container.settingsRepository.settings.first()) }
                if (granted) checkForUpdateSilently()
            }.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            checkForUpdateSilently()
        }
        showApp(intent.getBooleanExtra(EXTRA_START_SLIDESHOW, false))
    }

    /** 자동 확인은 네트워크 오류나 GitHub 요청 제한을 사용자에게 띄우지 않는다. */
    private fun checkForUpdateSilently() {
        lifecycleScope.launch {
            val result = UpdateChecker.check()
            if (result is UpdateCheckResult.Available) {
                UpdateNotifier.notifyIfNew(this@MainActivity, result.release)
            }
        }
    }

    /**
     * 화면 방향을 설정대로 맞춘다. 홈·설정·슬라이드쇼 어느 화면에서나 같게 동작하도록
     * 화면마다 따로 두지 않고 여기 한 곳에서만 정한다.
     *
     * 끄면 `SCREEN_ORIENTATION_USER` 다. **태블릿의 자동 회전 스위치를 그대로 따르는 값**이라,
     * 자동 회전을 꺼 둔 사람의 화면이 제멋대로 돌아가지 않는다. `SENSOR` 는 그 스위치를
     * 무시하고 무조건 돌아가므로 쓰지 않는다.
     */
    private fun applyOrientation(landscapeLocked: Boolean) {
        val wanted = if (landscapeLocked) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER
        }
        if (requestedOrientation != wanted) requestedOrientation = wanted
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_SLIDESHOW, false)) showApp(true)
    }

    private fun showApp(startSlideshow: Boolean) {
        Log.i("SerotoninLaunch", "showApp startSlideshow=$startSlideshow mode=${PlaybackModeController.current(this)}")
        if (startSlideshow) {
            SlideshowLauncher.clearNotification(this)
            wakeAndShowOverLockScreen()
        } else {
            // 슬라이드쇼로 켜 둔 화면 유지를 반드시 해제한다.
            // 남겨 두면 휴식이나 종료 시각 뒤에도 화면이 계속 켜져 있다.
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val container = (application as SerotoninApplication).container
        setContent { SerotoninTheme { SerotoninApp(AppViewModelFactory(container), startSlideshow) } }
    }

    private fun wakeAndShowOverLockScreen() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    override fun onStart() { super.onStart(); ContextCompat.registerReceiver(this, stopReceiver, IntentFilter(ACTION_STOP_SLIDESHOW), ContextCompat.RECEIVER_NOT_EXPORTED) }
    override fun onStop() { unregisterReceiver(stopReceiver); super.onStop() }

    companion object {
        const val EXTRA_START_SLIDESHOW = "start_slideshow"
        const val ACTION_STOP_SLIDESHOW = "com.serotonin.imageslider.STOP_SLIDESHOW"

        /** true 면 앱까지 닫는다. 빠져 있으면 슬라이드쇼만 닫고 홈 화면으로 돌아간다. */
        const val EXTRA_CLOSE_APP = "close_app"
    }
}
