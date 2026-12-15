package app.aurora.launcher.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.concurrent.atomic.AtomicBoolean

@Database(
    entities = [
        WorkspacePageEntity::class,
        WorkspaceItemEntity::class,
        AppEntryEntity::class,
        WidgetInstanceEntity::class,
        ShortcutPinEntity::class,
        IconOverrideEntity::class,
        AppUsageDailyEntity::class,
        AppUsageSlotEntity::class,
        SearchHistoryEntity::class,
        LayoutSnapshotEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AuroraDatabase : RoomDatabase() {
    abstract fun auroraDao(): AuroraDao

    companion object {
        private val migrationPendingPartialIndex = AtomicBoolean(false)

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Drop out-of-band partial index so Room's post-migration schema validation passes;
                // PartialIndexCallback.onOpen recreates uq_item_cell right after validation once.
                migrationPendingPartialIndex.set(true)
                db.execSQL("DROP INDEX IF EXISTS `uq_item_cell`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_usage_slot` (
                        `package_name` TEXT NOT NULL,
                        `activity_class` TEXT NOT NULL,
                        `user_serial` INTEGER NOT NULL,
                        `time_bucket` TEXT NOT NULL,
                        `launch_count` INTEGER NOT NULL,
                        `last_launch_at` INTEGER NOT NULL,
                        PRIMARY KEY(`package_name`, `activity_class`, `user_serial`, `time_bucket`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `icon_override_v2` (
                        `package_name` TEXT NOT NULL,
                        `activity_class` TEXT NOT NULL,
                        `user_serial` INTEGER NOT NULL,
                        `pack_id` TEXT,
                        `drawable_name` TEXT,
                        `custom_image_path` TEXT,
                        PRIMARY KEY(`package_name`, `activity_class`, `user_serial`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `icon_override_v2` (
                        `package_name`,
                        `activity_class`,
                        `user_serial`,
                        `pack_id`,
                        `drawable_name`,
                        `custom_image_path`
                    )
                    SELECT `package_name`, `activity_class`, 0, `pack_id`, `drawable_name`, NULL
                    FROM `icon_override`
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE `icon_override`")
                db.execSQL("ALTER TABLE `icon_override_v2` RENAME TO `icon_override`")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        val PartialIndexCallback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                ensurePartialCellIndex(db)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                if (migrationPendingPartialIndex.compareAndSet(true, false)) {
                    ensurePartialCellIndex(db)
                }
            }

            private fun ensurePartialCellIndex(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS uq_item_cell
                    ON workspace_item(container, container_id, cell_x, cell_y)
                    WHERE span_x = 1 AND span_y = 1 AND container = 'DESKTOP'
                    """.trimIndent(),
                )
            }
        }
    }
}
