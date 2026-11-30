package dev.yoanndev90.statusbarhider.overlay.poll

import dev.yoanndev90.statusbarhider.core.settings.OverlayPrefs

/**
 * Decides which conditional poll loops the overlay service must run.
 *
 * Pure decision logic: no Android and no coroutines, so the "should loop X be
 * armed?" rules live in exactly one place and are unit-testable. The service
 * keeps the coroutines (tied to a service's life, hence hard to test) and the
 * Android-only gate -- the usage-access check -- and arms / drops each job
 * from [Plan].
 *
 * The unconditional general poll is deliberately absent: it has no condition
 * to evaluate, so arming it stays a plain call in the service.
 */
object PollPlanner {
	/**
	 * Which conditional loops are wanted. A data class so a re-arm can compare
	 * two plans and only restart the loops whose answer actually changed.
	 *
	 * @property bandwidth 1 s bandwidth sampler, gated by [OverlayPrefs.showBandwidth].
	 * @property mobile 2 s cellular refresh, gated by [OverlayPrefs.showMobileData].
	 * @property foreground 2 s blacklist poll: armed, list non-empty, screen on.
	 * @property burnIn periodic burn-in shift, gated by a non-zero [OverlayPrefs.burnInMin].
	 */
	data class Plan(
		val bandwidth: Boolean,
		val mobile: Boolean,
		val foreground: Boolean,
		val burnIn: Boolean
	)

	/**
	 * The plan for [prefs] at the given screen state. Every loop additionally
	 * requires a lit screen, so [screenOn] short-circuits them all.
	 */
	fun plan(prefs: OverlayPrefs, screenOn: Boolean): Plan =
		Plan(
			bandwidth = prefs.showBandwidth && screenOn,
			mobile = prefs.showMobileData && screenOn,
			foreground = prefs.hideBarInApps && prefs.hiddenApps.isNotEmpty() && screenOn,
			burnIn = prefs.burnInMin > 0 && screenOn
		)

	/** One conditional loop, named so a re-arm can target it. */
	enum class Loop {
		BANDWIDTH,
		MOBILE,
		FOREGROUND,
		BURN_IN
	}

	/**
	 * Loops to restart when [next] replaces [previous]; a null [previous] (nothing
	 * armed yet) returns every loop. An unchanged plan returns none: a slider drag
	 * emits per frame, and restarting a binder poll per frame buys nothing.
	 */
	fun changedLoops(
		previous: Plan?,
		next: Plan
	): Set<Loop> =
		buildSet {
			if (previous?.bandwidth != next.bandwidth) add(Loop.BANDWIDTH)
			if (previous?.mobile != next.mobile) add(Loop.MOBILE)
			if (previous?.foreground != next.foreground) add(Loop.FOREGROUND)
			if (previous?.burnIn != next.burnIn) add(Loop.BURN_IN)
		}

	/**
	 * Loops to arm now: the ones whose plan changed, plus any wanted loop that is
	 * not running. The second half covers what the plan cannot express - the
	 * foreground loop stays idle while usage access is missing, and a loop can end
	 * on a condition it re-reads itself - so a later emission can bring it back
	 * instead of leaving it dead until the next screen cycle.
	 */
	fun loopsToArm(
		previous: Plan?,
		next: Plan,
		running: Set<Loop>
	): Set<Loop> =
		buildSet {
			addAll(changedLoops(previous, next))
			if (next.bandwidth && Loop.BANDWIDTH !in running) add(Loop.BANDWIDTH)
			if (next.mobile && Loop.MOBILE !in running) add(Loop.MOBILE)
			if (next.foreground && Loop.FOREGROUND !in running) add(Loop.FOREGROUND)
			if (next.burnIn && Loop.BURN_IN !in running) add(Loop.BURN_IN)
		}
}
