// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.ui.overlay.monitorPeriod
import org.nivoshell.penguinshell.ui.overlay.DeviceMemory
import org.nivoshell.penguinshell.ui.overlay.PerformanceReader

class WidgetModelTest {
    @Test fun noWidgetsByDefault() {
        val settings = WidgetSelection()
        assertTrue(settings.empty)
        assertTrue(settings.items.isEmpty())
        assertEquals(0, settings.nextSlot)
        assertEquals(1, WidgetSelection(ids = listOf(53)).nextSlot)
    }

    @Test fun independentBallForEveryReadingAndControlWithStableIds() {
        val all = WidgetSelection(WidgetCard.entries.toSet(), listOf(90, 91))
        assertFalse(all.empty)
        assertNull(all.nextSlot)
        assertEquals(10, all.items.size)
        assertEquals(10, all.items.map { it.id }.distinct().size)
        assertTrue(all.items.all { it.id.startsWith("@widget/") })
        for (mask in 0 until (1 shl WidgetCard.entries.size)) {
            val groups = WidgetCard.entries.filterIndexed { index, _ -> mask and (1 shl index) != 0 }
            val enabled = WidgetSelection(groups.reversed().toSet())
            assertEquals(all.items.filter { it.group in groups }, enabled.items)
        }
    }

    @Test fun memoryUsesAvailableRatherThanFreeAndDistinguishesUnavailable() {
        val gb = 1L shl 30
        assertEquals(DeviceMemory("3,5", "8,0", 3.5f / 8), DeviceMemory.from(9 * gb / 2, 8 * gb))
        assertEquals(DeviceMemory("0,0", "4,0", 0f), DeviceMemory.from(4 * gb, 4 * gb))
        assertNull(DeviceMemory.from(0, 0))
        assertNull(DeviceMemory.from(-1, 5))
        assertNull(DeviceMemory.from(6, 5))
    }

    @Test fun dataUpdatesChangeAccessibleLabelsAndKeepTheirPhysicsIdentity() {
        val clock = WidgetReading(WidgetItem.Clock, "23:00", "jue 17 dic")
        val next = clock.copy(value = "23:01")
        assertEquals(clock.item.id, next.item.id)
        assertEquals("23:01, jue 17 dic", next.label)
        assertNotEquals(clock.label, next.label)
        assertEquals("RAM usada del móvil, 6,6 de 10,3 GiB",
            WidgetReading(WidgetItem.Ram, "6,6", detail = "de 10,3 GiB").label)
        assertEquals("Temperatura de la batería, 31,4 °C",
            WidgetReading(WidgetItem.Temperature, "31,4 °C").label)
        assertEquals(listOf(WidgetItem.Previous, WidgetItem.Play, WidgetItem.Next),
            WidgetSelection(setOf(WidgetCard.Music)).items)
    }

    @Test fun entireProviderIncludingCornerButtonsFitsInCircle() {
        for (d in listOf(72, 96, 156, 320, 560)) {
            for ((w, h) in listOf(80 to 80, 320 to 104, 128 to 420, 560 to 64)) {
                val (x, y) = providerFrame(d, w, h)
                assertTrue(x > 0 && y > 0 && x * x + y * y < d * d)
            }
        }
    }

    @Test fun batteryReadsTenthsAndDoesNotInventValues() {
        assertEquals("31,7 °C", WidgetValues.temperature(317))
        assertEquals("−0,3 °C", WidgetValues.temperature(-3))
        assertNull(WidgetValues.temperature(Int.MIN_VALUE))
        assertNull(WidgetValues.temperature(1800))
        assertEquals(75, WidgetValues.battery(150, 200))
        assertEquals(0, WidgetValues.battery(0, 100))
        assertNull(WidgetValues.battery(-1, 100))
        assertNull(WidgetValues.battery(120, 100))
        assertNull(WidgetValues.battery(0, 0))
    }

    @Test fun monitorUsesFewerSamplesWhenFoldedAndInSaver() {
        assertTrue(monitorPeriod(true, false) >= 1_000L)
        for (mode in listOf(false, true)) {
            assertTrue(monitorPeriod(false, mode) > monitorPeriod(true, mode))
            assertTrue(monitorPeriod(mode, true) > monitorPeriod(mode, false))
        }
    }

    @Test fun resourcesStayIndependentEvenWhenGlobalCpuIsRestricted() {
        assertEquals(listOf(WidgetItem.Ram, WidgetItem.PhoneCpu), WidgetSelection(setOf(WidgetCard.Phone)).items)
        assertEquals(listOf(WidgetItem.Cpu, WidgetItem.LauncherRam), WidgetSelection(setOf(WidgetCard.Launcher)).items)
        val sample = PerformanceReader.Sample(150f, 148f, 20f, 32f, DeviceMemory.from(1L shl 30, 8L shl 30))
        assertEquals("32 %", WidgetValues.resource(WidgetItem.PhoneCpu, sample).value)
        assertEquals("7,0", WidgetValues.resource(WidgetItem.Ram, sample).value)
        assertEquals("150 %", WidgetValues.resource(WidgetItem.Cpu, sample).value)
        assertEquals("148 MiB", WidgetValues.resource(WidgetItem.LauncherRam, sample).value)
        val blocked = sample.copy(deviceCpu = null, deviceCpuUnavailable = true)
        assertEquals("N/D", WidgetValues.resource(WidgetItem.PhoneCpu, blocked).value)
        assertEquals("150 %", WidgetValues.resource(WidgetItem.Cpu, blocked).value)
        assertEquals("—", WidgetValues.resource(WidgetItem.PhoneCpu, null).value)
        assertEquals("—", WidgetValues.resource(WidgetItem.LauncherRam, sample.copy(rssMiB = null)).value)
    }

    @Test fun widgetTextureTracksTheChosenDiameterAndStaysBounded() {
        assertEquals(96, widgetPixels(28, 1f))
        assertEquals(144, widgetPixels(48, 3f))
        assertEquals(240, widgetPixels(80, 3f))
        assertEquals(288, widgetPixels(80, 4f))
    }
}
