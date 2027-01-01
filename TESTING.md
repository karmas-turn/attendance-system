# Testing and Verification Guide

## 0. Verification status (read first)

The machine this project was written on could not reach the Maven, PyPI or npm registries (TLS certificate
error for Maven, DNS failure for pip and npm). **No part of the code has been compiled, type-checked or run.**
Run these three commands first on a machine with internet access and fix anything they report:

| Order | Command | Folder | Expected |
|---|---|---|---|
| 1 | `mvn test` | `backend` | 26 tests pass (Haversine, QR, CSV, face math) |
| 2 | `python -m pytest -q` | `biometric-service` | 7 tests pass (after `pip install -r requirements.txt`) |
| 3 | `npm install; npm run build` | `frontend` | TypeScript compiles, Vite builds |

If Maven reports `PKIX path building failed`, your network (proxy, antivirus or campus firewall) is
intercepting HTTPS. Import its root certificate into the JDK truststore, or build on another network. Do not
disable certificate checks.

---

## 1. Run everything locally

### Option A: Docker Compose (whole stack)

```powershell
Copy-Item .env.example .env        # then change every secret
docker compose up --build
```

| Service | URL |
|---|---|
| Frontend | http://localhost:5173 |
| Backend API | http://localhost:8080/api/v1 |
| Biometric service | http://localhost:8001/health |
| PostgreSQL | localhost:5432 |

The first start of the biometric service downloads the `buffalo_l` model (about 280 MB) from GitHub and
caches it in the `insightface_models` volume. `/health` returns 503 until it has loaded. The first backend start
runs the Flyway migrations and creates the admin account from `ADMIN_EMAIL` / `ADMIN_PASSWORD`.

### Option B: Run each part from source (best for development)

```powershell
# 1. Database only
docker compose up -d db

# 2. Backend (Java 17+, Maven)
cd backend
mvn spring-boot:run

# 3. Biometric service (Python 3.10 to 3.12)
cd biometric-service
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
$env:INTERNAL_API_KEY = 'change_me_internal_api_key'
uvicorn app.main:app --port 8001

# 4. Frontend (Node 20+)
cd frontend
npm install
npm run dev
```

The defaults in `application.yml` match `.env.example`, so no extra backend variables are needed.

### Testing from a phone

Camera and GPS APIs only work on **HTTPS or localhost**. To test on a real phone, expose the frontend and the
backend over HTTPS (for example with Cloudflare Tunnel or ngrok), set `VITE_API_BASE_URL` to the HTTPS backend
URL, and add the frontend origin to `CORS_ORIGINS`. GPS inside a building is often 20 to 100 m accurate.
Test the geofence near a window or outdoors, or temporarily use a larger hall radius.

---

## 2. Automated tests

| Suite | Command | Covers |
|---|---|---|
| Java unit tests | `cd backend; mvn test` | `GeoUtilsTest` (Haversine known distances, symmetry, hall-radius boundary, antimeridian, coordinate validation), `QrTokenServiceTest` (fresh, next-step grace, expiry, future token, rotation, wrong seed, opening-QR-as-closing-QR, other session, tampering, malformed input), `ReportServiceTest` (CSV quoting and formula injection), `FaceMathTest` (cosine, normalization) |
| Python unit tests | `cd biometric-service; python -m pytest -q` | cosine and best-match, yaw sign, eye openness, enrollment pose rules, liveness (turn left/right, eyes closed, identity swap). They do not need the model. |
| API smoke test | `powershell -ExecutionPolicy Bypass -File scripts\smoke-test.ps1` | Needs the backend and database only. Covers admin setup, approval, RBAC (401/403), enrollment, the session state machine, QR rotation, closing QR, fail-fast confirm, final `ABSENT`, CSV export. Prints PASS/FAIL per check. |

Example of the QR tests (from `QrTokenServiceTest`):

```java
String t = qr.generate(7, CheckpointType.START, START_SEED, T0);
qr.validate(t, 7, CheckpointType.START, START_SEED, T0.plusSeconds(59));   // accepted (grace step)
qr.validate(t, 7, CheckpointType.START, START_SEED, T0.plusSeconds(60));   // QR_EXPIRED
qr.validate(t, 7, CheckpointType.END,   END_SEED,   T0);                   // INVALID_QR
```

---

## 3. Manual API walkthrough (curl)

Bash or Git Bash syntax. In PowerShell use `curl.exe`, or just run the smoke script, which does the same
with `Invoke-RestMethod`. Postman can import any of these with *Import > Raw text*.

```bash
B=http://localhost:8080/api/v1
json='Content-Type: application/json'

# Admin login
ADMIN=$(curl -s $B/auth/login -H "$json" -d '{"email":"admin@university.edu","password":"ChangeMe!12345"}' | jq -r .token)

# Hall (radius 10 to 200 m)
curl -s $B/admin/halls -H "Authorization: Bearer $ADMIN" -H "$json" \
  -d '{"hallName":"LH1","buildingName":"Science Block","centerLat":5.1160,"centerLng":-1.2995,"radiusMeters":40}'

# Register a lecturer and a student (both start PENDING)
curl -s $B/auth/register -H "$json" -d '{"email":"lec@uni.test","password":"Passw0rd!234","fullName":"Dr Lec","role":"LECTURER"}'
curl -s $B/auth/register -H "$json" -d '{"email":"stu@uni.test","password":"Passw0rd!234","fullName":"Stu Dent","role":"STUDENT","indexNumber":"IDX001"}'

# Approve them (ids from the pending list)
curl -s "$B/admin/users?status=PENDING" -H "Authorization: Bearer $ADMIN"
curl -s -X POST $B/admin/users/2/approve -H "Authorization: Bearer $ADMIN"
curl -s -X POST $B/admin/users/3/approve -H "Authorization: Bearer $ADMIN"

# Course with lecturer, then enroll the student
curl -s $B/admin/courses -H "Authorization: Bearer $ADMIN" -H "$json" \
  -d '{"courseCode":"CS401","courseTitle":"Distributed Systems","lecturerId":2}'
curl -s $B/admin/courses/1/enrollments -H "Authorization: Bearer $ADMIN" -H "$json" -d '{"studentIds":[3]}'

# Lecturer: start session, read the rotating QR, run the state machine
LEC=$(curl -s $B/auth/login -H "$json" -d '{"email":"lec@uni.test","password":"Passw0rd!234"}' | jq -r .token)
curl -s $B/lecturer/sessions -H "Authorization: Bearer $LEC" -H "$json" -d '{"courseId":1,"hallId":1,"durationMinutes":15}'
curl -s $B/lecturer/sessions/1/qr -H "Authorization: Bearer $LEC"            # new token every step
curl -s -X POST $B/lecturer/sessions/1/lock-opening -H "Authorization: Bearer $LEC"
curl -s $B/lecturer/sessions/1/open-closing -H "Authorization: Bearer $LEC" -H "$json" -d '{"durationMinutes":10}'
curl -s -X POST $B/lecturer/sessions/1/close -H "Authorization: Bearer $LEC"
curl -s -OJ $B/lecturer/sessions/1/export.csv -H "Authorization: Bearer $LEC"

# Student: face registration (real photos: front, slight left, slight right; un-mirrored)
STU=$(curl -s $B/auth/login -H "$json" -d '{"email":"stu@uni.test","password":"Passw0rd!234"}' | jq -r .token)
curl -s $B/student/face/register -H "Authorization: Bearer $STU" \
  -F front=@front.jpg -F left=@left.jpg -F right=@right.jpg

# Student: check-in (needs a registered face)
CH=$(curl -s $B/attendance/liveness-challenge -H "Authorization: Bearer $STU")
curl -s $B/attendance/confirm -H "Authorization: Bearer $STU" \
  -F sessionId=1 -F "qrToken=ATT1.1.S...." -F latitude=5.1160 -F longitude=-1.2995 \
  -F accuracyMeters=12 -F gpsTimestampMs=$(date +%s%3N) \
  -F "challenge=$(echo $CH | jq -r .challenge)" -F "challengeIssuedAtMs=$(echo $CH | jq -r .issuedAtMs)" \
  -F "challengeSignature=$(echo $CH | jq -r .signature)" \
  -F frame=@neutral.jpg -F challengeFrame=@challenge.jpg
```

### Testing the pipeline's early checks without a camera

Steps 1 to 4 of `/attendance/confirm` run before any face check, so you can test QR, window, sequence and
geofence rules by giving the test student a **fake** embedding. Do this only in a test database:

```sql
INSERT INTO face_embeddings (student_id, angle, embedding_vector)
SELECT 3, a, (SELECT array_agg(random()::real)::vector(512) FROM generate_series(1,512))
FROM unnest(ARRAY['FRONT','LEFT','RIGHT']) AS a;
UPDATE users SET face_registered = true WHERE id = 3;
```

Then call `/attendance/confirm` with deliberately wrong inputs. Real face matching still needs real images.

| Input | Expected response |
|---|---|
| Student not enrolled in the course | 403 `NOT_ENROLLED` |
| No registered face | 403 `FACE_NOT_REGISTERED` |
| Session in `IN_PROGRESS` or `CLOSED`, or window expired | 409 `CHECKIN_NOT_OPEN` |
| Closing check-in without an opening check-in | 403 `START_CHECKIN_MISSING` |
| Opening check-in twice | 409 `ALREADY_CHECKED_IN` |
| QR copied from an earlier step (older than one step) | 403 `QR_EXPIRED` |
| Opening QR sent during the closing window | 403 `INVALID_QR` |
| Edited QR text | 403 `INVALID_QR` |
| `accuracyMeters=80` | 422 `GPS_ACCURACY_TOO_LOW` |
| `gpsTimestampMs` more than 10 s old | 422 `GPS_TIMESTAMP_STALE` |
| Coordinates 100 m from the hall centre | 403 `OUT_OF_GEOFENCE` |
| Valid up to here with a fake face | 403 `FACE_MISMATCH` (needs the biometric service running) |
| Biometric service stopped | 503 `BIOMETRIC_UNAVAILABLE` |

---

## 4. Biometric service checks

```bash
curl -s http://localhost:8001/health
# {"status":"ok","model_loaded":true,"model":"buffalo_l","embedding_dim":512,...}

curl -s -X POST http://localhost:8001/v1/embed -H "X-API-Key: change_me_internal_api_key" \
  -F image=@front.jpg -F angle=FRONT | jq '{accepted, reason, quality}'
```

The response `quality` block shows `yaw_ratio` and `eye_openness`. **Use it to calibrate before relying on the
liveness checks.** Take photos facing the camera, turned to your left, turned to your right, and with eyes
closed, then compare against `app/config.py`:

- Facing the camera should give `yaw_ratio` near 0. Turning to **your own left** should give a positive value.
  If it is the other way round, your capture is mirrored or the landmark order differs: swap the signs in
  `engine.py`.
- Open eyes should give `eye_openness` of roughly 0.25 to 0.40 and closed eyes below about 0.15. The eye
  landmark indices (33 to 42 and 87 to 96 of InsightFace's 106-point model) were not verified against a live
  model. If the numbers do not separate, adjust them.

---

## 5. Honest limits of the biometric checks

- Liveness uses two still frames and a head-pose or eyes-closed rule. It stops a printed photo or a static
  screenshot. It does **not** reliably stop a replayed video or a 3D mask. State this in your report.
- The 0.85 cosine threshold is fixed by your specification. With `buffalo_l` (ArcFace), same-person webcam
  scores are often 0.5 to 0.8, so **0.85 may reject legitimate students**. Measure genuine and impostor score
  distributions with your own test group and report the false-reject and false-accept rates. Scores are stored in
  `attendance_records.*_face_score` and shown on the lecturer's live table, which helps with this.
- GPS can be spoofed on a rooted or developer-mode device, and the browser cannot detect that. The QR and face
  checks are the other two factors that cover this.
- The GPS timestamp rule compares the phone's clock with the server's. A phone with a wrong clock will fail with
  `GPS_TIMESTAMP_STALE`.

---

## 6. Before any real deployment

- Change `JWT_SECRET`, `BIOMETRIC_API_KEY`, `DB_PASSWORD` and the bootstrap admin password, then rotate the admin password.
- Serve the frontend and API over HTTPS and set `CORS_ORIGINS` to the real frontend origin only.
- Do not publish ports 5432 and 8001 outside the Docker network (remove them from `docker-compose.yml`).
- Face templates are personal biometric data. Check your institution's data-protection rules and get consent.
- Add a login rate limit (for example at the reverse proxy). The backend does not include one.
