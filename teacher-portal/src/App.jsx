import { Routes, Route, Navigate, Link, useNavigate } from 'react-router-dom';
import Login from './pages/Login.jsx';
import Register from './pages/Register.jsx';
import Students from './pages/Students.jsx';
import StudentForm from './pages/StudentForm.jsx';
import Sessions from './pages/Sessions.jsx';
import SessionDetail from './pages/SessionDetail.jsx';
import Recognize from './pages/Recognize.jsx';
import { getToken } from './api.js';

function Protected({ children }) {
  if (!getToken()) return <Navigate to="/login" replace />;
  return children;
}

export default function App() {
  const navigate = useNavigate();

  function logout() {
    localStorage.removeItem('token');
    navigate('/login');
  }

  return (
    <div className="layout">
      <header className="nav">
        <strong>Attendance — Teacher</strong>
        {getToken() && (
          <>
            <Link to="/students">Students</Link>
            <Link to="/students/new">Add student</Link>
            <Link to="/sessions">Sessions</Link>
            <Link to="/recognize">Recognize</Link>
            <button type="button" className="secondary" onClick={logout}>
              Log out
            </button>
          </>
        )}
      </header>
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />
        <Route
          path="/students"
          element={
            <Protected>
              <Students />
            </Protected>
          }
        />
        <Route
          path="/students/new"
          element={
            <Protected>
              <StudentForm />
            </Protected>
          }
        />
        <Route
          path="/sessions"
          element={
            <Protected>
              <Sessions />
            </Protected>
          }
        />
        <Route
          path="/sessions/:id"
          element={
            <Protected>
              <SessionDetail />
            </Protected>
          }
        />
        <Route
          path="/recognize"
          element={
            <Protected>
              <Recognize />
            </Protected>
          }
        />
        <Route path="/" element={<Navigate to="/students" replace />} />
      </Routes>
    </div>
  );
}
