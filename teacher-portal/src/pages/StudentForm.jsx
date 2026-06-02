import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api.js';

export default function StudentForm() {
  const nav = useNavigate();
  const [name, setName] = useState('');
  const [rollNo, setRollNo] = useState('');
  const [files, setFiles] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [feedback, setFeedback] = useState(null);

  function onFiles(e) {
    setFiles(Array.from(e.target.files || []).slice(0, 5));
  }

  async function onSubmit(e) {
    e.preventDefault();
    setError('');
    setFeedback(null);
    if (files.length < 1 || files.length > 5) {
      setError('Upload between 1 and 5 images.');
      return;
    }
    setLoading(true);
    try {
      const fd = new FormData();
      fd.append('name', name);
      fd.append('roll_no', rollNo);
      files.forEach((f) => fd.append('images', f));
      await api.createStudent(fd);
      nav('/students');
    } catch (err) {
      setError(err.message);
      if (err.details) setFeedback(err.details);
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="card">
      <h1>Add student</h1>
      <p style={{ marginTop: 0 }}>
        Upload 3-5 photos with angle diversity: front, left, and right. Avoid blur and strong backlight.
      </p>
      <form onSubmit={onSubmit}>
        <label htmlFor="name">Name</label>
        <input id="name" value={name} onChange={(e) => setName(e.target.value)} required />
        <label htmlFor="roll" style={{ marginTop: '0.75rem' }}>
          Roll no
        </label>
        <input id="roll" value={rollNo} onChange={(e) => setRollNo(e.target.value)} required />
        <label htmlFor="imgs" style={{ marginTop: '0.75rem' }}>
          Images (1-5)
        </label>
        <input id="imgs" type="file" accept="image/*" multiple onChange={onFiles} required />
        {error && <p className="error">{error}</p>}
        {feedback && (
          <div style={{ fontSize: '0.9rem', background: '#fff7ed', padding: '0.75rem', borderRadius: 8 }}>
            <p style={{ margin: 0 }}>
              Accepted: {feedback.accepted_images ?? 0} | Missing angles:{' '}
              {(feedback.missing_angles || []).join(', ') || 'none'}
            </p>
            {(feedback.quality_feedback || []).map((f) => (
              <p key={`${f.image_index}-${f.storage_key}`} style={{ margin: '0.25rem 0' }}>
                Image {f.image_index + 1}: {f.accepted ? 'accepted' : `rejected (${(f.reasons || []).join(', ')})`}
              </p>
            ))}
          </div>
        )}
        <div style={{ marginTop: '1rem' }}>
          <button type="submit" disabled={loading}>
            {loading ? 'Saving...' : 'Save'}
          </button>
        </div>
      </form>
    </div>
  );
}
