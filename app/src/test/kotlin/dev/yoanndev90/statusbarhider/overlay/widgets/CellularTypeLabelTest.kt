package dev.yoanndev90.statusbarhider.overlay.widgets

import dev.yoanndev90.statusbarhider.overlay.model.SimStatus
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins which SIM's generation label the cellular block draws. */
class CellularTypeLabelTest {
	@Test
	fun `the data SIM carries the label`() {
		val sims =
			listOf(
				SimStatus(slot = 1, type = "3G", level = 2),
				SimStatus(slot = 2, type = "5G", level = 3, isData = true)
			)
		assertEquals("5G", cellularTypeLabel(sims))
	}

	@Test
	fun `the first SIM carries it when no data SIM is known`() {
		val sims =
			listOf(
				SimStatus(slot = 1, type = "LTE", level = 4),
				SimStatus(slot = 2, type = "3G", level = 1)
			)
		assertEquals("LTE", cellularTypeLabel(sims))
	}

	@Test
	fun `a single SIM is unchanged`() {
		assertEquals("LTE", cellularTypeLabel(listOf(SimStatus(slot = 1, type = "LTE", level = 3, isData = true))))
	}

	@Test
	fun `no row at all yields empty so the widget can decide`() {
		assertEquals("", cellularTypeLabel(emptyList()))
	}
}

/** Pins what the bar writes when the platform does not know the network. */
class CellularLabelTest {
	@Test
	fun `a known generation wins`() {
		assertEquals("LTE", cellularLabel(listOf(SimStatus(slot = 1, type = "LTE", level = 3)), "No signal"))
	}

	@Test
	fun `signal without a known type draws no label instead of faking one`() {
		// The bars already say "there is signal"; inventing a "4G" would not.
		assertEquals("", cellularLabel(listOf(SimStatus(slot = 1, type = "", level = 2)), "No signal"))
	}

	@Test
	fun `nothing readable at all reports no signal`() {
		assertEquals("No signal", cellularLabel(listOf(SimStatus(slot = 1, type = "", level = -1)), "No signal"))
	}

	@Test
	fun `no row at all reports no signal`() {
		assertEquals("No signal", cellularLabel(emptyList(), "No signal"))
	}

	@Test
	fun `a known type is kept even when the level could not be read`() {
		assertEquals("5G", cellularLabel(listOf(SimStatus(slot = 1, type = "5G", level = -1)), "No signal"))
	}
}
