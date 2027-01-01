package com.university.attendance.geo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class GeoUtilsTest {

    @Test
    void identicalPointsAreZeroMetresApart() {
        assertThat(GeoUtils.haversineMeters(5.1160, -1.2995, 5.1160, -1.2995)).isZero();
    }

    @Test
    void oneDegreeOfLatitudeIsAbout111Kilometres() {
        double d = GeoUtils.haversineMeters(0, 0, 1, 0);
        assertThat(d).isCloseTo(111_195.0, within(10.0));
    }

    @Test
    void londonToParisIsAbout344Kilometres() {
        double d = GeoUtils.haversineMeters(51.5074, -0.1278, 48.8566, 2.3522);
        assertThat(d).isCloseTo(343_500.0, within(1_500.0));
    }

    @Test
    void isSymmetric() {
        double ab = GeoUtils.haversineMeters(5.10, -1.30, 5.12, -1.28);
        double ba = GeoUtils.haversineMeters(5.12, -1.28, 5.10, -1.30);
        assertThat(ab).isCloseTo(ba, within(1e-6));
    }

    @Test
    void shortDistanceAroundAHallRadiusIsAccurate() {
        // 0.0003 degrees of latitude is about 33.36 m
        double d = GeoUtils.haversineMeters(5.1160, -1.2995, 5.1163, -1.2995);
        assertThat(d).isCloseTo(33.36, within(0.1));
        // Inside a 40 m hall, outside a 30 m hall
        assertThat(d <= 40.0).isTrue();
        assertThat(d <= 30.0).isFalse();
    }

    @Test
    void worksAcrossTheAntimeridian() {
        double d = GeoUtils.haversineMeters(0, 179.9999, 0, -179.9999);
        assertThat(d).isCloseTo(22.2, within(0.5));
    }

    @Test
    void coordinateValidation() {
        assertThat(GeoUtils.isValidCoordinate(5.1, -1.3)).isTrue();
        assertThat(GeoUtils.isValidCoordinate(91, 0)).isFalse();
        assertThat(GeoUtils.isValidCoordinate(0, 181)).isFalse();
        assertThat(GeoUtils.isValidCoordinate(Double.NaN, 0)).isFalse();
        assertThat(GeoUtils.isValidCoordinate(0, Double.POSITIVE_INFINITY)).isFalse();
    }
}
