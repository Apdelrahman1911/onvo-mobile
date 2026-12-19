package me.onvo.platform.push

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Background alerts are displayed by FCM. Foreground alerts use the same launch extras. */
class OnvoMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        IncomingTokenChannel.flow.tryEmit(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val content = message.notification ?: return
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launch.action = Intent.ACTION_MAIN
        launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        message.data.forEach { (key, value) -> launch.putExtra(key, value) }
        val id = (message.messageId ?: message.data.toString()).hashCode()
        val tap = PendingIntent.getActivity(this, id, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val manager = getSystemService(NotificationManager::class.java)
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            val channel = "onvo_activity"
            manager.createNotificationChannel(NotificationChannel(channel, "ONVO", NotificationManager.IMPORTANCE_DEFAULT))
            Notification.Builder(this, channel)
        } else Notification.Builder(this)
        manager.notify(id, builder.setContentTitle(content.title).setContentText(content.body)
            .setSmallIcon(android.R.drawable.ic_dialog_email).setContentIntent(tap)
            .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build())
    }
}
