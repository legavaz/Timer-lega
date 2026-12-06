package ru.timer.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ru.timer.app.data.Presets
import ru.timer.app.domain.model.ExerciseMedia
import ru.timer.app.domain.model.RoundMediaType
import ru.timer.app.domain.model.TagCatalog
import ru.timer.app.domain.model.normalizeProgramNameKey
import java.util.UUID

@Database(
    entities = [
        WorkoutProgramEntity::class,
        ExerciseEntity::class,
        ProgramItemEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class TimerDatabase : RoomDatabase() {

    abstract fun workoutProgramDao(): WorkoutProgramDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun programItemDao(): ProgramItemDao

    companion object {
        private const val DB_NAME = "timer.db"

        fun create(context: Context): TimerDatabase = Room.databaseBuilder(
            context.applicationContext,
            TimerDatabase::class.java,
            DB_NAME,
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).addCallback(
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

        /** Линейные программы: справочник упражнений + пункты программы. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                createNewTables(db)
                migratePrograms(db)
            }
        }

        private fun createNewTables(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `exercises` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `externalId` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `tagsJson` TEXT NOT NULL,
                    `mediaJson` TEXT NOT NULL,
                    `mediaIntervalSec` INTEGER NOT NULL,
                    `mediaOptimized` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_exercises_externalId` " +
                    "ON `exercises` (`externalId`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `program_items` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `programId` INTEGER NOT NULL,
                    `position` INTEGER NOT NULL,
                    `exerciseId` INTEGER NOT NULL,
                    `workSec` INTEGER,
                    `pauseBeforeSec` INTEGER,
                    `customTiming` INTEGER NOT NULL,
                    FOREIGN KEY(`programId`) REFERENCES `workout_programs`(`id`)
                        ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`exerciseId`) REFERENCES `exercises`(`id`)
                        ON UPDATE NO ACTION ON DELETE RESTRICT
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_program_items_programId_position` " +
                    "ON `program_items` (`programId`, `position`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_program_items_exerciseId` " +
                    "ON `program_items` (`exerciseId`)",
            )
        }

        private fun migratePrograms(db: SupportSQLiteDatabase) {
            val programs = mutableListOf<OldProgram>()
            db.query(
                "SELECT id, rounds, mediaJson, infoJson FROM workout_programs ORDER BY id",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    programs += OldProgram(
                        id = cursor.getLong(0),
                        rounds = cursor.getInt(1),
                        mediaJson = cursor.getString(2),
                        infoJson = cursor.getString(3),
                    )
                }
            }

            programs.forEach { program ->
                val media = RoundMediaCodec.decode(program.mediaJson)
                val info = RoundInfoCodec.decode(program.infoJson)
                val exerciseIds = mutableMapOf<String, Long>()

                for (round in 1..program.rounds.coerceAtLeast(0)) {
                    val roundMedia = media.firstOrNull { it.round == round }
                        ?.takeIf { it.type != RoundMediaType.Video && it.files.isNotEmpty() }
                    val roundInfo = info.firstOrNull { it.round == round }
                    val title = roundInfo?.title?.trim().orEmpty()
                    val description = roundInfo?.description?.trim().orEmpty()

                    val exerciseId = if (
                        roundMedia == null && title.isBlank() && description.isBlank()
                    ) {
                        serviceExerciseId(db)
                    } else {
                        val key = "$title|$description|" +
                            "${roundMedia?.type}|${roundMedia?.intervalSec}|" +
                            "${roundMedia?.files?.size ?: 0}"
                        exerciseIds.getOrPut(key) {
                            insertExercise(
                                db = db,
                                name = title.ifBlank { "Упражнение $round" },
                                description = description,
                                tags = roundInfo?.tags.orEmpty(),
                                media = roundMedia,
                            )
                        }
                    }

                    insertProgramItem(db, program.id, round, exerciseId)
                }
            }
        }

        private fun serviceExerciseId(db: SupportSQLiteDatabase): Long {
            val existing = db.query(
                "SELECT id FROM exercises WHERE externalId = 'service:interval' LIMIT 1",
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
            if (existing != null) return existing

            val now = System.currentTimeMillis()
            db.execSQL(
                """
                INSERT INTO exercises
                    (externalId, name, description, tagsJson, mediaJson, mediaIntervalSec,
                     mediaOptimized, createdAt, updatedAt)
                VALUES ('service:interval', 'Интервальная работа', '', '[]', 'null', 10, 1, ?, ?)
                """.trimIndent(),
                arrayOf(now, now),
            )
            return db.query("SELECT last_insert_rowid()").use { cursor ->
                cursor.moveToFirst()
                cursor.getLong(0)
            }
        }

        private fun insertExercise(
            db: SupportSQLiteDatabase,
            name: String,
            description: String,
            tags: List<String>,
            media: ru.timer.app.domain.model.RoundMedia?,
        ): Long {
            val now = System.currentTimeMillis()
            val exerciseMedia = media?.let {
                ExerciseMedia(
                    type = it.type,
                    intervalSec = it.intervalSec,
                    files = it.files,
                )
            }
            db.execSQL(
                """
                INSERT INTO exercises
                    (externalId, name, description, tagsJson, mediaJson, mediaIntervalSec,
                     mediaOptimized, createdAt, updatedAt)
                VALUES (?, ?, ?, ?, ?, ?, 0, ?, ?)
                """.trimIndent(),
                arrayOf(
                    UUID.randomUUID().toString(),
                    name,
                    description,
                    TagCodec.encode(TagCatalog.resolveSlugs(tags)),
                    ExerciseMediaCodec.encode(exerciseMedia),
                    exerciseMedia?.intervalSec ?: 10,
                    now,
                    now,
                ),
            )
            return db.query("SELECT last_insert_rowid()").use { cursor ->
                cursor.moveToFirst()
                cursor.getLong(0)
            }
        }

        private fun insertProgramItem(
            db: SupportSQLiteDatabase,
            programId: Long,
            position: Int,
            exerciseId: Long,
        ) {
            db.execSQL(
                """
                INSERT INTO program_items
                    (programId, position, exerciseId, workSec, pauseBeforeSec, customTiming)
                VALUES (?, ?, ?, NULL, NULL, 0)
                """.trimIndent(),
                arrayOf(programId, position, exerciseId),
            )
        }

        /** Пресеты вставляются один раз — при создании базы. */
        private fun seedPresets(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            val serviceId = serviceExerciseId(db)
            Presets.programs.forEachIndexed { index, program ->
                val createdAt = now - index
                db.execSQL(
                    """
                    INSERT INTO workout_programs
                        (name, nameKey, prepareSec, workSec, restSec, rounds, createdAt, updatedAt, mediaJson, mediaOptimized)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, '[]', 1)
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
                    ),
                )
                val programId = db.query("SELECT last_insert_rowid()").use { cursor ->
                    cursor.moveToFirst()
                    cursor.getLong(0)
                }
                for (round in 1..program.rounds) {
                    insertProgramItem(db, programId, round, serviceId)
                }
            }
        }

        private data class OldProgram(
            val id: Long,
            val rounds: Int,
            val mediaJson: String,
            val infoJson: String,
        )
    }
}
