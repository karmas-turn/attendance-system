import { Play } from 'lucide-react';
import { FormEvent, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Alert, Badge, Button, Card, Empty, Field, PageTitle, Spinner, fmtDateTime, inputCls } from '../../components/ui';
import { api, errMsg } from '../../lib/api';
import { useLoad } from '../../lib/hooks';
import type { Hall, LecturerCourseStats, Session } from '../../lib/types';

export default function LecturerDashboard() {
  const navigate = useNavigate();
  const stats = useLoad(() => api<LecturerCourseStats[]>('/lecturer/courses'), []);
  const halls = useLoad(() => api<Hall[]>('/lecturer/halls'), []);
  const sessions = useLoad(() => api<Session[]>('/lecturer/sessions'), []);

  const [courseId, setCourseId] = useState('');
  const [hallId, setHallId] = useState('');
  const [minutes, setMinutes] = useState('15');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const open = sessions.data?.find((s) => s.phase !== 'CLOSED');

  async function start(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const s = await api<Session>('/lecturer/sessions', {
        method: 'POST',
        json: { courseId: Number(courseId), hallId: Number(hallId), durationMinutes: Number(minutes) },
      });
      navigate(`/lecturer/sessions/${s.id}`);
    } catch (err) {
      setError(errMsg(err));
      setBusy(false);
    }
  }

  return (
    <>
      <PageTitle title="Lecturer dashboard" subtitle="Your courses, attendance statistics and sessions." />

      {open && (
        <div className="mb-6">
          <Alert kind="warning">
            {open.courseCode} has an open session ({open.phase.replaceAll('_', ' ')}).{' '}
            <Link className="font-medium underline" to={`/lecturer/sessions/${open.id}`}>Open the console</Link>
          </Alert>
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-3">
        <Card title="Start a session" className="lg:col-span-1">
          <form onSubmit={start} className="space-y-3">
            {error && <Alert>{error}</Alert>}
            <Field label="Course">
              <select className={inputCls} required value={courseId} onChange={(e) => setCourseId(e.target.value)}>
                <option value="">Select course</option>
                {stats.data?.map((c) => <option key={c.courseId} value={c.courseId}>{c.courseCode} {c.courseTitle}</option>)}
              </select>
            </Field>
            <Field label="Lecture hall">
              <select className={inputCls} required value={hallId} onChange={(e) => setHallId(e.target.value)}>
                <option value="">Select hall</option>
                {halls.data?.map((h) => <option key={h.id} value={h.id}>{h.hallName}, {h.buildingName} ({h.radiusMeters} m)</option>)}
              </select>
            </Field>
            <Field label="Opening window (minutes)">
              <input className={inputCls} type="number" min={1} max={120} required value={minutes}
                onChange={(e) => setMinutes(e.target.value)} />
            </Field>
            <Button type="submit" loading={busy} className="w-full"><Play className="h-4 w-4" /> Start opening check-in</Button>
          </form>
        </Card>

        <Card title="My courses" className="lg:col-span-2">
          {stats.loading && !stats.data ? <Spinner /> : !stats.data?.length ? (
            <Empty>No courses are assigned to you yet. Ask an administrator.</Empty>
          ) : (
            <div className="grid gap-3 sm:grid-cols-2">
              {stats.data.map((c) => (
                <div key={c.courseId} className="rounded-lg border border-slate-200 p-4">
                  <p className="font-semibold">{c.courseCode}</p>
                  <p className="text-sm text-slate-500">{c.courseTitle}</p>
                  <dl className="mt-3 grid grid-cols-3 gap-2 text-center text-sm">
                    <div><dt className="text-xs text-slate-500">Students</dt><dd className="font-semibold">{c.enrolledCount}</dd></div>
                    <div><dt className="text-xs text-slate-500">Sessions</dt><dd className="font-semibold">{c.closedSessions}</dd></div>
                    <div><dt className="text-xs text-slate-500">Avg</dt>
                      <dd className="font-semibold text-brand-700">{c.averageAttendancePercent === null ? '-' : `${c.averageAttendancePercent}%`}</dd></div>
                  </dl>
                </div>
              ))}
            </div>
          )}
        </Card>
      </div>

      <Card title="Recent sessions" className="mt-6">
        {sessions.loading && !sessions.data ? <Spinner /> : !sessions.data?.length ? <Empty>No sessions yet.</Empty> : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-xs uppercase text-slate-500">
                <tr><th className="py-2">Course</th><th>Hall</th><th>Started</th><th>Phase</th><th>Opening</th><th>Closing</th><th /></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {sessions.data.slice(0, 15).map((s) => (
                  <tr key={s.id}>
                    <td className="py-2 font-medium">{s.courseCode}</td>
                    <td>{s.hallName}</td>
                    <td>{fmtDateTime(s.createdAt)}</td>
                    <td><Badge tone={s.phase === 'CLOSED' ? 'slate' : 'green'}>{s.phase.replaceAll('_', ' ')}</Badge></td>
                    <td>{s.startCheckIns}/{s.enrolledCount}</td>
                    <td>{s.endCheckIns}/{s.enrolledCount}</td>
                    <td className="text-right"><Link to={`/lecturer/sessions/${s.id}`} className="font-medium text-brand-700 hover:underline">Open</Link></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </>
  );
}
