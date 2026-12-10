/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        soc: {
          bg: '#080D19',
          secondary: '#0D1424',
          card: '#111C30',
          elevated: '#17243A',
          border: '#1E2D45',
          blue: '#3B82F6',
          electric: '#38BDF8',
          purple: '#8B5CF6',
          success: '#22C55E',
          warning: '#F59E0B',
          danger: '#EF4444',
        },
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'BlinkMacSystemFont', 'Segoe UI', 'sans-serif'],
        mono: ['JetBrains Mono', 'ui-monospace', 'SFMono-Regular', 'Menlo', 'monospace'],
      },
      boxShadow: {
        panel: '0 8px 24px -8px rgba(2, 6, 23, 0.65)',
        elevated: '0 12px 32px -12px rgba(2, 6, 23, 0.8)',
      },
    },
  },
  plugins: [],
};
