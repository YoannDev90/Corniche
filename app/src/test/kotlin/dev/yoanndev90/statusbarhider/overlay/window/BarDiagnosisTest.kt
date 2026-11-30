package dev.yoanndev90.statusbarhider.overlay.window

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * One test per gate: the order matters (a missing grant outranks the switch,
 * the switch outranks the blacklist), and the "nothing to report" cases are as
 * important as the findings - a healthy bar must not grow an explanation line.
 */
class BarDiagnosisTest {
	private val healthy =
		BarFacts(
			enabled = true,
			overlayAllowed = true,
			visible = true,
			suppressed = false,
			suppressedBy = null,
			locked = false,
			showOnLockScreen = true,
			screenOn = true,
			hideBarInApps = false,
			hiddenAppsEmpty = true,
			usageAccessGranted = true
		)

	@Test
	fun `a visible bar has nothing to report`() {
		assertNull(BarDiagnosis.blocking(healthy))
		assertNull(BarDiagnosis.advisory(healthy))
		assertNull(BarDiagnosis.diagnose(healthy))
	}

	@Test
	fun `a missing overlay grant outranks every other gate`() {
		val issue = BarDiagnosis.blocking(healthy.copy(overlayAllowed = false, enabled = false, visible = false))
		assertEquals(BarIssue.OverlayPermissionMissing, issue)
	}

	@Test
	fun `the switch is reported before the blacklist`() {
		val issue = BarDiagnosis.blocking(healthy.copy(enabled = false, suppressed = true, visible = false))
		assertEquals(BarIssue.Disabled, issue)
	}

	@Test
	fun `a blacklisted app is named`() {
		val issue =
			BarDiagnosis.blocking(
				healthy.copy(suppressed = true, suppressedBy = "com.example.browser", visible = false)
			)
		assertEquals(BarIssue.SuppressedByApp("com.example.browser"), issue)
	}

	@Test
	fun `an unnamed suppression still reports the suppression`() {
		assertEquals(
			BarIssue.SuppressedByApp(null),
			BarDiagnosis.blocking(healthy.copy(suppressed = true, visible = false))
		)
	}

	@Test
	fun `the keyguard hides the bar only while the lock-screen toggle is off`() {
		assertEquals(
			BarIssue.LockScreenShowsSystemBar,
			BarDiagnosis.blocking(healthy.copy(locked = true, showOnLockScreen = false, visible = false))
		)
		assertNull(BarDiagnosis.blocking(healthy.copy(locked = true)))
	}

	@Test
	fun `a screen that is off reports the screen, not the attachment`() {
		assertEquals(
			BarIssue.ScreenOff,
			BarDiagnosis.blocking(healthy.copy(screenOn = false, visible = false))
		)
	}

	@Test
	fun `an enabled bar that never attached is its own case`() {
		assertEquals(BarIssue.NotAttached, BarDiagnosis.blocking(healthy.copy(visible = false)))
	}

	@Test
	fun `the blacklist without usage access is advice, not a blocking reason`() {
		val inert = healthy.copy(hideBarInApps = true, hiddenAppsEmpty = false, usageAccessGranted = false)
		assertNull(BarDiagnosis.blocking(inert))
		assertEquals(BarIssue.UsageAccessMissing, BarDiagnosis.advisory(inert))
		assertEquals(BarIssue.UsageAccessMissing, BarDiagnosis.diagnose(inert))
	}

	@Test
	fun `the blacklist advice needs the feature, the list and the missing grant`() {
		assertNull(BarDiagnosis.advisory(healthy.copy(hideBarInApps = false, hiddenAppsEmpty = false, usageAccessGranted = false)))
		assertNull(BarDiagnosis.advisory(healthy.copy(hideBarInApps = true, hiddenAppsEmpty = true, usageAccessGranted = false)))
		assertNull(BarDiagnosis.advisory(healthy.copy(hideBarInApps = true, hiddenAppsEmpty = false, usageAccessGranted = true)))
	}

	@Test
	fun `a blocking reason outranks the advice`() {
		val issue =
			BarDiagnosis.diagnose(
				healthy.copy(
					enabled = false,
					visible = false,
					hideBarInApps = true,
					hiddenAppsEmpty = false,
					usageAccessGranted = false
				)
			)
		assertEquals(BarIssue.Disabled, issue)
	}
}
