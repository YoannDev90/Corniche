package dev.yoanndev90.statusbarhider.core.notif

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.yoanndev90.statusbarhider.MainActivity
import dev.yoanndev90.statusbarhider.R
import dev.yoanndev90.statusbarhider.core.log.LogStore
import dev.yoanndev90.statusbarhider.data.ShizukuRepository
import dev.yoanndev90.statusbarhider.data.ShizukuState
import dev.yoanndev90.statusbarhider.hide.HideInteractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Warns the user when the Shizuku binder dies while the system status bar is
 * hidden: restoring needs Shizuku, so until it is back there is no status bar
 * and no way to bring it back from the app. Nothing else in the app can say
 * that - the tile, the widget and Home all need the same grant to act.
 *
 * Registered once per process by every component that can be alive while the
 * hide is in force (the Activity and the overlay service). A process that is
 * not running cannot warn, which is the one gap this cannot close.
 */
object ShizukuWatch {
	private const val TAG = "ShizukuWatch"
	private const val CHANNEL_ID = "alerts"
	private const val NOTIFICATION_ID = 0x5A1D

	private val started = AtomicBoolean(false)
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

	fun start(context: Context) {
		if (!started.compareAndSet(false, true)) return
		val app = context.applicationContext
		scope.launch {
			val repo = ShizukuRepository.getInstance()
			// Seeded, not replayed: a device that boots with Shizuku off must not
			// warn about a hide the reboot already cleared.
			var previous = repo.state.value
			repo.state.collect { next ->
				if (shouldWarn(previous, next, HideInteractor.isHidden(app))) post(app)
				if (next != ShizukuState.NOT_RUNNING) cancel(app)
				previous = next
			}
		}
	}

	/** A binder that was running and died, while the bar is meant to be hidden. */
	internal fun shouldWarn(
		previous: ShizukuState,
		next: ShizukuState,
		hidden: Boolean
	): Boolean = previous != ShizukuState.NOT_RUNNING && next == ShizukuState.NOT_RUNNING && hidden

	private fun post(app: Context) {
		try {
			val nm = app.getSystemService(NotificationManager::class.java) ?: return
			if (nm.getNotificationChannel(CHANNEL_ID) == null) {
				nm.createNotificationChannel(
					NotificationChannel(
						CHANNEL_ID,
						app.getString(R.string.shizuku_dead_channel),
						NotificationManager.IMPORTANCE_DEFAULT
					)
				)
			}
			val contentIntent =
				PendingIntent.getActivity(
					app,
					0,
					Intent(app, MainActivity::class.java),
					PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
				)
			val notification =
				Notification
					.Builder(app, CHANNEL_ID)
					.setSmallIcon(R.drawable.ic_adb)
					.setContentTitle(app.getString(R.string.shizuku_dead_title))
					.setContentText(app.getString(R.string.shizuku_dead_text))
					.setContentIntent(contentIntent)
					.setAutoCancel(true)
					.build()
			nm.notify(NOTIFICATION_ID, notification)
			LogStore.append(app, "Shizuku stopped while the status bar is hidden - restore needs it back")
		} catch (e: Exception) {
			Log.w(TAG, "Cannot post the Shizuku warning", e)
		}
	}

	private fun cancel(app: Context) {
		try {
			app.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
		} catch (e: Exception) {
			Log.w(TAG, "Cannot clear the Shizuku warning", e)
		}
	}
}
