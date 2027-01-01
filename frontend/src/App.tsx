import { Navigate, Route, Routes } from 'react-router-dom';
import { RequireRole } from './components/Shell';
import { Spinner } from './components/ui';
import { homeFor, useAuth } from './lib/auth';
import AdminCourses from './pages/admin/AdminCourses';
import AdminHalls from './pages/admin/AdminHalls';
import AdminResets from './pages/admin/AdminResets';
import AdminUsers from './pages/admin/AdminUsers';
import Login from './pages/Login';
import Register from './pages/Register';
import LecturerDashboard from './pages/lecturer/LecturerDashboard';
import SessionConsole from './pages/lecturer/SessionConsole';
import CheckIn from './pages/student/CheckIn';
import FaceOnboarding from './pages/student/FaceOnboarding';
import StudentDashboard from './pages/student/StudentDashboard';

function Home() {
  const { user, loading } = useAuth();
  if (loading) return <Spinner />;
  return <Navigate to={user ? homeFor(user.role) : '/login'} replace />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<Home />} />
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />

      <Route element={<RequireRole roles={['ADMIN']} />}>
        <Route path="/admin/users" element={<AdminUsers />} />
        <Route path="/admin/halls" element={<AdminHalls />} />
        <Route path="/admin/courses" element={<AdminCourses />} />
        <Route path="/admin/resets" element={<AdminResets />} />
      </Route>

      <Route element={<RequireRole roles={['LECTURER']} />}>
        <Route path="/lecturer" element={<LecturerDashboard />} />
        <Route path="/lecturer/sessions/:id" element={<SessionConsole />} />
      </Route>

      <Route element={<RequireRole roles={['STUDENT']} />}>
        <Route path="/student" element={<StudentDashboard />} />
        <Route path="/student/face" element={<FaceOnboarding />} />
        <Route path="/student/check-in/:sessionId" element={<CheckIn />} />
      </Route>

      <Route path="*" element={<Home />} />
    </Routes>
  );
}
