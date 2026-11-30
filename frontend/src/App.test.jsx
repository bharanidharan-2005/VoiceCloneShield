import React from 'react';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { vi } from 'vitest';
import App from './App.jsx';
import { AudioScannerPage } from './components/AudioScannerPage.jsx';

describe('VoiceClone Shield Dashboard', () => {
  beforeEach(() => {
    globalThis.fetch = vi.fn((url) => {
      if (String(url).includes('/system/health')) {
        return Promise.resolve({
          ok: true,
          json: () =>
            Promise.resolve({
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
            }),
        });
      }
      if (String(url).includes('/analysis/history')) {
        return Promise.resolve({
          ok: true,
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
      if (String(url).includes('/models')) {
        return Promise.resolve({
          ok: true,
          json: () =>
            Promise.resolve({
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
            }),
        });
      }
      return Promise.reject(new Error(`Unexpected URL: ${url}`));
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  test('renders sidebar navigation, privacy posture, and navigates to Audio Scanner', async () => {
    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('Total Audio Analyses')).toBeInTheDocument();
    });

    expect(screen.getByText('AASIST Checkpoint Active')).toBeInTheDocument();
    expect(screen.getByText('Raw recordings deleted by default after inference')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /^Audio Scanner$/i }));
    expect(screen.getByText('Audio Authenticity & Scam Context Scanner')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Run Forensic Analysis/i })).toBeDisabled();
  });

  test('renders full analysis report view with explainable signals and limitations', () => {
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
        segments: [],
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
    expect(screen.getByText('Share the OTP immediately.')).toBeInTheDocument();
    expect(screen.getByText(/Never share OTPs or UPI PINs/i)).toBeInTheDocument();
    expect(screen.getByText(/Model output is not legal proof/i)).toBeInTheDocument();
  });
});
