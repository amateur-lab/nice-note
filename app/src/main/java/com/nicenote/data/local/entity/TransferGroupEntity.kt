package com.nicenote.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.nicenote.domain.model.Category
import com.nicenote.domain.model.SemanticType
import com.nicenote.domain.model.TransferGroup

/**
 * transfer_groups 表（technical-design.md §3.2）。
 */
@Entity(
    tableName = "transfer_groups",
    indices = [
        Index(value = ["occurred_at_epoch"], name = "idx_tg_time"),
        Index(value = ["semantic_type", "occurred_at_epoch"], name = "idx_tg_type"),
    ],
)
data class TransferGroupEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "timestamp_text") val timestampText: String,
    @ColumnInfo(name = "occurred_at_epoch") val occurredAtEpoch: Long,
    @ColumnInfo(name = "semantic_type") val semanticType: SemanticType,
    val category: Category,
    @ColumnInfo(name = "sub_category_id") val subCategoryId: String?,
    @ColumnInfo(name = "project_id") val projectId: String?,
    @ColumnInfo(defaultValue = "''") val note: String,
    @ColumnInfo(name = "linked_group_id") val linkedGroupId: String?,
)

fun TransferGroupEntity.toDomain(): TransferGroup = TransferGroup(
    id = id,
    timestampText = timestampText,
    occurredAtEpoch = occurredAtEpoch,
    semanticType = semanticType,
    category = category,
    subCategoryId = subCategoryId,
    projectId = projectId,
    note = note,
    linkedGroupId = linkedGroupId,
)

fun TransferGroup.toEntity(): TransferGroupEntity = TransferGroupEntity(
    id = id,
    timestampText = timestampText,
    occurredAtEpoch = occurredAtEpoch,
    semanticType = semanticType,
    category = category,
    subCategoryId = subCategoryId,
    projectId = projectId,
    note = note,
    linkedGroupId = linkedGroupId,
)
