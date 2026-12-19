import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// "npm run build" puts the app inside the Java server, so one program serves everything.
// Vercel and the phone apps use their own "dist" folder instead.
export default defineConfig(({ mode }) => ({
  plugins: [react()],
  build: {
    outDir: mode === 'native' || process.env.VERCEL ? 'dist' : '../server/src/main/resources/static',
    emptyOutDir: true,
  },
  server: { proxy: { '/api': process.env.SNAPFIND_SERVER ?? 'http://localhost:8080' } },
}));
