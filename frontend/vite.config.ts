import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The browser talks to Vite on the same origin. Forward that request as a
// same-origin backend request; direct production API calls still use its CORS policy.
const apiProxy = {
  target: 'http://localhost:8080',
  changeOrigin: true,
  headers: { origin: 'http://localhost:8080' },
};

export default defineConfig({
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    port: 5173,
    strictPort: true,
    proxy: { '/api': apiProxy, '/swagger-ui': apiProxy, '/v3/api-docs': apiProxy },
  },
  preview: {
    proxy: { '/api': apiProxy, '/swagger-ui': apiProxy, '/v3/api-docs': apiProxy },
  },
});
