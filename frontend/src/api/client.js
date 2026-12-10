/**
 * VoiceClone Shield REST API client.
 * Communicates strictly with Django REST Framework backend endpoints; never fabricates data.
 */

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api/v1';

function buildHeaders(extra = {}) {
  const headers = { ...extra };
  const apiKey = sessionStorage.getItem('vcs_api_key');
  if (apiKey) {
    headers['X-API-Key'] = apiKey;
  }
  return headers;
}

async function parseError(res) {
  let detail = `Request failed (${res.status})`;
  try {
    const data = await res.json();
    if (data?.detail?.message) {
      detail = data.detail.message;
    } else if (typeof data?.detail === 'string') {
      detail = data.detail;
    }
  } catch {
    if (res.status >= 500) {
      detail = `Backend API unreachable (HTTP ${res.status}). Ensure Django is running on http://127.0.0.1:8000.`;
    }
  }
  const err = new Error(detail);
  err.status = res.status;
  return err;
}

export async function fetchSystemHealth() {
  const res = await fetch(`${API_BASE}/system/health`, { headers: buildHeaders() });
  if (!res.ok) throw await parseError(res);
  return res.json();
}

export async function fetchModels() {
  const res = await fetch(`${API_BASE}/models`, { headers: buildHeaders() });
  if (!res.ok) throw await parseError(res);
  return res.json();
}

export async function fetchHistory({ limit = 50, offset = 0, assessment = '' } = {}) {
  const params = new URLSearchParams({ limit: String(limit), offset: String(offset) });
  if (assessment) params.set('assessment', assessment);
  const res = await fetch(`${API_BASE}/analysis/history?${params.toString()}`, {
    headers: buildHeaders(),
  });
  if (!res.ok) throw await parseError(res);
  return res.json();
}

export async function fetchAnalysisById(analysisId) {
  const res = await fetch(`${API_BASE}/analysis/${encodeURIComponent(analysisId)}`, {
    headers: buildHeaders(),
  });
  if (!res.ok) throw await parseError(res);
  return res.json();
}

export async function fetchReportJson(analysisId) {
  const res = await fetch(`${API_BASE}/reports/${encodeURIComponent(analysisId)}?format=json`, {
    headers: buildHeaders(),
  });
  if (!res.ok) throw await parseError(res);
  return res.json();
}

export async function downloadReportPdf(analysisId) {
  const res = await fetch(`${API_BASE}/reports/${encodeURIComponent(analysisId)}?format=pdf`, {
    headers: buildHeaders(),
  });
  if (!res.ok) throw await parseError(res);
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
  const res = await fetch(`${API_BASE}/analysis/${encodeURIComponent(analysisId)}`, {
    method: 'DELETE',
    headers: buildHeaders(),
  });
  if (!res.ok) throw await parseError(res);
  return res.json();
}

/**
 * Upload and analyze audio via XMLHttpRequest so upload progress can be reported cleanly
 * while preserving the exact multipart/form-data contract with Django.
 */
export function analyzeAudioWithProgress({
  file,
  callerContext,
  languageHint,
  transcriptOverride,
  retainAudio,
  retentionConsent,
  onUploadProgress,
}) {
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

    const apiKey = sessionStorage.getItem('vcs_api_key');
    if (apiKey) {
      xhr.setRequestHeader('X-API-Key', apiKey);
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
          const msg =
            data?.detail?.message ||
            (typeof data?.detail === 'string' ? data.detail : null) ||
            (xhr.status >= 500
              ? `Backend API unreachable (HTTP ${xhr.status}). Ensure Django is running on http://127.0.0.1:8000.`
              : `Analysis failed (${xhr.status})`);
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

export async function analyzeAudio(params) {
  return analyzeAudioWithProgress(params);
}
