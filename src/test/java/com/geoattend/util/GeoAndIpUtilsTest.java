package com.geoattend.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class GeoAndIpUtilsTest {

    @Test
    void haversineMatchesKnownDistances() {
        // Dar es Salaam (Askari Monument) -> Dodoma (Nyerere Square): ~ 400 km
        double d = GeoUtils.distanceMeters(-6.8160, 39.2894, -6.1731, 35.7419);
        assertThat(d).isBetween(395_000.0, 405_000.0);
        // 0.001 degree of latitude ~ 111 m
        assertThat(GeoUtils.distanceMeters(-6.8, 39.28, -6.801, 39.28)).isCloseTo(111.2, within(0.5));
        assertThat(GeoUtils.distanceMeters(1, 1, 1, 1)).isZero();
    }

    @Test
    void ipRules() {
        assertThat(IpUtils.isAllowed("41.59.10.7", null)).isTrue();
        assertThat(IpUtils.isAllowed("41.59.10.7", "")).isTrue();
        assertThat(IpUtils.isAllowed("41.59.10.7", "41.59.10.7")).isTrue();
        assertThat(IpUtils.isAllowed("41.59.10.7", "41.59.10.")).isTrue();
        assertThat(IpUtils.isAllowed("41.59.10.7", "10.0.0.1, 41.59.10.0/24")).isTrue();
        assertThat(IpUtils.isAllowed("41.59.11.7", "41.59.10.0/24")).isFalse();
        assertThat(IpUtils.isAllowed("41.59.11.7", "41.59.8.0/22")).isTrue();
        assertThat(IpUtils.isAllowed("41.59.12.7", "41.59.8.0/22")).isFalse();
        assertThat(IpUtils.isAllowed("192.168.1.5", "41.59.10.7")).isFalse();
        assertThat(IpUtils.isAllowed(null, "41.59.10.7")).isFalse();
    }
}
