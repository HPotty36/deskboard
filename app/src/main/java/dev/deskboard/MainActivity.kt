package dev.deskboard

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.deskboard.ui.BoardScreen
import dev.deskboard.ui.SettingsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val app get() = application as BoardApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 책상에 세워 두고 계속 보는 화면이라 끄지 않는다
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val settings by app.store.settings.collectAsStateWithLifecycle()
            var inSettings by rememberSaveable { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            LaunchedEffect(settings.turn, inSettings) {
                requestedOrientation = when {
                    // 설정은 폰을 손에 들고 한다. 가로에서는 키보드가 화면을 거의 다 가린다.
                    inSettings -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    settings.turn == Turn.Wide -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    settings.turn == Turn.Tall -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    else -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                }
            }
            LaunchedEffect(inSettings) {
                showBars(inSettings)
                // 설정 화면에는 비밀 주소가 보이므로 화면 캡처와 최근 앱 미리보기에서 가린다. 개발용 빌드는 화면을 찍어 확인해야 해서 뺀다.
                if (inSettings && !BuildConfig.DEBUG) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            // 몇 달씩 켜 두는 앱이라 켤 때 한 번만 보면 새 버전을 영영 모른다. 확인 자체는 하루에 한 번만 나간다.
            LaunchedEffect(Unit) {
                while (true) {
                    app.updater.checkIfDue()
                    delay(60 * 60_000L)
                }
            }
            if (inSettings) {
                SettingsScreen(
                    initial = settings,
                    updater = app.updater,
                    installed = BuildConfig.VERSION_NAME,
                    onSave = {
                        app.store.save(it)
                        app.model.restart()
                        inSettings = false
                    },
                    onCancel = { inSettings = false },
                    onCheckUpdate = { scope.launch { app.updater.check() } },
                    onInstallUpdate = { scope.launch { app.updater.downloadAndInstall() } },
                )
            } else {
                // 뒤로 가기로 상황판이 닫히면 누가 다시 켤 때까지 런처 화면만 남는다
                BackHandler { }
                BoardScreen(app.model, settings, app.updater, onSettings = { inSettings = true })
            }
        }
    }

    /** 상황판에서는 상태 표시줄과 내비게이션 바를 숨긴다. 설정에서는 키보드와 뒤로 가기를 쓰므로 보인다. */
    private fun showBars(show: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, show)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) controller.show(WindowInsetsCompat.Type.systemBars()) else controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onStart() {
        super.onStart()
        app.model.start()
    }

    override fun onStop() {
        app.model.stop()
        super.onStop()
    }
}
