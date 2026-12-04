package com.nicenote.data.local

import com.nicenote.domain.model.AccountType
import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {

    private val converters = Converters()

    @Test
    fun `all account types round-trip through string`() {
        AccountType.entries.forEach { type ->
            assertEquals(type, converters.toAccountType(converters.fromAccountType(type)))
        }
    }
}
