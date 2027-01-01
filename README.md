# Biometric & Geofenced Dual-Checkpoint Attendance System

A role-based web app (ADMIN, LECTURER, STUDENT) that requires every student to pass a three-factor check twice per
lecture, once in the opening window and once in the closing window:

1. a rotating HMAC-SHA256 QR code shown by the lecturer,
2. a GPS position inside the lecture hall's geofence (Haversine distance),
3. a live face match (ArcFace cosine similarity >= 0.85) plus a short liveness action.

```
.
├── docker-compose.yml        db (PostgreSQL + pgvector), biometric, backend, frontend
├── .env.example              copy to .env and change every secret
├── backend/                  Spring Boot 3, Java 17: JWT + RBAC, JPA, Flyway, session state machine
├── biometric-service/        FastAPI + InsightFace: embeddings, matching, liveness (in-memory images)
├── frontend/                 React + TypeScript + Tailwind
├── scripts/smoke-test.ps1    API smoke test (no camera needed)
└── TESTING.md                run instructions, tests, curl examples, error matrix, known limits
```

## Quick start

```powershell
Copy-Item .env.example .env
docker compose up --build
```

Open http://localhost:5173 and sign in as the bootstrap admin (`ADMIN_EMAIL` / `ADMIN_PASSWORD` from `.env`).

See [TESTING.md](TESTING.md) for running each service from source, the automated tests, the API walkthrough, and
the limits of the biometric checks. Read its first section before anything else: the code has not yet been
compiled or run.
