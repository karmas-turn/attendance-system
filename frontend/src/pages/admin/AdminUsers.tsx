import { useState } from 'react';
import { Alert, Badge, Button, Card, Empty, PageTitle, Spinner, fmtDateTime } from '../../components/ui';
import { api, errMsg } from '../../lib/api';
import { useLoad } from '../../lib/hooks';
import type { AccountStatus, User } from '../../lib/types';

const FILTERS: (AccountStatus | 'ALL')[] = ['PENDING', 'APPROVED', 'REJECTED', 'SUSPENDED', 'ALL'];
const tone = { PENDING: 'amber', APPROVED: 'green', REJECTED: 'red', SUSPENDED: 'orange' } as const;

export default function AdminUsers() {
  const [filter, setFilter] = useState<AccountStatus | 'ALL'>('PENDING');
  const [actionError, setActionError] = useState<string | null>(null);
  const { data, error, loading, reload } = useLoad(
    () => api<User[]>(`/admin/users${filter === 'ALL' ? '' : `?status=${filter}`}`),
    [filter],
  );

  async function act(id: number, action: 'approve' | 'reject' | 'suspend') {
    setActionError(null);
    try {
      await api(`/admin/users/${id}/${action}`, { method: 'POST' });
      reload();
    } catch (e) {
      setActionError(errMsg(e));
    }
  }

  return (
    <>
      <PageTitle title="Accounts" subtitle="Approve new registrations and manage access." />
      <div className="mb-4 flex flex-wrap gap-2">
        {FILTERS.map((f) => (
          <button key={f} onClick={() => setFilter(f)}
            className={`rounded-full px-3 py-1 text-sm ${filter === f ? 'bg-brand-600 text-white' : 'bg-white text-slate-600 ring-1 ring-slate-200 hover:bg-slate-50'}`}>
            {f}
          </button>
        ))}
      </div>
      {(error || actionError) && <Alert>{error ?? actionError}</Alert>}
      <Card>
        {loading && !data ? <Spinner /> : !data?.length ? <Empty>No accounts in this view.</Empty> : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="text-xs uppercase text-slate-500">
                <tr><th className="py-2">Name</th><th>Email</th><th>Index</th><th>Role</th><th>Status</th><th>Registered</th><th /></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.map((u) => (
                  <tr key={u.id}>
                    <td className="py-2 font-medium">{u.fullName}</td>
                    <td>{u.email}</td>
                    <td>{u.indexNumber ?? '-'}</td>
                    <td>{u.role}</td>
                    <td><Badge tone={tone[u.accountStatus]}>{u.accountStatus}</Badge></td>
                    <td>{fmtDateTime(u.createdAt)}</td>
                    <td className="space-x-2 whitespace-nowrap text-right">
                      {u.role !== 'ADMIN' && u.accountStatus !== 'APPROVED' && (
                        <Button variant="primary" className="!px-3 !py-1" onClick={() => act(u.id, 'approve')}>Approve</Button>
                      )}
                      {u.role !== 'ADMIN' && u.accountStatus === 'PENDING' && (
                        <Button variant="secondary" className="!px-3 !py-1" onClick={() => act(u.id, 'reject')}>Reject</Button>
                      )}
                      {u.role !== 'ADMIN' && u.accountStatus === 'APPROVED' && (
                        <Button variant="danger" className="!px-3 !py-1" onClick={() => act(u.id, 'suspend')}>Suspend</Button>
                      )}
                    </td>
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
