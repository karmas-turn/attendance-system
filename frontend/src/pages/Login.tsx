import { Lock, Mail } from 'lucide-react';
import { FormEvent, useState } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import AuthLayout, { NoteCard } from '../components/AuthLayout';
import { Alert, Button, Field, inputCls } from '../components/ui';
import { errMsg } from '../lib/api';
import { homeFor, useAuth } from '../lib/auth';

export default function Login() {
  const { user, login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  if (user) return <Navigate to={homeFor(user.role)} replace />;

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const u = await login(email.trim(), password);
      navigate(homeFor(u.role), { replace: true });
    } catch (err) {
      setError(errMsg(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <AuthLayout
      icon={Lock}
      title="Sign In"
      subtitle="Secure access required"
      note={<NoteCard>New accounts must be approved by an administrator before you can sign in. If you forgot your password, contact the administrator.</NoteCard>}
    >
      <form onSubmit={submit} className="space-y-4">
        <p className="text-sm text-slate-600">Use your university account to view your attendance and check in to lectures.</p>
        {error && <Alert>{error}</Alert>}
        <Field label="Email">
          <div className="relative">
            <Mail className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input className={`${inputCls} pl-9`} type="email" required autoComplete="username" value={email}
              onChange={(e) => setEmail(e.target.value)} />
          </div>
        </Field>
        <Field label="Password">
          <div className="relative">
            <Lock className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input className={`${inputCls} pl-9`} type="password" required autoComplete="current-password" value={password}
              onChange={(e) => setPassword(e.target.value)} />
          </div>
        </Field>
        <Button type="submit" loading={busy} className="w-full !py-3 text-base">Sign In</Button>
        <p className="text-center text-xs text-slate-500">
          New here? <Link to="/register" className="font-medium text-brand-700 hover:underline">Create an account</Link>
        </p>
      </form>
    </AuthLayout>
  );
}
