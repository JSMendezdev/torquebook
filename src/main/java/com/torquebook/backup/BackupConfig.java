package com.torquebook.backup;

import java.nio.file.Path;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Automatic backups. This whole configuration exists only when the setting
 * torquebook.backup.folder has a value, which only the "local" profile gives it. The demo and
 * the tests therefore have no backup objects and no timer at all.
 *
 * Two triggers: once at every start (a shop computer is often switched off at night, so a
 * clock time alone could be missed for weeks), and once a day at a set time for a computer
 * that stays on.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "torquebook.backup.folder")
public class BackupConfig {

    @Bean
    BackupService backupService(JdbcTemplate jdbc, Clock clock,
            @Value("${torquebook.backup.folder}") String folder,
            @Value("${torquebook.backup.keep:14}") int keep) {
        return new BackupService(jdbc, clock, Path.of(folder), keep);
    }

    /** Runs after the first-administrator setup (order 1), so even the first start is backed up. */
    @Bean
    @Order(10)
    ApplicationRunner backupAtStartup(BackupService backups) {
        return args -> backups.backupAndReport();
    }

    @Bean
    DailyBackup dailyBackup(BackupService backups) {
        return new DailyBackup(backups);
    }

    /** A cron expression: second minute hour day month weekday. The default is 12:30 every day. */
    public static class DailyBackup {
        private final BackupService backups;

        DailyBackup(BackupService backups) {
            this.backups = backups;
        }

        @Scheduled(cron = "${torquebook.backup.cron:0 30 12 * * *}", zone = "${torquebook.backup.zone:}")
        public void run() {
            backups.backupAndReport();
        }
    }
}
