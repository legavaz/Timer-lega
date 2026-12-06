-- Add per-exercise slideshow interval
ALTER TABLE "Exercise" ADD COLUMN "mediaIntervalSec" INTEGER NOT NULL DEFAULT 10;

-- Remove free tags and their links
DELETE FROM "ExerciseTag"
WHERE "tagId" IN (SELECT "id" FROM "Tag" WHERE "kind" = 'FREE');

DELETE FROM "Tag" WHERE "kind" = 'FREE';

-- Create linear program items
CREATE TABLE "ProgramItem" (
    "id" TEXT NOT NULL,
    "programId" TEXT NOT NULL,
    "position" INTEGER NOT NULL,
    "exerciseId" TEXT NOT NULL,
    "workSec" INTEGER,
    "pauseBeforeSec" INTEGER,
    "customTiming" BOOLEAN NOT NULL DEFAULT false,

    CONSTRAINT "ProgramItem_pkey" PRIMARY KEY ("id")
);

CREATE INDEX "ProgramItem_exerciseId_idx" ON "ProgramItem"("exerciseId");
CREATE UNIQUE INDEX "ProgramItem_programId_position_key" ON "ProgramItem"("programId", "position");

-- Convert existing rounds into program items with default timings
INSERT INTO "ProgramItem" (
    "id",
    "programId",
    "position",
    "exerciseId",
    "workSec",
    "pauseBeforeSec",
    "customTiming"
)
SELECT
    "id",
    "programId",
    "round",
    "exerciseId",
    NULL,
    NULL,
    false
FROM "ProgramRound";

-- Drop legacy round table
ALTER TABLE "ProgramRound" DROP CONSTRAINT "ProgramRound_exerciseId_fkey";
ALTER TABLE "ProgramRound" DROP CONSTRAINT "ProgramRound_programId_fkey";
DROP TABLE "ProgramRound";

-- Rounds are now derived from program items
ALTER TABLE "Program" DROP COLUMN "rounds";

-- Foreign keys for program items
ALTER TABLE "ProgramItem" ADD CONSTRAINT "ProgramItem_programId_fkey"
    FOREIGN KEY ("programId") REFERENCES "Program"("id") ON DELETE CASCADE ON UPDATE CASCADE;

ALTER TABLE "ProgramItem" ADD CONSTRAINT "ProgramItem_exerciseId_fkey"
    FOREIGN KEY ("exerciseId") REFERENCES "Exercise"("id") ON DELETE RESTRICT ON UPDATE CASCADE;
