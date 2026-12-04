package com.nicenote.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 1 -> 2：新增交易组与分录表（technical-design.md §3.2）。
 * 迁移发布后不得修改；后续结构变更必须新增更高版本的迁移。
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `transfer_groups` (
                `id` TEXT NOT NULL,
                `timestamp_text` TEXT NOT NULL,
                `occurred_at_epoch` INTEGER NOT NULL,
                `semantic_type` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `sub_category_id` TEXT,
                `project_id` TEXT,
                `note` TEXT NOT NULL DEFAULT '',
                `linked_group_id` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_tg_time` ON `transfer_groups` (`occurred_at_epoch`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_tg_type` ON `transfer_groups` " +
                "(`semantic_type`, `occurred_at_epoch`)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ledger_entries` (
                `id` TEXT NOT NULL,
                `group_id` TEXT NOT NULL,
                `account_id` TEXT NOT NULL,
                `direction` TEXT NOT NULL,
                `amount_cents` INTEGER NOT NULL,
                `balance_after_cents` INTEGER NOT NULL,
                `occurred_at_epoch` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`group_id`) REFERENCES `transfer_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_entry_group` ON `ledger_entries` (`group_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_entry_account_time` ON `ledger_entries` " +
                "(`account_id`, `occurred_at_epoch`)",
        )
    }
}

/**
 * 2 -> 3：新增投资持仓缓存表与投资交易明细表（切片 10）。
 * investment_trades 是回滚/盈亏重算的事实来源，investment_positions 由其在同一事务内重算。
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `investment_positions` (
                `id` TEXT NOT NULL,
                `account_id` TEXT NOT NULL,
                `symbol` TEXT NOT NULL,
                `quantity_milli` INTEGER NOT NULL,
                `cost_cents` INTEGER NOT NULL,
                `market_value_cents` INTEGER NOT NULL,
                `realized_pnl_cents` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `idx_position_account_symbol` ON " +
                "`investment_positions` (`account_id`, `symbol`)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `investment_trades` (
                `group_id` TEXT NOT NULL,
                `account_id` TEXT NOT NULL,
                `symbol` TEXT NOT NULL,
                `side` TEXT NOT NULL,
                `quantity_milli` INTEGER NOT NULL,
                `unit_price_cents` INTEGER NOT NULL,
                `amount_cents` INTEGER NOT NULL,
                `cost_basis_cents` INTEGER NOT NULL,
                `realized_pnl_cents` INTEGER NOT NULL,
                `occurred_at_epoch` INTEGER NOT NULL,
                PRIMARY KEY(`group_id`),
                FOREIGN KEY(`group_id`) REFERENCES `transfer_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_trade_position` ON `investment_trades` " +
                "(`account_id`, `symbol`, `occurred_at_epoch`)",
        )
    }
}
