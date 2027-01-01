/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        // Navy palette matching the reference UI. Success states use Tailwind's built-in green.
        brand: {
          50: '#f3f6fb',
          100: '#e3eaf6',
          200: '#c9d6ec',
          300: '#9fb4da',
          400: '#6786bf',
          500: '#3f63a3',
          600: '#27508f',
          700: '#1c3a73',
          800: '#16305f',
          900: '#0f1f45',
        },
      },
    },
  },
  plugins: [],
};
