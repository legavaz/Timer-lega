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
    version = 2,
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
        ).addMigrations(MIGRATION_1_2).addCallback(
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

        /** Пресеты вставляются один раз — при создании базы. */
        private fun seedPresets(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            Presets.programs.forEachIndexed { index, program ->
                val createdAt = now - index
                db.execSQL(
                    """
                    INSERT INTO workout_programs
                        (name, nameKey, prepareSec, workSec, restSec, rounds, createdAt, updatedAt, mediaJson)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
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
                    ),
                )
            }
        }
    }
}
