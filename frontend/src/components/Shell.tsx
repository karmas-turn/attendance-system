import {
  BookOpen,
  LayoutDashboard,
  LogOut,
  MapPin,
  ScanFace,
  ShieldCheck,
  Users,
} from 'lucide-react';
import type { ReactNode } from 'react';
import { Navigate, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { TopBar } from './AuthLayout';
import { homeFor, useAuth } from '../lib/auth';
import type { Role } from '../lib/types';
import { Badge, Spinner } from './ui';

const NAV: Record<Role, { to: string; label: string; icon: ReactNode; end?: boolean }[]> = {
  ADMIN: [
    { to: '/admin/users', label: 'Accounts', icon: <Users className="h-4 w-4" /> },
    { to: '/admin/halls', label: 'Lecture halls', icon: <MapPin className="h-4 w-4" /> },
    { to: '/admin/courses', label: 'Courses', icon: <BookOpen className="h-4 w-4" /> },
    { to: '/admin/resets', label: 'Biometric resets', icon: <ShieldCheck className="h-4 w-4" /> },
  ],
  LECTURER: [{ to: '/lecturer', label: 'Dashboard', icon: <LayoutDashboard className="h-4 w-4" />, end: true }],
  STUDENT: [
    { to: '/student', label: 'Dashboard', icon: <LayoutDashboard className="h-4 w-4" />, end: true },
    { to: '/student/face', label: 'Face registration', icon: <ScanFace className="h-4 w-4" /> },
  ],
};

export function Shell() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  if (!user) return null;
  return (
    <div className="min-h-screen bg-slate-50">
      <TopBar
        right={
          <div className="flex items-center gap-3 text-sm">
            <span className="hidden font-medium text-slate-700 sm:inline">{user.fullName}</span>
            <Badge tone="slate">{user.role}</Badge>
            <button
              onClick={() => {
                logout();
                navigate('/login');
              }}
              className="inline-flex items-center gap-1 rounded-xl px-2 py-1 text-slate-600 hover:bg-slate-100"
              aria-label="Log out"
            >
              <LogOut className="h-4 w-4" /> <span className="hidden sm:inline">Log out</span>
            </button>
          </div>
        }
      />
      <nav className="border-b border-slate-100 bg-white">
        <div className="mx-auto flex max-w-6xl gap-1 overflow-x-auto px-4 py-2">
          {NAV[user.role].map((n) => (
            <NavLink
              key={n.to}
              to={n.to}
              end={n.end}
              className={({ isActive }) =>
                `inline-flex items-center gap-2 whitespace-nowrap rounded-xl px-3 py-1.5 text-sm font-medium ${
                  isActive ? 'bg-brand-800 text-white' : 'text-slate-600 hover:bg-slate-100'
                }`
              }
            >
              {n.icon} {n.label}
            </NavLink>
          ))}
        </div>
      </nav>
      <main className="mx-auto max-w-6xl px-4 py-6">
        <Outlet />
      </main>
    </div>
  );
}

/** Requires a signed-in user with one of the given roles. */
export function RequireRole({ roles }: { roles: Role[] }) {
  const { user, loading } = useAuth();
  if (loading) return <Spinner />;
  if (!user) return <Navigate to="/login" replace />;
  if (!roles.includes(user.role)) return <Navigate to={homeFor(user.role)} replace />;
  return <Shell />;
}
