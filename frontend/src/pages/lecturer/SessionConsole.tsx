import { Download, Lock, Maximize2, Minimize2, Square, Timer } from 'lucide-react';
import { QRCodeSVG } from 'qrcode.react';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  Alert, Badge, Button, Card, Empty, PageTitle, Spinner, StatusBadge, fmtTime, inputCls,
} from '../../components/ui';
import { api, ApiError, download, errMsg } from '../../lib/api';
import { useInterval } from '../../lib/hooks';
import type { AttendanceRecord, Qr, Session } from '../../lib/types';

/** Colour coding: opening = navy, closing = orange. */
const THEME = {
  START: { label: 'OPENING CHECK-IN', bg: 'bg-brand-800', ring: 'ring-brand-600', fg: '#0f1f45', text: 'text-brand-800' },
  END: { label: 'CLOSING CHECK-IN', bg: 'bg-orange-600', ring: 'ring-orange-500', fg: '#7c2d12', text: 'text-orange-800' },
} as const;

export default function SessionConsole() {
  const { id } = useParams();
  const [session, setSession] = useState<Session | null>(null);
  const [records, setRecords] = useState<AttendanceRecord[]>([]);
  const [qr, setQr] = useState<Qr | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [fullscreen, setFullscreen] = useState(false);
  const [closingMinutes, setClosingMinutes] = useState('10');
  const [excuse, setExcuse] = useState<AttendanceRecord | null>(null);
  const [note, setNote] = useState('');
  const [now, setNow] = useState(Date.now());
  const qrAt = useRef(0); // client time when the QR was fetched

  const loadAll = useCallback(async () => {
    const [s, r] = await Promise.all([
      api<Session>(`/lecturer/sessions/${id}`),
      api<AttendanceRecord[]>(`/lecturer/sessions/${id}/records`),
    ]);
    setSession(s);
    setRecords(r);
  }, [id]);

  useEffect(() => {
    loadAll().catch((e) => setError(errMsg(e)));
  }, [loadAll]);
  useInterval(loadAll, 3000, session?.phase !== 'CLOSED');
  useInterval(() => setNow(Date.now()), 250);

  // Rotating QR: fetch, then fetch again exactly when the current token rotates.
  const phase = session?.phase;
  const showingQr = phase === 'START_WINDOW' || phase === 'END_WINDOW';
  useEffect(() => {
    if (!showingQr) {
      setQr(null);
      return;
    }
    let cancelled = false;
    let timer: number | undefined;
    const tick = async () => {
      let next = 3000;
      try {
        const q = await api<Qr>(`/lecturer/sessions/${id}/qr`);
        if (cancelled) return;
        qrAt.current = Date.now();
        setQr(q);
        next = Math.max(400, q.validForMs + 120);
      } catch (e) {
        if (cancelled) return;
        if (e instanceof ApiError && e.code === 'NO_ACTIVE_QR') setQr(null);
      }
      if (!cancelled) timer = window.setTimeout(tick, next);
    };
    void tick();
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
  }, [id, showingQr, phase]);

  async function act(path: string, json?: unknown) {
    setBusy(true);
    setError(null);
    try {
      const s = await api<Session>(`/lecturer/sessions/${id}/${path}`, { method: 'POST', json });
      setSession(s);
      await loadAll();
    } catch (e) {
      setError(errMsg(e));
    } finally {
      setBusy(false);
    }
  }

  async function saveExcuse() {
    if (!excuse) return;
    try {
      await api(`/lecturer/sessions/${id}/records/${excuse.studentId}/excuse`, { method: 'POST', json: { note } });
      setExcuse(null);
      setNote('');
      await loadAll();
    } catch (e) {
      setError(errMsg(e));
    }
  }

  if (!session) return error ? <Alert>{error}</Alert> : <Spinner />;

  const theme = qr ? THEME[qr.checkpoint] : null;
  const remainingMs = qr ? Math.max(0, qr.validForMs - (now - qrAt.current)) : 0;
  const windowLeftMs = qr ? Math.max(0, Date.parse(qr.windowExpiresAt) - (Date.parse(qr.serverTime) + (now - qrAt.current))) : 0;
  const mmss = (ms: number) => `${Math.floor(ms / 60000)}:${String(Math.floor((ms % 60000) / 1000)).padStart(2, '0')}`;

  const qrPanel = qr && theme && (
    <div className={`rounded-2xl ${theme.bg} p-4 text-white ${fullscreen ? 'w-full max-w-xl' : ''}`}>
      <div className="mb-3 flex items-center justify-between text-sm font-semibold tracking-wide">
        <span>{theme.label}</span>
        <span className="inline-flex items-center gap-1"><Timer className="h-4 w-4" /> window {mmss(windowLeftMs)}</span>
      </div>
      <div className={`rounded-xl bg-white p-4 ring-4 ${theme.ring}`}>
        <QRCodeSVG value={qr.token} level="M" marginSize={2} fgColor={theme.fg}
          style={{ width: '100%', height: 'auto', maxHeight: fullscreen ? '70vh' : 360 }} />
      </div>
      <div className="mt-3 h-1.5 overflow-hidden rounded bg-white/30" aria-hidden>
        <div className="h-full bg-white" style={{ width: `${(remainingMs / (qr.stepSeconds * 1000)) * 100}%` }} />
      </div>
      <p className="mt-1 text-center text-xs text-white/80">Code changes every {qr.stepSeconds} seconds. Do not share photos of it.</p>
    </div>
  );

  const counts = {
    present: records.filter((r) => r.finalStatus === 'PRESENT').length,
    start: records.filter((r) => r.startCheckInTime).length,
    end: records.filter((r) => r.endCheckInTime).length,
  };

  return (
    <>
      {fullscreen && qrPanel && (
        <div className="fixed inset-0 z-50 flex flex-col items-center justify-center gap-4 bg-slate-900/95 p-6">
          <h2 className="text-xl font-semibold text-white">{session.courseCode} · {session.hallName}</h2>
          {qrPanel}
          <Button variant="secondary" onClick={() => setFullscreen(false)}><Minimize2 className="h-4 w-4" /> Exit projector view</Button>
        </div>
      )}

      <PageTitle
        title={`${session.courseCode} · ${session.courseTitle}`}
        subtitle={`${session.hallName}, ${session.buildingName}`}
        actions={<div className="flex items-center gap-2"><Badge tone={phase === 'CLOSED' ? 'slate' : 'green'}>{phase?.replaceAll('_', ' ')}</Badge>
          <Link to="/lecturer" className="text-sm text-brand-700 hover:underline">All sessions</Link></div>}
      />
      {error && <div className="mb-4"><Alert>{error}</Alert></div>}

      <div className="grid gap-6 lg:grid-cols-5">
        <div className="space-y-4 lg:col-span-2">
          {showingQr ? (
            <Card title="Live QR" actions={qr && <Button variant="secondary" onClick={() => setFullscreen(true)}><Maximize2 className="h-4 w-4" /> Project</Button>}>
              {qr ? qrPanel : <Spinner label="Waiting for QR" />}
            </Card>
          ) : (
            <Card title="Check-in closed">
              <p className="text-sm text-slate-600">
                {phase === 'IN_PROGRESS' && 'The opening window is locked. Late arrivals cannot check in. Open the closing check-in before dismissal.'}
                {phase === 'END_WINDOW' && 'The closing window has ended. Close the session to finalise attendance.'}
                {phase === 'CLOSED' && 'This session is closed and statuses are final.'}
              </p>
            </Card>
          )}

          <Card title="Session control">
            <div className="space-y-3">
              {phase === 'START_WINDOW' && (
                <Button className="w-full" loading={busy} onClick={() => act('lock-opening')}>
                  <Lock className="h-4 w-4" /> Lock opening window now
                </Button>
              )}
              {phase === 'IN_PROGRESS' && (
                <div className="flex gap-2">
                  <input className={`${inputCls} w-24`} type="number" min={1} max={60} value={closingMinutes}
                    onChange={(e) => setClosingMinutes(e.target.value)} aria-label="Closing window minutes" />
                  <Button className="flex-1" loading={busy}
                    onClick={() => act('open-closing', { durationMinutes: Number(closingMinutes) })}>
                    Open closing check-in
                  </Button>
                </div>
              )}
              {phase !== 'CLOSED' && (
                <Button variant="danger" className="w-full" loading={busy} onClick={() => window.confirm('Close this session and finalise attendance?') && act('close')}>
                  <Square className="h-4 w-4" /> Close session
                </Button>
              )}
              <div className="flex gap-2">
                <Button variant="secondary" className="flex-1" onClick={() => download(`/lecturer/sessions/${id}/export.csv`, `attendance-${session.courseCode}-${session.id}.csv`).catch((e) => setError(errMsg(e)))}>
                  <Download className="h-4 w-4" /> CSV
                </Button>
                <Button variant="secondary" className="flex-1" onClick={() => download(`/lecturer/sessions/${id}/export.pdf`, `attendance-${session.courseCode}-${session.id}.pdf`).catch((e) => setError(errMsg(e)))}>
                  <Download className="h-4 w-4" /> PDF
                </Button>
              </div>
            </div>
          </Card>
        </div>

        <Card title="Live attendance" className="lg:col-span-3"
          actions={<span className="text-xs text-slate-500">Opening {counts.start} · Closing {counts.end} · Present {counts.present} / {session.enrolledCount}</span>}>
          {!records.length ? <Empty>No enrolled students.</Empty> : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="text-xs uppercase text-slate-500">
                  <tr><th className="py-2">Student</th><th>Status</th><th>Opening</th><th>Closing</th><th /></tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {records.map((r) => (
                    <tr key={r.studentId}>
                      <td className="py-2"><p className="font-medium">{r.studentName}</p><p className="text-xs text-slate-500">{r.indexNumber}</p></td>
                      <td><StatusBadge status={r.finalStatus} />{r.excuseNote && <p className="text-xs text-slate-500">{r.excuseNote}</p>}</td>
                      <td className="text-xs">{r.startCheckInTime ? <>{fmtTime(r.startCheckInTime)}<br />{r.startDistanceMeters?.toFixed(0)} m · {r.startFaceScore?.toFixed(2)}</> : '-'}</td>
                      <td className="text-xs">{r.endCheckInTime ? <>{fmtTime(r.endCheckInTime)}<br />{r.endDistanceMeters?.toFixed(0)} m · {r.endFaceScore?.toFixed(2)}</> : '-'}</td>
                      <td className="text-right">
                        {r.finalStatus !== 'EXCUSED' && (
                          <button className="text-xs text-brand-700 hover:underline" onClick={() => { setExcuse(r); setNote(''); }}>Excuse</button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>
      </div>

      {excuse && (
        <div className="fixed inset-0 z-40 flex items-center justify-center bg-black/40 p-4" role="dialog" aria-modal="true">
          <div className="w-full max-w-sm space-y-3 rounded-xl bg-white p-5 shadow-xl">
            <h3 className="font-semibold">Excuse {excuse.studentName}</h3>
            <textarea className={inputCls} rows={3} maxLength={500} placeholder="Reason (optional)" value={note}
              onChange={(e) => setNote(e.target.value)} />
            <div className="flex justify-end gap-2">
              <Button variant="secondary" onClick={() => setExcuse(null)}>Cancel</Button>
              <Button onClick={saveExcuse}>Mark excused</Button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
