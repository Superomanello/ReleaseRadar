package ru.releaseradar

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate

object Notifier {

    private const val CHANNEL_RELEASES = "releases"
    private const val CHANNEL_STATUS = "status"

    private const val ID_RELEASES = 1001
    private const val ID_CHECK_FAILED = 1002
    private const val ID_IMPORT_FAILED = 1003
    private const val ID_CHECK_POSTPONED = 1004

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val res = Locales.wrap(context)

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RELEASES,
                res.getString(R.string.notification_channel_releases),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = res.getString(R.string.notification_channel_releases_desc)
                setShowBadge(true)
            }
        )

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STATUS,
                res.getString(R.string.notification_channel_status),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = res.getString(R.string.notification_channel_status_desc)
            }
        )
    }

    fun notifyReleases(context: Context, releases: List<Release>) {
        if (releases.isEmpty()) return
        ensureChannels(context)
        if (!canNotify(context)) return
        val res = Locales.wrap(context)

        val today = LocalDate.now().toString()
        val lines = releases
            .sortedByDescending { it.date ?: "" }
            .take(12)
            .map { release ->
                val prefix = if (release.date != null && release.date > today) {
                    res.getString(R.string.notification_soon_prefix)
                } else {
                    ""
                }
                val date = release.date?.let { " ($it)" } ?: ""
                "$prefix${release.artist} - ${release.title}$date"
            }

        val title = if (releases.size == 1) {
            res.getString(R.string.notification_new_one)
        } else {
            res.getString(R.string.notification_new_many, releases.size)
        }

        post(context, CHANNEL_RELEASES, ID_RELEASES, title, lines, badgeCount = releases.size)
    }

    fun notifyCheckFailed(
        context: Context,
        failedNames: List<String>,
        total: Int,
        generic: Boolean
    ) {
        ensureChannels(context)
        if (!canNotify(context)) return
        val res = Locales.wrap(context)

        val nameList = failedNames.distinct().take(10)
        val text = if (generic || nameList.isEmpty()) {
            res.getString(R.string.notification_check_failed_generic)
        } else {
            res.resources.getQuantityString(
                R.plurals.notification_check_failed,
                nameList.size,
                nameList.size
            )
        }

        val lines = if (generic || nameList.isEmpty()) {
            listOf(res.getString(R.string.notification_check_failed_generic))
        } else {
            nameList
        }

        post(
            context,
            CHANNEL_STATUS,
            ID_CHECK_FAILED,
            res.getString(R.string.notification_check_failed_title),
            lines,
            text
        )
    }

    /** Проверка отложена: нет сети, повторим через час. */
    fun notifyCheckPostponed(context: Context) {
        ensureChannels(context)
        if (!canNotify(context)) return
        val res = Locales.wrap(context)

        post(
            context,
            CHANNEL_STATUS,
            ID_CHECK_POSTPONED,
            res.getString(R.string.notification_check_postponed_title),
            listOf(res.getString(R.string.notification_check_postponed_text))
        )
    }

    fun notifyImportFailed(context: Context, added: Int, notFound: List<String>) {
        if (notFound.isEmpty()) return
        ensureChannels(context)
        if (!canNotify(context)) return
        val res = Locales.wrap(context)

        val names = notFound.distinct().take(10)
        val summary = res.resources.getQuantityString(
            R.plurals.notification_import_failed,
            names.size,
            names.size
        )

        post(
            context,
            CHANNEL_STATUS,
            ID_IMPORT_FAILED,
            res.getString(R.string.notification_import_failed_title),
            names,
            summary
        )
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun post(
        context: Context,
        channel: String,
        id: Int,
        title: String,
        lines: List<String>,
        text: String = lines.firstOrNull() ?: "",
        badgeCount: Int = 0
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val inbox = NotificationCompat.InboxStyle()
        lines.forEach { line -> inbox.addLine(line) }

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(inbox)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setNumber(badgeCount)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)

        NotificationManagerCompat.from(context).notify(id, builder.build())
    }
}
