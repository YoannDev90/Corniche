package dev.yoanndev90.statusbarhider.overlay.window

import dev.yoanndev90.statusbarhider.core.settings.OverlayPrefs

/**
 * The bar's existence rule, shared by both hosts: the switch is on, no
 * blacklisted app is up front, and the keyguard is not hiding it. Kept pure so
 * the regular window and the accessibility-hosted one cannot drift apart.
 */
internal fun barVisible(
	prefs: OverlayPrefs,
	locked: Boolean,
	suppressed: Boolean
): Boolean = prefs.enabled && !suppressed && !(locked && !prefs.showOnLockScreen)
