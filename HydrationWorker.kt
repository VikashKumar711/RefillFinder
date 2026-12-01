package com.example.myapplication

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import java.util.concurrent.TimeUnit

object NotificationHelper {
    const val HYDRATION_CHANNEL_ID = "hydration_reminder_channel"
    const val ADMIN_ALERT_CHANNEL_ID = "admin_broken_alert_channel"
    private const val HYDRATION_WORK_NAME = "hourly_hydration_reminder_work"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val hydrationChannel = NotificationChannel(
                HYDRATION_CHANNEL_ID,
                "Hourly Water Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminds you every hour to drink 100ml–200ml of water"
            }

            val adminChannel = NotificationChannel(
                ADMIN_ALERT_CHANNEL_ID,
                "Broken Water Refiller Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts admin when a campus water refiller is reported broken"
            }

            manager.createNotificationChannel(hydrationChannel)
            manager.createNotificationChannel(adminChannel)
        }
    }

    fun showHydrationNotification(context: Context, sipAmountMl: Int) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val notification = NotificationCompat.Builder(context, HYDRATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Time to Hydrate! 💧")
            .setContentText("Drink ${sipAmountMl}ml of water now to stay on track with your daily goal.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(1001, notification)
    }

    fun showAdminBrokenAlertNotification(
        context: Context,
        title: String,
        message: String
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val notification = NotificationCompat.Builder(context, ADMIN_ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context)
            .notify((System.currentTimeMillis() % 100000).toInt(), notification)
    }

    fun scheduleHourlyHydrationReminder(context: Context, sipAmountMl: Int) {
        ensureChannels(context)
        val inputData = workDataOf(HydrationReminderWorker.KEY_SIP_AMOUNT_ML to sipAmountMl)

        val request = PeriodicWorkRequestBuilder<HydrationReminderWorker>(1, TimeUnit.HOURS)
            .setInputData(inputData)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            HYDRATION_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelHourlyHydrationReminder(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(HYDRATION_WORK_NAME)
    }

    private fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}

class HydrationReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {

    override fun doWork(): Result {
        val sipMl = inputData.getInt(KEY_SIP_AMOUNT_ML, 150)
        NotificationHelper.showHydrationNotification(applicationContext, sipMl)
        return Result.success()
    }

    companion object {
        const val KEY_SIP_AMOUNT_ML = "sip_amount_ml"
    }
}

fun openGoogleMapsWalkingDirections(
    context: Context,
    originLat: Double,
    originLng: Double,
    destLat: Double,
    destLng: Double
) {
    val mapsUri = Uri.parse(
        "https://www.google.com/maps/dir/?api=1&origin=$originLat,$originLng&destination=$destLat,$destLng&travelmode=walking"
    )
    val mapIntent = Intent(Intent.ACTION_VIEW, mapsUri).apply {
        setPackage("com.google.android.apps.maps")
    }

    try {
        context.startActivity(mapIntent)
    } catch (_: Exception) {
        context.startActivity(Intent(Intent.ACTION_VIEW, mapsUri))
    }
}
