package com.nicenote.presentation.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuantityFormatTest {

    @Test
    fun parseQuantity_acceptsUpToThreeDecimals() {
        assertEquals(1_000L, parseQuantityToMilli("1"))
        assertEquals(500L, parseQuantityToMilli("0.5"))
        assertEquals(1L, parseQuantityToMilli("0.001"))
        assertEquals(1_250L, parseQuantityToMilli(" 1.25 "))
    }

    @Test
    fun parseQuantity_rejectsMoreThanThreeDecimals() {
        assertNull(parseQuantityToMilli("0.0001"))
    }

    @Test
    fun parseQuantity_rejectsNegativeAndInvalid() {
        assertNull(parseQuantityToMilli("-1"))
        assertNull(parseQuantityToMilli("abc"))
        assertNull(parseQuantityToMilli(""))
    }

    @Test
    fun formatQuantity_removesTrailingZeros() {
        assertEquals("1.5", formatQuantityMilli(1_500L))
        assertEquals("1", formatQuantityMilli(1_000L))
        assertEquals("0.001", formatQuantityMilli(1L))
    }
}
