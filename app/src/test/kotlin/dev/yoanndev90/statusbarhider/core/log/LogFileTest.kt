package dev.yoanndev90.statusbarhider.core.log

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The append/trim half of the log, against a real temp file. */
class LogFileTest {
	private lateinit var dir: File

	@Before
	fun setUp() {
		dir = Files.createTempDirectory("logfile-test").toFile()
	}

	@After
	fun tearDown() {
		dir.deleteRecursively()
	}

	private fun logFile(name: String = "statusbarhider.log") = LogFile(File(dir, name))

	@Test
	fun `a missing file reads as empty`() {
		val file = logFile()
		assertEquals(emptyList<String>(), file.read())
		assertEquals(0, file.lineCount)
	}

	@Test
	fun `appends keep one line per call and count them`() {
		val file = logFile()
		file.read()
		file.append("10:00:00 one")
		file.append("10:00:01 two")
		assertEquals(2, file.lineCount)
		assertEquals(listOf("10:00:00 one", "10:00:01 two"), logFile().read())
	}

	@Test
	fun `a rewrite replaces the file and resets the count`() {
		val file = logFile()
		file.read()
		repeat(5) { file.append("line $it") }
		file.rewrite(listOf("kept"))
		assertEquals(1, file.lineCount)
		assertEquals(listOf("kept"), logFile().read())
	}

	@Test
	fun `blank stored lines are ignored`() {
		File(dir, "statusbarhider.log").writeText("a\n\nb\n")
		assertEquals(listOf("a", "b"), logFile().read())
	}

	@Test
	fun `appending creates the parent directory`() {
		val file = logFile("nested/deeper/statusbarhider.log")
		file.read()
		file.append("x")
		assertTrue(File(dir, "nested/deeper/statusbarhider.log").isFile)
	}
}
