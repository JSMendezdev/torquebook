package com.torquebook;

import static org.assertj.core.api.Assertions.assertThat;

import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.BusinessRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * Security review B1: the demo users (whose passwords are in the README) exist ONLY with the
 * "dev" profile. Here the app starts with another profile, as a real server would, and must
 * contain no demo business and no accounts at all.
 *
 * (All other tests run with "dev", set in pom.xml. Properties given in @SpringBootTest win over
 * that setting, so this test really starts without "dev".)
 */
@SpringBootTest(properties = "spring.profiles.active=production-like")
class DemoDataProfileTests {

    @Autowired ApplicationContext context;
    @Autowired AppUserRepository users;
    @Autowired BusinessRepository businesses;

    @Test
    void withoutTheDevProfileNoDemoAccountsAreCreated() {
        assertThat(context.getEnvironment().getActiveProfiles()).containsExactly("production-like");
        assertThat(context.getBeanNamesForType(DemoDataSeeder.class)).isEmpty();
        assertThat(context.getBeanNamesForType(NoDemoDataWarning.class)).hasSize(1);
        assertThat(users.count()).isZero();
        assertThat(businesses.count()).isZero();
        assertThat(users.findByUsername("demo.admin")).isEmpty();
    }
}

/** And the other way round: the normal test run uses "dev", so the demo accounts exist. */
@SpringBootTest
class DemoDataDevProfileTests {

    @Autowired ApplicationContext context;
    @Autowired AppUserRepository users;

    @Test
    void withTheDevProfileTheDemoAccountsExist() {
        assertThat(context.getEnvironment().getActiveProfiles()).contains("dev");
        assertThat(users.findByUsername("demo.admin")).isPresent();
    }
}
