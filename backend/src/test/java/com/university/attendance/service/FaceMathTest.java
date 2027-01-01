package com.university.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.university.attendance.web.ApiException;
import org.junit.jupiter.api.Test;

class FaceMathTest {

    @Test
    void cosineOfIdenticalVectorsIsOne() {
        float[] v = {0.3f, -0.4f, 0.5f};
        assertThat(FaceEnrollmentService.cosine(v, v)).isCloseTo(1.0, within(1e-6));
    }

    @Test
    void cosineOfOrthogonalVectorsIsZero() {
        assertThat(FaceEnrollmentService.cosine(new float[] {1, 0}, new float[] {0, 1})).isCloseTo(0.0, within(1e-9));
    }

    @Test
    void cosineIsScaleInvariant() {
        assertThat(FaceEnrollmentService.cosine(new float[] {1, 2, 3}, new float[] {10, 20, 30}))
                .isCloseTo(1.0, within(1e-6));
    }

    @Test
    void normalizeProducesUnitLength() {
        float[] n = FaceEnrollmentService.normalize(new float[] {3, 4});
        assertThat(n[0]).isCloseTo(0.6f, within(1e-6f));
        assertThat(n[1]).isCloseTo(0.8f, within(1e-6f));
    }

    @Test
    void normalizeRejectsZeroAndNonFinite() {
        assertThatThrownBy(() -> FaceEnrollmentService.normalize(new float[] {0, 0})).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> FaceEnrollmentService.normalize(new float[] {Float.NaN, 1})).isInstanceOf(ApiException.class);
    }
}
