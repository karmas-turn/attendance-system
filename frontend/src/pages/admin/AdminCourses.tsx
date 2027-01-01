import { Trash2, Users } from 'lucide-react';
import { FormEvent, useMemo, useState } from 'react';
import { Alert, Badge, Button, Card, Empty, Field, PageTitle, Spinner, inputCls } from '../../components/ui';
import { api, errMsg } from '../../lib/api';
import { useLoad } from '../../lib/hooks';
import type { Course, Department, Enrollment, User } from '../../lib/types';

export default function AdminCourses() {
  const courses = useLoad(() => api<Course[]>('/admin/courses'), []);
  const depts = useLoad(() => api<Department[]>('/admin/departments'), []);
  const lecturers = useLoad(() => api<User[]>('/admin/users?role=LECTURER&status=APPROVED'), []);
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);
  const [managing, setManaging] = useState<Course | null>(null);

  const [dName, setDName] = useState('');
  const [dCode, setDCode] = useState('');
  const [code, setCode] = useState('');
  const [title, setTitle] = useState('');
  const [deptId, setDeptId] = useState('');
  const [lecId, setLecId] = useState('');

  async function run(fn: () => Promise<unknown>, ok: string, after?: () => void) {
    setMsg(null);
    try {
      await fn();
      setMsg({ kind: 'success', text: ok });
      after?.();
    } catch (e) {
      setMsg({ kind: 'error', text: errMsg(e) });
    }
  }

  const addDept = (e: FormEvent) => {
    e.preventDefault();
    void run(() => api('/admin/departments', { method: 'POST', json: { name: dName.trim(), code: dCode.trim() } }),
      'Department created.', () => { setDName(''); setDCode(''); depts.reload(); });
  };

  const addCourse = (e: FormEvent) => {
    e.preventDefault();
    void run(() => api('/admin/courses', {
      method: 'POST',
      json: {
        courseCode: code.trim(), courseTitle: title.trim(),
        departmentId: deptId ? Number(deptId) : null, lecturerId: lecId ? Number(lecId) : null,
      },
    }), 'Course created.', () => { setCode(''); setTitle(''); setDeptId(''); setLecId(''); courses.reload(); });
  };

  return (
    <>
      <PageTitle title="Courses and enrollments" subtitle="Create courses, assign lecturers, and enroll students." />
      {msg && <div className="mb-4"><Alert kind={msg.kind}>{msg.text}</Alert></div>}
      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6">
          <Card title="New department">
            <form onSubmit={addDept} className="space-y-3">
              <Field label="Name"><input className={inputCls} required value={dName} onChange={(e) => setDName(e.target.value)} /></Field>
              <Field label="Code"><input className={inputCls} required maxLength={20} value={dCode} onChange={(e) => setDCode(e.target.value)} /></Field>
              <Button type="submit">Add department</Button>
            </form>
            {depts.data && depts.data.length > 0 && (
              <div className="mt-3 flex flex-wrap gap-1">{depts.data.map((d) => <Badge key={d.id} tone="green">{d.code}</Badge>)}</div>
            )}
          </Card>
          <Card title="New course">
            <form onSubmit={addCourse} className="space-y-3">
              <Field label="Course code"><input className={inputCls} required maxLength={20} value={code} onChange={(e) => setCode(e.target.value)} /></Field>
              <Field label="Title"><input className={inputCls} required maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} /></Field>
              <Field label="Department">
                <select className={inputCls} value={deptId} onChange={(e) => setDeptId(e.target.value)}>
                  <option value="">None</option>
                  {depts.data?.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
                </select>
              </Field>
              <Field label="Lecturer">
                <select className={inputCls} value={lecId} onChange={(e) => setLecId(e.target.value)}>
                  <option value="">Assign later</option>
                  {lecturers.data?.map((l) => <option key={l.id} value={l.id}>{l.fullName}</option>)}
                </select>
              </Field>
              <Button type="submit">Create course</Button>
            </form>
          </Card>
        </div>

        <div className="space-y-6 lg:col-span-2">
          <Card title="Courses">
            {courses.error && <Alert>{courses.error}</Alert>}
            {courses.loading && !courses.data ? <Spinner /> : !courses.data?.length ? <Empty>No courses yet.</Empty> : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="text-xs uppercase text-slate-500">
                    <tr><th className="py-2">Code</th><th>Title</th><th>Lecturer</th><th>Students</th><th /></tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {courses.data.map((c) => (
                      <tr key={c.id}>
                        <td className="py-2 font-medium">{c.courseCode}</td>
                        <td>{c.courseTitle}</td>
                        <td>
                          <select className={`${inputCls} !py-1`} value={c.lecturerId ?? ''} aria-label={`Lecturer for ${c.courseCode}`}
                            onChange={(e) => e.target.value && void run(
                              () => api(`/admin/courses/${c.id}/lecturer`, { method: 'PUT', json: { lecturerId: Number(e.target.value) } }),
                              'Lecturer assigned.', courses.reload)}>
                            <option value="">Unassigned</option>
                            {lecturers.data?.map((l) => <option key={l.id} value={l.id}>{l.fullName}</option>)}
                          </select>
                        </td>
                        <td>{c.enrolledCount}</td>
                        <td className="space-x-1 whitespace-nowrap text-right">
                          <Button variant="secondary" className="!px-3 !py-1" onClick={() => setManaging(c)}>
                            <Users className="h-4 w-4" /> Enroll
                          </Button>
                          <Button variant="ghost" className="!px-2 !py-1" aria-label={`Delete ${c.courseCode}`}
                            onClick={() => window.confirm(`Delete ${c.courseCode}? Its sessions and attendance are deleted too.`) &&
                              void run(() => api(`/admin/courses/${c.id}`, { method: 'DELETE' }), 'Course deleted.', () => {
                                if (managing?.id === c.id) setManaging(null);
                                courses.reload();
                              })}>
                            <Trash2 className="h-4 w-4 text-red-600" />
                          </Button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>
          {managing && <EnrollmentPanel course={managing} onChanged={courses.reload} onClose={() => setManaging(null)} />}
        </div>
      </div>
    </>
  );
}

function EnrollmentPanel({ course, onChanged, onClose }: { course: Course; onChanged: () => void; onClose: () => void }) {
  const enrolled = useLoad(() => api<Enrollment[]>(`/admin/courses/${course.id}/enrollments`), [course.id]);
  const students = useLoad(() => api<User[]>('/admin/users?role=STUDENT&status=APPROVED'), []);
  const [filter, setFilter] = useState('');
  const [picked, setPicked] = useState<Set<number>>(new Set());
  const [err, setErr] = useState<string | null>(null);

  const available = useMemo(() => {
    const taken = new Set((enrolled.data ?? []).map((e) => e.studentId));
    const q = filter.trim().toLowerCase();
    return (students.data ?? []).filter((s) => !taken.has(s.id) &&
      (!q || s.fullName.toLowerCase().includes(q) || (s.indexNumber ?? '').toLowerCase().includes(q)));
  }, [enrolled.data, students.data, filter]);

  async function enroll() {
    setErr(null);
    try {
      await api(`/admin/courses/${course.id}/enrollments`, { method: 'POST', json: { studentIds: [...picked] } });
      setPicked(new Set());
      enrolled.reload();
      onChanged();
    } catch (e) {
      setErr(errMsg(e));
    }
  }

  async function remove(studentId: number) {
    setErr(null);
    try {
      await api(`/admin/courses/${course.id}/enrollments/${studentId}`, { method: 'DELETE' });
      enrolled.reload();
      onChanged();
    } catch (e) {
      setErr(errMsg(e));
    }
  }

  return (
    <Card title={`Enrollment: ${course.courseCode}`} actions={<Button variant="ghost" onClick={onClose}>Close</Button>}>
      {err && <Alert>{err}</Alert>}
      <div className="grid gap-6 md:grid-cols-2">
        <div>
          <h3 className="mb-2 text-sm font-semibold">Enrolled ({enrolled.data?.length ?? 0})</h3>
          {enrolled.loading && !enrolled.data ? <Spinner /> : !enrolled.data?.length ? <Empty>No students enrolled.</Empty> : (
            <ul className="max-h-72 divide-y divide-slate-100 overflow-y-auto text-sm">
              {enrolled.data.map((e) => (
                <li key={e.id} className="flex items-center justify-between py-1.5">
                  <span>{e.studentName} <span className="text-slate-400">{e.indexNumber}</span>
                    {!e.faceRegistered && <Badge tone="amber">no face</Badge>}</span>
                  <button className="text-red-600 hover:underline" onClick={() => remove(e.studentId)}>Remove</button>
                </li>
              ))}
            </ul>
          )}
        </div>
        <div>
          <h3 className="mb-2 text-sm font-semibold">Add students</h3>
          <input className={`${inputCls} mb-2`} placeholder="Search name or index" value={filter} onChange={(e) => setFilter(e.target.value)} />
          <ul className="max-h-60 divide-y divide-slate-100 overflow-y-auto text-sm">
            {available.map((s) => (
              <li key={s.id}>
                <label className="flex cursor-pointer items-center gap-2 py-1.5">
                  <input type="checkbox" checked={picked.has(s.id)} onChange={(e) => {
                    const n = new Set(picked);
                    if (e.target.checked) n.add(s.id); else n.delete(s.id);
                    setPicked(n);
                  }} />
                  {s.fullName} <span className="text-slate-400">{s.indexNumber}</span>
                </label>
              </li>
            ))}
            {!available.length && <li className="py-2 text-slate-500">No matching students.</li>}
          </ul>
          <Button className="mt-2" disabled={!picked.size} onClick={enroll}>Enroll {picked.size || ''} selected</Button>
        </div>
      </div>
    </Card>
  );
}
