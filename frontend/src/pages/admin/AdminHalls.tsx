import { Navigation, Pencil, Trash2 } from 'lucide-react';
import { FormEvent, useState } from 'react';
import HallMap from '../../components/HallMap';
import { Alert, Button, Card, Empty, Field, PageTitle, Spinner, inputCls } from '../../components/ui';
import { api, errMsg } from '../../lib/api';
import { getFix, useLoad } from '../../lib/hooks';
import type { Hall } from '../../lib/types';

interface Form {
  id: number | null;
  hallName: string;
  buildingName: string;
  lat: string;
  lng: string;
  radius: string;
}

const EMPTY: Form = { id: null, hallName: '', buildingName: '', lat: '', lng: '', radius: '40' };

export default function AdminHalls() {
  const { data: halls, error, loading, reload } = useLoad(() => api<Hall[]>('/admin/halls'), []);
  const [form, setForm] = useState<Form>(EMPTY);
  const [msg, setMsg] = useState<{ kind: 'error' | 'success'; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const lat = parseFloat(form.lat);
  const lng = parseFloat(form.lng);
  const radius = parseFloat(form.radius);
  const validPoint = Number.isFinite(lat) && Number.isFinite(lng);
  const selected = validPoint ? { lat, lng, radius: Number.isFinite(radius) ? radius : 0 } : null;
  const others = (halls ?? []).filter((h) => h.id !== form.id)
    .map((h) => ({ lat: h.centerLat, lng: h.centerLng, radius: h.radiusMeters }));

  function pick(la: number, ln: number) {
    setForm((f) => ({ ...f, lat: la.toFixed(6), lng: ln.toFixed(6) }));
  }

  async function useMyLocation() {
    try {
      const p = await getFix();
      pick(p.coords.latitude, p.coords.longitude);
    } catch (e) {
      setMsg({ kind: 'error', text: errMsg(e) });
    }
  }

  async function submit(e: FormEvent) {
    e.preventDefault();
    setMsg(null);
    if (!validPoint) return setMsg({ kind: 'error', text: 'Click the map or enter coordinates first.' });
    setBusy(true);
    try {
      const body = {
        hallName: form.hallName.trim(),
        buildingName: form.buildingName.trim(),
        centerLat: lat,
        centerLng: lng,
        radiusMeters: radius,
      };
      if (form.id) await api(`/admin/halls/${form.id}`, { method: 'PUT', json: body });
      else await api('/admin/halls', { method: 'POST', json: body });
      setMsg({ kind: 'success', text: form.id ? 'Hall updated.' : 'Hall created.' });
      setForm(EMPTY);
      reload();
    } catch (err) {
      setMsg({ kind: 'error', text: errMsg(err) });
    } finally {
      setBusy(false);
    }
  }

  async function remove(h: Hall) {
    if (!window.confirm(`Delete ${h.hallName}, ${h.buildingName}?`)) return;
    try {
      await api(`/admin/halls/${h.id}`, { method: 'DELETE' });
      if (form.id === h.id) setForm(EMPTY);
      reload();
    } catch (err) {
      setMsg({ kind: 'error', text: errMsg(err) });
    }
  }

  return (
    <>
      <PageTitle title="Lecture halls" subtitle="Click the map to place the centre of the hall, then set the allowed radius." />
      {msg && <div className="mb-4"><Alert kind={msg.kind}>{msg.text}</Alert></div>}
      <div className="grid gap-6 lg:grid-cols-2">
        <Card title={form.id ? 'Edit hall' : 'New hall'}>
          <form onSubmit={submit} className="space-y-3">
            <div className="grid grid-cols-2 gap-3">
              <Field label="Hall name">
                <input className={inputCls} required maxLength={100} value={form.hallName}
                  onChange={(e) => setForm({ ...form, hallName: e.target.value })} />
              </Field>
              <Field label="Building">
                <input className={inputCls} required maxLength={100} value={form.buildingName}
                  onChange={(e) => setForm({ ...form, buildingName: e.target.value })} />
              </Field>
              <Field label="Latitude">
                <input className={inputCls} required inputMode="decimal" value={form.lat}
                  onChange={(e) => setForm({ ...form, lat: e.target.value })} />
              </Field>
              <Field label="Longitude">
                <input className={inputCls} required inputMode="decimal" value={form.lng}
                  onChange={(e) => setForm({ ...form, lng: e.target.value })} />
              </Field>
              <Field label="Radius (metres)" hint="Typically 30 to 45 m. Allowed: 10 to 200 m.">
                <input className={inputCls} required type="number" min={10} max={200} step={1} value={form.radius}
                  onChange={(e) => setForm({ ...form, radius: e.target.value })} />
              </Field>
            </div>
            <HallMap selected={selected} others={others} onPick={pick} />
            <div className="flex flex-wrap gap-2">
              <Button type="submit" loading={busy}>{form.id ? 'Save changes' : 'Create hall'}</Button>
              <Button type="button" variant="secondary" onClick={useMyLocation}>
                <Navigation className="h-4 w-4" /> Use my location
              </Button>
              {form.id && <Button type="button" variant="ghost" onClick={() => setForm(EMPTY)}>Cancel edit</Button>}
            </div>
          </form>
        </Card>

        <Card title="Registered halls">
          {error && <Alert>{error}</Alert>}
          {loading && !halls ? <Spinner /> : !halls?.length ? <Empty>No halls yet.</Empty> : (
            <ul className="divide-y divide-slate-100">
              {halls.map((h) => (
                <li key={h.id} className="flex items-center justify-between gap-3 py-3">
                  <div>
                    <p className="font-medium">{h.hallName}, {h.buildingName}</p>
                    <p className="text-xs text-slate-500">
                      {h.centerLat.toFixed(6)}, {h.centerLng.toFixed(6)} · radius {h.radiusMeters} m
                    </p>
                  </div>
                  <div className="flex gap-1">
                    <Button variant="ghost" aria-label="Edit hall" onClick={() => setForm({
                      id: h.id, hallName: h.hallName, buildingName: h.buildingName,
                      lat: String(h.centerLat), lng: String(h.centerLng), radius: String(h.radiusMeters),
                    })}><Pencil className="h-4 w-4" /></Button>
                    <Button variant="ghost" aria-label="Delete hall" onClick={() => remove(h)}>
                      <Trash2 className="h-4 w-4 text-red-600" />
                    </Button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </>
  );
}
