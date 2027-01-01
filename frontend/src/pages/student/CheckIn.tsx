import { Html5Qrcode } from 'html5-qrcode';
import { CheckCircle2, Loader2, MapPin, RotateCcw, ScanFace } from 'lucide-react';
import { FormEvent, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { Alert, Badge, Button, Card, Field, PageTitle, Spinner, inputCls } from '../../components/ui';
import { api, errMsg } from '../../lib/api';
import { getFix, useCamera, useLoad } from '../../lib/hooks';
import type { ActiveSession, Challenge, ConfirmResponse } from '../../lib/types';

type Step = 'scan' | 'verify' | 'done' | 'error';

const TOKEN_RE = /^ATT1\.(\d+)\.([SE])\.\d+\.[A-Za-z0-9_-]+$/;
const MAX_GPS_ACCURACY = 50;
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

function beep() {
  try {
    const ctx = new AudioContext();
    const osc = ctx.createOscillator();
    osc.frequency.value = 880;
    osc.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.12);
    osc.onended = () => void ctx.close();
  } catch {
    /* audio is optional */
  }
}

const INSTRUCTION: Record<Challenge['challenge'], string> = {
  BLINK: 'Close your eyes and keep them closed',
  TURN_LEFT: 'Turn your head to YOUR LEFT and hold',
  TURN_RIGHT: 'Turn your head to YOUR RIGHT and hold',
};

export default function CheckIn() {
  const sessionId = Number(useParams().sessionId);
  const active = useLoad(() => api<ActiveSession[]>('/student/sessions/active'), []);
  const info = active.data?.find((s) => s.sessionId === sessionId);

  const [step, setStep] = useState<Step>('scan');
  const [token, setToken] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<ConfirmResponse | null>(null);

  function fail(message: string) {
    setError(message);
    setStep('error');
  }

  function accept(text: string) {
    const m = TOKEN_RE.exec(text.trim());
    if (!m) return fail('That is not an attendance QR code.');
    if (Number(m[1]) !== sessionId) return fail('This QR code belongs to a different session.');
    if (info && ((m[2] === 'S') !== (info.checkpoint === 'START'))) {
      return fail(info.checkpoint === 'START'
        ? 'This is the closing QR code. The opening check-in is open right now.'
        : 'This is the opening QR code. Scan the closing QR code instead.');
    }
    setToken(text.trim());
    setStep('verify');
  }

  function restart() {
    setError(null);
    setToken('');
    setStep('scan');
  }

  if (active.loading && !active.data) return <Spinner />;
  if (!info && step !== 'done') {
    return (
      <>
        <PageTitle title="Check in" />
        <Alert kind="warning">
          No check-in is open for this session right now. <Link className="underline" to="/student">Back to dashboard</Link>
        </Alert>
      </>
    );
  }

  return (
    <>
      <PageTitle
        title={info ? `${info.courseCode}: ${info.checkpoint === 'START' ? 'Opening' : 'Closing'} check-in` : 'Check in'}
        subtitle={info ? `${info.hallName}, ${info.buildingName}` : undefined}
      />
      <Steps step={step} />

      {step === 'scan' && <ScanStep onToken={accept} />}
      {step === 'verify' && <VerifyStep sessionId={sessionId} token={token} onDone={(r) => { setResult(r); setStep('done'); }} onFail={fail} />}
      {step === 'error' && (
        <Card>
          <Alert>{error}</Alert>
          <Button className="mt-4" onClick={restart}><RotateCcw className="h-4 w-4" /> Scan the QR code again</Button>
        </Card>
      )}
      {step === 'done' && result && (
        <Card>
          <Alert kind="success">
            {result.checkpoint === 'START' ? 'Opening check-in recorded.' : 'Closing check-in recorded. You are marked present.'}
          </Alert>
          <dl className="mt-4 grid grid-cols-3 gap-3 text-center text-sm">
            <div><dt className="text-xs text-slate-500">Status</dt><dd><Badge tone="green">{result.finalStatus.replaceAll('_', ' ')}</Badge></dd></div>
            <div><dt className="text-xs text-slate-500">Distance from hall centre</dt><dd className="font-semibold">{result.distanceMeters.toFixed(0)} m</dd></div>
            <div><dt className="text-xs text-slate-500">Face match</dt><dd className="font-semibold">{(result.faceScore * 100).toFixed(0)}%</dd></div>
          </dl>
          {result.checkpoint === 'START' && (
            <p className="mt-4 text-sm text-slate-600">Stay for the whole lecture. You must scan the closing QR code before you leave.</p>
          )}
          <Link to="/student" className="mt-4 inline-block text-sm font-medium text-brand-700 underline">Back to dashboard</Link>
        </Card>
      )}
    </>
  );
}

function Steps({ step }: { step: Step }) {
  const idx = step === 'scan' ? 0 : step === 'verify' ? 1 : step === 'done' ? 3 : 0;
  const labels = ['1. Scan QR', '2. Location and face', '3. Done'];
  return (
    <ol className="mb-4 flex gap-2 text-xs">
      {labels.map((l, i) => (
        <li key={l} className={`rounded-full px-3 py-1 ${i <= Math.min(idx, 2) && step !== 'error' ? 'bg-brand-600 text-white' : 'bg-slate-200 text-slate-600'}`}>{l}</li>
      ))}
    </ol>
  );
}

/** Step 1: scan the lecturer's rotating QR. */
function ScanStep({ onToken }: { onToken: (text: string) => void }) {
  const [camError, setCamError] = useState<string | null>(null);
  const [manual, setManual] = useState('');
  const handled = useRef(false);
  const onTokenRef = useRef(onToken);
  onTokenRef.current = onToken;

  useEffect(() => {
    handled.current = false;
    let cancelled = false;
    let started = false;
    const scanner = new Html5Qrcode('qr-reader');
    scanner
      .start({ facingMode: 'environment' }, { fps: 10, qrbox: { width: 240, height: 240 } },
        (text) => {
          if (handled.current) return;
          handled.current = true;
          onTokenRef.current(text);
        }, () => undefined)
      .then(() => {
        started = true;
        if (cancelled) void scanner.stop().then(() => scanner.clear()).catch(() => undefined);
      })
      .catch(() => setCamError('Could not start the camera for scanning. Allow camera access, or enter the code manually.'));
    return () => {
      cancelled = true;
      if (started) void scanner.stop().then(() => scanner.clear()).catch(() => undefined);
    };
  }, []);

  function submitManual(e: FormEvent) {
    e.preventDefault();
    if (handled.current) return;
    handled.current = true;
    onToken(manual);
  }

  return (
    <Card title="Scan the QR code on the lecturer's screen">
      {camError && <div className="mb-3"><Alert kind="warning">{camError}</Alert></div>}
      <div id="qr-reader" className="mx-auto w-full max-w-sm overflow-hidden rounded-xl bg-black" />
      <p className="mt-3 text-center text-sm text-slate-500">The code changes every few seconds. Scan it live; photos will not work.</p>
      <details className="mt-4 text-sm">
        <summary className="cursor-pointer text-slate-600">Enter the code manually</summary>
        <form onSubmit={submitManual} className="mt-2 space-y-2">
          <Field label="QR text"><input className={inputCls} value={manual} onChange={(e) => setManual(e.target.value)} /></Field>
          <Button type="submit" variant="secondary">Use this code</Button>
        </form>
      </details>
    </Card>
  );
}

/** Step 2: GPS fix + liveness selfie, then upload for server-side verification. */
function VerifyStep({ sessionId, token, onDone, onFail }: {
  sessionId: number;
  token: string;
  onDone: (r: ConfirmResponse) => void;
  onFail: (m: string) => void;
}) {
  const [camOn, setCamOn] = useState(false);
  const camera = useCamera(camOn);
  const [prompt, setPrompt] = useState('Press start when you are ready.');
  const [running, setRunning] = useState(false);
  const [gps, setGps] = useState<'pending' | 'ok' | 'bad'>('pending');
  const gpsRef = useRef<Promise<GeolocationPosition> | null>(null);

  // Give the scanner a moment to release the camera before the selfie camera opens.
  useEffect(() => {
    const t = window.setTimeout(() => setCamOn(true), 600);
    return () => window.clearTimeout(t);
  }, []);

  // Start the GPS request immediately; it runs while the student does the liveness step.
  useEffect(() => {
    const p = getFix();
    gpsRef.current = p;
    p.then((pos) => setGps(pos.coords.accuracy <= MAX_GPS_ACCURACY ? 'ok' : 'bad')).catch(() => setGps('bad'));
  }, []);

  async function freshFix(): Promise<GeolocationPosition> {
    let pos = await gpsRef.current!;
    if (Date.now() - pos.timestamp > 6000 || pos.coords.accuracy > MAX_GPS_ACCURACY) {
      pos = await getFix();
    }
    if (pos.coords.accuracy > MAX_GPS_ACCURACY) {
      throw new Error(`GPS accuracy is ${pos.coords.accuracy.toFixed(0)} m. It must be within ${MAX_GPS_ACCURACY} m. Move near a window or outdoors.`);
    }
    return pos;
  }

  async function run() {
    setRunning(true);
    try {
      const challengePromise = api<Challenge>('/attendance/liveness-challenge');
      setPrompt('Look straight at the camera');
      await sleep(1500);
      const neutral = await camera.capture();

      const ch = await challengePromise;
      setPrompt(INSTRUCTION[ch.challenge]);
      await sleep(1800);
      beep();
      const moved = await camera.capture();
      setPrompt('Checking your location and face...');

      const pos = await freshFix();
      const form = new FormData();
      form.append('sessionId', String(sessionId));
      form.append('qrToken', token);
      form.append('latitude', String(pos.coords.latitude));
      form.append('longitude', String(pos.coords.longitude));
      form.append('accuracyMeters', String(pos.coords.accuracy));
      form.append('gpsTimestampMs', String(pos.timestamp));
      form.append('challenge', ch.challenge);
      form.append('challengeIssuedAtMs', String(ch.issuedAtMs));
      form.append('challengeSignature', ch.signature);
      form.append('frame', neutral, 'frame.jpg');
      form.append('challengeFrame', moved, 'challenge.jpg');
      onDone(await api<ConfirmResponse>('/attendance/confirm', { method: 'POST', form }));
    } catch (e) {
      onFail(errMsg(e));
    }
  }

  return (
    <Card title="Verify it is you">
      {camera.error && <div className="mb-3"><Alert>{camera.error}</Alert></div>}
      <div className="relative mx-auto max-w-md overflow-hidden rounded-xl bg-black">
        <video ref={camera.videoRef} playsInline muted className="aspect-[4/3] w-full -scale-x-100 object-cover" />
        <div className="pointer-events-none absolute inset-x-0 bottom-0 bg-black/60 p-3 text-center text-sm font-medium text-white" aria-live="assertive">
          {prompt}
        </div>
      </div>
      <div className="mt-3 flex flex-wrap items-center gap-3 text-sm">
        <span className="inline-flex items-center gap-1">
          <MapPin className="h-4 w-4" />
          {gps === 'pending' ? <><Loader2 className="h-3 w-3 animate-spin" /> Locating...</> : gps === 'ok'
            ? <span className="text-brand-700">Location ready</span>
            : <span className="text-amber-700">Weak or blocked GPS. Allow location access.</span>}
        </span>
        <span className="inline-flex items-center gap-1 text-slate-500"><ScanFace className="h-4 w-4" /> One quick liveness action</span>
      </div>
      <Button className="mt-4" onClick={run} loading={running} disabled={!camera.ready}>
        <CheckCircle2 className="h-4 w-4" /> Start verification
      </Button>
      <p className="mt-2 text-xs text-slate-500">
        You will be asked to look at the camera, then to do one action (close your eyes or turn your head). Your photos are not stored.
      </p>
    </Card>
  );
}
