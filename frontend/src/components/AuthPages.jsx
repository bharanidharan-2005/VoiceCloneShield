import React, { useState } from 'react';
import { AlertCircle, ArrowRight, Lock, Mail, Shield, User, UserPlus } from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';

export function AuthPages() {
  const { login, register, sessionExpiredNotice } = useAuth();
  const [mode, setMode] = useState('login'); // 'login' | 'register'

  const [identifier, setIdentifier] = useState('');
  const [username, setUsername] = useState('');
  const [email, setEmail] = useState('');
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');

  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  const switchMode = (nextMode) => {
    setMode(nextMode);
    setErrorMsg('');
  };

  const handleLoginSubmit = async (e) => {
    e.preventDefault();
    setErrorMsg('');
    if (!identifier.trim() || !password) {
      setErrorMsg('Please enter your username or email and password.');
      return;
    }
    setSubmitting(true);
    try {
      await login({ identifier: identifier.trim(), password });
    } catch (err) {
      setErrorMsg(err.message || 'Sign in failed. Please check your credentials.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleRegisterSubmit = async (e) => {
    e.preventDefault();
    setErrorMsg('');

    const cleanUsername = username.trim();
    const cleanEmail = email.trim();
    if (cleanUsername.length < 3 || !/^[A-Za-z0-9_.-]+$/.test(cleanUsername)) {
      setErrorMsg(
        'Username must be at least 3 characters (letters, digits, dots, underscores, hyphens).',
      );
      return;
    }
    if (!cleanEmail.includes('@')) {
      setErrorMsg('Please enter a valid email address.');
      return;
    }
    if (password.length < 8) {
      setErrorMsg('Password must be at least 8 characters long.');
      return;
    }
    if (password !== confirmPassword) {
      setErrorMsg('Password and confirmation do not match.');
      return;
    }

    setSubmitting(true);
    try {
      await register({
        username: cleanUsername,
        email: cleanEmail,
        password,
        first_name: firstName.trim(),
        last_name: lastName.trim(),
      });
    } catch (err) {
      setErrorMsg(err.message || 'Registration failed. Please review your details.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#080D19] text-slate-100 flex flex-col justify-center px-4 py-10">
      <div className="mx-auto w-full max-w-md space-y-6">
        {/* Brand Header */}
        <div className="text-center space-y-2">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-xl border border-[#3B82F6]/40 bg-[#3B82F6]/15 shadow-panel">
            <Shield className="h-6 w-6 text-[#38BDF8]" />
          </div>
          <h1 className="text-xl font-bold tracking-tight text-white">VoiceClone Shield</h1>
          <p className="text-xs text-slate-400">
            AI Voice Authenticity & Scam Protection Workbench • Multi-User Web Platform
          </p>
        </div>

        {/* Mode Switcher Card */}
        <div className="rounded-xl border border-[#1E2D45] bg-[#111C30] p-6 shadow-elevated space-y-5">
          <div className="grid grid-cols-2 rounded-lg border border-[#1E2D45] bg-[#080D19] p-1 text-xs font-semibold">
            <button
              type="button"
              onClick={() => switchMode('login')}
              className={`rounded-md py-2 transition ${
                mode === 'login'
                  ? 'bg-[#3B82F6] text-white'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              Sign In
            </button>
            <button
              type="button"
              onClick={() => switchMode('register')}
              className={`rounded-md py-2 transition ${
                mode === 'register'
                  ? 'bg-[#3B82F6] text-white'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              Create Account
            </button>
          </div>

          {sessionExpiredNotice && !errorMsg && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-[#F59E0B]/40 bg-[#F59E0B]/10 p-3 text-xs text-amber-200"
            >
              <AlertCircle className="h-4 w-4 shrink-0 text-[#F59E0B] mt-0.5" />
              <span>{sessionExpiredNotice}</span>
            </div>
          )}

          {errorMsg && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-[#EF4444]/40 bg-[#EF4444]/10 p-3 text-xs text-red-200"
            >
              <AlertCircle className="h-4 w-4 shrink-0 text-[#EF4444] mt-0.5" />
              <span>{errorMsg}</span>
            </div>
          )}

          {mode === 'login' ? (
            <form onSubmit={handleLoginSubmit} className="space-y-4" noValidate>
              <div>
                <label
                  htmlFor="login-identifier"
                  className="block text-xs font-medium text-slate-300 mb-1.5"
                >
                  Username or Email
                </label>
                <div className="relative">
                  <User className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    id="login-identifier"
                    type="text"
                    autoComplete="username"
                    value={identifier}
                    onChange={(e) => setIdentifier(e.target.value)}
                    placeholder="analyst@example.com"
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] pl-9 pr-3 py-2.5 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                  />
                </div>
              </div>

              <div>
                <label
                  htmlFor="login-password"
                  className="block text-xs font-medium text-slate-300 mb-1.5"
                >
                  Password
                </label>
                <div className="relative">
                  <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    id="login-password"
                    type="password"
                    autoComplete="current-password"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="Enter your password"
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] pl-9 pr-3 py-2.5 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="flex w-full items-center justify-center gap-2 rounded-lg bg-[#3B82F6] px-4 py-2.5 text-xs font-semibold text-white hover:bg-blue-500 transition disabled:opacity-50"
              >
                {submitting ? 'Signing In...' : 'Sign In to Workspace'}
                <ArrowRight className="h-3.5 w-3.5" />
              </button>
            </form>
          ) : (
            <form onSubmit={handleRegisterSubmit} className="space-y-3.5" noValidate>
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div>
                  <label
                    htmlFor="reg-first-name"
                    className="block text-xs font-medium text-slate-300 mb-1"
                  >
                    First Name
                  </label>
                  <input
                    id="reg-first-name"
                    type="text"
                    value={firstName}
                    onChange={(e) => setFirstName(e.target.value)}
                    placeholder="Optional"
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                  />
                </div>
                <div>
                  <label
                    htmlFor="reg-last-name"
                    className="block text-xs font-medium text-slate-300 mb-1"
                  >
                    Last Name
                  </label>
                  <input
                    id="reg-last-name"
                    type="text"
                    value={lastName}
                    onChange={(e) => setLastName(e.target.value)}
                    placeholder="Optional"
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                  />
                </div>
              </div>

              <div>
                <label
                  htmlFor="reg-username"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Username
                </label>
                <div className="relative">
                  <User className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    id="reg-username"
                    type="text"
                    autoComplete="username"
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                    placeholder="e.g. priya_analyst"
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] pl-9 pr-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                  />
                </div>
              </div>

              <div>
                <label
                  htmlFor="reg-email"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Email Address
                </label>
                <div className="relative">
                  <Mail className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    id="reg-email"
                    type="email"
                    autoComplete="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="name@example.com"
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] pl-9 pr-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                  />
                </div>
              </div>

              <div>
                <label
                  htmlFor="reg-password"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Password
                </label>
                <div className="relative">
                  <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    id="reg-password"
                    type="password"
                    autoComplete="new-password"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="Minimum 8 characters"
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] pl-9 pr-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                  />
                </div>
              </div>

              <div>
                <label
                  htmlFor="reg-confirm-password"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Confirm Password
                </label>
                <div className="relative">
                  <Lock className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                  <input
                    id="reg-confirm-password"
                    type="password"
                    autoComplete="new-password"
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    placeholder="Re-enter password"
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] pl-9 pr-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="flex w-full items-center justify-center gap-2 rounded-lg bg-[#3B82F6] px-4 py-2.5 text-xs font-semibold text-white hover:bg-blue-500 transition disabled:opacity-50"
              >
                <UserPlus className="h-3.5 w-3.5" />
                {submitting ? 'Creating Account...' : 'Create Secure Account'}
              </button>
            </form>
          )}
        </div>

        <p className="text-center text-[11px] leading-relaxed text-slate-500">
          Short-lived JWT access tokens stay in memory; refresh tokens use HttpOnly cookies. Raw
          audio recordings are deleted immediately after analysis unless explicit consent is given.
        </p>
      </div>
    </div>
  );
}
