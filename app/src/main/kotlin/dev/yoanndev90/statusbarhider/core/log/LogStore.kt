package dev.yoanndev90.statusbarhider.core.log

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale

/**
 * Bounded, timestamped in-app log.
 *
 * The same lines are mirrored to `cache/logs/statusbarhider.log` so the history
 * survives process death (boot-time failures would otherwise only be in logcat,
 * which the user may not be able to read) and can be shared as a file.
 */
object LogStore {
	private const val TAG = "LogStore"
	private const val MAX_LINES = 500

	/**
	 * The file may hold twice the in-memory cap before it is rewritten: trimming
	 * per line would put back the O(history) write that appending removes.
	 */
	private const val TRIM_AT_LINES = MAX_LINES * 2
	private const val FILE_NAME = "statusbarhider.log"

	private val lock = Any()
	private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

	// One lane: the mirror rewrites the whole file, so writes must not race
	// each other. Nothing here ever runs on a caller's thread.
	private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
	private val onceKeys = Collections.synchronizedSet(mutableSetOf<String>())

	private val _lines = MutableStateFlow<List<String>>(emptyList())
	val lines: StateFlow<List<String>> = _lines.asStateFlow()

	/** The mirror file, created on first use; guarded by [lock] while it is created. */
	@Volatile
	private var logFile: LogFile? = null

	/**
	 * Appends a line (prefixed with the time) and mirrors it to the log file.
	 *
	 * The caller only ever touches memory: UI callers append from the main
	 * thread (selectOem, setOverlayEnabled...), and the disk half - loading a
	 * previous session and appending one line - belongs to [ioScope], a single
	 * lane, so appends cannot interleave and only an occasional trim rewrites
	 * the file.
	 */
	fun append(
		context: Context,
		line: String
	) {
		val app = context.applicationContext
		val stamped =
			synchronized(lock) {
				// timeFormat is a shared SimpleDateFormat and append() is reached
				// from both the main thread and Dispatchers.IO: format under the lock.
				val next = "${timeFormat.format(Date())} $line"
				val lines = _lines.value + next
				_lines.value = if (lines.size > MAX_LINES) lines.takeLast(MAX_LINES) else lines
				next
			}
		ioScope.launch {
			val file = synchronized(lock) { ensureLoadedLocked(app) }
			try {
				file.append(stamped)
				if (file.lineCount > TRIM_AT_LINES) file.rewrite(synchronized(lock) { _lines.value })
			} catch (e: Exception) {
				Log.w(TAG, "Failed to write log file", e)
			}
		}
	}

	/**
	 * Like [append], but drops repeats of [key]. Polling call sites rethrow
	 * the same failure every cycle, and every accepted line touches the file,
	 * so repeating would only churn it.
	 */
	fun appendOnce(
		context: Context,
		key: String,
		line: String
	) {
		if (onceKeys.add(key)) append(context, line)
	}

	/** Reloads the persisted lines into [lines] (no-op once loaded). */
	fun ensureLoaded(context: Context) {
		synchronized(lock) { ensureLoadedLocked(context) }
	}

	/**
	 * Same load, off the caller's thread. Startup and ViewModel construction
	 * are main-thread entry points: reading the whole file there is a StrictMode
	 * disk violation and startup jank for no benefit - [lines] just fills in a
	 * moment later.
	 */
	fun ensureLoadedAsync(context: Context) {
		val app = context.applicationContext
		ioScope.launch { synchronized(lock) { ensureLoadedLocked(app) } }
	}

	/** [Intent] sharing the log file, or null when it could not be built. */
	fun shareIntent(context: Context): Intent? =
		try {
			ensureLoaded(context)
			val uri =
				FileProvider.getUriForFile(
					context,
					"${context.packageName}.fileprovider",
					file(context)
				)
			Intent(Intent.ACTION_SEND).apply {
				type = "text/plain"
				putExtra(Intent.EXTRA_STREAM, uri)
				addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
			}
		} catch (e: Exception) {
			Log.w(TAG, "Failed to build share intent", e)
			null
		}

	/** The backing file (exists even when empty, so sharing always has a target). */
	fun file(context: Context): File = File(dir(context), FILE_NAME)

	private fun dir(context: Context): File = File(context.cacheDir, "logs")

	private fun ensureLoadedLocked(context: Context): LogFile {
		logFile?.let { return it }
		val file = LogFile(file(context))
		logFile = file
		val stored =
			try {
				file.read()
			} catch (e: Exception) {
				Log.w(TAG, "Failed to read log file", e)
				emptyList()
			}
		_lines.value = if (stored.size > MAX_LINES) stored.takeLast(MAX_LINES) else stored
		// A file left oversized by an older build is trimmed once, here.
		if (stored.size > MAX_LINES) {
			try {
				file.rewrite(_lines.value)
			} catch (e: Exception) {
				Log.w(TAG, "Failed to trim log file", e)
			}
		}
		return file
	}
}
