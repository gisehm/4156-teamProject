import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

const SERVICE_URL = process.env.VITE_API_URL ||
  "https://meal-planning-service-441033941199.us-east1.run.app";

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      "/v1": {
        target: SERVICE_URL,
        changeOrigin: true,
      },
    },
  },
})
