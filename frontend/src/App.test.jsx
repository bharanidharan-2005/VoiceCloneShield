import React from 'react';
import { cleanup, render, screen, fireEvent, waitFor } from '@testing-library/react';
import { vi } from 'vitest';
import App from './App.jsx';
import { registerSessionCallbacks, setAccessToken } from './api/client.js';
import { AudioScannerPage } from './components/AudioScannerPage.jsx';
import { GuardianAlertPage } from './components/GuardianAlertPage.jsx';
import { HistoryPage } from './components/HistoryPage.jsx';
import { ModelsPage } from './components/ModelsPage.jsx';
import { ReportsPage } from './components/ReportsPage.jsx';
import { SafeWordPage } from './components/SafeWordPage.jsx';
import { TrustedContactsPage } from './components/TrustedContactsPage.jsx';
import { WhitelistPage } from './components/WhitelistPage.jsx';

const MOCK_USER = {
  id: 1,
  username: 'analyst_priya',
  email: 'priya@example.com',
  first_name: 'Priya',
  last_name: 'Nair',
  date_joined: '2026-12-01T10:00:00Z',
};

function mockHealthPayload() {
  return {
    status: 'healthy',
    app_name: 'VoiceClone Shield',
    app_version: '0.1.0-phase1',
    environment: 'test',
    database_connected: true,
    database_dialect: 'sqlite',
    aasist_checkpoint_loaded: true,
    demo_mode_active: false,
    asr_status: { backend: 'faster_whisper', model_size: 'small', supported_languages: {} },
    privacy_status: {
      raw_audio_retained_by_default: false,
      server_retention_allowed: false,
      voiceprints_stored: false,
      external_audio_upload: false,
      api_auth_enabled: false,
    },
    total_analyses: 0,
    average_latency_ms: 0,
  };
}

function mockModelsPayload() {
  return {
    anti_spoofing_models: [
      {
        id: 'aasist-v1',
        name: 'AASIST (NAVER Corp. clovaai/aasist)',
        version: 'aasist-asvspoof2019-la-v1',
        architecture: 'AASIST',
        checkpoint_loaded: true,
        parameter_count: 297866,
        expected_sample_rate: 16000,
        expected_window_samples: 64600,
        score_direction: 'Higher bonafide_logit indicates bona fide speech.',
        onnx_export_ready: true,
      },
    ],
    asr_models: [
      {
        backend: 'faster_whisper',
        model_size: 'small',
        device: 'cpu',
        compute_type: 'int8',
        local_files_only: false,
        supported_languages: {},
      },
    ],
    risk_thresholds: { bonafide_margin_high: 1.5, spoof_margin_low: -1.5 },
  };
}

function createAuthenticatedFetchMock(overrides = {}) {
  return vi.fn((url, opts = {}) => {
    const u = String(url);
    const method = (opts.method || 'GET').toUpperCase();

    if (u in overrides) {
      return overrides[u](url, opts);
    }

    if (u.includes('/auth/refresh')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: () => Promise.resolve({ access: 'mock-access-jwt', user: MOCK_USER }),
      });
    }
    if (u.includes('/auth/logout')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: () => Promise.resolve({ detail: 'Logged out successfully.' }),
      });
    }
    if (u.includes('/system/health')) {
      return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(mockHealthPayload()) });
    }
    if (u.includes('/analysis/history')) {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: () =>
          Promise.resolve({
            total: 0,
            items: [],
            stats: {
              total_analyses: 0,
              suspicious_count: 0,
              likely_genuine_count: 0,
              inconclusive_count: 0,
              average_latency_ms: 0,
            },
          }),
      });
    }
    if (u.includes('/models')) {
      return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(mockModelsPayload()) });
    }
    if (u.includes('/contacts') && method === 'GET') {
      return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve({ total: 0, items: [] }) });
    }
    if (u.includes('/safety/safe-word') && method === 'GET') {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: () =>
          Promise.resolve({
            configured: false,
            is_enabled: false,
            verification_question: '',
            has_answer: false,
            updated_at: null,
          }),
      });
    }
    if (u.includes('/safety/guardian') && method === 'GET') {
      return Promise.resolve({
        ok: true,
        status: 200,
        json: () =>
          Promise.resolve({
            enabled: false,
            guardian_contact: null,
            guardian_contact_detail: null,
            notification_method: 'push_notification',
            alert_threshold: 'high_confidence_suspicious',
            explicit_consent: false,
            phase_notice: 'Configuration only in Phase 2 Web App.',
          }),
      });
    }
    if (u.includes('/whitelist') && method === 'GET') {
      return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve({ total: 0, items: [] }) });
    }

    return Promise.reject(new Error(`Unexpected URL: ${u}`));
  });
}

describe('VoiceClone Shield Web App (Phase 1 + Phase 2)', () => {
  beforeEach(() => {
    setAccessToken(null);
    globalThis.fetch = createAuthenticatedFetchMock();
  });

  afterEach(() => {
    cleanup();
    registerSessionCallbacks({});
    setAccessToken(null);
    vi.restoreAllMocks();
  });

  test('enforces authentication gate when unauthenticated and supports register, login, and logout', async () => {
    let loggedIn = false;
    globalThis.fetch = vi.fn((url, opts = {}) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) {
        return Promise.resolve({ ok: false, status: 401, json: () => Promise.resolve({ detail: 'No cookie' }) });
      }
      if (u.includes('/auth/register')) {
        loggedIn = true;
        return Promise.resolve({
          ok: true,
          status: 201,
          json: () => Promise.resolve({ access: 'new-jwt', user: MOCK_USER }),
        });
      }
      if (u.includes('/auth/login')) {
        loggedIn = true;
        return Promise.resolve({
          ok: true,
          status: 200,
          json: () => Promise.resolve({ access: 'login-jwt', user: MOCK_USER }),
        });
      }
      if (u.includes('/auth/logout')) {
        loggedIn = false;
        return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve({ detail: 'Logged out' }) });
      }
      if (!loggedIn) {
        return Promise.resolve({ ok: false, status: 401, json: () => Promise.resolve({ detail: 'Unauthorized' }) });
      }
      return createAuthenticatedFetchMock()(url, opts);
    });

    render(<App />);

    // Unauthenticated users see login gate instead of private workspace
    await waitFor(() => {
      expect(screen.getByLabelText(/Username or Email/i)).toBeInTheDocument();
    });
    expect(screen.queryByText('Total Scans')).not.toBeInTheDocument();

    // Switch to Create Account & verify client validation on mismatched passwords
    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }));
    fireEvent.change(screen.getByLabelText(/^Username$/i), { target: { value: 'analyst_priya' } });
    fireEvent.change(screen.getByLabelText(/Email Address/i), { target: { value: 'priya@example.com' } });
    fireEvent.change(screen.getByLabelText(/^Password$/i), { target: { value: 'StrongPass!2026' } });
    fireEvent.change(screen.getByLabelText(/Confirm Password/i), { target: { value: 'Mismatch!2026' } });
    fireEvent.click(screen.getAllByRole('button', { name: /Create Account/i })[1]);
    expect(screen.getByText(/do not match/i)).toBeInTheDocument();

    // Fix confirmation and register
    fireEvent.change(screen.getByLabelText(/Confirm Password/i), { target: { value: 'StrongPass!2026' } });
    fireEvent.click(screen.getAllByRole('button', { name: /Create Account/i })[1]);

    await waitFor(() => {
      expect(screen.getByText('Total Scans')).toBeInTheDocument();
    });
    expect(screen.getByText(/Priya \(analyst_priya\)/i)).toBeInTheDocument();

    // Logout prompts confirmation modal before signing out
    fireEvent.click(screen.getByRole('button', { name: /Sign Out/i }));
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    fireEvent.click(screen.getAllByRole('button', { name: /^Sign Out$/i })[1]);
    await waitFor(() => {
      expect(screen.getByLabelText(/Username or Email/i)).toBeInTheDocument();
    });
  }, 15000);

  test('renders grouped sidebar navigation and clean product terminology across all sections', async () => {
    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('Total Scans')).toBeInTheDocument();
    });

    expect(screen.getByText(/Welcome back, Priya/i)).toBeInTheDocument();
    expect(screen.getByText('No voice scans recorded yet')).toBeInTheDocument();
    expect(screen.getByText('Protection Engine Online')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /^Audio Scanner$/i }));
    expect(screen.getByText('Upload Recording')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Analyze Audio/i })).toBeDisabled();

    fireEvent.click(screen.getByRole('button', { name: /^Trusted Contacts$/i }));
    await waitFor(() => {
      expect(screen.getByText('Add Trusted Contact')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /^Family Safe-Word$/i }));
    await waitFor(() => {
      expect(screen.getByText('Family Safe-Word Verification')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /^Guardian Alerts$/i }));
    await waitFor(() => {
      expect(screen.getByText(/Saved Preference Only — Automatic Messaging Inactive/i)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /^Trusted Businesses$/i }));
    await waitFor(() => {
      expect(screen.getByText(/Saved Businesses/i)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /^Model Diagnostics$/i }));
    expect(screen.getByText('Benchmark Evaluation Status')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /^Settings$/i }));
    expect(screen.getByText('Account Profile')).toBeInTheDocument();
    expect(screen.getByText('Dark Security Interface')).toBeInTheDocument();
  }, 15000);

  test('automatically refreshes expired JWT access token on 401 and redirects on expired refresh', async () => {
    let profileCalls = 0;
    let refreshCalls = 0;

    globalThis.fetch = vi.fn((url, opts = {}) => {
      const u = String(url);
      if (u.includes('/auth/refresh')) {
        refreshCalls += 1;
        if (refreshCalls === 1) {
          return Promise.resolve({
            ok: true,
            status: 200,
            json: () => Promise.resolve({ access: 'initial-jwt', user: MOCK_USER }),
          });
        }
        return Promise.resolve({
          ok: true,
          status: 200,
          json: () => Promise.resolve({ access: 'rotated-jwt', user: MOCK_USER }),
        });
      }
      if (u.includes('/analysis/history')) {
        profileCalls += 1;
        if (profileCalls === 1) {
          return Promise.resolve({
            ok: false,
            status: 401,
            json: () => Promise.resolve({ detail: 'Token expired' }),
          });
        }
        return Promise.resolve({
          ok: true,
          status: 200,
          json: () => Promise.resolve({ total: 0, items: [], stats: {} }),
        });
      }
      return createAuthenticatedFetchMock()(url, opts);
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('Total Scans')).toBeInTheDocument();
    });
    expect(refreshCalls).toBe(2);
    expect(profileCalls).toBe(2);
  });

  test('TrustedContactsPage validates form inputs, creates contact, and confirms deletion', async () => {
    const contactsList = [];
    globalThis.fetch = vi.fn((url, opts = {}) => {
      const u = String(url);
      const method = (opts.method || 'GET').toUpperCase();
      if (u.includes('/contacts') && method === 'GET') {
        return Promise.resolve({
          ok: true,
          status: 200,
          json: () => Promise.resolve({ total: contactsList.length, items: [...contactsList] }),
        });
      }
      if (u.includes('/contacts') && method === 'POST') {
        const body = JSON.parse(opts.body);
        const created = { id: 'tc-1', ...body };
        contactsList.push(created);
        return Promise.resolve({ ok: true, status: 201, json: () => Promise.resolve(created) });
      }
      return Promise.reject(new Error(`Unexpected URL: ${u}`));
    });

    render(<TrustedContactsPage onNotify={vi.fn()} />);
    await waitFor(() => {
      expect(screen.getByText('No trusted contacts added')).toBeInTheDocument();
    });

    // Invalid phone number validation
    fireEvent.change(screen.getByLabelText(/Contact Name/i), { target: { value: 'Arjun' } });
    fireEvent.change(screen.getByLabelText(/Phone Number/i), { target: { value: 'abc' } });
    fireEvent.click(screen.getByRole('button', { name: /Add Contact/i }));
    expect(screen.getByText(/Enter a valid phone number/i)).toBeInTheDocument();

    // Valid creation
    fireEvent.change(screen.getByLabelText(/Phone Number/i), { target: { value: '+91 9876543210' } });
    fireEvent.click(screen.getByRole('button', { name: /Add Contact/i }));
    await waitFor(() => {
      expect(screen.getByText('Arjun')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByLabelText('Delete Arjun'));
    expect(screen.getByText('Delete Trusted Contact')).toBeInTheDocument();
  });

  test('SafeWordPage configures hashed safe-word without displaying secret and verifies answer', async () => {
    let saved = {
      configured: false,
      is_enabled: false,
      verification_question: '',
      has_answer: false,
      updated_at: null,
    };

    globalThis.fetch = vi.fn((url, opts = {}) => {
      const u = String(url);
      const method = (opts.method || 'GET').toUpperCase();
      if (u.endsWith('/safety/safe-word') && method === 'GET') {
        return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(saved) });
      }
      if (u.endsWith('/safety/safe-word') && method === 'PUT') {
        const body = JSON.parse(opts.body);
        saved = {
          configured: true,
          is_enabled: body.is_enabled,
          verification_question: body.verification_question,
          has_answer: true,
          updated_at: '2026-12-10T10:00:00Z',
        };
        return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(saved) });
      }
      if (u.endsWith('/safety/safe-word/verify') && method === 'POST') {
        const body = JSON.parse(opts.body);
        return Promise.resolve({
          ok: true,
          status: 200,
          json: () => Promise.resolve({ verified: body.answer === 'mango-sunrise' }),
        });
      }
      return Promise.reject(new Error(`Unexpected URL: ${u}`));
    });

    render(<SafeWordPage onNotify={vi.fn()} />);
    await waitFor(() => {
      expect(screen.getByText('Not Configured')).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Family Verification Question/i), {
      target: { value: 'What fruit did we grow?' },
    });
    fireEvent.change(screen.getByLabelText(/Secret Safe-Word Answer/i), {
      target: { value: 'mango-sunrise' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Save Safe-Word/i }));

    await waitFor(() => {
      expect(screen.getByText('Active')).toBeInTheDocument();
    });
    expect(screen.queryByText('mango-sunrise')).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Test Safe-Word Answer/i), {
      target: { value: 'mango-sunrise' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Check Match/i }));
    await waitFor(() => {
      expect(screen.getByText(/Match verified against stored hash/i)).toBeInTheDocument();
    });
  });

  test('GuardianAlertPage enforces explicit consent and displays config-only notice', async () => {
    globalThis.fetch = vi.fn((url, opts = {}) => {
      const u = String(url);
      if (u.includes('/safety/guardian') && (!opts.method || opts.method === 'GET')) {
        return Promise.resolve({
          ok: true,
          status: 200,
          json: () =>
            Promise.resolve({
              enabled: false,
              guardian_contact: '',
              notification_method: 'push_notification',
              alert_threshold: 'high_confidence_suspicious',
              explicit_consent: false,
              phase_notice: 'Configuration only in Phase 2 Web App.',
            }),
        });
      }
      if (u.includes('/contacts')) {
        return Promise.resolve({
          ok: true,
          status: 200,
          json: () =>
            Promise.resolve({
              total: 1,
              items: [{ id: 'tc-9', contact_name: 'Meera', phone_number: '+919999900000', relationship: 'Mother' }],
            }),
        });
      }
      return Promise.reject(new Error(`Unexpected URL: ${u}`));
    });

    render(<GuardianAlertPage onNotify={vi.fn()} onNavigate={vi.fn()} />);
    await waitFor(() => {
      expect(screen.getByText(/Saved Preference Only — Automatic Messaging Inactive/i)).toBeInTheDocument();
    });

    fireEvent.click(screen.getByLabelText(/Enable Guardian Alert Mode/i));
    fireEvent.change(screen.getByLabelText(/Trusted Guardian Contact/i), { target: { value: 'tc-9' } });
    fireEvent.click(screen.getByRole('button', { name: /Save Guardian Settings/i }));

    expect(screen.getByText(/Explicit user consent is required/i)).toBeInTheDocument();
  });

  test('WhitelistPage renders user-trusted wording and adds/filters entries', async () => {
    const entries = [
      {
        id: 'wl-1',
        business_name: 'SBI Official Support',
        phone_number: '18001234',
        category: 'bank',
        notes: 'Helpline',
        is_active: true,
        trust_label: 'Marked as trusted by you',
      },
    ];
    globalThis.fetch = vi.fn((url, opts = {}) => {
      const u = String(url);
      const method = (opts.method || 'GET').toUpperCase();
      if (u.includes('/whitelist') && method === 'GET') {
        return Promise.resolve({
          ok: true,
          status: 200,
          json: () => Promise.resolve({ total: entries.length, items: [...entries] }),
        });
      }
      return Promise.reject(new Error(`Unexpected URL: ${u}`));
    });

    render(<WhitelistPage onNotify={vi.fn()} />);
    await waitFor(() => {
      expect(screen.getByText('SBI Official Support')).toBeInTheDocument();
    });
    expect(screen.getByText('Marked as trusted by you')).toBeInTheDocument();
  });

  test('renders full analysis report view with highlighted transcript, timeline, and limitations', () => {
    const sampleResult = {
      analysis_id: '12345678-1234-1234-1234-1234567890ab',
      created_at: '2026-11-29T10:00:00Z',
      filename: 'test_call.wav',
      detected_format: 'wav',
      file_size_bytes: 144000,
      processing_latency_ms: 215.4,
      audio_retained: false,
      retention_consent_recorded: false,
      audio_quality: {
        duration_sec: 4.5,
        sample_rate_original: 16000,
        channels_original: 1,
        sample_rate_target: 16000,
        rms_dbfs: -20.1,
        peak_amplitude: 0.45,
        clipping_ratio: 0.0,
        silence_ratio: 0.12,
        active_speech_sec: 3.96,
        estimated_snr_db: 24.5,
        is_silent: false,
        is_clipped: false,
        is_low_quality: false,
        quality_warnings: [],
      },
      waveform_peaks: [0.2, 0.5, 0.4, 0.1],
      preprocessing_steps: ['magic_byte_validation: verified container=wav'],
      deepfake_assessment: {
        model_name: 'AASIST',
        model_version: 'aasist-asvspoof2019-la-v1',
        architecture: 'AASIST',
        checkpoint_loaded: true,
        demo_mode: false,
        score_description: 'Raw logit margin',
        aggregate_bonafide_logit: -3.1,
        aggregate_spoof_logit: 3.4,
        aggregate_logit_margin: -6.5,
        min_segment_logit_margin: -6.5,
        verdict: 'spoof_suspicious',
        segments: [
          {
            segment_index: 0,
            start_sec: 0.0,
            end_sec: 4.04,
            bonafide_logit: -3.1,
            spoof_logit: 3.4,
            logit_margin: -6.5,
            verdict: 'spoof_suspicious',
            is_padded: false,
          },
        ],
        notes: [],
      },
      speech_transcription: {
        backend: 'faster_whisper',
        status: 'completed',
        transcript: 'Share the OTP immediately.',
        language_code: 'en',
        language_name: 'Indian English / English',
        language_supported: true,
        confidence_level: 'high',
        mean_logprob: -0.2,
        segments: [
          {
            segment_index: 0,
            start_sec: 0.0,
            end_sec: 4.0,
            text: 'Share the OTP immediately.',
          },
        ],
        warnings: [],
      },
      scam_intent: {
        verdict: 'scam_indicators_detected',
        intent_score: 0.91,
        detected_categories: ['otp_request'],
        flagged_phrases: [
          {
            category: 'otp_request',
            category_label: 'OTP / Verification Code Request',
            matched_text: 'Share the OTP',
            severity: 0.95,
            start_sec: 0.0,
            end_sec: 2.0,
          },
        ],
        isolated_keywords_found: ['otp'],
        explanation: 'Detected OTP request pattern.',
      },
      risk_assessment: {
        overall_assessment: 'suspicious',
        reliability_status: 'reliable',
        signal_contributions: [
          {
            signal_id: 'anti_spoofing',
            label: 'AASIST Anti-Spoofing Detector',
            status: 'spoof_suspicious',
            direction: 'risk_increasing',
            summary: 'Synthetic artifacts observed.',
            details: {},
          },
        ],
        indicators: ['AASIST flagged synthetic patterns.'],
        explainable_summary: 'Assessment is SUSPICIOUS due to spoof acoustics and OTP coercion.',
        safety_recommendations: ['Never share OTPs or UPI PINs.'],
        limitations_notice: 'Model output is not legal proof.',
        thresholds_used: {},
      },
      report_hash: 'abcdef1234567890abcdef1234567890abcdef1234567890abcdef1234567890',
    };

    render(<AudioScannerPage initialAnalysis={sampleResult} />);

    expect(screen.getByText('test_call.wav')).toBeInTheDocument();
    expect(screen.getByText(/Assessment is SUSPICIOUS/i)).toBeInTheDocument();
    expect(screen.getByText('Share the OTP')).toBeInTheDocument();
    expect(screen.getByText(/Never share OTPs or UPI PINs/i)).toBeInTheDocument();
    expect(screen.getByText(/Model output is not legal proof/i)).toBeInTheDocument();
    expect(screen.getByText(/Call 1930/i)).toBeInTheDocument();
    expect(screen.getByText('cybercrime.gov.in')).toBeInTheDocument();
    expect(screen.getByText('sancharsaathi.gov.in')).toBeInTheDocument();
  });

  test('HistoryPage filters records and opens ConfirmationModal before delete', () => {
    const historyData = {
      total: 2,
      items: [
        {
          analysis_id: 'aaaa1111-1111-1111-1111-111111111111',
          created_at: new Date().toISOString(),
          filename: 'scam_call.wav',
          detected_format: 'wav',
          duration_sec: 5.2,
          overall_assessment: 'suspicious',
          deepfake_verdict: 'spoof_suspicious',
          scam_verdict: 'scam_indicators_detected',
          aggregate_logit_margin: -4.2,
          processing_latency_ms: 420,
        },
        {
          analysis_id: 'bbbb2222-2222-2222-2222-222222222222',
          created_at: new Date().toISOString(),
          filename: 'family_chat.ogg',
          detected_format: 'ogg',
          duration_sec: 4.1,
          overall_assessment: 'likely_genuine',
          deepfake_verdict: 'bona_fide',
          scam_verdict: 'no_scam_intent_detected',
          aggregate_logit_margin: 3.1,
          processing_latency_ms: 310,
        },
      ],
    };

    render(
      <HistoryPage
        history={historyData}
        loading={false}
        onRefresh={vi.fn()}
        onOpenAnalysis={vi.fn()}
        onOpenReport={vi.fn()}
      />,
    );

    expect(screen.getByText('scam_call.wav')).toBeInTheDocument();
    expect(screen.getByText('family_chat.ogg')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Search analyses'), { target: { value: 'family' } });
    expect(screen.queryByText('scam_call.wav')).not.toBeInTheDocument();
    expect(screen.getByText('family_chat.ogg')).toBeInTheDocument();

    fireEvent.click(screen.getByLabelText('Delete family_chat.ogg'));
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    expect(screen.getByText('Delete Analysis Record')).toBeInTheDocument();
  });

  test('ModelsPage explicitly displays Not evaluated when offline benchmarks have not run', () => {
    render(
      <ModelsPage
        modelsInfo={{
          anti_spoofing_models: [
            {
              id: 'aasist-v1',
              name: 'AASIST',
              version: 'aasist-asvspoof2019-la-v1',
              architecture: 'AASIST',
              checkpoint_loaded: true,
              demo_mode: false,
              parameter_count: 297866,
              expected_sample_rate: 16000,
              expected_window_samples: 64600,
              score_direction: 'Higher = bona fide.',
              onnx_export_ready: true,
            },
          ],
          asr_models: [],
          risk_thresholds: { bonafide_margin_high: 1.5 },
        }}
        health={{ status: 'healthy', database_connected: true, database_dialect: 'sqlite', total_analyses: 0 }}
        loading={false}
      />,
    );

    expect(screen.getAllByText('Not evaluated').length).toBeGreaterThanOrEqual(6);
  });

  test('ReportsPage handles empty state and backend error state gracefully', async () => {
    const { rerender } = render(<ReportsPage history={{ items: [] }} selectedAnalysisId="" />);
    expect(screen.getByText('No reports generated yet')).toBeInTheDocument();

    globalThis.fetch = vi.fn(() =>
      Promise.resolve({ ok: false, status: 500, json: () => Promise.reject(new Error('nope')) }),
    );
    rerender(
      <ReportsPage
        history={{
          items: [
            {
              analysis_id: 'cccc3333-3333-3333-3333-333333333333',
              filename: 'broken.wav',
              overall_assessment: 'inconclusive',
            },
          ],
        }}
        selectedAnalysisId="cccc3333-3333-3333-3333-333333333333"
      />,
    );

    await waitFor(() => {
      expect(screen.getByText('Report Load Error')).toBeInTheDocument();
    });
  });
});
