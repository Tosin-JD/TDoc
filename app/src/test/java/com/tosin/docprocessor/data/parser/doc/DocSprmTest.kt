package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import org.junit.Assert.assertEquals
import org.junit.Test

class DocSprmTest {

    @Test
    fun `bold italic strike toggles decode`() {
        // sprmCFBold=0x0835, sprmCFItalic=0x0836, sprmCFStrike=0x0837; u8 operand=1.
        val grpprl = byteArrayOf(
            0x35, 0x08, 0x01,
            0x36, 0x08, 0x01,
            0x37, 0x08, 0x01
        )
        val result = applyChpx(grpprl, DocCharProps(), DocCharProps())
        assertEquals(true, result.bold)
        assertEquals(true, result.italic)
        assertEquals(true, result.strike)
    }

    @Test
    fun `toggle off semantics`() {
        val on = applyChpx(byteArrayOf(0x35, 0x08, 1), DocCharProps(), DocCharProps())
        assertEquals(true, on.bold)
        val off = applyChpx(byteArrayOf(0x35, 0x08, 0), on, DocCharProps())
        assertEquals(false, off.bold)
    }

    @Test
    fun `font size half points converts to points`() {
        // sprmCHps op 0x43 type CHP, sizeCode=2 -> 0x4843, i16 operand = 30 half-points = 15pt.
        val grpprl = byteArrayOf(0x43, 0x48, 0x1E, 0x00)
        val result = applyChpx(grpprl, DocCharProps(), DocCharProps())
        assertEquals(30, result.hps)
        assertEquals(15.0, result.toTextStyle { null }.fontSizePoints!!, 0.001)
    }

    @Test
    fun `underline single maps to underline kind`() {
        // sprmCKul op 0x3E type CHP = 0x083E, u8 value 1.
        val grpprl = byteArrayOf(0x3E, 0x08, 1)
        val result = applyChpx(grpprl, DocCharProps(), DocCharProps())
        assertEquals(UnderlineKind.SINGLE, result.toTextStyle { null }.underline)
    }

    @Test
    fun `papx jc decodes alignment operand`() {
        val delta = DocSprm.PapDelta()
        // sprmPjc (0x0403) operand 3 = justified. grpprl excludes the istd prefix.
        DocSprm.applyPapSprms(byteArrayOf(0x03, 0x04, 0x03), ByteArray(0), delta)
        assertEquals(3, delta.jc)
    }

    @Test
    fun `papx indentation and spacing decode`() {
        val delta = DocSprm.PapDelta()
        // sprmPDxaLeft 0x440F i16=720, sprmPDyaBefore 0x4413 i16=120.
        val grpprl = byteArrayOf(
            0x0F, 0x44, 0xD0.toByte(), 0x02,
            0x13, 0x44, 0x78.toByte(), 0x00
        )
        DocSprm.applyPapSprms(grpprl, ByteArray(0), delta)
        assertEquals(720, delta.dxaLeft)
        assertEquals(120, delta.dyaBefore)
    }

    @Test
    fun `tdef table parses boundaries and cells`() {
        // TDefTableOperand: u16 cb, u8 cols, (cols+1) i16 boundaries, TC80s.
        val cols = 2
        val operand = java.io.ByteArrayOutputStream()
        operand.write(0); operand.write(47)
        operand.write(cols)
        intArrayOf(0, 2000, 4000).forEach {
            operand.write(it and 0xFF); operand.write(it ushr 8 and 0xFF)
        }
        repeat(cols * 20) { operand.write(0) }
        val tap = DocSprm.parseTdefTable(operand.toByteArray())!!
        assertEquals(3, tap.boundaries.size)
        assertEquals(2000, tap.boundaries[1])
        assertEquals(cols, tap.cells.size)
    }
}
