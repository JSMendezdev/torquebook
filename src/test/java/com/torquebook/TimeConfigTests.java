package com.torquebook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** Decision 7.8: one time zone for the whole installation, from one setting. */
class TimeConfigTests {

    @Test
    void aZoneNameIsUsedAsGiven() {
        assertThat(TimeConfig.zoneFor("America/Chicago")).isEqualTo(ZoneId.of("America/Chicago"));
        assertThat(TimeConfig.zoneFor("  UTC  ")).isEqualTo(ZoneId.of("UTC"));
        assertThat(new TimeConfig().clock("Asia/Tokyo").getZone()).isEqualTo(ZoneId.of("Asia/Tokyo"));
    }

    @Test
    void systemOrBlankMeansTheServersZone() {
        for (String setting : new String[] {"system", "SYSTEM", "", "   ", null}) {
            assertThat(TimeConfig.zoneFor(setting)).isEqualTo(ZoneId.systemDefault());
        }
    }

    @Test
    void anUnknownZoneStopsTheAppWithAClearMessage() {
        assertThatThrownBy(() -> TimeConfig.zoneFor("Mars/Olympus"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("torquebook.time-zone");
    }
}
