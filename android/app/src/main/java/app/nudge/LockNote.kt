package app.nudge

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

/** Lock-screen and fallback delivery: a reminder notification whose full-screen intent opens the note over the lock screen. */
object Notifier {
    private const val CHANNEL = "nudges"
    private const val NOTE_ID = 7
    const val EXTRA_ID = "id"
    const val EXTRA_WHO = "who"

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    fun canNotify(c: Context) = nm(c).areNotificationsEnabled()

    fun activeId(c: Context): String? =
        nm(c).activeNotifications.firstOrNull { it.id == NOTE_ID }?.notification?.extras?.getString(EXTRA_ID)

    fun cancel(c: Context) = nm(c).cancel(NOTE_ID)

    fun post(c: Context, r: Reminder): Boolean {
        if (!canNotify(c)) return false
        nm(c).createNotificationChannel(
            NotificationChannel(CHANNEL, "Nudges", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Your notes, popping up at random"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        val who = Characters.resolve(r.character)
        val open = PendingIntent.getActivity(
            c, 1,
            Intent(c, LockNoteActivity::class.java).putExtra(EXTRA_ID, r.id).putExtra(EXTRA_WHO, who)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cleared = PendingIntent.getBroadcast(
            c, 2, Intent(c, NoteClearedReceiver::class.java).putExtra(EXTRA_ID, r.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${Characters.name(who)} has a note for you")
            .setContentText(r.text)
            .setStyle(Notification.BigTextStyle().bigText(r.text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setDeleteIntent(cleared)
            .setFullScreenIntent(open, true)
            .addExtras(Bundle().apply { putString(EXTRA_ID, r.id) })
            .build()
        nm(c).notify(NOTE_ID, n)
        return true
    }
}

/** Swiping the notification away counts as seeing the note. */
class NoteClearedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra(Notifier.EXTRA_ID)?.let { Delivery.onDismissed(context.applicationContext, it) }
    }
}

/** The note over the lock screen (or over whatever is open), with the rest blurred. Only tapping the note closes it. */
class LockNoteActivity : ComponentActivity() {
    companion object {
        var showing = false
            private set
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        if (Build.VERSION.SDK_INT >= 31 && windowManager.isCrossWindowBlurEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = 60; dimAmount = 0.25f }
        } else {
            window.setDimAmount(0.45f)
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {}
        })

        val r = intent.getStringExtra(Notifier.EXTRA_ID)?.let { ReminderStore.get(this, it) }
        if (r == null) {
            Notifier.cancel(this)
            finish()
            return
        }
        showing = true
        val who = intent.getStringExtra(Notifier.EXTRA_WHO) ?: r.character
        setContentView(NoteView(this, r.text, who, onGone = {
            Notifier.cancel(this)
            Delivery.onDismissed(applicationContext, r.id)
            finish()
            overridePendingTransition(0, 0)
        }, onOpen = {
            getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = MainActivity.openNotes(applicationContext)
            })
        }))
    }

    override fun onDestroy() {
        showing = false
        super.onDestroy()
    }
}
