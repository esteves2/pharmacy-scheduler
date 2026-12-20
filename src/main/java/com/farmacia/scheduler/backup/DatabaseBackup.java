package com.farmacia.scheduler.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Copies the SQLite database into a {@code backups} folder next to it, once per launch, before
 * Spring and Flyway open it. Plain Java on purpose: it runs from {@code main()} before the
 * application context exists. Decision 045.
 *
 * <p>The copy uses SQLite's {@code VACUUM INTO}, which writes a consistent snapshot even if
 * another connection (a second app instance) has the file open, where a raw file copy could
 * catch a half-written page.
 *
 * <p>The snapshot goes to a {@code .tmp} file first and only gets its final name once it is
 * complete, so a failed run (disk full, corrupt database) never leaves a broken file that counts
 * as a backup. Each run records its outcome in {@value #STATUS_FILE}, the one place a failure
 * shows when the app runs without a console.
 *
 * <p>Retention: every backup from the last {@value #RETENTION_DAYS} days stays, and the newest
 * {@value #MIN_KEPT} stay whatever their age. Dates come from the file names, not file times.
 */
public final class DatabaseBackup {

    static final int RETENTION_DAYS = 60;
    static final int MIN_KEPT = 10;
    static final String STATUS_FILE = "last-backup.txt";

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final Pattern BACKUP_NAME = Pattern.compile("pharmacy-(\\d{8})-(\\d{6})\\.db");

    private final Path database;
    private final Path backupDir;

    public DatabaseBackup(Path database, Path backupDir) {
        this.database = database;
        this.backupDir = backupDir;
    }

    /** For {@code main()}: backs up to {@code <data dir>/backups}. Never throws. */
    public static void runBeforeStartup(Path database) {
        new DatabaseBackup(database, database.resolveSibling("backups")).run(LocalDateTime.now());
    }

    /**
     * Runs one backup and records the outcome in {@value #STATUS_FILE}. Never throws: a failed
     * backup must not stop the pharmacy from opening the schedule.
     */
    void run(LocalDateTime now) {
        String status;
        try {
            status = backup(now)
                    .map(p -> "OK " + now + " " + p.getFileName())
                    .orElse("SKIPPED " + now + " (no database yet, or a backup with this time exists)");
        } catch (Exception e) {
            status = "FAILED " + now + " " + e;
        }
        System.out.println("Database backup: " + status);
        try {
            Files.createDirectories(backupDir);
            Files.writeString(backupDir.resolve(STATUS_FILE), status + System.lineSeparator());
        } catch (IOException | RuntimeException e) {
            System.err.println("Could not write backup status: " + e);
        }
    }

    /**
     * Writes a snapshot and prunes old ones. Returns the new file, or empty when there is
     * nothing to back up yet (first launch) or a backup with this timestamp already exists.
     */
    public Optional<Path> backup(LocalDateTime now) throws IOException, SQLException {
        if (!Files.isRegularFile(database) || Files.size(database) == 0) {
            return Optional.empty();
        }
        Files.createDirectories(backupDir);
        deleteLeftoverTempFiles();
        Path target = backupDir.resolve("pharmacy-" + STAMP.format(now) + ".db");
        if (Files.exists(target)) {
            return Optional.empty();
        }
        Path temp = backupDir.resolve(target.getFileName() + ".tmp");
        try {
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + database);
                 Statement s = c.createStatement()) {
                s.execute("VACUUM INTO '" + temp.toString().replace("'", "''") + "'");
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
        prune(now.toLocalDate());
        return Optional.of(target);
    }

    /** Removes {@code .tmp} files a crashed run (power cut mid-copy) may have left behind. */
    private void deleteLeftoverTempFiles() throws IOException {
        try (Stream<Path> files = Files.list(backupDir)) {
            for (Path p : files.filter(f -> f.getFileName().toString().endsWith(".db.tmp")).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    /** Deletes backups older than the retention window, always keeping the newest MIN_KEPT. */
    void prune(LocalDate today) throws IOException {
        List<Backup> backups = new ArrayList<>();
        try (Stream<Path> files = Files.list(backupDir)) {
            files.forEach(p -> parse(p).ifPresent(backups::add));
        }
        backups.sort(Comparator.comparing(Backup::stamp).reversed());
        LocalDate cutoff = today.minusDays(RETENTION_DAYS);
        for (int i = MIN_KEPT; i < backups.size(); i++) {
            Backup b = backups.get(i);
            if (b.stamp().toLocalDate().isBefore(cutoff)) {
                Files.deleteIfExists(b.path());
            }
        }
    }

    private static Optional<Backup> parse(Path p) {
        Matcher m = BACKUP_NAME.matcher(p.getFileName().toString());
        if (!m.matches()) return Optional.empty();
        try {
            return Optional.of(new Backup(p, LocalDateTime.parse(m.group(1) + "-" + m.group(2), STAMP)));
        } catch (RuntimeException e) {
            return Optional.empty(); // a name that looks like a backup but isn't a real date
        }
    }

    private record Backup(Path path, LocalDateTime stamp) {}
}
