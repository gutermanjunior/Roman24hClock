package com.example.roman24hclock.provider

import com.example.roman24hclock.solar.CoordinateFormatter
import com.example.roman24hclock.solar.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Slot2ContractTest {

    // Mirrors watchface.xml Slot 2 <Expression name="isSetupPill">
    private fun wffIsSetupPill(title: String?, text: String?): Boolean {
        return (title == null || title == "") &&
            text != null &&
            text != "" &&
            text != "-" &&
            text != "--"
    }

    private fun resolve(
        coarse: Boolean,
        background: Boolean,
        coords: Coordinates? = Coordinates(-23.584001, -46.642150),
        busy: Boolean = false
    ): Slot2Payload = resolveSlot2Payload(
        hasCoarsePermission = coarse,
        hasBackgroundPermission = background,
        coordinates = coords,
        busy = busy,
        setupText = "CONFIG.",
        busyTitle = "LOC",
        busyText = "ATUALIZ…",
        retryTitle = "TOQUE P/",
        retryText = "TENTAR"
    )

    @Test fun missingPermissionsAlwaysProduceSetupPillContract() {
        val cases = listOf(
            resolve(coarse = false, background = false),
            resolve(coarse = true, background = false),
            resolve(coarse = false, background = true),
            resolve(coarse = true, background = false, coords = null, busy = true)
        )
        for (payload in cases) {
            assertTrue(payload.isSetup)
            assertEquals("", payload.title)
            assertEquals("CONFIG.", payload.text)
            assertTrue(wffIsSetupPill(payload.title, payload.text))
        }
    }

    @Test fun operationalStatesNeverTriggerSetupPill() {
        val sp = Coordinates(-23.584001, -46.642150)
        val formatted = CoordinateFormatter.format(sp)

        val coordsPayload = resolve(coarse = true, background = true, coords = sp, busy = false)
        assertFalse(coordsPayload.isSetup)
        assertEquals(formatted.latitudeText, coordsPayload.title)
        assertEquals(formatted.longitudeText, coordsPayload.text)
        assertFalse(wffIsSetupPill(coordsPayload.title, coordsPayload.text))

        val busyPayload = resolve(coarse = true, background = true, coords = sp, busy = true)
        assertFalse(busyPayload.isSetup)
        assertEquals("LOC", busyPayload.title)
        assertEquals("ATUALIZ…", busyPayload.text)
        assertFalse(wffIsSetupPill(busyPayload.title, busyPayload.text))

        val retryPayload = resolve(coarse = true, background = true, coords = null, busy = false)
        assertFalse(retryPayload.isSetup)
        assertEquals("TOQUE P/", retryPayload.title)
        assertEquals("TENTAR", retryPayload.text)
        assertFalse(wffIsSetupPill(retryPayload.title, retryPayload.text))
    }

    @Test fun lockedScreenRedactionsDoNotTriggerSetupPill() {
        assertFalse(wffIsSetupPill("-", "-"))
        assertFalse(wffIsSetupPill("--", "--"))
        assertFalse(wffIsSetupPill(null, "-"))
        assertFalse(wffIsSetupPill("", "-"))
        assertFalse(wffIsSetupPill("", ""))
        assertFalse(wffIsSetupPill(null, null))
    }
}