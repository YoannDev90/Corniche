package dev.yoanndev90.statusbarhider.overlay.poll

import dev.yoanndev90.statusbarhider.core.settings.OverlayPrefs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The arming/cancelling side of [OverlayPoller], against a fake [PollHost], on
 * virtual time: every loop ticks immediately on launch, so a tick count says
 * whether a loop was (re)started, and the periods are driven by `advanceTimeBy`
 * instead of wall-clock waits.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OverlayPollerTest {
	private class FakeHost(
		override var currentPrefs: OverlayPrefs,
		override var isScreenOn: Boolean,
		override var usageAccessGranted: Boolean
	) : PollHost {
		var bandwidthTicks = 0
		var foregroundTicks = 0
		var ensureCalls = 0

		override suspend fun refreshPolled() = Unit

		override suspend fun sampleBandwidth() {
			bandwidthTicks++
		}

		override suspend fun refreshMobile() = Unit

		override suspend fun refreshSuppressed() {
			foregroundTicks++
		}

		override suspend fun shiftForBurnIn() = Unit

		override fun onUsageAccessMissing() = Unit

		override fun ensureNotSuppressed() {
			ensureCalls++
		}
	}

	private fun prefs() =
		OverlayPrefs().copy(
			showBandwidth = true,
			hideBarInApps = true,
			hiddenApps = listOf("com.example.app")
		)

	@Test
	fun `the foreground loop is armed once usage access is granted`() =
		runTest {
			val host = FakeHost(prefs(), isScreenOn = true, usageAccessGranted = false)
			val poller = OverlayPoller(backgroundScope, host)

			poller.rearmIfChanged()
			runCurrent()
			assertEquals("no loop may run without usage access", 0, host.foregroundTicks)

			// The plan did not change: only the gate did. The loop must come back.
			host.usageAccessGranted = true
			poller.rearmIfChanged()
			runCurrent()
			assertEquals(1, host.foregroundTicks)
		}

	@Test
	fun `an unchanged plan does not restart a running loop`() =
		runTest {
			val host = FakeHost(prefs(), isScreenOn = true, usageAccessGranted = true)
			val poller = OverlayPoller(backgroundScope, host)

			poller.rearmIfChanged()
			runCurrent()
			assertEquals(1, host.bandwidthTicks)

			poller.rearmIfChanged()
			poller.rearmIfChanged()
			runCurrent()
			assertEquals("a restart would tick again", 1, host.bandwidthTicks)

			// The live loop keeps its own 1 s cadence.
			advanceTimeBy(1_000)
			runCurrent()
			assertEquals(2, host.bandwidthTicks)
		}

	@Test
	fun `turning the blacklist off un-suppresses the bar`() =
		runTest {
			val host = FakeHost(prefs(), isScreenOn = true, usageAccessGranted = true)
			val poller = OverlayPoller(backgroundScope, host)

			poller.rearmIfChanged()
			assertEquals(0, host.ensureCalls)

			host.currentPrefs = prefs().copy(hideBarInApps = false)
			poller.rearmIfChanged()
			assertEquals(1, host.ensureCalls)
		}
}
