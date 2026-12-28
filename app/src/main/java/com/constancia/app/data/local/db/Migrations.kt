package com.constancia.app.data.local.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** v1 → v2: historial de frecuencias. Solo añade una tabla vacía; no toca ningún dato existente. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `habit_schedules` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`habit_id` INTEGER NOT NULL, " +
                "`effective_from` INTEGER NOT NULL, " +
                "`frequency_type` TEXT NOT NULL, " +
                "`days_of_week` INTEGER NOT NULL, " +
                "`times_per_week` INTEGER, " +
                "`paused` INTEGER NOT NULL, " +
                "FOREIGN KEY(`habit_id`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_schedules_habit_id_effective_from` " +
                "ON `habit_schedules` (`habit_id`, `effective_from`)",
        )
    }
}

/** v2 → v3: tipos de hábito, cantidades, rutinas y tareas que se repiten. Solo añade columnas. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'CHECK'")
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `target_amount` INTEGER")
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `unit` TEXT")
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `day_part` TEXT NOT NULL DEFAULT 'ANY'")
        db.execSQL("ALTER TABLE `habit_logs` ADD COLUMN `amount` INTEGER")
        db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeat_rule` TEXT")
        db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeat_day` INTEGER")
        db.execSQL("ALTER TABLE `tasks` ADD COLUMN `next_task_id` INTEGER")
    }
}
