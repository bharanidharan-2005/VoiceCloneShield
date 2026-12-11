/**
 * VoiceClone Shield REST API client.
 * Communicates strictly with Django REST Framework backend endpoints; never fabricates data.
 * Access tokens remain in memory only; refresh tokens use HttpOnly cookies via credentials: 'include'.
 */

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api/v1';

let inMemoryAccessToken = null;
let refreshPromise = null;
let sessionCallbacks = {
  onRefreshed: null,
  onExpired: null,
};

export function setAccessToken(token) {
  inMemoryAccessToken = token || null;
}

export function getAccessToken() {
  return inMemoryAccessToken;
}

export function registerSessionCallbacks({ onRefreshed, onExpired } = {}) {
  sessionCallbacks = {
    onRefreshed: onRefreshed || null,
    onExpired: onExpired || null,
  };
}

function buildHeaders(extra = {}, includeAuth = true) {
  const headers = { ...extra };
  const apiKey = typeof sessionStorage !== 'undefined' ? sessionStorage.getItem('vcs_api_key') : null;
  if (apiKey) {
    headers['X-API-Key'] = apiKey;
  }
  if (includeAuth && inMemoryAccessToken && !headers.Authorization) {
    headers.Authorization = `Bearer ${inMemoryAccessToken}`;
  }
  return headers;
}

function formatErrorPayload(data, statusCode) {
  if (!data || typeof data !== 'object') {
    return statusCode >= 500
      ? `Backend API unreachable (HTTP ${statusCode}). Ensure Django is running on http://127.0.0.1:8000.`
      : `Request failed (${statusCode})`;
  }
  if (data?.detail?.message) return data.detail.message;
  if (typeof data?.detail === 'string') return data.detail;

  const messages = [];
  for (const [key, val] of Object.entries(data)) {
    const label = key === 'non_field_errors' ? '' : `${key.replace(/_/g, ' ')}: `;
    if (Array.isArray(val) && val.length > 0) {
      messages.push(`${label}${val.join(' ')}`);
    } else if (typeof val === 'string') {
      messages.push(`${label}${val}`);
    }
  }
  if (messages.length > 0) return messages.join(' ');
  return `Request failed (${statusCode})`;
}

async function parseError(res) {
  let detail = `Request failed (${res.status})`;
  let fields = null;
  try {
    const data = await res.json();
    fields = data;
    detail = formatErrorPayload(data, res.status);
  } catch {
    if (res.status >= 500) {
      detail = `Backend API unreachable (HTTP ${res.status}). Ensure Django is running on http://127.0.0.1:8000.`;
    }
  }
  const err = new Error(detail);
  err.status = res.status;
  err.fields = fields;
  return err;
}

export async function refreshAccessToken() {
  if (refreshPromise) return refreshPromise;
  refreshPromise = (async () => {
    try {
      const res = await fetch(`${API_BASE}/auth/refresh`, {
        method: 'POST',
        credentials: 'include',
        headers: buildHeaders({ 'Content-Type': 'application/json' }, false),
        body: JSON.stringify({}),
      });
      if (!res.ok) {
        inMemoryAccessToken = null;
        if (sessionCallbacks.onExpired) sessionCallbacks.onExpired();
        return null;
      }
      const data = await res.json();
      inMemoryAccessToken = data?.access || null;
      if (inMemoryAccessToken && sessionCallbacks.onRefreshed) {
        sessionCallbacks.onRefreshed(data);
      }
      return data;
    } catch {
      return null;
    } finally {
      refreshPromise = null;
    }
  })();
  return refreshPromise;
}

async function apiFetch(path, options = {}, { authRequired = true, retryOn401 = true } = {}) {
  const res = await fetch(`${API_BASE}${path}`, {
    credentials: 'include',
    ...options,
    headers: buildHeaders(options.headers || {}, authRequired),
  });

  if (res.status === 401 && authRequired && retryOn401) {
    const refreshed = await refreshAccessToken();
    if (refreshed?.access) {
      const retryRes = await fetch(`${API_BASE}${path}`, {
        credentials: 'include',
        ...options,
        headers: buildHeaders(options.headers || {}, true),
      });
      if (!retryRes.ok) throw await parseError(retryRes);
      return retryRes;
    }
  }

  if (!res.ok) throw await parseError(res);
  return res;
}

/* ---------------- Authentication & Profile ---------------- */

export async function registerUser({ username, email, password, first_name = '', last_name = '' }) {
  const res = await apiFetch(
    '/auth/register',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, email, password, first_name, last_name }),
    },
    { authRequired: false, retryOn401: false },
  );
  const data = await res.json();
  inMemoryAccessToken = data?.access || null;
  return data;
}

export async function loginUser({ identifier, password }) {
  const res = await apiFetch(
    '/auth/login',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ identifier, password }),
    },
    { authRequired: false, retryOn401: false },
  );
  const data = await res.json();
  inMemoryAccessToken = data?.access || null;
  return data;
}

export async function logoutUser() {
  try {
    await fetch(`${API_BASE}/auth/logout`, {
      method: 'POST',
      credentials: 'include',
      headers: buildHeaders({ 'Content-Type': 'application/json' }, false),
      body: JSON.stringify({}),
    });
  } finally {
    inMemoryAccessToken = null;
  }
}

export async function fetchProfile() {
  const res = await apiFetch('/auth/profile');
  return res.json();
}

export async function updateProfile(payload) {
  const res = await apiFetch('/auth/profile', {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return res.json();
}

/* ---------------- System & Models ---------------- */

export async function fetchSystemHealth() {
  const res = await apiFetch('/system/health', {}, { authRequired: true, retryOn401: false });
  return res.json();
}

export async function fetchModels() {
  const res = await apiFetch('/models', {}, { authRequired: true, retryOn401: false });
  return res.json();
}

/* ---------------- Analysis History & Reports ---------------- */

export async function fetchHistory({
  limit = 50,
  offset = 0,
  assessment = '',
  search = '',
  sort = '-created_at',
} = {}) {
  const params = new URLSearchParams({ limit: String(limit), offset: String(offset) });
  if (assessment) params.set('assessment', assessment);
  if (search) params.set('search', search);
  if (sort) params.set('sort', sort);
  const res = await apiFetch(`/analysis/history?${params.toString()}`);
  return res.json();
}

export async function fetchAnalysisById(analysisId) {
  const res = await apiFetch(`/analysis/${encodeURIComponent(analysisId)}`);
  return res.json();
}

export async function fetchReportJson(analysisId) {
  const res = await apiFetch(`/reports/${encodeURIComponent(analysisId)}?format=json`);
  return res.json();
}

export async function downloadReportPdf(analysisId) {
  const res = await apiFetch(`/reports/${encodeURIComponent(analysisId)}?format=pdf`);
  const blob = await res.blob();
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = `voiceclone-shield-report-${analysisId.slice(0, 8)}.pdf`;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

export async function deleteAnalysis(analysisId) {
  const res = await apiFetch(`/analysis/${encodeURIComponent(analysisId)}`, {
    method: 'DELETE',
  });
  return res.json();
}

function sendAnalyzeXhr(params) {
  const {
    file,
    callerContext,
    languageHint,
    transcriptOverride,
    retainAudio,
    retentionConsent,
    onUploadProgress,
  } = params;

  return new Promise((resolve, reject) => {
    const formData = new FormData();
    formData.append('file', file);
    if (callerContext) {
      formData.append('caller_context_json', JSON.stringify(callerContext));
    }
    if (languageHint) {
      formData.append('language_hint', languageHint);
    }
    if (transcriptOverride && transcriptOverride.trim()) {
      formData.append('transcript_override', transcriptOverride.trim());
    }
    formData.append('retain_audio', String(Boolean(retainAudio)));
    formData.append('retention_consent', String(Boolean(retentionConsent)));

    const xhr = new XMLHttpRequest();
    xhr.open('POST', `${API_BASE}/audio/analyze`, true);
    xhr.withCredentials = true;

    const apiKey = typeof sessionStorage !== 'undefined' ? sessionStorage.getItem('vcs_api_key') : null;
    if (apiKey) {
      xhr.setRequestHeader('X-API-Key', apiKey);
    }
    if (inMemoryAccessToken) {
      xhr.setRequestHeader('Authorization', `Bearer ${inMemoryAccessToken}`);
    }

    xhr.upload.onprogress = (evt) => {
      if (evt.lengthComputable && onUploadProgress) {
        const pct = Math.min(100, Math.round((evt.loaded / evt.total) * 100));
        onUploadProgress(pct);
      }
    };

    xhr.onload = () => {
      try {
        const data = xhr.responseText ? JSON.parse(xhr.responseText) : null;
        if (xhr.status >= 200 && xhr.status < 300) {
          resolve(data);
        } else {
          const msg = formatErrorPayload(data, xhr.status);
          const err = new Error(msg);
          err.status = xhr.status;
          reject(err);
        }
      } catch {
        reject(new Error(`Unexpected response (${xhr.status})`));
      }
    };

    xhr.onerror = () => {
      reject(new Error('Network error communicating with Django backend on http://127.0.0.1:8000.'));
    };

    xhr.send(formData);
  });
}

/**
 * Upload and analyze audio via XMLHttpRequest with automatic 401 JWT refresh retry.
 */
export async function analyzeAudioWithProgress(params) {
  try {
    return await sendAnalyzeXhr(params);
  } catch (err) {
    if (err?.status === 401) {
      const refreshed = await refreshAccessToken();
      if (refreshed?.access) {
        return sendAnalyzeXhr(params);
      }
    }
    throw err;
  }
}

export async function analyzeAudio(params) {
  return analyzeAudioWithProgress(params);
}

/* ---------------- Trusted Contacts ---------------- */

export async function fetchContacts() {
  const res = await apiFetch('/contacts');
  return res.json();
}

export async function createContact(payload) {
  const res = await apiFetch('/contacts', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return res.json();
}

export async function updateContact(contactId, payload) {
  const res = await apiFetch(`/contacts/${encodeURIComponent(contactId)}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return res.json();
}

export async function deleteContact(contactId) {
  const res = await apiFetch(`/contacts/${encodeURIComponent(contactId)}`, {
    method: 'DELETE',
  });
  return res.json();
}

/* ---------------- Family Safe-Word & Guardian Alerts ---------------- */

export async function fetchSafeWordStatus() {
  const res = await apiFetch('/safety/safe-word');
  return res.json();
}

export async function saveSafeWord(payload) {
  const res = await apiFetch('/safety/safe-word', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return res.json();
}

export async function deleteSafeWord() {
  const res = await apiFetch('/safety/safe-word', {
    method: 'DELETE',
  });
  return res.json();
}

export async function verifySafeWord(answer) {
  const res = await apiFetch('/safety/safe-word/verify', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ answer }),
  });
  return res.json();
}

export async function fetchGuardianSettings() {
  const res = await apiFetch('/safety/guardian');
  return res.json();
}

export async function updateGuardianSettings(payload) {
  const res = await apiFetch('/safety/guardian', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return res.json();
}

/* ---------------- Trusted Business Whitelist ---------------- */

export async function fetchWhitelist({
  search = '',
  category = '',
  is_active = '',
  limit = 100,
  offset = 0,
} = {}) {
  const params = new URLSearchParams({ limit: String(limit), offset: String(offset) });
  if (search) params.set('search', search);
  if (category) params.set('category', category);
  if (is_active !== '' && is_active !== null && is_active !== undefined) {
    params.set('is_active', String(is_active));
  }
  const res = await apiFetch(`/whitelist?${params.toString()}`);
  return res.json();
}

export async function createWhitelistEntry(payload) {
  const res = await apiFetch('/whitelist', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return res.json();
}

export async function updateWhitelistEntry(entryId, payload) {
  const res = await apiFetch(`/whitelist/${encodeURIComponent(entryId)}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return res.json();
}

export async function deleteWhitelistEntry(entryId) {
  const res = await apiFetch(`/whitelist/${encodeURIComponent(entryId)}`, {
    method: 'DELETE',
  });
  return res.json();
}
