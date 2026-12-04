package com.nicenote.data.local

import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.DebtDirection
import com.nicenote.domain.model.DebtStatus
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

    @Test
    fun `debt direction and status round-trip through string`() {
        DebtDirection.entries.forEach { direction ->
            assertEquals(
                direction,
                converters.toDebtDirection(converters.fromDebtDirection(direction)),
            )
        }
        DebtStatus.entries.forEach { status ->
            assertEquals(status, converters.toDebtStatus(converters.fromDebtStatus(status)))
        }
    }
}
