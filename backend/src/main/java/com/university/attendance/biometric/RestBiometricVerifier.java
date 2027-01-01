package com.university.attendance.biometric;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.university.attendance.config.AppProperties;
import com.university.attendance.web.ApiException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Calls the FastAPI biometric service (POST /v1/verify, multipart).
 * Parts: frame, challenge_frame (images), challenge (text), embeddings (JSON array of 512-float arrays).
 */
@Component
public class RestBiometricVerifier implements BiometricVerifier {
    private static final Logger log = LoggerFactory.getLogger(RestBiometricVerifier.class);

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record VerifyResponse(@JsonProperty("face_detected") boolean faceDetected,
                                 @JsonProperty("liveness_passed") boolean livenessPassed,
                                 double score,
                                 String reason) {}

    private final RestClient client;
    private final ObjectMapper mapper;

    public RestBiometricVerifier(AppProperties props, ObjectMapper mapper) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3_000);
        factory.setReadTimeout(20_000);
        this.client = RestClient.builder()
                .baseUrl(props.biometric().url())
                .defaultHeader("X-API-Key", props.biometric().apiKey())
                .requestFactory(factory)
                .build();
        this.mapper = mapper;
    }

    @Override
    public VerificationResult verify(List<float[]> storedEmbeddings, byte[] frame, byte[] challengeFrame,
                                     LivenessChallenge challenge) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("frame", named(frame, "frame.jpg"));
        body.add("challenge_frame", named(challengeFrame, "challenge.jpg"));
        body.add("challenge", challenge.name());
        try {
            body.add("embeddings", mapper.writeValueAsString(storedEmbeddings));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize embeddings", e);
        }
        try {
            VerifyResponse r = client.post()
                    .uri("/v1/verify")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(VerifyResponse.class);
            if (r == null) {
                throw unavailable();
            }
            return new VerificationResult(r.faceDetected(), r.livenessPassed(), r.score(), r.reason());
        } catch (RestClientException e) {
            log.error("Biometric service call failed: {}", e.getMessage());
            throw unavailable();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EmbedResponse(boolean accepted, String reason, float[] embedding) {}

    @Override
    public EmbeddingResult extract(byte[] image, FaceAngle angle) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("image", named(image, "face.jpg"));
        body.add("angle", angle.name());
        try {
            EmbedResponse r = client.post()
                    .uri("/v1/embed")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(EmbedResponse.class);
            if (r == null || (r.accepted() && (r.embedding() == null || r.embedding().length != 512))) {
                throw unavailable();
            }
            return new EmbeddingResult(r.accepted(), r.reason(), r.embedding());
        } catch (RestClientException e) {
            log.error("Biometric embed call failed: {}", e.getMessage());
            throw unavailable();
        }
    }

    private static ByteArrayResource named(byte[] data, String filename) {
        return new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "BIOMETRIC_UNAVAILABLE",
                "Face verification is temporarily unavailable. Try again shortly.");
    }
}
