import { useState } from 'react';
import { Alert, Badge, Button, Card, Empty, PageTitle, Spinner, fmtDateTime } from '../../components/ui';
import { api, errMsg } from '../../lib/api';
import { useLoad } from '../../lib/hooks';
import type { ResetRequest } from '../../lib/types';

export default function AdminResets() {
  const [actionError, setActionError] = useState<string | null>(null);
  const { data, error, loading, reload } = useLoad(() => api<ResetRequest[]>('/admin/biometric-resets'), []);

  async function resolve(id: number, action: 'approve' | 'reject') {
    setActionError(null);
    try {
      await api(`/admin/biometric-resets/${id}/${action}`, { method: 'POST' });
      reload();
    } catch (e) {
      setActionError(errMsg(e));
    }
  }

  return (
    <>
      <PageTitle title="Biometric reset requests"
        subtitle="Approving deletes the student's stored face data so they can register again." />
      {(error || actionError) && <Alert>{error ?? actionError}</Alert>}
      <Card>
        {loading && !data ? <Spinner /> : !data?.length ? <Empty>No requests.</Empty> : (
          <ul className="divide-y divide-slate-100">
            {data.map((r) => (
              <li key={r.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                <div>
                  <p className="font-medium">{r.studentName} <span className="text-slate-500">({r.indexNumber ?? 'no index'})</span></p>
                  <p className="text-sm text-slate-600">{r.reason}</p>
                  <p className="text-xs text-slate-400">Requested {fmtDateTime(r.createdAt)}</p>
                </div>
                {r.status === 'PENDING' ? (
                  <div className="flex gap-2">
                    <Button onClick={() => resolve(r.id, 'approve')}>Approve</Button>
                    <Button variant="secondary" onClick={() => resolve(r.id, 'reject')}>Reject</Button>
                  </div>
                ) : (
                  <Badge tone={r.status === 'APPROVED' ? 'green' : 'red'}>{r.status}</Badge>
                )}
              </li>
            ))}
          </ul>
        )}
      </Card>
    </>
  );
}
