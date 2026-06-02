import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, fileUrl } from '../api.js';

export default function Students() {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const res = await api.listStudents(1);
        if (!cancelled) setData(res);
      } catch (e) {
        if (!cancelled) setError(e.message);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  if (error) return <p className="error">{error}</p>;
  if (!data) return <p>Loading…</p>;

  return (
    <div>
      <div className="card">
        <h1 className="page-title">Students</h1>
        <p>
          <Link to="/students/new">Add student</Link>
        </p>
        <table>
          <thead>
            <tr>
              <th>Photo</th>
              <th>Name</th>
              <th>Roll no</th>
              <th>Embeddings #</th>
            </tr>
          </thead>
          <tbody>
            {data.items.length === 0 ? (
              <tr>
                <td colSpan={4} className="empty">
                  No students yet. Add at least one with 3–5 face photos before running attendance.
                </td>
              </tr>
            ) : (
            data.items.map((s) => {
              const first = s.images?.[0]?.storage_key;
              return (
                <tr key={s._id}>
                  <td>
                    {first ? (
                      <img className="thumb" src={fileUrl(first)} alt="" />
                    ) : (
                      '—'
                    )}
                  </td>
                  <td>{s.name}</td>
                  <td>{s.roll_no}</td>
                  <td>{s.embeddingCount ?? s.embeddings?.length ?? 0}</td>
                </tr>
              );
            })
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
