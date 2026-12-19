package com.geoattend.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(AppProperties.class)
public class ClockConfig {

    /** Every "now" in the app comes from this clock, in the organisation's time zone. */
    @Bean
    public Clock clock(AppProperties props) {
        return Clock.system(ZoneId.of(props.getTimezone()));
    }
}
