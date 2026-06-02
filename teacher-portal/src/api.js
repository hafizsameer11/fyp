const base = import.meta.env.VITE_API_URL?.replace(/\/$/, '') || 'http://localhost:4000';

export function getToken() {
  return localStorage.getItem('token');
}

export function setToken(t) {
  if (t) localStorage.setItem('token', t);
  else localStorage.removeItem('token');
}

async function request(path, { method = 'GET', body, headers = {} } = {}) {
  const token = getToken();
  const h = { ...headers };
  if (token) h.Authorization = `Bearer ${token}`;
  let reqBody = body;
  if (body instanceof FormData) {
    reqBody = body;
  } else if (body != null && typeof body === 'object') {
    h['Content-Type'] = 'application/json';
    reqBody = JSON.stringify(body);
  }
  const res = await fetch(`${base}${path}`, { method, headers: h, body: reqBody });
  const text = await res.text();
  let data;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  if (!res.ok) {
    const msg = data?.error || res.statusText || 'Request failed';
    const err = new Error(msg);
    err.details = data?.details;
    throw err;
  }
  return data;
}

export const api = {
  login: (email, password) => request('/auth/login', { method: 'POST', body: { email, password } }),
  register: (email, password, name) =>
    request('/auth/register', { method: 'POST', body: { email, password, name } }),
  listStudents: (page = 1) => request(`/students?page=${page}`),
  getStudent: (id) => request(`/students/${id}`),
  createStudent: (formData) => request('/students', { method: 'POST', body: formData }),
  listSessions: () => request('/sessions'),
  getSession: (id) => request(`/sessions/${id}`),
  createSession: () => request('/sessions', { method: 'POST' }),
  captureSession: (sessionId, formData) =>
    request(`/sessions/${sessionId}/capture`, { method: 'POST', body: formData }),
  recognize: (formData, debug = false) =>
    request(`/recognize${debug ? '?debug=1' : ''}`, { method: 'POST', body: formData }),
};

export function fileUrl(storageKey) {
  if (!storageKey) return '';
  return `${base}/files/${storageKey}`;
}
