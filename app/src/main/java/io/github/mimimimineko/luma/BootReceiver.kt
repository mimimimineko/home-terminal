package io.github.mimimimineko.luma

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings as SystemSettings
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 端末の再起動やアプリの更新のあとに画面を開く。「他のアプリの上に重ねて表示」の許可がいる。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!SystemSettings.canDrawOverlays(context)) return
        val app = context.applicationContext as LumaApp
        val pending = goAsync()
        app.scope.launch {
            try {
                if (app.config.filterNotNull().first().settings.startOnBoot) {
                    app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } finally {
                pending.finish()
            }
        }
    }
}
