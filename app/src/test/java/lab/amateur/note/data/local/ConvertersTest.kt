package lab.amateur.note.data.local

import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtStatus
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
