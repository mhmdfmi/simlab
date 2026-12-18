package com.example.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.report.shared.IndonesianNumber

class IndonesianNumberTest {

    @Test
    fun `terbilang covers base numbers teens hundreds thousands and millions accurately`() {
        assertEquals("nol", IndonesianNumber.terbilang(0))
        assertEquals("sebelas", IndonesianNumber.terbilang(11))
        assertEquals("dua belas", IndonesianNumber.terbilang(12))
        assertEquals("lima belas", IndonesianNumber.terbilang(15))
        assertEquals("seratus", IndonesianNumber.terbilang(100))
        assertEquals("seratus satu", IndonesianNumber.terbilang(101))
        assertEquals("seratus sebelas", IndonesianNumber.terbilang(111))
        assertEquals("seribu", IndonesianNumber.terbilang(1_000))
        assertEquals("seribu lima ratus", IndonesianNumber.terbilang(1_500))
        assertEquals("dua juta lima ratus ribu", IndonesianNumber.terbilang(2_500_000))
        assertEquals("dua belas juta tiga ratus empat puluh ribu", IndonesianNumber.terbilang(12_340_000))
        assertEquals("delapan juta seratus empat puluh lima ribu", IndonesianNumber.terbilang(8_145_000))
        assertEquals("satu miliar", IndonesianNumber.terbilang(1_000_000_000))
    }

    @Test
    fun `formatRupiah uses dot thousands separator and formatPercent uses comma decimal`() {
        assertEquals("9.795.000", IndonesianNumber.formatRupiah(9_795_000L))
        assertEquals("0", IndonesianNumber.formatRupiah(0L))
        assertEquals("69,8%", IndonesianNumber.formatPercent(231, 331))
        assertEquals("100,0%", IndonesianNumber.formatPercent(13, 13))
        assertEquals("0,0%", IndonesianNumber.formatPercent(0, 0))
    }

    @Test
    fun `compareNatural orders PC-2 before PC-10`() {
        val sorted = listOf("PC-10", "PC-2", "PC-01", "PC-3").sortedWith(IndonesianNumber::compareNatural)
        assertEquals(listOf("PC-01", "PC-2", "PC-3", "PC-10"), sorted)
        assertTrue(IndonesianNumber.compareNatural("PC-2", "PC-10") < 0)
    }

    @Test
    fun `romawi and cityPart work as expected`() {
        assertEquals("XII", IndonesianNumber.romawi(12))
        assertEquals("I", IndonesianNumber.romawi(1))
        assertEquals("Cileungsi", IndonesianNumber.cityPart("Cileungsi, Kab. Bogor"))
        assertEquals("Cileungsi", IndonesianNumber.cityPart(""))
    }
}
