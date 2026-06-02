import { useState, useCallback, useEffect } from 'react';
import {
  StyleSheet,
  Text,
  View,
  TextInput,
  Pressable,
  ScrollView,
  ActivityIndicator,
  Platform,
  Alert,
} from 'react-native';
import * as ImagePicker from 'expo-image-picker';
import AsyncStorage from '@react-native-async-storage/async-storage';
import StatusBar from 'expo-status-bar';
import { API_BASE_URL } from './apiconfig';

const TOKEN_KEY = 'token';

function getApiBase() {
  const fromEnv = process.env.EXPO_PUBLIC_API_URL?.replace(/\/$/, '');
  const fromFile = API_BASE_URL?.replace(/\/$/, '');
  return fromEnv || fromFile || 'http://localhost:4000';
}

async function apiLogin(email, password) {
  const res = await fetch(`${getApiBase()}/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || 'Login failed');
  return data;
}

async function apiRecognize(token, uri, debug = true) {
  const form = new FormData();
  form.append('image', {
    uri,
    name: 'capture.jpg',
    type: 'image/jpeg',
  });
  const suffix = debug ? '?debug=1' : '';
  const res = await fetch(`${getApiBase()}/recognize${suffix}`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: form,
  });
  const text = await res.text();
  let data;
  try {
    data = JSON.parse(text);
  } catch {
    data = { error: text };
  }
  if (!res.ok) throw new Error(data.error || 'Recognize failed');
  return data;
}

export default function App() {
  const [screen, setScreen] = useState('splash');
  const [token, setToken] = useState(null);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [results, setResults] = useState(null);
  const [err, setErr] = useState('');

  const boot = useCallback(async () => {
    const t = await AsyncStorage.getItem(TOKEN_KEY);
    setToken(t);
    setScreen(t ? 'home' : 'login');
  }, []);

  useEffect(() => {
    boot();
  }, [boot]);

  async function login() {
    setErr('');
    setBusy(true);
    try {
      const data = await apiLogin(email, password);
      await AsyncStorage.setItem(TOKEN_KEY, data.token);
      setToken(data.token);
      setScreen('home');
    } catch (e) {
      setErr(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function logout() {
    await AsyncStorage.removeItem(TOKEN_KEY);
    setToken(null);
    setResults(null);
    setScreen('login');
  }

  async function runRecognizeFromAsset(asset) {
    if (!asset?.uri) return;
    setBusy(true);
    setResults(null);
    setErr('');
    try {
      const data = await apiRecognize(token, asset.uri, true);
      setResults(data);
      setScreen('results');
    } catch (e) {
      setErr(e.message);
    } finally {
      setBusy(false);
    }
  }

  async function captureAndRecognize() {
    setErr('');
    const perm = await ImagePicker.requestCameraPermissionsAsync();
    if (!perm.granted) {
      Alert.alert('Permission required', 'Camera access is needed to capture photos.');
      return;
    }
    const pic = await ImagePicker.launchCameraAsync({
      mediaTypes: ImagePicker.MediaTypeOptions.Images,
      quality: 0.65,
      base64: false,
    });
    if (pic.canceled || !pic.assets?.[0]?.uri) return;
    await runRecognizeFromAsset(pic.assets[0]);
  }


  async function pickAndRecognize() {
    setErr('');
    const perm = await ImagePicker.requestMediaLibraryPermissionsAsync();
    if (!perm.granted) {
      Alert.alert('Permission required', 'Gallery access is needed to pick photos.');
      return;
    }
    const selected = await ImagePicker.launchImageLibraryAsync({
      mediaTypes: ImagePicker.MediaTypeOptions.Images,
      quality: 0.8,
      allowsMultipleSelection: false,
    });
    if (selected.canceled || !selected.assets?.[0]?.uri) return;
    await runRecognizeFromAsset(selected.assets[0]);
  }

  if (screen === 'splash') {
    return (
      <View style={styles.center}>
        <ActivityIndicator size="large" />
        <Text style={styles.muted}>Loading…</Text>
      </View>
    );
  }

  if (screen === 'login') {
    return (
      <ScrollView contentContainerStyle={styles.container}>
        <StatusBar style="dark" />
        <Text style={styles.title}>Teacher login</Text>
        <Text style={styles.label}>Email</Text>
        <TextInput
          style={styles.input}
          autoCapitalize="none"
          keyboardType="email-address"
          value={email}
          onChangeText={setEmail}
        />
        <Text style={styles.label}>Password</Text>
        <TextInput style={styles.input} secureTextEntry value={password} onChangeText={setPassword} />
        {!!err && <Text style={styles.error}>{err}</Text>}
        <Pressable style={styles.btn} onPress={login} disabled={busy}>
          {busy ? <ActivityIndicator color="#fff" /> : <Text style={styles.btnText}>Sign in</Text>}
        </Pressable>
        <Text style={styles.hint}>API: {getApiBase()}</Text>
      </ScrollView>
    );
  }

  if (screen === 'results') {
    return (
      <ScrollView contentContainerStyle={styles.container}>
        <StatusBar style="dark" />
        <Text style={styles.title}>Results</Text>
        {results?.totals && (
          <Text style={styles.muted}>
            Matches: {results.totals.matches ?? 0} | Unknown: {results.totals.unknown ?? 0}
          </Text>
        )}
        {!!results?.totals?.unknown && (
          <Text style={styles.warning}>Some faces were low-quality/ambiguous and marked unknown.</Text>
        )}
        <Text style={styles.mono}>{JSON.stringify(results, null, 2)}</Text>
        <Pressable style={styles.btn} onPress={() => setScreen('home')}>
          <Text style={styles.btnText}>Back</Text>
        </Pressable>
        <Pressable style={[styles.btn, styles.btnSecondary]} onPress={logout}>
          <Text style={styles.btnText}>Log out</Text>
        </Pressable>
      </ScrollView>
    );
  }

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <StatusBar style="dark" />
      <Text style={styles.title}>Capture attendance</Text>
      <Text style={styles.muted}>Signed in. Capture a class photo to recognize students.</Text>
      {!!err && <Text style={styles.error}>{err}</Text>}
      <Pressable style={styles.btn} onPress={captureAndRecognize} disabled={busy}>
        {busy ? <ActivityIndicator color="#fff" /> : <Text style={styles.btnText}>Open camera & recognize</Text>}
      </Pressable>
      <Pressable style={[styles.btn, styles.btnAlt]} onPress={pickAndRecognize} disabled={busy}>
        {busy ? <ActivityIndicator color="#fff" /> : <Text style={styles.btnText}>Pick photo & recognize</Text>}
      </Pressable>
      <Pressable style={[styles.btn, styles.btnSecondary]} onPress={logout}>
        <Text style={styles.btnText}>Log out</Text>
      </Pressable>
      <Text style={styles.hint}>Device: {Platform.OS}</Text>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  center: { flex: 1, alignItems: 'center', justifyContent: 'center' },
  container: { padding: 20, paddingTop: 56, gap: 10 },
  title: { fontSize: 22, fontWeight: '700', marginBottom: 8 },
  label: { fontWeight: '600', marginTop: 8 },
  input: {
    borderWidth: 1,
    borderColor: '#cbd5e1',
    borderRadius: 8,
    padding: 10,
    fontSize: 16,
  },
  btn: {
    backgroundColor: '#2563eb',
    padding: 14,
    borderRadius: 10,
    alignItems: 'center',
    marginTop: 12,
  },
  btnSecondary: { backgroundColor: '#64748b' },
  btnAlt: { backgroundColor: '#0f766e' },
  btnText: { color: '#fff', fontWeight: '600', fontSize: 16 },
  error: { color: '#b91c1c', marginTop: 8 },
  warning: { color: '#92400e', marginTop: 8 },
  muted: { color: '#64748b' },
  mono: { fontFamily: Platform.select({ ios: 'Menlo', android: 'monospace', default: 'monospace' }), fontSize: 12 },
  hint: { marginTop: 16, color: '#94a3b8', fontSize: 12 },
});
