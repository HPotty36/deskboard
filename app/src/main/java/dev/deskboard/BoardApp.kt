package dev.deskboard

import android.app.Application
import dev.deskboard.update.Updater
import dev.deskboard.update.installApk
import dev.deskboard.update.verifyUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

class BoardApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var store: Store
        private set
    lateinit var model: BoardModel
        private set
    lateinit var updater: Updater
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        model = BoardModel(store, scope)
        updater = Updater(
            installed = BuildConfig.VERSION_NAME,
            enabled = !BuildConfig.DEBUG,
            dir = File(cacheDir, "update"),
            verify = { verifyUpdate(this, it) },
            install = { installApk(this, it) },
            lastCheck = { store.lastUpdateCheck },
            saveLastCheck = { store.lastUpdateCheck = it },
        )
    }
}
