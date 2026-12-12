package com.torquebook.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquebook.TorqueBookApplication;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.org.OrgService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Automatic backups of the "local" profile's database file. Each test starts the real
 * application on a throwaway database file in a temporary folder.
 */
class BackupTests {

    private static final String DB_PASSWORD = "backup-test-db-pw";

    @TempDir Path dir;

    private ConfigurableApplicationContext start(String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "--spring.profiles.active=local",
                "--spring.datasource.url=jdbc:h2:file:" + dir.resolve("data/torquebook"),
                "--TORQUEBOOK_DB_PASSWORD=" + DB_PASSWORD,
                "--TORQUEBOOK_BACKUP_FOLDER=" + dir.resolve("backups"),
                "--torquebook.setup.admin-username=backup.owner",
                "--torquebook.setup.admin-password=backup-first-pw-1",
                "--server.port=0", "--spring.main.banner-mode=off"));
        args.addAll(List.of(extra));
        return new SpringApplicationBuilder(TorqueBookApplication.class).run(args.toArray(String[]::new));
    }

    /** Security review 2, S6: a backup holds password hashes, so only the owner may read it. */
    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void aBackupAndItsFolderAreReadableOnlyByTheOwner() throws Exception {
        try (ConfigurableApplicationContext app = start()) {
            Path backup = app.getBean(BackupService.class).backupNow();
            assertThat(java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(backup)))
                    .isEqualTo("rw-------");
            assertThat(java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(backup.getParent())))
                    .isEqualTo("rwx------");
        }
    }

    @Test
    void aBackupIsWrittenAtStartupAndCanBeRestoredIntoAWorkingDatabase() throws Exception {
        Path backup;
        try (ConfigurableApplicationContext app = start()) {
            BackupService backups = app.getBean(BackupService.class);
            assertThat(backups.list()).as("the backup made at startup").hasSize(1);

            AppUser owner = app.getBean(AppUserRepository.class).findByUsername("backup.owner").orElseThrow();
            app.getBean(OrgService.class).createDepartment(owner, "Kept Department");
            backup = backups.backupNow();
            app.getBean(OrgService.class).createDepartment(owner, "Made After The Backup");
        }

        // Restore: unzip into an empty folder and open it as a database, with the same password.
        Path restored = dir.resolve("restored");
        Files.createDirectories(restored);
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(backup))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                Path target = restored.resolve(entry.getName()).normalize();
                assertThat(target.startsWith(restored)).isTrue();
                Files.copy(zip, target);
            }
        }
        assertThat(restored.resolve("torquebook.mv.db")).isRegularFile();
        String url = "jdbc:h2:file:" + restored.resolve("torquebook") + ";IFEXISTS=TRUE";
        try (Connection c = DriverManager.getConnection(url, "torquebook", DB_PASSWORD); Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery("select name from department order by name")) {
                List<String> names = new ArrayList<>();
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
                assertThat(names).as("exactly what existed when the backup was made").containsExactly("Kept Department");
            }
            try (ResultSet rs = st.executeQuery("select username from app_user")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("backup.owner");
            }
        }
        assertThatThrownBy(() -> DriverManager.getConnection(url, "torquebook", "a-wrong-password"))
                .as("the restored copy still needs the database password").isInstanceOf(java.sql.SQLException.class);
    }

    @Test
    void onlyTheNewestCopiesAreKeptAndOtherFilesAreNeverDeleted() throws Exception {
        try (ConfigurableApplicationContext app = start("--torquebook.backup.keep=3")) {
            BackupService backups = app.getBean(BackupService.class);
            Path folder = dir.resolve("backups");
            Path stranger = Files.writeString(folder.resolve("notes.txt"), "not a backup");
            Path lookalike = Files.writeString(folder.resolve("torquebook-old.zip"), "not ours either");
            Path first = backups.list().get(0);
            List<Path> made = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                made.add(backups.backupNow());
            }
            assertThat(backups.list()).containsExactly(made.get(3), made.get(2), made.get(1));
            assertThat(first).doesNotExist();
            assertThat(made.get(0)).doesNotExist();
            assertThat(stranger).exists();
            assertThat(lookalike).exists();
        }
    }

    @Test
    void aFailedBackupIsReportedButDoesNotStopTheApplication() throws Exception {
        // A FILE where the backup folder should be: creating the folder must fail.
        Files.writeString(dir.resolve("backups"), "in the way");
        try (ConfigurableApplicationContext app = start()) {
            BackupService backups = app.getBean(BackupService.class);
            assertThatThrownBy(backups::backupNow).isInstanceOf(IOException.class);
            backups.backupAndReport();   // must not throw
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("select count(*) from app_user", Integer.class)).isEqualTo(1);
        }
    }

    @Test
    void keepingZeroCopiesIsRefused() {
        assertThatThrownBy(() -> new BackupService(null, Clock.systemUTC(), dir, 0))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("torquebook.backup.keep");
    }

    @Test
    void theDemoHasNoBackupObjectsAtAll() {
        try (ConfigurableApplicationContext app = new SpringApplicationBuilder(TorqueBookApplication.class)
                .run("--spring.profiles.active=dev", "--server.port=0", "--spring.main.banner-mode=off")) {
            assertThatThrownBy(() -> app.getBean(BackupService.class)).isInstanceOf(NoSuchBeanDefinitionException.class);
        }
    }
}
