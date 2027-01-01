-- V1: Core schema for the Dual-Checkpoint Attendance System (PostgreSQL 15+ with pgvector)

CREATE EXTENSION IF NOT EXISTS vector;

-- ---------------------------------------------------------------------------
-- Departments
-- ---------------------------------------------------------------------------
CREATE TABLE departments (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(150) NOT NULL UNIQUE,
    code        VARCHAR(20)  NOT NULL UNIQUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------------
-- Users
-- ---------------------------------------------------------------------------
CREATE TABLE users (
    id              BIGSERIAL PRIMARY KEY,
    email           VARCHAR(190) NOT NULL UNIQUE,
    password_hash   VARCHAR(100) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    index_number    VARCHAR(50)  UNIQUE,                 -- students (and optionally staff IDs)
    role            VARCHAR(20)  NOT NULL
                    CHECK (role IN ('ADMIN', 'LECTURER', 'STUDENT')),
    account_status  VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
                    CHECK (account_status IN ('PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED')),
    face_registered BOOLEAN      NOT NULL DEFAULT FALSE,
    department_id   BIGINT       REFERENCES departments (id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_student_index CHECK (role <> 'STUDENT' OR index_number IS NOT NULL)
);
CREATE INDEX idx_users_role_status ON users (role, account_status);

-- ---------------------------------------------------------------------------
-- Face embeddings (one row per enrolled angle; raw images are never stored)
-- ---------------------------------------------------------------------------
CREATE TABLE face_embeddings (
    id               BIGSERIAL PRIMARY KEY,
    student_id       BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    angle            VARCHAR(10) NOT NULL CHECK (angle IN ('FRONT', 'LEFT', 'RIGHT')),
    embedding_vector vector(512) NOT NULL,
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_face_student_angle UNIQUE (student_id, angle)
);
CREATE INDEX idx_face_student ON face_embeddings (student_id);

-- ---------------------------------------------------------------------------
-- Biometric reset requests (student asks, admin resolves)
-- ---------------------------------------------------------------------------
CREATE TABLE biometric_reset_requests (
    id           BIGSERIAL PRIMARY KEY,
    student_id   BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    reason       VARCHAR(500) NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                 CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    resolved_by  BIGINT      REFERENCES users (id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at  TIMESTAMPTZ
);
CREATE INDEX idx_reset_status ON biometric_reset_requests (status);

-- ---------------------------------------------------------------------------
-- Lecture halls (geofence definition)
-- ---------------------------------------------------------------------------
CREATE TABLE lecture_halls (
    id             BIGSERIAL PRIMARY KEY,
    hall_name      VARCHAR(100)     NOT NULL,
    building_name  VARCHAR(100)     NOT NULL,
    center_lat     DOUBLE PRECISION NOT NULL CHECK (center_lat BETWEEN -90 AND 90),
    center_lng     DOUBLE PRECISION NOT NULL CHECK (center_lng BETWEEN -180 AND 180),
    radius_meters  DOUBLE PRECISION NOT NULL CHECK (radius_meters BETWEEN 10 AND 200),
    created_at     TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT uq_hall UNIQUE (building_name, hall_name)
);

-- ---------------------------------------------------------------------------
-- Courses & enrollments
-- ---------------------------------------------------------------------------
CREATE TABLE courses (
    id            BIGSERIAL PRIMARY KEY,
    course_code   VARCHAR(20)  NOT NULL UNIQUE,
    course_title  VARCHAR(200) NOT NULL,
    department_id BIGINT       REFERENCES departments (id) ON DELETE SET NULL,
    lecturer_id   BIGINT       REFERENCES users (id) ON DELETE SET NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_courses_lecturer ON courses (lecturer_id);

CREATE TABLE enrollments (
    id          BIGSERIAL PRIMARY KEY,
    student_id  BIGINT      NOT NULL REFERENCES users (id)   ON DELETE CASCADE,
    course_id   BIGINT      NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    enrolled_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_enrollment UNIQUE (student_id, course_id)
);
CREATE INDEX idx_enrollments_course ON enrollments (course_id);

-- ---------------------------------------------------------------------------
-- Attendance sessions (state machine: START_WINDOW -> IN_PROGRESS -> END_WINDOW -> CLOSED)
-- ---------------------------------------------------------------------------
CREATE TABLE attendance_sessions (
    id                       BIGSERIAL PRIMARY KEY,
    course_id                BIGINT      NOT NULL REFERENCES courses (id)       ON DELETE CASCADE,
    hall_id                  BIGINT      NOT NULL REFERENCES lecture_halls (id),
    created_by               BIGINT      NOT NULL REFERENCES users (id),
    current_phase            VARCHAR(20) NOT NULL DEFAULT 'START_WINDOW'
                             CHECK (current_phase IN ('START_WINDOW', 'IN_PROGRESS', 'END_WINDOW', 'CLOSED')),
    start_secret_seed        VARCHAR(128) NOT NULL,
    end_secret_seed          VARCHAR(128) NOT NULL,
    start_window_expires_at  TIMESTAMPTZ NOT NULL,
    end_window_expires_at    TIMESTAMPTZ,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    closed_at                TIMESTAMPTZ,
    CONSTRAINT chk_seeds_differ CHECK (start_secret_seed <> end_secret_seed)
);
CREATE INDEX idx_sessions_course_phase ON attendance_sessions (course_id, current_phase);
-- A lecturer-visible rule: only one open session per hall at a time.
CREATE UNIQUE INDEX uq_one_open_session_per_hall
    ON attendance_sessions (hall_id) WHERE current_phase <> 'CLOSED';

-- ---------------------------------------------------------------------------
-- Attendance records (one per student per session; two checkpoints)
-- ---------------------------------------------------------------------------
CREATE TABLE attendance_records (
    id                     BIGSERIAL PRIMARY KEY,
    session_id             BIGINT      NOT NULL REFERENCES attendance_sessions (id) ON DELETE CASCADE,
    student_id             BIGINT      NOT NULL REFERENCES users (id)               ON DELETE CASCADE,

    start_check_in_time    TIMESTAMPTZ,
    start_lat              DOUBLE PRECISION,
    start_lng              DOUBLE PRECISION,
    start_distance_meters  DOUBLE PRECISION,
    start_face_score       DOUBLE PRECISION,

    end_check_in_time      TIMESTAMPTZ,
    end_lat                DOUBLE PRECISION,
    end_lng                DOUBLE PRECISION,
    end_distance_meters    DOUBLE PRECISION,
    end_face_score         DOUBLE PRECISION,

    final_status           VARCHAR(25) NOT NULL DEFAULT 'PENDING'
                           CHECK (final_status IN ('PENDING', 'CHECKED_IN_START', 'PRESENT',
                                                   'PARTIAL_START_ONLY', 'ABSENT', 'EXCUSED')),
    excused_by             BIGINT      REFERENCES users (id) ON DELETE SET NULL,
    excuse_note            VARCHAR(500),
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_record_session_student UNIQUE (session_id, student_id),
    -- Sequence integrity enforced at DB level: no closing check-in without opening check-in.
    CONSTRAINT chk_end_requires_start CHECK (end_check_in_time IS NULL OR start_check_in_time IS NOT NULL)
);
CREATE INDEX idx_records_student ON attendance_records (student_id);
CREATE INDEX idx_records_session_status ON attendance_records (session_id, final_status);
