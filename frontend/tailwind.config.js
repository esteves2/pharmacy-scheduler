/** @type {import('tailwindcss').Config} */
export default {
  content: [
    './index.html',
    './src/**/*.{ts,tsx}'
  ],
  theme: {
    extend: {
      // Design tokens, decision 042. Green means the pharmacy: the cross, main actions, today.
      colors: {
        brand: {
          DEFAULT: '#17734A',   // pharmacy green: primary actions, today, pharmacist shifts
          dark:    '#0F3D2A',   // deep green: brand name, pressed states
          light:   '#1F8A4C',   // the cross mark
          faint:   '#EAF3EE',   // hover / selected tint
        },
        paper: '#F3F5F4',       // page
        ink:   { DEFAULT: '#18211D', soft: '#55625C' },
        rule:  '#DDE3E0',       // hairlines and borders
      },
      fontFamily: {
        sans: ['"IBM Plex Sans"', 'system-ui', 'Segoe UI', 'sans-serif'],
        condensed: ['"IBM Plex Sans Condensed"', '"IBM Plex Sans"', 'system-ui', 'sans-serif'],
      },
      fontSize: {
        // 1.2 scale from 14px body
        xs:   ['12px', '16px'],
        sm:   ['13px', '18px'],
        base: ['14px', '20px'],
        md:   ['16px', '22px'],
        lg:   ['19px', '26px'],
        xl:   ['23px', '30px'],
      },
    }
  },
  plugins: []
}
