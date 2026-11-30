package dev.yoanndev90.statusbarhider.core.notif

import dev.yoanndev90.statusbarhider.data.ShizukuState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The warning is only worth a notification when a binder that *was* working
 * died: the app also sees NOT_RUNNING at start-up (Shizuku not started yet),
 * and a reboot clears the flags anyway, so that case must stay silent.
 */
class ShizukuWatchTest {
	@Test
	fun `a running binder that dies while hidden warns`() {
		assertTrue(ShizukuWatch.shouldWarn(ShizukuState.READY, ShizukuState.NOT_RUNNING, hidden = true))
		assertTrue(ShizukuWatch.shouldWarn(ShizukuState.NOT_GRANTED, ShizukuState.NOT_RUNNING, hidden = true))
	}

	@Test
	fun `nothing to restore means no warning`() {
		assertFalse(ShizukuWatch.shouldWarn(ShizukuState.READY, ShizukuState.NOT_RUNNING, hidden = false))
	}

	@Test
	fun `a binder that was never up is not a death`() {
		assertFalse(ShizukuWatch.shouldWarn(ShizukuState.NOT_RUNNING, ShizukuState.NOT_RUNNING, hidden = true))
	}

	@Test
	fun `a binder that comes back is not a death`() {
		assertFalse(ShizukuWatch.shouldWarn(ShizukuState.NOT_RUNNING, ShizukuState.READY, hidden = true))
		assertFalse(ShizukuWatch.shouldWarn(ShizukuState.READY, ShizukuState.NOT_GRANTED, hidden = true))
	}
}
