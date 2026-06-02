const axios = require('axios');

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function buildServiceUrls() {
  const primary = process.env.PYTHON_SERVICE_URL;
  if (!primary) return [];
  const clean = primary.replace(/\/$/, '');
  const urls = [clean];

  // Local fallback when backend is run outside Docker.
  if (clean.includes('face-service')) {
    urls.push('http://127.0.0.1:8000');
    urls.push('http://localhost:8000');
  }

  // Docker-network fallback when someone uses localhost inside container.
  if (clean.includes('127.0.0.1') || clean.includes('localhost')) {
    urls.push('http://face-service:8000');
  }

  return Array.from(new Set(urls));
}

function isRetryableError(error) {
  const code = error?.code;
  return ['ENOTFOUND', 'ECONNREFUSED', 'ETIMEDOUT', 'ECONNABORTED', 'EAI_AGAIN'].includes(code);
}

/**
 * Call Python face service with base64 JPEG payload.
 * @param {string} base64Jpeg — raw base64 without data URL prefix
 * @returns {Promise<Array<{ embedding: number[], face_box: object }>>}
 */
async function extractFacesAndEmbeddings(base64Jpeg, options = {}) {
  const urls = buildServiceUrls();
  if (!urls.length) {
    throw new Error('PYTHON_SERVICE_URL is not set');
  }

  const headers = { 'Content-Type': 'application/json' };
  const token = process.env.PYTHON_SERVICE_TOKEN;
  if (token) {
    headers['X-Internal-Token'] = token;
  }

  let lastErr;
  let endpoint = '/extract';
  if (options.classPhotoMode) endpoint = '/extract/class-photo';
  else if (options.liveMode) endpoint = '/extract/live';
  for (const baseUrl of urls) {
    for (let attempt = 1; attempt <= 3; attempt += 1) {
      try {
        const { data } = await axios.post(
          `${baseUrl}${endpoint}`,
          { image: base64Jpeg },
          { headers, timeout: 120000, maxBodyLength: Infinity, maxContentLength: Infinity },
        );
        if (!Array.isArray(data)) {
          throw new Error('Invalid face service response');
        }
        return data;
      } catch (err) {
        lastErr = err;
        if (!isRetryableError(err) || attempt === 3) break;
        await sleep(400 * attempt);
      }
    }
  }

  if (lastErr) throw lastErr;
  throw new Error('Failed to call face service');
}

/**
 * Trusted face crop: /embed/crop (no full-image multi-scale detection on Python side).
 * @param {string} base64Jpeg
 * @returns {Promise<Array<{ embedding: number[], face_box: object }>>}
 */
async function extractTrustedCropEmbeddings(base64Jpeg) {
  const urls = buildServiceUrls();
  if (!urls.length) {
    throw new Error('PYTHON_SERVICE_URL is not set');
  }

  const headers = { 'Content-Type': 'application/json' };
  const token = process.env.PYTHON_SERVICE_TOKEN;
  if (token) {
    headers['X-Internal-Token'] = token;
  }

  let lastErr;
  for (const baseUrl of urls) {
    for (let attempt = 1; attempt <= 3; attempt += 1) {
      try {
        const { data } = await axios.post(
          `${baseUrl}/embed/crop`,
          { image: base64Jpeg },
          { headers, timeout: 120000, maxBodyLength: Infinity, maxContentLength: Infinity },
        );
        if (!Array.isArray(data)) {
          throw new Error('Invalid face service response');
        }
        return data;
      } catch (err) {
        lastErr = err;
        if (!isRetryableError(err) || attempt === 3) break;
        await sleep(400 * attempt);
      }
    }
  }

  if (lastErr) throw lastErr;
  throw new Error('Failed to call face service /embed/crop');
}

module.exports = { extractFacesAndEmbeddings, extractTrustedCropEmbeddings };
