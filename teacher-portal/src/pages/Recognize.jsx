import { useState } from 'react';
import { api } from '../api.js';

export default function Recognize() {
  const [file, setFile] = useState(null);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function run() {
    if (!file) {
      setError('Choose an image.');
      return;
    }
    setBusy(true);
    setError('');
    setResult(null);
    try {
      const fd = new FormData();
      fd.append('image', file);
      const data = await api.recognize(fd, true);
      setResult(data);
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  const unknownCount = result?.totals?.unknown ?? 0;

  return (
    <div className="card">
      <h1>Quick recognize</h1>
      <p>Upload a class photo to see matched students and uncertain/unknown faces.</p>
      <input type="file" accept="image/*" onChange={(e) => setFile(e.target.files?.[0] || null)} />
      {error && <p className="error">{error}</p>}
      <p>
        <button type="button" onClick={run} disabled={busy}>
          {busy ? 'Working…' : 'Recognize'}
        </button>
      </p>
      {result && (
        <>
          <p>
            Matches: <strong>{result.totals?.matches ?? 0}</strong> | Unknown/uncertain faces:{' '}
            <strong>{unknownCount}</strong>
          </p>
          {unknownCount > 0 && (
            <p style={{ color: '#92400e' }}>
              Warning: some faces were too low-quality or too ambiguous to match safely.
            </p>
          )}
          <pre style={{ background: '#0f172a', color: '#e2e8f0', padding: '1rem', borderRadius: 8 }}>
            {JSON.stringify(result, null, 2)}
          </pre>
        </>
      )}
    </div>
  );
}
