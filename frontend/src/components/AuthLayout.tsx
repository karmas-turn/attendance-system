import { ChevronLeft, Info, UserCheck } from 'lucide-react';
import type { ElementType, ReactNode } from 'react';
import { Link } from 'react-router-dom';

/** White top bar with logo circle, as in the reference design. */
export function TopBar({ right }: { right?: ReactNode }) {
  return (
    <header className="border-b border-slate-100 bg-white shadow-sm">
      <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-4 py-3">
        <div className="flex items-center gap-3">
          <span className="flex h-11 w-11 items-center justify-center rounded-full bg-brand-800 text-white">
            <UserCheck className="h-5 w-5" />
          </span>
          <span className="text-lg font-bold text-brand-800">Attendance System</span>
        </div>
        {right}
      </div>
    </header>
  );
}

export function NoteCard({ title = 'Security Note', children }: { title?: string; children: ReactNode }) {
  return (
    <div className="flex gap-3 rounded-2xl border border-slate-200 bg-slate-50 p-4">
      <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-amber-100 text-amber-600">
        <Info className="h-4 w-4" />
      </span>
      <div>
        <p className="text-sm font-semibold text-slate-800">{title}</p>
        <p className="mt-0.5 text-xs leading-relaxed text-slate-500">{children}</p>
      </div>
    </div>
  );
}

/** Light rounded row with a blue icon circle (label + value). */
export function InfoRow({ icon: Icon, label, value }: { icon: ElementType; label: string; value: ReactNode }) {
  return (
    <div className="flex items-center gap-3 rounded-2xl bg-slate-50 p-4">
      <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-brand-100 text-brand-700">
        <Icon className="h-4 w-4" />
      </span>
      <div className="min-w-0">
        <p className="text-sm font-medium text-slate-700">{label}</p>
        <p className="truncate text-sm font-semibold text-slate-900">{value}</p>
      </div>
    </div>
  );
}

/** Centered card with a navy gradient header (icon, title, subtitle) and a body. */
export default function AuthLayout({ icon: Icon, title, subtitle, children, note, backTo }: {
  icon: ElementType;
  title: string;
  subtitle: string;
  children: ReactNode;
  note?: ReactNode;
  backTo?: { to: string; label: string };
}) {
  return (
    <div className="min-h-screen bg-slate-50">
      <TopBar
        right={backTo && (
          <Link to={backTo.to} className="inline-flex items-center gap-1 text-sm text-slate-600 hover:text-brand-800">
            <ChevronLeft className="h-4 w-4" /> {backTo.label}
          </Link>
        )}
      />
      <main className="mx-auto w-full max-w-md space-y-5 px-4 py-8">
        <div className="overflow-hidden rounded-2xl bg-white shadow-lg ring-1 ring-slate-100">
          <div className="flex items-center gap-4 bg-gradient-to-r from-brand-900 to-brand-700 px-6 py-5 text-white">
            <span className="flex h-14 w-14 items-center justify-center rounded-xl bg-white/15">
              <Icon className="h-6 w-6" />
            </span>
            <div>
              <h1 className="text-lg font-bold leading-tight">{title}</h1>
              <p className="text-sm text-white/80">{subtitle}</p>
            </div>
          </div>
          <div className="space-y-4 p-6">{children}</div>
        </div>
        {note}
      </main>
    </div>
  );
}
