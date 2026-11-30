package dev.yoanndev90.statusbarhider.core.log

import java.io.File

/**
 * The on-disk half of [LogStore]: one line appended per log call, and a full
 * rewrite only when the file has grown well past the in-memory cap.
 *
 * Rewriting the whole history per line made every log call O(history) on disk;
 * appending is O(1) and the trim amortizes to one rewrite per [LogStore] cap.
 * Not thread-safe: [LogStore] owns it on a single IO lane.
 */
internal class LogFile(
	private val file: File
) {
	/** Lines in the file, as far as this process knows. */
	var lineCount: Int = 0
		private set

	/** Reads the stored lines (blank ones dropped) and records the count. */
	fun read(): List<String> {
		val lines =
			if (file.isFile) {
				file
					.readText()
					.lineSequence()
					.filter { it.isNotEmpty() }
					.toList()
			} else {
				emptyList()
			}
		lineCount = lines.size
		return lines
	}

	/** Appends one line; the parent directory is created when missing. */
	fun append(line: String) {
		file.parentFile?.mkdirs()
		file.appendText(line + "\n")
		lineCount++
	}

	/** Replaces the file with [lines] (the trim). */
	fun rewrite(lines: List<String>) {
		file.parentFile?.mkdirs()
		file.writeText(lines.joinToString("\n") + "\n")
		lineCount = lines.size
	}
}
