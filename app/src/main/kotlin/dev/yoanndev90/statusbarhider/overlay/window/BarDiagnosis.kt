package dev.yoanndev90.statusbarhider.overlay.window

/**
 * Everything the bar's existence depends on, as plain data: the persisted
 * switch and lock-screen prefs, the service's live state and the two grants
 * that can silently block it.
 */
internal data class BarFacts(
	val enabled: Boolean,
	val overlayAllowed: Boolean,
	val visible: Boolean,
	val suppressed: Boolean,
	val suppressedBy: String?,
	val locked: Boolean,
	val showOnLockScreen: Boolean,
	val screenOn: Boolean,
	val hideBarInApps: Boolean,
	val hiddenAppsEmpty: Boolean,
	val usageAccessGranted: Boolean
)

/** One reason the bar is off screen, or one fixable thing that keeps a feature inert. */
internal sealed interface BarIssue {
	data object OverlayPermissionMissing : BarIssue

	data object Disabled : BarIssue

	data class SuppressedByApp(
		val app: String?
	) : BarIssue

	data object LockScreenShowsSystemBar : BarIssue

	data object ScreenOff : BarIssue

	data object NotAttached : BarIssue

	data object UsageAccessMissing : BarIssue
}

/**
 * "Why is my bar not showing?", answered from [BarFacts] instead of the logs.
 *
 * [barVisible] is the rule; the gates below are that rule in the order a user
 * hits them, plus the one state it cannot see - a window the service asked for
 * but never got attached. Pure, so every branch is a unit test.
 */
internal object BarDiagnosis {
	/** The first gate that keeps the bar off screen, or null when it should be up. */
	fun blocking(facts: BarFacts): BarIssue? =
		when {
			!facts.overlayAllowed -> BarIssue.OverlayPermissionMissing
			!facts.enabled -> BarIssue.Disabled
			facts.suppressed -> BarIssue.SuppressedByApp(facts.suppressedBy)
			facts.locked && !facts.showOnLockScreen -> BarIssue.LockScreenShowsSystemBar
			!facts.screenOn -> BarIssue.ScreenOff
			!facts.visible -> BarIssue.NotAttached
			else -> null
		}

	/** A problem that does not keep the bar off screen but makes a feature inert. */
	fun advisory(facts: BarFacts): BarIssue? =
		when {
			facts.hideBarInApps && !facts.hiddenAppsEmpty && !facts.usageAccessGranted -> BarIssue.UsageAccessMissing
			else -> null
		}

	/** [blocking] first: a bar that is off needs its reason before any advice. */
	fun diagnose(facts: BarFacts): BarIssue? = blocking(facts) ?: advisory(facts)
}
