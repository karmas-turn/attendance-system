import { CheckCircle2, UserPlus } from 'lucide-react';
import { FormEvent, useState } from 'react';
import { Link } from 'react-router-dom';
import AuthLayout, { NoteCard } from '../components/AuthLayout';
import { Alert, Button, Field, inputCls } from '../components/ui';
import { api, ApiError, errMsg } from '../lib/api';

export default function Register() {
  const [role, setRole] = useState<'STUDENT' | 'LECTURER'>('STUDENT');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [indexNumber, setIndexNumber] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [fields, setFields] = useState<Record<string, string>>({});
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setFields({});
    try {
      await api('/auth/register', {
        method: 'POST',
        json: {
          role,
          fullName: fullName.trim(),
          email: email.trim(),
          password,
          indexNumber: role === 'STUDENT' ? indexNumber.trim() : null,
        },
      });
      setDone(true);
    } catch (err) {
      setError(errMsg(err));
      if (err instanceof ApiError && err.fields) setFields(err.fields);
    } finally {
      setBusy(false);
    }
  }

  if (done) {
    return (
      <AuthLayout icon={CheckCircle2} title="Registration received" subtitle="Awaiting approval"
        backTo={{ to: '/login', label: 'Back to Sign In' }}>
        <Alert kind="success">An administrator must approve your account before you can sign in.</Alert>
        <Link to="/login" className="block rounded-xl bg-brand-700 px-4 py-3 text-center text-sm font-semibold text-white hover:bg-brand-800">
          Go to Sign In
        </Link>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout
      icon={UserPlus}
      title="Create Account"
      subtitle="Register as a student or lecturer"
      backTo={{ to: '/login', label: 'Back to Sign In' }}
      note={<NoteCard title="Approval required">Your account stays pending until an administrator approves it. Students register their face after the first sign in.</NoteCard>}
    >
      <form onSubmit={submit} className="space-y-4">
        {error && <Alert>{error}</Alert>}
        <Field label="I am a">
          <select className={inputCls} value={role} onChange={(e) => setRole(e.target.value as 'STUDENT' | 'LECTURER')}>
            <option value="STUDENT">Student</option>
            <option value="LECTURER">Lecturer</option>
          </select>
        </Field>
        <Field label="Full name">
          <input className={inputCls} required maxLength={150} value={fullName} onChange={(e) => setFullName(e.target.value)} />
        </Field>
        <Field label="University email" hint={fields.email}>
          <input className={inputCls} type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        {role === 'STUDENT' && (
          <Field label="Index number">
            <input className={inputCls} required maxLength={50} value={indexNumber}
              onChange={(e) => setIndexNumber(e.target.value)} />
          </Field>
        )}
        <Field label="Password" hint={fields.password ?? 'At least 8 characters'}>
          <input className={inputCls} type="password" required minLength={8} maxLength={72} autoComplete="new-password"
            value={password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
        <Button type="submit" loading={busy} className="w-full !py-3 text-base">Register</Button>
      </form>
    </AuthLayout>
  );
}
