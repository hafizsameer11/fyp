import { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { api, fileUrl } from '../api.js';

export default function SessionDetail() {
  const { id } = useParams();
  const [session, setSession] = useState(null);
  const [error, setError] = useState('');
  const [file, setFile] = useState(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const s = await api.getSession(id);
        if (!cancelled) setSession(s);
      } catch (e) {
        if (!cancelled) setError(e.message);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [id]);

  async function capture() {
    if (!file) {
      setError('Choose an image first.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      const fd = new FormData();
      fd.append('image', file);
      const updated = await api.captureSession(id, fd);
      setSession(updated);
      setFile(null);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  if (error && !session) return <p className="error">{error}</p>;
  if (!session) return <p>Loading…</p>;

  return (
    <div>
      <p>
        <Link to="/sessions">← Sessions</Link>
      </p>
      <div className="card">
        <h1 className="page-title">Session #{session.id ?? id}</h1>
        <p>
          Status: <span className="badge">{session.status}</span>
        </p>
        {session.captured_image_key && (
          <p>
            <img
              src={fileUrl(session.captured_image_key)}
              alt="Capture"
              style={{ maxWidth: '100%', borderRadius: 8 }}
            />
          </p>
        )}
        <h2>Upload capture</h2>
        <input type="file" accept="image/*" onChange={(e) => setFile(e.target.files?.[0] || null)} />
        {error && <p className="error">{error}</p>}
        <p>
          <button type="button" onClick={capture} disabled={busy}>
            {busy ? 'Processing…' : 'Run recognition'}
          </button>
        </p>
      </div>
      <div className="card">
        <h2>Present ({(session.detected_students || []).length})</h2>
        <table>
          <thead>
            <tr>
              <th>Roll no</th>
              <th>Name</th>
              <th>Confidence</th>
            </tr>
          </thead>
          <tbody>
            {(session.detected_students || []).length === 0 ? (
              <tr>
                <td colSpan={3} className="empty">
                  No attendance yet. Upload a class photo or run live attendance on Android.
                </td>
              </tr>
            ) : (
              (session.detected_students || []).map((d, i) => (
                <tr key={`${d.roll_no}-${i}`}>
                  <td>{d.roll_no}</td>
                  <td>{d.name || '—'}</td>
                  <td>{d.confidence?.toFixed?.(4) ?? d.confidence}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
        {(session.absent_students || []).length > 0 && (
          <>
            <h2 style={{ marginTop: '1.25rem' }}>Absent ({session.absent_students.length})</h2>
            <p className="empty" style={{ paddingTop: 0 }}>
              {(session.absent_students || []).map((a) => `${a.roll_no} (${a.name || '—'})`).join(', ')}
            </p>
          </>
        )}
      </div>
    </div>
  );
}
