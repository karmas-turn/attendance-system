export type Role = 'ADMIN' | 'LECTURER' | 'STUDENT';
export type AccountStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'SUSPENDED';
export type SessionPhase = 'START_WINDOW' | 'IN_PROGRESS' | 'END_WINDOW' | 'CLOSED';
export type Checkpoint = 'START' | 'END';
export type AttendanceStatus =
  | 'PENDING'
  | 'CHECKED_IN_START'
  | 'PRESENT'
  | 'PARTIAL_START_ONLY'
  | 'ABSENT'
  | 'EXCUSED';
export type LivenessChallenge = 'BLINK' | 'TURN_LEFT' | 'TURN_RIGHT';

export interface User {
  id: number;
  email: string;
  fullName: string;
  indexNumber: string | null;
  role: Role;
  accountStatus: AccountStatus;
  faceRegistered: boolean;
  departmentId: number | null;
  createdAt: string;
}

export interface AuthResponse {
  token: string;
  expiresInSeconds: number;
  user: User;
}

export interface Department {
  id: number;
  name: string;
  code: string;
}

export interface Hall {
  id: number;
  hallName: string;
  buildingName: string;
  centerLat: number;
  centerLng: number;
  radiusMeters: number;
}

export interface Course {
  id: number;
  courseCode: string;
  courseTitle: string;
  departmentId: number | null;
  lecturerId: number | null;
  lecturerName: string | null;
  enrolledCount: number;
}

export interface Enrollment {
  id: number;
  studentId: number;
  studentName: string;
  indexNumber: string | null;
  faceRegistered: boolean;
  enrolledAt: string;
}

export interface ResetRequest {
  id: number;
  studentId: number;
  studentName: string;
  indexNumber: string | null;
  reason: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED';
  createdAt: string;
  resolvedAt: string | null;
}

export interface Session {
  id: number;
  courseId: number;
  courseCode: string;
  courseTitle: string;
  hallId: number;
  hallName: string;
  buildingName: string;
  phase: SessionPhase;
  startWindowExpiresAt: string;
  endWindowExpiresAt: string | null;
  createdAt: string;
  closedAt: string | null;
  enrolledCount: number;
  startCheckIns: number;
  endCheckIns: number;
}

export interface Qr {
  token: string;
  checkpoint: Checkpoint;
  step: number;
  stepSeconds: number;
  validForMs: number;
  serverTime: string;
  windowExpiresAt: string;
}

export interface AttendanceRecord {
  studentId: number;
  studentName: string;
  indexNumber: string | null;
  startCheckInTime: string | null;
  startDistanceMeters: number | null;
  startFaceScore: number | null;
  endCheckInTime: string | null;
  endDistanceMeters: number | null;
  endFaceScore: number | null;
  finalStatus: AttendanceStatus;
  excuseNote: string | null;
}

export interface LecturerCourseStats {
  courseId: number;
  courseCode: string;
  courseTitle: string;
  enrolledCount: number;
  closedSessions: number;
  averageAttendancePercent: number | null;
}

export interface StudentCourseStats {
  courseId: number;
  courseCode: string;
  courseTitle: string;
  sessionsCounted: number;
  present: number;
  partial: number;
  absent: number;
  excused: number;
  percentage: number | null;
  belowThreshold: boolean;
  thresholdPercent: number;
}

export interface ActiveSession {
  sessionId: number;
  courseCode: string;
  courseTitle: string;
  hallName: string;
  buildingName: string;
  checkpoint: Checkpoint;
  windowExpiresAt: string;
  startCheckedIn: boolean;
  endCheckedIn: boolean;
}

export interface Challenge {
  challenge: LivenessChallenge;
  issuedAtMs: number;
  signature: string;
  validForSeconds: number;
}

export interface ConfirmResponse {
  checkpoint: Checkpoint;
  finalStatus: AttendanceStatus;
  checkInTime: string;
  distanceMeters: number;
  faceScore: number;
}
