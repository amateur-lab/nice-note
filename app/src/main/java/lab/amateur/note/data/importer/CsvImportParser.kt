package lab.amateur.note.data.importer

import lab.amateur.note.data.export.CsvExportWriter
import lab.amateur.note.domain.exception.ImportException
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.SubCategoryType
import java.math.RoundingMode
import java.util.Locale

/**
 * 解析 NiceNote v2 备份 CSV。
 *
 * 只做格式、主数据约束与引用完整性校验；账户余额、债务结算等以快照为准，
 * 不重算。部分导出（is_partial=true）不在解析阶段拒绝，由导入仓储给出用户提示。
 */
internal object CsvImportParser {

    private val COLUMNS = CsvExportWriter.HEADER.withIndex()
        .associate { (index, name) -> name to index }

    private val LEGACY_HEADER = listOf(
        "group_id",
        "timestamp",
        "semantic_type",
        "account_name",
        "account_type",
        "direction",
        "amount",
        "category",
        "sub_category",
        "project",
        "counterparty",
        "note",
        "linked_group_id",
        "balance_after",
        "due_date_epoch",
    )

    fun parse(text: String): ParsedBackup {
        val records = CsvParser.parse(text)
        if (records.isEmpty()) {
            throw ImportException("CSV 为空，没有可导入的数据")
        }

        val header = records.first()
        if (header.fields == LEGACY_HEADER) {
            throw ImportException(
                "这是旧版 CSV 导出，不包含账户与主数据快照，无法完整恢复；" +
                    "请使用当前版本重新导出“全部”备份",
            )
        }
        if (header.fields != CsvExportWriter.HEADER) {
            throw ImportException(
                "CSV 表头不是 NiceNote v2 备份格式，请使用当前版本导出的“全部”备份",
            )
        }

        val dataRows = records.drop(1)
        if (dataRows.isEmpty()) {
            throw ImportException("CSV 只有表头，没有备份数据")
        }

        val accounts = mutableListOf<BackupAccount>()
        val subCategories = mutableListOf<BackupSubCategory>()
        val projects = mutableListOf<BackupProject>()
        val counterparties = mutableListOf<BackupCounterparty>()
        val groups = mutableListOf<BackupGroup>()
        val entries = mutableListOf<BackupEntry>()
        val debts = mutableListOf<BackupDebt>()
        var meta: Meta? = null

        dataRows.forEach { record ->
            if (record.fields.size != CsvExportWriter.HEADER.size) {
                throw ImportException(
                    "第 ${record.lineNumber} 行字段数为 ${record.fields.size}，" +
                        "应为 ${CsvExportWriter.HEADER.size} 列",
                )
            }
            when (record.required("record_type")) {
                "META" -> {
                    if (meta != null) {
                        throw ImportException("第 ${record.lineNumber} 行存在重复 META")
                    }
                    meta = parseMeta(record)
                }

                "ACCOUNT" -> accounts += parseAccount(record)
                "SUB_CATEGORY" -> subCategories += parseSubCategory(record)
                "PROJECT" -> projects += parseProject(record)
                "COUNTERPARTY" -> counterparties += parseCounterparty(record)
                "GROUP" -> groups += parseGroup(record)
                "ENTRY" -> entries += parseEntry(record)
                "DEBT" -> debts += parseDebt(record)
                else -> throw ImportException(
                    "第 ${record.lineNumber} 行 record_type 无效：" +
                        record.required("record_type"),
                )
            }
        }

        val parsedMeta = meta ?: throw ImportException("备份缺少 META 记录")
        val parsed = ParsedBackup(
            isPartial = parsedMeta.isPartial,
            exportedAtEpoch = parsedMeta.exportedAtEpoch,
            accounts = accounts,
            subCategories = subCategories,
            projects = projects,
            counterparties = counterparties,
            groups = groups,
            entries = entries,
            debts = debts,
        )
        validateUniqueIds(parsed)
        if (!parsed.isPartial) {
            validateReferences(parsed)
        }
        return parsed
    }

    private fun parseMeta(record: CsvRecord): Meta {
        val version = record.requiredLong("format_version")
        if (version != CsvExportWriter.FORMAT_VERSION.toLong()) {
            throw ImportException("不支持的备份格式版本：$version")
        }
        return Meta(
            exportedAtEpoch = record.requiredLong("exported_at_epoch"),
            isPartial = record.requiredBoolean("is_partial"),
        )
    }

    private fun parseAccount(record: CsvRecord): BackupAccount {
        val id = record.required("id")
        val name = record.required("name")
        val type = record.requiredEnum<AccountType>("type", "account type")
        val balanceCents = record.requiredCents("balance")
        if (balanceCents < 0) {
            throw ImportException("第 ${record.lineNumber} 行账户 $id 的余额不能为负")
        }
        val creditLimitCents = record.optionalCents("credit_limit")
        val billingDay = record.optionalDay("billing_day")
        val dueDay = record.optionalDay("due_day")
        if (type == AccountType.CREDIT) {
            if (creditLimitCents == null || creditLimitCents < 0) {
                throw ImportException("第 ${record.lineNumber} 行信用卡 $id 缺少有效额度")
            }
            // 早期版本曾允许初始欠款超过额度；历史备份按快照恢复，不据此拒绝。
            if (billingDay == null || dueDay == null) {
                throw ImportException("第 ${record.lineNumber} 行信用卡 $id 缺少账单日/还款日")
            }
        } else if (creditLimitCents != null || billingDay != null || dueDay != null) {
            throw ImportException(
                "第 ${record.lineNumber} 行账户 $id 不是信用卡，不应包含额度或账期字段",
            )
        }
        return BackupAccount(
            id = id,
            name = name,
            type = type,
            balanceCents = balanceCents,
            creditLimitCents = creditLimitCents,
            billingDay = billingDay,
            dueDay = dueDay,
            enabled = record.requiredBoolean("enabled"),
            createdAtEpoch = record.requiredLong("created_at_epoch"),
        )
    }

    private fun parseSubCategory(record: CsvRecord): BackupSubCategory = BackupSubCategory(
        id = record.required("id"),
        name = record.required("name"),
        type = record.requiredEnum<SubCategoryType>("type", "sub_category type"),
        enabled = record.requiredBoolean("enabled"),
    )

    private fun parseProject(record: CsvRecord): BackupProject = BackupProject(
        id = record.required("id"),
        name = record.required("name"),
        subCategoryId = record.required("parent_id"),
        enabled = record.requiredBoolean("enabled"),
    )

    private fun parseCounterparty(record: CsvRecord): BackupCounterparty = BackupCounterparty(
        id = record.required("id"),
        name = record.required("name"),
        note = record.raw("note"),
    )

    private fun parseGroup(record: CsvRecord): BackupGroup {
        val projectId = record.optional("project_id")
        val subCategoryId = record.optional("sub_category_id")
        if (projectId != null && subCategoryId == null) {
            throw ImportException(
                "第 ${record.lineNumber} 行交易组带有项目但缺少分类",
            )
        }
        val occurredAtEpoch = record.requiredLong("occurred_at_epoch")
        if (occurredAtEpoch < 0) {
            throw ImportException("第 ${record.lineNumber} 行交易时间不能为负")
        }
        return BackupGroup(
            id = record.required("id"),
            timestampText = record.required("timestamp_text"),
            occurredAtEpoch = occurredAtEpoch,
            semanticType = record.requiredEnum<SemanticType>("semantic_type", "semantic_type"),
            category = record.requiredEnum<Category>("category", "category"),
            subCategoryId = subCategoryId,
            projectId = projectId,
            note = record.raw("note"),
            linkedGroupId = record.optional("linked_group_id"),
        )
    }

    private fun parseEntry(record: CsvRecord): BackupEntry {
        val amountCents = record.requiredCents("amount")
        if (amountCents <= 0) {
            throw ImportException("第 ${record.lineNumber} 行分录金额必须大于 0")
        }
        val balanceAfterCents = record.requiredCents("balance_after")
        if (balanceAfterCents < 0) {
            throw ImportException("第 ${record.lineNumber} 行分录余额不能为负")
        }
        return BackupEntry(
            groupId = record.required("group_id"),
            accountId = record.required("account_id"),
            direction = record.requiredEnum<EntryDirection>("direction", "direction"),
            amountCents = amountCents,
            balanceAfterCents = balanceAfterCents,
        )
    }

    private fun parseDebt(record: CsvRecord): BackupDebt {
        val principalCents = record.requiredCents("amount")
        if (principalCents <= 0) {
            throw ImportException("第 ${record.lineNumber} 行债务本金必须大于 0")
        }
        val settledCents = record.requiredCents("settled")
        if (settledCents < 0 || settledCents > principalCents) {
            throw ImportException("第 ${record.lineNumber} 行债务已结清金额超出范围")
        }
        return BackupDebt(
            id = record.required("id"),
            counterpartyId = record.required("parent_id"),
            direction = record.requiredEnum<DebtDirection>("direction", "debt direction"),
            principalCents = principalCents,
            settledCents = settledCents,
            dueDateEpoch = record.optionalLong("due_date_epoch"),
            issueGroupId = record.required("group_id"),
            status = record.requiredEnum<DebtStatus>("status", "debt status"),
            note = record.raw("note"),
        )
    }

    private fun validateUniqueIds(parsed: ParsedBackup) {
        requireUniqueIds(parsed.accounts.map { it.id }, "账户")
        requireUniqueIds(parsed.subCategories.map { it.id }, "分类")
        requireUniqueIds(parsed.projects.map { it.id }, "项目")
        requireUniqueIds(parsed.counterparties.map { it.id }, "往来对象")
        requireUniqueIds(parsed.groups.map { it.id }, "交易组")
        requireUniqueIds(parsed.debts.map { it.id }, "债务")
        val duplicateIssueGroup = parsed.debts
            .groupingBy { it.issueGroupId }
            .eachCount()
            .extractDuplicate()
        if (duplicateIssueGroup != null) {
            throw ImportException("债务 issue_group_id 重复：$duplicateIssueGroup")
        }

        val duplicateAccountName = parsed.accounts
            .filter { it.enabled }
            .groupingBy { it.name }
            .eachCount()
            .extractDuplicate()
        if (duplicateAccountName != null) {
            throw ImportException("启用账户名称重复：$duplicateAccountName")
        }

        val duplicateSubCategory = parsed.subCategories
            .groupingBy { it.type to it.name }
            .eachCount()
            .extractDuplicate()
        if (duplicateSubCategory != null) {
            throw ImportException("分类名称重复：${duplicateSubCategory.second}")
        }

        val duplicateProject = parsed.projects
            .groupingBy { it.subCategoryId to it.name }
            .eachCount()
            .extractDuplicate()
        if (duplicateProject != null) {
            throw ImportException("项目名称重复：${duplicateProject.second}")
        }
    }

    private fun validateReferences(parsed: ParsedBackup) {
        val subCategoryIds = parsed.subCategories.map { it.id }.toSet()
        val projectById = parsed.projects.associateBy { it.id }
        parsed.projects.forEach { project ->
            if (project.subCategoryId !in subCategoryIds) {
                throw ImportException(
                    "项目 ${project.id} 所属分类不存在：${project.subCategoryId}",
                )
            }
        }

        val groupById = parsed.groups.associateBy { it.id }
        val accountIds = parsed.accounts.map { it.id }.toSet()
        val entriesByGroup = parsed.entries.groupBy { it.groupId }

        parsed.groups.forEach { group ->
            group.subCategoryId?.let { id ->
                if (id !in subCategoryIds) {
                    throw ImportException("交易组 ${group.id} 的分类不存在：$id")
                }
            }
            group.projectId?.let { id ->
                val project = projectById[id]
                    ?: throw ImportException("交易组 ${group.id} 的项目不存在：$id")
                if (project.subCategoryId != group.subCategoryId) {
                    throw ImportException("交易组 ${group.id} 的项目与分类不匹配")
                }
            }
            val groupEntries = entriesByGroup[group.id].orEmpty()
            if (groupEntries.isEmpty()) {
                throw ImportException("交易组 ${group.id} 没有分录")
            }
            validateGroupShape(group, groupEntries)
        }

        parsed.entries.forEach { entry ->
            if (entry.groupId !in groupById) {
                throw ImportException("分录所属交易组不存在：${entry.groupId}")
            }
            if (entry.accountId !in accountIds) {
                throw ImportException("分录所属账户不存在：${entry.accountId}")
            }
        }

        val counterpartyIds = parsed.counterparties.map { it.id }.toSet()
        val debtByIssueGroup = parsed.debts.associateBy { it.issueGroupId }
        parsed.debts.forEach { debt ->
            if (debt.counterpartyId !in counterpartyIds) {
                throw ImportException(
                    "债务 ${debt.id} 的往来对象不存在：${debt.counterpartyId}",
                )
            }
            val issueGroup = groupById[debt.issueGroupId]
                ?: throw ImportException(
                    "债务 ${debt.id} 的借出/借入交易组不存在：${debt.issueGroupId}",
                )
            val expectedSemantic = when (debt.direction) {
                DebtDirection.LEND -> SemanticType.DEBT_LEND
                DebtDirection.BORROW -> SemanticType.DEBT_BORROW
            }
            if (issueGroup.semanticType != expectedSemantic) {
                throw ImportException("债务 ${debt.id} 的方向与交易组不匹配")
            }
            val expectedStatus = if (debt.settledCents >= debt.principalCents) {
                DebtStatus.SETTLED
            } else {
                DebtStatus.OPEN
            }
            if (debt.status != expectedStatus) {
                throw ImportException("债务 ${debt.id} 的状态与已结清金额不匹配")
            }
        }

        // 借出/借入交易组必须对应一笔债务。
        parsed.groups
            .filter {
                it.semanticType == SemanticType.DEBT_LEND ||
                    it.semanticType == SemanticType.DEBT_BORROW
            }
            .forEach { group ->
                if (debtByIssueGroup[group.id] == null) {
                    throw ImportException("借出/借入交易组 ${group.id} 缺少债务记录")
                }
            }

        // 收款/还款必须能回指到方向匹配的债务；退款允许原支出已被删除，因此不强制。
        parsed.groups
            .filter {
                it.semanticType == SemanticType.DEBT_RECEIVE ||
                    it.semanticType == SemanticType.DEBT_REPAY
            }
            .forEach { group ->
                val linkedGroupId = group.linkedGroupId
                    ?: throw ImportException("交易组 ${group.id} 缺少关联债务")
                val linkedDebt = debtByIssueGroup[linkedGroupId]
                    ?: throw ImportException(
                        "交易组 ${group.id} 关联的债务不存在：$linkedGroupId",
                    )
                val expectedDirection = when (group.semanticType) {
                    SemanticType.DEBT_RECEIVE -> DebtDirection.LEND
                    SemanticType.DEBT_REPAY -> DebtDirection.BORROW
                    else -> error("非收款/还款交易组")
                }
                if (linkedDebt.direction != expectedDirection) {
                    throw ImportException("交易组 ${group.id} 关联的债务方向不匹配")
                }
            }
    }

    private fun validateGroupShape(
        group: BackupGroup,
        entries: List<BackupEntry>,
    ) {
        val expectedEntryCount = when (group.semanticType) {
            SemanticType.TRANSFER,
            SemanticType.INVEST_TRANSFER,
            SemanticType.CREDIT_CARD_REPAY -> 2

            SemanticType.INCOME,
            SemanticType.EXPENSE,
            SemanticType.DEBT_LEND,
            SemanticType.DEBT_BORROW,
            SemanticType.DEBT_RECEIVE,
            SemanticType.DEBT_REPAY,
            SemanticType.REFUND,
            SemanticType.INVEST_TRADE,
            SemanticType.ADJUSTMENT -> 1
        }
        if (entries.size != expectedEntryCount) {
            throw ImportException(
                "交易组 ${group.id} 的分录数应为 $expectedEntryCount，当前为 ${entries.size}",
            )
        }
        if (expectedEntryCount == 2) {
            val credit = entries.firstOrNull { it.direction == EntryDirection.CREDIT }
            val debit = entries.firstOrNull { it.direction == EntryDirection.DEBIT }
            if (credit == null || debit == null || credit.amountCents != debit.amountCents) {
                throw ImportException("交易组 ${group.id} 的转出/转入分录不匹配")
            }
        }
    }

    private fun requireUniqueIds(ids: List<String>, label: String) {
        val seen = HashSet<String>()
        ids.forEach { id ->
            if (!seen.add(id)) {
                throw ImportException("$label id 重复：$id")
            }
        }
    }

    private fun <T> Map<T, Int>.extractDuplicate(): T? =
        entries.firstOrNull { it.value > 1 }?.key

    private fun CsvRecord.raw(column: String): String = fields[COLUMNS.getValue(column)]

    private fun CsvRecord.required(column: String): String =
        raw(column).trim().takeIf { it.isNotEmpty() }
            ?: throw ImportException("第 $lineNumber 行 $column 不能为空")

    private fun CsvRecord.optional(column: String): String? =
        raw(column).trim().takeIf { it.isNotEmpty() }

    private fun CsvRecord.requiredLong(column: String): Long {
        val value = required(column)
        return value.toLongOrNull()
            ?: throw ImportException("第 $lineNumber 行 $column 不是有效整数：$value")
    }

    private fun CsvRecord.optionalLong(column: String): Long? {
        val value = optional(column) ?: return null
        return value.toLongOrNull()
            ?: throw ImportException("第 $lineNumber 行 $column 不是有效整数：$value")
    }

    private fun CsvRecord.requiredCents(column: String): Long =
        parseCents(column, required(column))

    private fun CsvRecord.optionalCents(column: String): Long? =
        optional(column)?.let { parseCents(column, it) }

    private fun CsvRecord.parseCents(column: String, value: String): Long {
        val decimal = value.toBigDecimalOrNull()
            ?: throw ImportException("第 $lineNumber 行 $column 不是有效金额：$value")
        return try {
            decimal.setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact()
        } catch (_: ArithmeticException) {
            throw ImportException(
                "第 $lineNumber 行 $column 小数位超过两位或数值超出范围：$value",
            )
        }
    }

    private fun CsvRecord.optionalDay(column: String): Int? {
        val value = optionalLong(column) ?: return null
        if (value !in 1..28) {
            throw ImportException("第 $lineNumber 行 $column 必须在 1-28 之间")
        }
        return value.toInt()
    }

    private fun CsvRecord.requiredBoolean(column: String): Boolean =
        when (required(column).lowercase(Locale.US)) {
            "true" -> true
            "false" -> false
            else -> throw ImportException("第 $lineNumber 行 $column 必须是 true/false")
        }

    private inline fun <reified T : Enum<T>> CsvRecord.requiredEnum(
        column: String,
        label: String,
    ): T {
        val value = required(column)
        return try {
            enumValueOf<T>(value)
        } catch (_: IllegalArgumentException) {
            throw ImportException("第 $lineNumber 行 $label 的值无效：$value")
        }
    }

    private data class Meta(
        val exportedAtEpoch: Long,
        val isPartial: Boolean,
    )
}
