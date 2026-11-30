package dev.yoanndev90.statusbarhider.overlay.poll

import dev.yoanndev90.statusbarhider.core.settings.OverlayPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The arming/cancelling side of [OverlayPoller], against a fake [PollHost].
 *
 * The loops tick immediately on launch, so a tick count is a direct witness of
 * "was this loop (re)started?". Delays are the production ones (1 s / 2 s), so
 * the assertions stay well inside one period.
 */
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
		runBlocking {
			val host = FakeHost(prefs(), isScreenOn = true, usageAccessGranted = false)
			val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
			try {
				val poller = OverlayPoller(scope, host)
				poller.rearmIfChanged()
				delay(100)
				assertEquals("no loop may run without usage access", 0, host.foregroundTicks)

				// The plan did not change: only the gate did. The loop must come back.
				host.usageAccessGranted = true
				poller.rearmIfChanged()
				withTimeout(2_000) {
					while (host.foregroundTicks == 0) delay(5)
				}
				assertTrue(host.foregroundTicks >= 1)
			} finally {
				scope.cancel()
			}
		}

	@Test
	fun `an unchanged plan does not restart a running loop`() =
		runBlocking {
			val host = FakeHost(prefs(), isScreenOn = true, usageAccessGranted = true)
			val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
			try {
				val poller = OverlayPoller(scope, host)
				poller.rearmIfChanged()
				withTimeout(2_000) {
					while (host.bandwidthTicks == 0) delay(5)
				}
				val ticks = host.bandwidthTicks

				poller.rearmIfChanged()
				poller.rearmIfChanged()
				// A restart would tick immediately; the live loop waits a full second.
				delay(300)
				assertEquals(ticks, host.bandwidthTicks)
			} finally {
				scope.cancel()
			}
		}

	@Test
	fun `turning the blacklist off un-suppresses the bar`() =
		runBlocking {
			val host = FakeHost(prefs(), isScreenOn = true, usageAccessGranted = true)
			val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
			try {
				val poller = OverlayPoller(scope, host)
				poller.rearmIfChanged()
				assertEquals(0, host.ensureCalls)

				host.currentPrefs = prefs().copy(hideBarInApps = false)
				poller.rearmIfChanged()
				assertEquals(1, host.ensureCalls)
			} finally {
				scope.cancel()
			}
		}
}
