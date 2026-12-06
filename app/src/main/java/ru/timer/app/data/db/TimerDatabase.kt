package ru.timer.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ru.timer.app.data.Presets
import ru.timer.app.domain.model.normalizeProgramNameKey

@Database(
    entities = [WorkoutProgramEntity::class],
    version = 4,
    exportSchema = true,
)
abstract class TimerDatabase : RoomDatabase() {

    abstract fun workoutProgramDao(): WorkoutProgramDao

    companion object {
        private const val DB_NAME = "timer.db"

        fun create(context: Context): TimerDatabase = Room.databaseBuilder(
            context.applicationContext,
            TimerDatabase::class.java,
            DB_NAME,
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).addCallback(
            object : Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    seedPresets(db)
                }
            },
        ).build()

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE workout_programs ADD COLUMN mediaJson TEXT NOT NULL DEFAULT '[]'",
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE workout_programs ADD COLUMN mediaOptimized INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE workout_programs ADD COLUMN infoJson TEXT NOT NULL DEFAULT '[]'",
                )
            }
        }

        /** Пресеты вставляются один раз — при создании базы. */
        private fun seedPresets(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            Presets.programs.forEachIndexed { index, program ->
                val createdAt = now - index
                db.execSQL(
                    """
                    INSERT INTO workout_programs
                        (name, nameKey, prepareSec, workSec, restSec, rounds, createdAt, updatedAt, mediaJson, mediaOptimized)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(
                        program.name,
                        normalizeProgramNameKey(program.name),
                        program.prepareSec,
                        program.workSec,
                        program.restSec,
                        program.rounds,
                        createdAt,
                        createdAt,
                        "[]",
                        0,
                    ),
                )
            }
        }
    }
}
