package com.geoattend.demo;

import com.geoattend.config.AppProperties;
import com.geoattend.model.User;
import com.geoattend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Clock;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** A fresh database in demo mode: the seeded accounts must not look as if they joined today. */
@SpringBootTest(properties = {
        "app.demo.enabled=true",
        "spring.datasource.url=jdbc:h2:mem:demoseed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
})
class DemoSeederTest {

    @Autowired UserRepository userRepository;
    @Autowired AppProperties props;
    @Autowired Clock clock;

    @Test
    void demoAccountsAreBackdatedSoTheirHistoryCounts() {
        LocalDate today = LocalDate.now(clock);
        for (DemoAccounts.Account a : DemoAccounts.ALL) {
            User u = userRepository.findByEmailIgnoreCase(DemoSeeder.email(a.key(), props)).orElseThrow();
            assertThat(u.getCreatedAt()).as(a.key()).isNotNull();
            assertThat(u.getCreatedAt().toLocalDate()).as(a.key()).isBeforeOrEqualTo(today.minusDays(28));
        }
    }
}
