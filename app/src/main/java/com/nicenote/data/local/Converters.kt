package com.nicenote.data.local

import androidx.room.TypeConverter
import com.nicenote.domain.model.AccountType

/**
 * Room 枚举落库转换：枚举以 name 文本存储，便于 SQL 过滤与后续迁移。
 */
class Converters {

    @TypeConverter
    fun fromAccountType(type: AccountType): String = type.name

    @TypeConverter
    fun toAccountType(value: String): AccountType = AccountType.valueOf(value)
}
