import 'leaflet/dist/leaflet.css';
import { useEffect } from 'react';
import { Circle, CircleMarker, MapContainer, TileLayer, useMap, useMapEvents } from 'react-leaflet';

export interface MapCircle {
  lat: number;
  lng: number;
  radius: number;
}

function ClickPicker({ onPick }: { onPick: (lat: number, lng: number) => void }) {
  useMapEvents({ click: (e) => onPick(e.latlng.lat, e.latlng.lng) });
  return null;
}

function Recenter({ lat, lng }: { lat: number; lng: number }) {
  const map = useMap();
  useEffect(() => {
    map.setView([lat, lng], Math.max(map.getZoom(), 17));
  }, [lat, lng, map]);
  return null;
}

/** Click the map to place the hall centre; the circle previews the geofence radius. */
export default function HallMap({ selected, others, onPick }: {
  selected: MapCircle | null;
  others: MapCircle[];
  onPick: (lat: number, lng: number) => void;
}) {
  const start: [number, number] = selected
    ? [selected.lat, selected.lng]
    : others.length
      ? [others[0].lat, others[0].lng]
      : [20, 0];
  const zoom = selected || others.length ? 17 : 2;
  return (
    <MapContainer center={start} zoom={zoom} className="h-80 w-full rounded-lg" scrollWheelZoom>
      <TileLayer
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        maxZoom={19}
      />
      <ClickPicker onPick={onPick} />
      {others.map((o, i) => (
        <Circle key={i} center={[o.lat, o.lng]} radius={o.radius}
          pathOptions={{ color: '#94a3b8', weight: 1, fillOpacity: 0.08 }} />
      ))}
      {selected && (
        <>
          <Recenter lat={selected.lat} lng={selected.lng} />
          <Circle center={[selected.lat, selected.lng]} radius={selected.radius}
            pathOptions={{ color: '#1c3a73', fillColor: '#3f63a3', fillOpacity: 0.2 }} />
          <CircleMarker center={[selected.lat, selected.lng]} radius={5}
            pathOptions={{ color: '#0f1f45', fillColor: '#1c3a73', fillOpacity: 1 }} />
        </>
      )}
    </MapContainer>
  );
}
