package dev.yoanndev90.statusbarhider.overlay.window

import dev.yoanndev90.statusbarhider.core.settings.OverlayPrefs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one rule both overlay hosts share. The service-side wiring (window
 * attachment, the a11y shade exception) is covered by device checks; this pins
 * the decision itself, including the `enabled` gate the regular host missed.
 */
class BarVisibilityTest {
	private val on = OverlayPrefs().copy(enabled = true)

	@Test
	fun `the master switch keeps the bar down even when nothing else hides it`() {
		assertFalse(barVisible(OverlayPrefs().copy(enabled = false), locked = false, suppressed = false))
		assertTrue(barVisible(on, locked = false, suppressed = false))
	}

	@Test
	fun `a blacklisted app hides the bar`() {
		assertFalse(barVisible(on, locked = false, suppressed = true))
	}

	@Test
	fun `the keyguard hides the bar only while the lock-screen toggle is off`() {
		assertFalse(barVisible(on.copy(showOnLockScreen = false), locked = true, suppressed = false))
		assertTrue(barVisible(on.copy(showOnLockScreen = true), locked = true, suppressed = false))
		// The toggle is about the keyguard only: unlocked, it changes nothing.
		assertTrue(barVisible(on.copy(showOnLockScreen = false), locked = false, suppressed = false))
	}

	@Test
	fun `suppression wins over the lock-screen toggle`() {
		assertFalse(barVisible(on.copy(showOnLockScreen = true), locked = true, suppressed = true))
	}
}
