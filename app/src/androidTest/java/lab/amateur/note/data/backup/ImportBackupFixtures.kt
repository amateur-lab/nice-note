package lab.amateur.note.data.backup

import lab.amateur.note.data.export.BackupSnapshot
import lab.amateur.note.data.local.entity.AccountEntity
import lab.amateur.note.data.local.entity.CounterpartyEntity
import lab.amateur.note.data.local.entity.DebtEntity
import lab.amateur.note.data.local.entity.ProjectEntity
import lab.amateur.note.data.local.entity.SubCategoryEntity
import lab.amateur.note.data.local.model.ExportRow
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.SubCategoryType

object ImportBackupFixtures {

    const val EXPORTED_AT = 1_800_000_000_000L

    const val BANK_ACCOUNT_ID = "acc-bank"
    const val EMPTY_ACCOUNT_ID = "acc-empty"
    const val CARD_ACCOUNT_ID = "acc-card"
    const val LEND_ACCOUNT_ID = "acc-lend"

    const val FOOD_CATEGORY_ID = "food"
    const val UNUSED_CATEGORY_ID = "unused"
    const val MEAL_PROJECT_ID = "food_meal"
    const val OLD_PROJECT_ID = "food_old"

    const val COUNTERPARTY_ID = "cp-1"
    const val DEBT_ID = "debt-1"

    const val LEND_GROUP_ID = "g-lend"
    const val RECEIVE_GROUP_ID = "g-receive"
    const val INCOME_GROUP_ID = "g-income"
    const val EXPENSE_GROUP_ID = "g-expense"

    fun snapshot(isPartial: Boolean = false): BackupSnapshot = BackupSnapshot(
        accounts = listOf(
            AccountEntity(
                id = BANK_ACCOUNT_ID,
                type = AccountType.BANK_DEBIT,
                name = "工资卡",
                balanceCents = 7_000L,
                creditLimitCents = null,
                billingDay = null,
                dueDay = null,
                enabled = true,
                createdAt = 1L,
            ),
            AccountEntity(
                id = EMPTY_ACCOUNT_ID,
                type = AccountType.CASH,
                name = "现金",
                balanceCents = 0L,
                creditLimitCents = null,
                billingDay = null,
                dueDay = null,
                enabled = true,
                createdAt = 2L,
            ),
            AccountEntity(
                id = CARD_ACCOUNT_ID,
                type = AccountType.CREDIT,
                name = "信用卡",
                balanceCents = 50_000L,
                creditLimitCents = 500_000L,
                billingDay = 5,
                dueDay = 20,
                enabled = false,
                createdAt = 3L,
            ),
            AccountEntity(
                id = LEND_ACCOUNT_ID,
                type = AccountType.BANK_DEBIT,
                name = "出借账户",
                balanceCents = 20_000L,
                creditLimitCents = null,
                billingDay = null,
                dueDay = null,
                enabled = true,
                createdAt = 4L,
            ),
        ),
        subCategories = listOf(
            SubCategoryEntity(
                id = FOOD_CATEGORY_ID,
                name = "饮食",
                type = SubCategoryType.EXPENSE,
                enabled = true,
            ),
            SubCategoryEntity(
                id = UNUSED_CATEGORY_ID,
                name = "未使用分类",
                type = SubCategoryType.EXPENSE,
                enabled = false,
            ),
        ),
        projects = listOf(
            ProjectEntity(
                id = MEAL_PROJECT_ID,
                name = "正餐",
                subCategoryId = FOOD_CATEGORY_ID,
                enabled = true,
            ),
            ProjectEntity(
                id = OLD_PROJECT_ID,
                name = "旧项目",
                subCategoryId = FOOD_CATEGORY_ID,
                enabled = false,
            ),
        ),
        counterparties = listOf(
            CounterpartyEntity(
                id = COUNTERPARTY_ID,
                name = "张三",
                note = "朋友,常联系",
            ),
        ),
        debts = listOf(
            DebtEntity(
                id = DEBT_ID,
                counterpartyId = COUNTERPARTY_ID,
                direction = DebtDirection.LEND,
                principalCents = 50_000L,
                settledCents = 20_000L,
                dueDateEpoch = 1_810_000_000_000L,
                issueGroupId = LEND_GROUP_ID,
                status = DebtStatus.OPEN,
                note = "买水果",
            ),
        ),
        entries = listOf(
            ExportRow(
                groupId = INCOME_GROUP_ID,
                timestampText = "2026-01-03-10-00-00-00",
                occurredAtEpoch = 1_767_500_000_000L,
                semanticType = SemanticType.INCOME,
                category = Category.INCOME,
                subCategoryId = null,
                projectId = null,
                note = "工资",
                linkedGroupId = null,
                accountId = BANK_ACCOUNT_ID,
                direction = EntryDirection.DEBIT,
                amountCents = 10_000L,
                balanceAfterCents = 10_000L,
            ),
            ExportRow(
                groupId = EXPENSE_GROUP_ID,
                timestampText = "2025-10-01-10-00-00-00",
                occurredAtEpoch = 1_759_000_000_000L,
                semanticType = SemanticType.EXPENSE,
                category = Category.EXPENSE,
                subCategoryId = FOOD_CATEGORY_ID,
                projectId = MEAL_PROJECT_ID,
                note = "午饭",
                linkedGroupId = null,
                accountId = BANK_ACCOUNT_ID,
                direction = EntryDirection.CREDIT,
                amountCents = 3_000L,
                balanceAfterCents = 7_000L,
            ),
            ExportRow(
                groupId = LEND_GROUP_ID,
                timestampText = "2026-01-01-10-00-00-00",
                occurredAtEpoch = 1_767_000_000_000L,
                semanticType = SemanticType.DEBT_LEND,
                category = Category.DEBT_LEND,
                subCategoryId = null,
                projectId = null,
                note = "借给张三",
                linkedGroupId = null,
                accountId = LEND_ACCOUNT_ID,
                direction = EntryDirection.CREDIT,
                amountCents = 50_000L,
                balanceAfterCents = 0L,
            ),
            // 收款事件时间早于借出（后补记），验证导入不按事件顺序重放债务。
            ExportRow(
                groupId = RECEIVE_GROUP_ID,
                timestampText = "2025-12-30-10-00-00-00",
                occurredAtEpoch = 1_766_000_000_000L,
                semanticType = SemanticType.DEBT_RECEIVE,
                category = Category.DEBT_RECEIVE,
                subCategoryId = null,
                projectId = null,
                note = "收回部分",
                linkedGroupId = LEND_GROUP_ID,
                accountId = LEND_ACCOUNT_ID,
                direction = EntryDirection.DEBIT,
                amountCents = 20_000L,
                balanceAfterCents = 20_000L,
            ),
        ),
        exportedAtEpoch = EXPORTED_AT,
        isPartial = isPartial,
    )
}
