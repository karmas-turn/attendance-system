package com.university.attendance.biometric;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Reads and writes pgvector embeddings. Only numeric vectors are stored, never images. */
@Repository
public class FaceEmbeddingStore {
    private final JdbcTemplate jdbc;

    public FaceEmbeddingStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<float[]> load(long studentId) {
        return jdbc.query(
                "SELECT embedding_vector::text FROM face_embeddings WHERE student_id = ? ORDER BY angle",
                (rs, i) -> parse(rs.getString(1)), studentId);
    }

    /** Replaces all of a student's embeddings. Call inside a transaction. */
    @Transactional
    public void replaceAll(long studentId, Map<FaceAngle, float[]> byAngle) {
        jdbc.update("DELETE FROM face_embeddings WHERE student_id = ?", studentId);
        for (Map.Entry<FaceAngle, float[]> e : byAngle.entrySet()) {
            jdbc.update("INSERT INTO face_embeddings (student_id, angle, embedding_vector, updated_at) "
                            + "VALUES (?, ?, ?::vector, now())",
                    studentId, e.getKey().name(), toVectorLiteral(e.getValue()));
        }
    }

    /** Highest cosine similarity between {@code embedding} and any other student's stored embedding. */
    public Optional<Double> bestSimilarityToOthers(long studentId, float[] embedding) {
        String literal = toVectorLiteral(embedding);
        List<Double> r = jdbc.queryForList(
                "SELECT 1 - (embedding_vector <=> ?::vector) FROM face_embeddings WHERE student_id <> ? "
                        + "ORDER BY embedding_vector <=> ?::vector LIMIT 1",
                Double.class, literal, studentId, literal);
        return r.isEmpty() ? Optional.empty() : Optional.ofNullable(r.get(0));
    }

    static String toVectorLiteral(float[] v) {
        StringJoiner j = new StringJoiner(",", "[", "]");
        for (float x : v) {
            j.add(Float.toString(x));
        }
        return j.toString();
    }

    /** Parses pgvector text form "[0.1,0.2,...]". */
    static float[] parse(String text) {
        String s = text.trim();
        if (s.startsWith("[")) s = s.substring(1);
        if (s.endsWith("]")) s = s.substring(0, s.length() - 1);
        String[] parts = s.split(",");
        float[] v = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            v[i] = Float.parseFloat(parts[i].trim());
        }
        return v;
    }
}
