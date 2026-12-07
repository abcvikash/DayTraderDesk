package com.daytraderdesk.app.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.daytraderdesk.app.bridge.PythonSkillEngine

/**
 * Periodically runs `trader-alerts/alerts.py` and checks the 3:55 PM ET flatten window
 * so Android Doze/screen-off never silently misses stop, target, or pre-close flatten alerts.
 */
class IntradayAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val engine = PythonSkillEngine(applicationContext)
        val clocks = engine.fetchClocks()
        if (clocks.phase.contains("FLATTEN")) {
            pushAlert(
                "3:55 PM ET Flatten Window",
                "Intraday close approaching (${clocks.nyTime}). Review open intraday positions now."
            )
        }
        val symbol = inputData.getString("symbol") ?: return Result.success()
        val res = engine.runSkill("alerts", "quote $symbol --write")
        if (res.stdout.isNotBlank()) {
            pushAlert("Quote & Plan Check: $symbol", res.stdout.lines().lastOrNull() ?: res.stdout)
        }
        return Result.success()
    }

    private fun pushAlert(title: String, body: String) {
        val mgr = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "daytrader_intraday_alerts"
        val channel = NotificationChannel(
            channelId,
            "Intraday Price & Flatten Alerts",
            NotificationManager.IMPORTANCE_HIGH
        )
        mgr.createNotificationChannel(channel)

        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()

        mgr.notify(title.hashCode(), notif)
    }
}
