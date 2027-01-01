package com.university.attendance.service;

import com.university.attendance.biometric.BiometricVerifier;
import com.university.attendance.biometric.EmbeddingResult;
import com.university.attendance.biometric.FaceAngle;
import com.university.attendance.biometric.FaceEmbeddingStore;
import com.university.attendance.config.AppProperties;
import com.university.attendance.domain.User;
import com.university.attendance.repository.UserRepository;
import com.university.attendance.web.ApiException;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** One-time multi-angle face registration (front, slight left, slight right). */
@Service
public class FaceEnrollmentService {
    /** The three captures must come from the same person. */
    static final double SAME_PERSON_MIN = 0.50;

    private final BiometricVerifier verifier;
    private final FaceEmbeddingStore store;
    private final UserRepository users;
    private final AppProperties props;
    private final TransactionTemplate tx;

    public FaceEnrollmentService(BiometricVerifier verifier, FaceEmbeddingStore store, UserRepository users,
                                 AppProperties props, PlatformTransactionManager tm) {
        this.verifier = verifier;
        this.store = store;
        this.users = users;
        this.props = props;
        this.tx = new TransactionTemplate(tm);
    }

    public boolean isRegistered(Long studentId) {
        return users.findById(studentId).map(User::isFaceRegistered).orElse(false);
    }

    /** Images are used in memory only; just the three normalised embeddings are stored. */
    public void enroll(Long studentId, Map<FaceAngle, byte[]> images) {
        User user = users.findById(studentId).orElseThrow(() -> ApiException.notFound("User"));
        if (user.isFaceRegistered()) {
            throw ApiException.conflict("A face is already registered. Ask an administrator for a biometric reset.");
        }

        Map<FaceAngle, float[]> embeddings = new EnumMap<>(FaceAngle.class);
        for (FaceAngle angle : FaceAngle.values()) {
            byte[] img = images.get(angle);
            if (img == null) throw ApiException.badRequest("Missing " + angle + " image");
            EmbeddingResult r = verifier.extract(img, angle);
            if (!r.accepted()) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "FACE_QUALITY",
                        angle + ": " + (r.reason() == null ? "capture rejected" : r.reason()));
            }
            embeddings.put(angle, normalize(r.embedding()));
        }

        float[] front = embeddings.get(FaceAngle.FRONT);
        for (FaceAngle side : new FaceAngle[] {FaceAngle.LEFT, FaceAngle.RIGHT}) {
            if (cosine(front, embeddings.get(side)) < SAME_PERSON_MIN) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "FACE_INCONSISTENT",
                        "The three captures do not appear to show the same person");
            }
        }

        // Block one face being registered under two student accounts.
        for (float[] e : embeddings.values()) {
            boolean taken = store.bestSimilarityToOthers(studentId, e)
                    .map(sim -> sim >= props.faceThreshold()).orElse(false);
            if (taken) {
                throw new ApiException(HttpStatus.CONFLICT, "FACE_ALREADY_REGISTERED",
                        "This face is already registered to another account");
            }
        }

        tx.executeWithoutResult(status -> {
            User u = users.findById(studentId).orElseThrow(() -> ApiException.notFound("User"));
            if (u.isFaceRegistered()) {
                throw ApiException.conflict("A face is already registered");
            }
            store.replaceAll(studentId, embeddings);
            u.setFaceRegistered(true);
            users.save(u);
        });
    }

    static float[] normalize(float[] v) {
        double n = 0;
        for (float x : v) {
            if (!Float.isFinite(x)) throw ApiException.badRequest("Invalid embedding");
            n += (double) x * x;
        }
        n = Math.sqrt(n);
        if (n == 0) throw ApiException.badRequest("Invalid embedding");
        float[] out = new float[v.length];
        for (int i = 0; i < v.length; i++) out[i] = (float) (v[i] / n);
        return out;
    }

    static double cosine(float[] a, float[] b) {
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            na += (double) a[i] * a[i];
            nb += (double) b[i] * b[i];
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }
}
