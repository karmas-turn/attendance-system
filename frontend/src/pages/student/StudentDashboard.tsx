import { AlertTriangle, ScanFace, ScanLine } from 'lucide-react';
import { FormEvent, useState } from 'react';
import { Link } from 'react-router-dom';
import { Alert, Badge, Button, Card, Empty, PageTitle, Spinner, fmtTime, inputCls } from '../../components/ui';
import { api, errMsg } from '../../lib/api';
import { useAuth } from '../../lib/auth';
import { useInterval, useLoad } from '../../lib/hooks';
import type { ActiveSession, StudentCourseStats } from '../../lib/types';

export default function StudentDashboard() {
  const { user } = useAuth();
  const stats = useLoad(() => api<StudentCourseStats[]>('/student/courses'), []);
  const active = useLoad(() => api<ActiveSession[]>('/student/sessions/active'), []);
  useInterval(active.reload, 5000);

  const low = stats.data?.filter((c) => c.belowThreshold) ?? [];

  return (
    <>
      <PageTitle title={`Hello, ${user?.fullName.split(' ')[0] ?? ''}`} subtitle="Your attendance and open check-ins." />

      {!user?.faceRegistered && (
        <div className="mb-4">
          <Alert kind="warning">
            You must register your face before you can check in.{' '}
            <Link to="/student/face" className="font-medium underline">Register now</Link>
          </Alert>
        </div>
      )}
      {low.length > 0 && (
        <div className="mb-4">
          <Alert kind="error">
            <span className="inline-flex items-center gap-1 font-medium"><AlertTriangle className="h-4 w-4" /> Attendance below 75%:</span>{' '}
            {low.map((c) => `${c.courseCode} (${c.percentage}%)`).join(', ')}. You may be barred from the exam.
          </Alert>
        </div>
      )}

      <Card title="Open check-ins" className="mb-6">
        {active.loading && !active.data ? <Spinner /> : !active.data?.length ? (
          <Empty>No check-in is open for your courses right now.</Empty>
        ) : (
          <ul className="divide-y divide-slate-100">
            {active.data.map((s) => {
              const done = s.checkpoint === 'START' ? s.startCheckedIn : s.endCheckedIn;
              const blocked = s.checkpoint === 'END' && !s.startCheckedIn;
              return (
                <li key={s.sessionId} className="flex flex-wrap items-center justify-between gap-3 py-3">
                  <div>
                    <p className="font-medium">{s.courseCode} · {s.courseTitle}</p>
                    <p className="text-xs text-slate-500">{s.hallName}, {s.buildingName} · open until {fmtTime(s.windowExpiresAt)}</p>
                    <Badge tone={s.checkpoint === 'START' ? 'green' : 'orange'}>
                      {s.checkpoint === 'START' ? 'Opening check-in' : 'Closing check-in'}
                    </Badge>
                  </div>
                  {done ? <Badge tone="green">Done</Badge> : blocked ? (
                    <span className="text-xs text-red-600">You missed the opening check-in</span>
                  ) : user?.faceRegistered ? (
                    <Link to={`/student/check-in/${s.sessionId}`}
                      className="inline-flex items-center gap-2 rounded-lg bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700">
                      <ScanLine className="h-4 w-4" /> Check in
                    </Link>
                  ) : (
                    <Link to="/student/face" className="text-sm font-medium text-brand-700 underline">Register face first</Link>
                  )}
                </li>
              );
            })}
          </ul>
        )}
      </Card>

      <Card title="Attendance by course">
        {stats.loading && !stats.data ? <Spinner /> : !stats.data?.length ? <Empty>You are not enrolled in any course.</Empty> : (
          <div className="grid gap-4 sm:grid-cols-2">
            {stats.data.map((c) => (
              <div key={c.courseId} className={`rounded-lg border p-4 ${c.belowThreshold ? 'border-red-300 bg-red-50' : 'border-slate-200'}`}>
                <div className="flex items-start justify-between">
                  <div>
                    <p className="font-semibold">{c.courseCode}</p>
                    <p className="text-sm text-slate-500">{c.courseTitle}</p>
                  </div>
                  <p className={`text-2xl font-bold ${c.belowThreshold ? 'text-red-700' : 'text-brand-700'}`}>
                    {c.percentage === null ? '-' : `${c.percentage}%`}
                  </p>
                </div>
                <div className="mt-3 h-2 overflow-hidden rounded bg-slate-200" role="progressbar" aria-valuenow={c.percentage ?? 0} aria-valuemin={0} aria-valuemax={100}>
                  <div className={`h-full ${c.belowThreshold ? 'bg-red-500' : 'bg-brand-500'}`} style={{ width: `${c.percentage ?? 0}%` }} />
                </div>
                <p className="mt-2 text-xs text-slate-500">
                  Present {c.present} · Partial {c.partial} · Absent {c.absent} · Excused {c.excused}
                </p>
                {c.belowThreshold && <p className="mt-1 text-xs font-medium text-red-700">Below the {c.thresholdPercent}% requirement</p>}
              </div>
            ))}
          </div>
        )}
      </Card>

      {user?.faceRegistered && <ResetRequest />}
    </>
  );
}

function ResetRequest() {
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);

  async function submit(e: FormEvent) {
    e.preventDefault();
    try {
      await api('/student/biometric-resets', { method: 'POST', json: { reason: reason.trim() } });
      setMsg({ kind: 'success', text: 'Request sent. An administrator will review it.' });
      setOpen(false);
      setReason('');
    } catch (err) {
      setMsg({ kind: 'error', text: errMsg(err) });
    }
  }

  return (
    <div className="mt-6 text-sm text-slate-600">
      {msg && <div className="mb-2"><Alert kind={msg.kind}>{msg.text}</Alert></div>}
      {!open ? (
        <button className="inline-flex items-center gap-1 text-brand-700 hover:underline" onClick={() => setOpen(true)}>
          <ScanFace className="h-4 w-4" /> Request a face re-registration
        </button>
      ) : (
        <form onSubmit={submit} className="max-w-md space-y-2">
          <textarea className={inputCls} required rows={2} maxLength={500} placeholder="Why do you need to re-register?"
            value={reason} onChange={(e) => setReason(e.target.value)} />
          <div className="flex gap-2">
            <Button type="submit">Send request</Button>
            <Button type="button" variant="secondary" onClick={() => setOpen(false)}>Cancel</Button>
          </div>
        </form>
      )}
    </div>
  );
}
