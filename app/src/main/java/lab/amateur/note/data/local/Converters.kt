package lab.amateur.note.data.local

import androidx.room.TypeConverter
import lab.amateur.note.domain.model.AccountType
import lab.amateur.note.domain.model.Category
import lab.amateur.note.domain.model.DebtDirection
import lab.amateur.note.domain.model.DebtStatus
import lab.amateur.note.domain.model.EntryDirection
import lab.amateur.note.domain.model.SemanticType
import lab.amateur.note.domain.model.SubCategoryType

/**
 * Room 枚举落库转换：枚举以 name 文本存储，便于 SQL 过滤与后续迁移。
 */
class Converters {

    @TypeConverter
    fun fromAccountType(type: AccountType): String = type.name

    @TypeConverter
    fun toAccountType(value: String): AccountType = AccountType.valueOf(value)

    @TypeConverter
    fun fromSemanticType(type: SemanticType): String = type.name

    @TypeConverter
    fun toSemanticType(value: String): SemanticType = SemanticType.valueOf(value)

    @TypeConverter
    fun fromCategory(category: Category): String = category.name

    @TypeConverter
    fun toCategory(value: String): Category = Category.valueOf(value)

    @TypeConverter
    fun fromSubCategoryType(type: SubCategoryType): String = type.name

    @TypeConverter
    fun toSubCategoryType(value: String): SubCategoryType = SubCategoryType.valueOf(value)

    @TypeConverter
    fun fromEntryDirection(direction: EntryDirection): String = direction.name

    @TypeConverter
    fun toEntryDirection(value: String): EntryDirection = EntryDirection.valueOf(value)

    @TypeConverter
    fun fromDebtDirection(direction: DebtDirection): String = direction.name

    @TypeConverter
    fun toDebtDirection(value: String): DebtDirection = DebtDirection.valueOf(value)

    @TypeConverter
    fun fromDebtStatus(status: DebtStatus): String = status.name

    @TypeConverter
    fun toDebtStatus(value: String): DebtStatus = DebtStatus.valueOf(value)
}
