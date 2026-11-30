package dev.yoanndev90.statusbarhider

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import dev.yoanndev90.statusbarhider.core.command.ShellRunner
import dev.yoanndev90.statusbarhider.core.log.LogStore
import dev.yoanndev90.statusbarhider.core.notif.ShizukuWatch
import dev.yoanndev90.statusbarhider.core.watcher.SystemUiWatcher
import dev.yoanndev90.statusbarhider.hide.HideInteractor
import dev.yoanndev90.statusbarhider.ui.shell.MainScreen
import dev.yoanndev90.statusbarhider.ui.theme.StatusBarHiderTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
	companion object {
		private const val TAG = "MainActivity"
	}

	private val notificationsPermission =
		registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
			// A denial is fine (the service still runs); the grant only stops
			// this from being asked again on the next launch.
			if (!granted) Log.d(TAG, "POST_NOTIFICATIONS denied - FGS notification suppressed")
		}

	private val bluetoothPermission =
		registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
			// Same contract as notifications: a denial keeps the generic
			// Bluetooth glyph, the grant enables per-device icons.
			if (!granted) Log.d(TAG, "BLUETOOTH_CONNECT denied - generic Bluetooth icon kept")
		}

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		enableEdgeToEdge()
		// Persisted lines (from a previous run, or a boot auto-hide) are shown too.
		LogStore.ensureLoadedAsync(this)
		SystemUiWatcher.start(this, this)
		// The hide outlives the app: warn if the binder it depends on dies.
		ShizukuWatch.start(this)
		setContent {
			StatusBarHiderTheme {
				MainScreen()
			}
		}
		requestNotificationPermissionIfNeeded()
		requestBluetoothPermissionIfNeeded()
	}

	override fun onResume() {
		super.onResume()
		repairHideAfterUnlock()
	}

	/**
	 * A third-party app's own `send-disable-flag` can replace our record shortly
	 * after unlock (docs/limitations.md). The overlay service repairs that from
	 * ACTION_USER_PRESENT, but only while the custom bar runs; opening the app is
	 * the other moment the user sees the state, so repair it here too - one
	 * `dumpsys` read, and a re-apply only when our flags are actually gone.
	 */
	private fun repairHideAfterUnlock() {
		if (!HideInteractor.isHidden(this)) return
		if (!ShellRunner.granted()) return
		lifecycleScope.launch {
			if (HideInteractor.isApplied(this@MainActivity)) return@launch
			// On the process scope: leaving the app must not cancel a sequence
			// half-way through.
			HideInteractor.hideLogged(application, hide = true, label = "Re-applying hide after unlock...")
		}
	}

	override fun onDestroy() {
		// The watcher belongs to the process, not the Activity: only detach when
		// the app is really going away, not on a configuration change.
		if (isFinishing) {
			SystemUiWatcher.stop(this)
		}
		super.onDestroy()
	}

	/**
	 * The overlay runs as a foreground service: without POST_NOTIFICATIONS its
	 * "custom bar active" notification is silently suppressed on API 33+.
	 * The result arrives through [notificationsPermission] - the old
	 * `requestPermissions` overload had no callback here, so a denial was
	 * thrown away and the dialog reappeared on every launch.
	 */
	private fun requestNotificationPermissionIfNeeded() {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
		if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
		notificationsPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
	}

	/**
	 * Per-device Bluetooth icons need the connected device list, which
	 * Android 12 gates behind BLUETOOTH_CONNECT. A denial is harmless: the
	 * overlay keeps the generic Bluetooth glyph.
	 */
	private fun requestBluetoothPermissionIfNeeded() {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
		if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) return
		bluetoothPermission.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
	}
}
