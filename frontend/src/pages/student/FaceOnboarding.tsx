import { Camera, CheckCircle2, RotateCcw } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Alert, Button, Card, PageTitle } from '../../components/ui';
import { api, errMsg } from '../../lib/api';
import { useAuth } from '../../lib/auth';
import { useCamera } from '../../lib/hooks';

type Angle = 'front' | 'left' | 'right';

const STEPS: { key: Angle; title: string; hint: string }[] = [
  { key: 'front', title: 'Look straight at the camera', hint: 'Keep a neutral face with your eyes open.' },
  { key: 'left', title: 'Turn your head slightly to your left', hint: 'About 20 to 30 degrees. Keep your eyes on the camera if you can.' },
  { key: 'right', title: 'Turn your head slightly to your right', hint: 'About 20 to 30 degrees. Keep your eyes on the camera if you can.' },
];

export default function FaceOnboarding() {
  const { user, refresh } = useAuth();
  const registered = !!user?.faceRegistered;
  const camera = useCamera(!registered);
  const [shots, setShots] = useState<Partial<Record<Angle, Blob>>>({});
  const [urls, setUrls] = useState<Partial<Record<Angle, string>>>({});
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const current = STEPS.find((s) => !shots[s.key]);

  useEffect(() => () => Object.values(urls).forEach((u) => u && URL.revokeObjectURL(u)), [urls]);

  async function take() {
    if (!current) return;
    setError(null);
    try {
      const blob = await camera.capture();
      setShots((s) => ({ ...s, [current.key]: blob }));
      setUrls((u) => ({ ...u, [current.key]: URL.createObjectURL(blob) }));
    } catch (e) {
      setError(errMsg(e));
    }
  }

  function retake(key: Angle) {
    setShots((s) => {
      const { [key]: _drop, ...rest } = s;
      return rest;
    });
    setUrls((u) => {
      if (u[key]) URL.revokeObjectURL(u[key]!);
      const { [key]: _drop, ...rest } = u;
      return rest;
    });
  }

  async function submit() {
    setBusy(true);
    setError(null);
    try {
      const form = new FormData();
      form.append('front', shots.front!, 'front.jpg');
      form.append('left', shots.left!, 'left.jpg');
      form.append('right', shots.right!, 'right.jpg');
      await api('/student/face/register', { method: 'POST', form });
      await refresh();
    } catch (e) {
      setError(errMsg(e)); // the message names the angle that failed, e.g. "LEFT: Turn your head slightly..."
    } finally {
      setBusy(false);
    }
  }

  if (registered) {
    return (
      <>
        <PageTitle title="Face registration" />
        <Alert kind="success">
          Your face is registered. Only face data (numbers) is stored. The photos you just took were not kept.
        </Alert>
        <p className="mt-4 text-sm"><Link className="text-brand-700 underline" to="/student">Back to dashboard</Link></p>
      </>
    );
  }

  const done = !current;
  return (
    <>
      <PageTitle title="Register your face"
        subtitle="One-time setup. Three photos are used to compute a face template, then discarded." />
      {error && <div className="mb-4"><Alert>{error}</Alert></div>}
      {camera.error && <div className="mb-4"><Alert>{camera.error}</Alert></div>}

      <div className="grid gap-6 lg:grid-cols-2">
        <Card title={done ? 'All three captured' : `Step ${STEPS.indexOf(current!) + 1} of 3: ${current!.title}`}>
          <div className="relative overflow-hidden rounded-xl bg-black">
            <video ref={camera.videoRef} playsInline muted className="aspect-[4/3] w-full -scale-x-100 object-cover" />
            <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
              <div className="h-3/4 w-1/2 rounded-[50%] border-4 border-dashed border-white/70" />
            </div>
          </div>
          {!done && <p className="mt-2 text-sm text-slate-500">{current!.hint} Use even light on your face and remove glasses or masks.</p>}
          <div className="mt-3 flex gap-2">
            {!done ? (
              <Button onClick={take} disabled={!camera.ready}><Camera className="h-4 w-4" /> Capture</Button>
            ) : (
              <Button onClick={submit} loading={busy}><CheckCircle2 className="h-4 w-4" /> Submit registration</Button>
            )}
          </div>
        </Card>

        <Card title="Captured photos">
          <div className="grid grid-cols-3 gap-3">
            {STEPS.map((s) => (
              <div key={s.key} className="text-center">
                <div className="aspect-[4/3] overflow-hidden rounded-lg border border-slate-200 bg-slate-100">
                  {urls[s.key] && <img src={urls[s.key]} alt={`${s.key} capture`} className="h-full w-full object-cover" />}
                </div>
                <p className="mt-1 text-xs font-medium capitalize">{s.key}</p>
                {shots[s.key] && (
                  <button className="inline-flex items-center gap-1 text-xs text-brand-700 hover:underline" onClick={() => retake(s.key)}>
                    <RotateCcw className="h-3 w-3" /> Retake
                  </button>
                )}
              </div>
            ))}
          </div>
          <p className="mt-4 text-xs text-slate-500">
            The preview is mirrored like a mirror, but the saved photos are not. "Left" always means your own left.
          </p>
        </Card>
      </div>
    </>
  );
}
