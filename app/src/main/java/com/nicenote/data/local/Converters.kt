package com.nicenote.data.local

import androidx.room.TypeConverter
import com.nicenote.domain.model.AccountType
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.EntryDirection
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TradeSide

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
    fun fromEntryDirection(direction: EntryDirection): String = direction.name

    @TypeConverter
    fun toEntryDirection(value: String): EntryDirection = EntryDirection.valueOf(value)

    @TypeConverter
    fun fromTradeSide(side: TradeSide): String = side.name

    @TypeConverter
    fun toTradeSide(value: String): TradeSide = TradeSide.valueOf(value)
}
