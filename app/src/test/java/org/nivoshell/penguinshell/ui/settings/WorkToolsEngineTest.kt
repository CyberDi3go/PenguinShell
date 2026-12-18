// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkToolsEngineTest {
    private fun rows(text: String) = WorkToolsEngine.query(text).values.map { it.text }
    private fun first(text: String) = rows(text).first()
    private fun reject(vararg inputs: String) {
        inputs.forEach { input ->
            val answer = WorkToolsEngine.query(input)
            assertTrue(input, answer.values.isEmpty() && !answer.hint.isNullOrBlank())
        }
    }

    @Test fun allExamplesWorkDuringEditing() {
        assertEquals(WorkToolsAnswer(), WorkToolsEngine.query("   "))
        WorkToolsEngine.examples.forEach { (_, example) ->
            for (end in 0..example.length) WorkToolsEngine.query(example.take(end))
            assertTrue(example, rows(example).isNotEmpty())
        }
    }

    @Test fun calculatorHonorsPrecedenceAndSigns() {
        assertEquals("14", first(" 2 + 3 * 4 "))
        assertEquals("-20", first("−(2+3) × 4"))
        assertEquals("4", first("24 ÷ 3 / 2"))
        assertEquals("7", first("10-2-1"))
        assertEquals("6", first("2 * -(-3)"))
        assertEquals("193.6", first("(125 + 35) * 1,21"))
        assertEquals("0.3", first("0,1 + 0.2"))
        assertEquals("-0.125", first("1 / -8"))
        assertEquals("1", first("1/3 * 3"))
        assertEquals("1", first("1/3 + 2/3"))
        assertEquals("9".repeat(75), first("9".repeat(75) + " / 1"))
        assertTrue(WorkToolsEngine.query("1/3").values.single().label.contains("aproximado"))
        assertTrue(WorkToolsEngine.query("1/(5-5)").hint.orEmpty().contains("cero"))
    }

    @Test fun malformedOrUnboundedExpressionsProduceNoPartialAnswer() {
        reject("2(3)", ".", "1.2,3", "2 + ", "1 * (", "7)", "()", "4/0", "2 4",
            "1e300", "9".repeat(WorkToolsEngine.LIMIT + 1), "(".repeat(17) + "0" + ")".repeat(17),
            "1 + 2; echo 3", "1\n2", "1 + x", ">", "NaN", "Infinity", "0xGG", "0o8", "0b102")
        assertEquals("9".repeat(WorkToolsEngine.LIMIT), first("9".repeat(WorkToolsEngine.LIMIT)))
    }

    @Test fun decimalAndBinaryUnitsAndRatesAreDistinct() {
        assertEquals("1073741824 B", rows("1 GiB").last())
        assertEquals("1000000000 B", rows("1 GB").last())
        assertEquals("125000000 B", rows("1 Gb").last())
        assertEquals("1500000000000 B", rows("1,5 TB").last())
        assertEquals("0.125 B", first("1 b"))
        assertTrue("1 KiB" in rows("1024 B"))
        assertTrue("12.5 MB/s" in rows("100 Mbps"))
        assertTrue("800 Mbps" in rows("100 MB/s"))
        assertEquals("12500000 B/s", rows("100 Mb/s").last())
        assertEquals("1048576 B/s", rows("1 MiBps").last())
        assertEquals("0 B", first("0 GiB"))
        reject("1 iB", "-2 MB", "12 GB /", "100 MB / 2 MB", "1 PB / 0 Mbps", "1 GiB + 2 MB")
    }

    @Test fun transferUsesBitsPerSecondAndRoundsOnlyTheClock() {
        assertEquals(listOf("00:17:11", "1030.79215104 s", "12.5 MB/s"), rows("12 GiB / 100 Mbps"))
        assertEquals("01:00:00", first("3.6 GB/1 MB/s"))
        assertEquals("27:00:00", first("97200 MB / 1 MBps"))
        assertEquals("0.125 s", first("1 MiB / 8 MiB/s"))
        assertEquals("0 s", first("0 GB / 1 Gbps"))
        assertEquals("8 s", rows("1 GB / 1 Gbps")[1])
        assertEquals("1 s", rows("1 GB / 1 GB/s")[1])
    }

    @Test fun integerConversionsHaveNoMachineWordLimit() {
        val expected = listOf("255", "0xFF", "0b11111111", "0o377")
        expected.forEach { assertEquals(expected, rows(it)) }
        assertEquals("-15", first("-0xF"))
        assertEquals("-0b1111", rows("-15")[2])
        assertEquals("18446744073709551616", first("0x10000000000000000"))
        assertEquals("10", first("010"))
    }

    @Test fun timestampsUseExplicitUtcAndPreserveNegativeMilliseconds() {
        assertEquals("1970-01-01T00:00:00Z", first("unix 0"))
        assertEquals("1969-12-31T23:59:59.999Z", first("unix -1 ms"))
        assertEquals("1970-01-01T00:00:01.500Z", first("unix 1,5 s"))
        assertEquals("2023-11-14T22:13:20Z", first("1700000000"))
        assertEquals(first("1700000000"), first("1700000000000"))
        assertEquals("0", rows("1970-01-01")[1])
        assertEquals("-0.001", rows("1969-12-31T23:59:59.999Z")[1])
        assertEquals("1500", rows("1970-01-01 01:00:01.500+01:00")[2])
        assertEquals("2024-02-29T13:00:00Z", first("2024-02-29T12:00-01:00"))
        assertEquals("2024-02-29T12:00:00Z", first("2024-02-29 12:00"))
        reject("unix invalid", "unix 0.1 ms", "unix 9223372036854775807 s",
            "2023-02-29", "2024-13-40", "2024-02-29T29:70Z", "2024-01-01T01:02:03.1234Z")
    }

    @Test fun permissionsExplainSpecialBitsAndRoundTripEveryMode() {
        assertEquals("rwxr-x---", first("chmod 750"))
        assertEquals("rwsr-xr-x", first("chmod 4755"))
        assertEquals("rwSr-Sr-T", first("chmod 7644"))
        assertEquals("1777", rows("drwxrwxrwt")[1])
        assertEquals("600", rows("-rw-------")[1])
        assertEquals("sin permisos", rows("chmod 000").last())
        assertEquals("755", first("755"))
        reject("chmod 888", "chmod 75", "chmod 777 file", "chmod -R 755", "rwxrwxrws")
        for (number in 0..4095) {
            val mode = number.toString(8).padStart(3, '0')
            val symbolic = first("chmod $mode")
            assertEquals(mode, rows(symbolic)[1])
        }
    }
}
