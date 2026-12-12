package com.torquebook.backup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Copies the whole H2 database into a zip file, and keeps only the newest few copies.
 *
 * It uses H2's own SQL command BACKUP TO, which is safe while the application is running:
 * the database writes a consistent copy of itself. Copying the data file by hand while the
 * app runs could catch it half-written.
 *
 * This class is plain Java (no Spring annotations). BackupConfig constructs it and decides
 * when it runs; see there.
 */
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    /** Only files with exactly this shape are ever deleted, so nothing else in the folder is at risk. */
    static final Pattern OWN_FILE = Pattern.compile("torquebook-\\d{8}-\\d{6}-\\d{3}\\.zip");

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final Path folder;
    private final int keep;

    public BackupService(JdbcTemplate jdbc, Clock clock, Path folder, int keep) {
        if (keep < 1) {
            throw new IllegalStateException("torquebook.backup.keep must be 1 or more, but is " + keep + ".");
        }
        this.jdbc = jdbc;
        this.clock = clock;
        this.folder = folder.toAbsolutePath().normalize();
        this.keep = keep;
    }

    /** Makes one backup now and removes the oldest ones beyond the limit. Returns the new file. */
    public synchronized Path backupNow() throws IOException {
        Files.createDirectories(folder);
        ownerOnly(folder, "rwx------");   // before the file exists, so it is never readable by others
        Path target = folder.resolve("torquebook-" + LocalDateTime.now(clock).format(STAMP) + ".zip");
        if (Files.exists(target)) {
            throw new IOException("A backup named " + target.getFileName() + " already exists.");
        }
        // The file name is our own (folder from configuration plus a timestamp), never user input.
        // BACKUP TO takes a SQL string literal, so a quote in the folder name is doubled.
        jdbc.execute("BACKUP TO '" + target.toString().replace("'", "''") + "'");
        if (!Files.isRegularFile(target) || Files.size(target) == 0) {
            throw new IOException("The database reported success but " + target + " is missing or empty.");
        }
        ownerOnly(target, "rw-------");
        deleteOldest();
        return target;
    }

    /** The existing backups, newest first. The timestamp in the name makes name order = time order. */
    public List<Path> list() throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(p -> OWN_FILE.matcher(p.getFileName().toString()).matches())
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .toList();
        }
    }

    private void deleteOldest() throws IOException {
        List<Path> all = list();
        for (Path old : all.subList(Math.min(keep, all.size()), all.size())) {
            Files.delete(old);
        }
    }

    /** For the scheduler and startup: a failed backup is reported loudly but never stops the app. */
    /**
     * A backup holds every row, password hashes included (security review 2, S6), so only the
     * account that runs TorqueBook may read it. On Windows the file system has no such
     * permission bits; there the folder's own access settings apply.
     */
    private static void ownerOnly(Path path, String permissions) throws IOException {
        if (path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(permissions));
        }
    }

    public void backupAndReport() {
        try {
            Path file = backupNow();
            log.info("Backup written: {} ({} kB). Keeping the newest {}.", file, Files.size(file) / 1024, keep);
        } catch (Exception e) {
            log.error("BACKUP FAILED. The data is NOT backed up. Folder: {}. Cause: {}", folder, e.toString(), e);
        }
    }
}
