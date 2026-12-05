package lab.amateur.note.data.local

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
 * 2 -> 3：新增往来对象与债务表（technical-design.md §2.4 / §3.2）。
 * 收款/还款通过 transfer_groups.linked_group_id 关联 debts.issue_group_id，不改现有表。
 * 迁移发布后不得修改；后续结构变更必须新增更高版本的迁移。
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `counterparties` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `note` TEXT NOT NULL DEFAULT '',
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_counterparty_name` ON `counterparties` (`name`)",
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `debts` (
                `id` TEXT NOT NULL,
                `counterparty_id` TEXT NOT NULL,
                `direction` TEXT NOT NULL,
                `principal_cents` INTEGER NOT NULL,
                `settled_cents` INTEGER NOT NULL DEFAULT 0,
                `due_date_epoch` INTEGER,
                `issue_group_id` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `note` TEXT NOT NULL DEFAULT '',
                PRIMARY KEY(`id`),
                FOREIGN KEY(`counterparty_id`) REFERENCES `counterparties`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_debt_counterparty` ON `debts` (`counterparty_id`)",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `idx_debt_issue_group` ON `debts` (`issue_group_id`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_debt_status_due` ON `debts` " +
                "(`status`, `due_date_epoch`)",
        )
    }
}

/**
 * 3 -> 4：新增自定义分类（大类 sub_categories）与小类（projects）表，
 * 并补种原写死的默认分类及默认小类。
 * 迁移发布后不得修改；后续结构变更必须新增更高版本的迁移。
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sub_categories` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `enabled` INTEGER NOT NULL DEFAULT 1,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_sub_category_type_enabled` " +
                "ON `sub_categories` (`type`, `enabled`)",
        )
        insertDefaultSubCategories(db)

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `projects` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `sub_category_id` TEXT NOT NULL,
                `enabled` INTEGER NOT NULL DEFAULT 1,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`sub_category_id`) REFERENCES `sub_categories`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `idx_project_sub_category` " +
                "ON `projects` (`sub_category_id`)",
        )
        insertDefaultProjects(db)
    }
}
