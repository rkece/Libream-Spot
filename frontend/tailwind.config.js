/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        canvas: '#FAF7F2',      // Warm Cream
        surface: '#FFFFFF',     // Crisp card surface
        elevated: '#F3ECE4',    // Soft alabaster / clay tint
        sand: '#E8DFD5',        // Sand Clay
        border: '#E8DFD5',      // Sand Clay borders
        ink: {
          DEFAULT: '#1F1A17',   // Espresso Ink
          muted: '#5C524A',     // Warm muted brown-gray
          subtle: '#8A7E75',    // Soft secondary label
        },
        terracotta: {
          DEFAULT: '#D95D39',   // Primary Terracotta
          hover: '#C44D2B',     // Pressed Terracotta
          soft: '#F9EAE4',      // Pale Terracotta wash
        },
        accent: {
          DEFAULT: '#D95D39',
          hover: '#C44D2B',
        },
      },
      fontFamily: {
        sans: ['"Outfit"', 'system-ui', '-apple-system', 'sans-serif'],
        mono: ['"JetBrains Mono"', 'Fira Code', 'Consolas', 'monospace'],
      },
      boxShadow: {
        warm: '0 1px 3px rgba(31, 26, 23, 0.06), 0 1px 2px rgba(31, 26, 23, 0.04)',
        'warm-md': '0 4px 16px rgba(31, 26, 23, 0.08)',
      },
    },
  },
  plugins: [],
};
