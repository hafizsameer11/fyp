import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api.js';

export default function Sessions() {
  const [items, setItems] = useState([]);
  const [error, setError] = useState('');
  const [creating, setCreating] = useState(false);

  async function refresh() {
    const res = await api.listSessions();
    setItems(res.items || []);
  }

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const res = await api.listSessions();
        if (!cancelled) setItems(res.items || []);
      } catch (e) {
        if (!cancelled) setError(e.message);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  async function create() {
    setCreating(true);
    setError('');
    try {
      await api.createSession();
      await refresh();
    } catch (e) {
      setError(e.message);
    } finally {
      setCreating(false);
    }
  }

  if (error) return <p className="error">{error}</p>;

  return (
    <div className="card">
      <h1 className="page-title">Attendance sessions</h1>
      <p>
        <button type="button" onClick={create} disabled={creating}>
          {creating ? 'Creating…' : 'New session'}
        </button>
      </p>
      <table>
        <thead>
          <tr>
            <th>ID</th>
            <th>Status</th>
            <th>Detected</th>
            <th />
          </tr>
        </thead>
        <tbody>
          {items.length === 0 ? (
            <tr>
              <td colSpan={4} className="empty">
                No sessions yet. Create one, enroll students, then capture or use the Android live app.
              </td>
            </tr>
          ) : (
            items.map((s) => (
              <tr key={s._id}>
                <td style={{ fontFamily: 'monospace', fontSize: '0.85rem' }}>{s._id}</td>
                <td>
                  <span className="badge">{s.status}</span>
                </td>
                <td>{s.detected_count ?? s.detected_students?.length ?? 0}</td>
                <td>
                  <Link to={`/sessions/${s._id}`}>Open</Link>
                </td>
              </tr>
            ))
          )}
        </tbody>
      </table>
    </div>
  );
}
