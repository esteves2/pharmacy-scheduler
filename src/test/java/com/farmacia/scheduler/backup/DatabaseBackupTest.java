package com.farmacia.scheduler.backup;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Decision 045: launch-time database backup. */
class DatabaseBackupTest {

    @TempDir Path dir;

    private Path createDb(Path db, int rows) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             Statement s = c.createStatement()) {
            s.execute("CREATE TABLE t (id INTEGER PRIMARY KEY, v TEXT)");
            for (int i = 0; i < rows; i++) s.execute("INSERT INTO t (v) VALUES ('row" + i + "')");
        }
        return db;
    }

    private int countRows(Path db) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM t")) {
            return rs.getInt(1);
        }
    }

    private long backupCount(Path backups) throws Exception {
        try (Stream<Path> files = Files.list(backups)) {
            return files.count();
        }
    }

    @Test
    void backup_writesAReadableSnapshotWithTheData() throws Exception {
        Path db = createDb(dir.resolve("pharmacy.db"), 5);
        Path backups = dir.resolve("backups");

        Optional<Path> result = new DatabaseBackup(db, backups).backup(LocalDateTime.of(2026, 12, 20, 9, 30, 0));

        assertThat(result).hasValue(backups.resolve("pharmacy-20261220-093000.db"));
        assertThat(countRows(result.get())).isEqualTo(5);
        assertThat(countRows(db)).isEqualTo(5); // source untouched
    }

    @Test
    void backup_isConsistentWhileAnotherConnectionHoldsTheDatabase() throws Exception {
        Path db = createDb(dir.resolve("pharmacy.db"), 3);
        try (Connection other = DriverManager.getConnection("jdbc:sqlite:" + db)) {
            other.setAutoCommit(false);
            other.createStatement().execute("INSERT INTO t (v) VALUES ('uncommitted')");

            Path copy = new DatabaseBackup(db, dir.resolve("backups"))
                    .backup(LocalDateTime.of(2026, 12, 20, 9, 30, 0)).orElseThrow();

            assertThat(countRows(copy)).isEqualTo(3); // committed state only
            other.rollback();
        }
    }

    @Test
    void backup_skipsWhenThereIsNoDatabaseYet() throws Exception {
        Path backups = dir.resolve("backups");

        Optional<Path> result = new DatabaseBackup(dir.resolve("pharmacy.db"), backups)
                .backup(LocalDateTime.of(2026, 12, 20, 9, 30, 0));

        assertThat(result).isEmpty();
        assertThat(backups).doesNotExist();
    }

    @Test
    void run_onACorruptDatabase_leavesNoBackupFileAndRecordsTheFailure() throws Exception {
        Path db = Files.writeString(dir.resolve("pharmacy.db"), "this is not an SQLite database, just text");
        Path backups = dir.resolve("backups");

        new DatabaseBackup(db, backups).run(LocalDateTime.of(2026, 12, 20, 9, 30, 0)); // must not throw

        try (Stream<Path> files = Files.list(backups)) {
            assertThat(files.map(p -> p.getFileName().toString()))
                    .containsExactly(DatabaseBackup.STATUS_FILE); // no .db, no .db.tmp left behind
        }
        assertThat(Files.readString(backups.resolve(DatabaseBackup.STATUS_FILE))).startsWith("FAILED ");
    }

    @Test
    void run_recordsSuccessInTheStatusFile() throws Exception {
        Path db = createDb(dir.resolve("pharmacy.db"), 1);
        Path backups = dir.resolve("backups");

        new DatabaseBackup(db, backups).run(LocalDateTime.of(2026, 12, 20, 9, 30, 0));

        assertThat(Files.readString(backups.resolve(DatabaseBackup.STATUS_FILE)))
                .startsWith("OK ").contains("pharmacy-20261220-093000.db");
    }

    @Test
    void backup_removesTempFilesLeftByACrashedRun() throws Exception {
        Path db = createDb(dir.resolve("pharmacy.db"), 1);
        Path backups = Files.createDirectories(dir.resolve("backups"));
        Path leftover = Files.writeString(backups.resolve("pharmacy-20261219-080000.db.tmp"), "half a copy");

        new DatabaseBackup(db, backups).backup(LocalDateTime.of(2026, 12, 20, 9, 30, 0));

        assertThat(leftover).doesNotExist();
        assertThat(backups.resolve("pharmacy-20261220-093000.db")).exists();
    }

    @Test
    void prune_dropsOldBackupsButKeepsTheNewestTen() throws Exception {
        Path backups = Files.createDirectories(dir.resolve("backups"));
        LocalDate today = LocalDate.of(2026, 12, 20);
        // 12 old backups (well past the 60-day window), one per day in early 2026.
        for (int d = 1; d <= 12; d++) {
            Files.createFile(backups.resolve("pharmacy-202601%02d-080000.db".formatted(d)));
        }
        Files.createFile(backups.resolve("notes.txt")); // not a backup: never touched

        new DatabaseBackup(dir.resolve("pharmacy.db"), backups).prune(today);

        // Only the 2 oldest go: the newest 10 stay even though they are all past the window.
        assertThat(backups.resolve("pharmacy-20260101-080000.db")).doesNotExist();
        assertThat(backups.resolve("pharmacy-20260102-080000.db")).doesNotExist();
        assertThat(backups.resolve("pharmacy-20260103-080000.db")).exists();
        assertThat(backups.resolve("notes.txt")).exists();
        assertThat(backupCount(backups)).isEqualTo(11);
    }

    @Test
    void prune_keepsEverythingInsideTheRetentionWindow() throws Exception {
        Path backups = Files.createDirectories(dir.resolve("backups"));
        LocalDate today = LocalDate.of(2026, 12, 20);
        // 15 backups across the last 15 days, three of them on the same day.
        for (int d = 0; d < 13; d++) {
            Files.createFile(backups.resolve("pharmacy-%s-080000.db"
                    .formatted(today.minusDays(d).toString().replace("-", ""))));
        }
        Files.createFile(backups.resolve("pharmacy-20261220-120000.db"));
        Files.createFile(backups.resolve("pharmacy-20261220-170000.db"));

        new DatabaseBackup(dir.resolve("pharmacy.db"), backups).prune(today);

        assertThat(backupCount(backups)).isEqualTo(15);
    }
}
