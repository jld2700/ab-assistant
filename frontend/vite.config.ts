import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

const backendTarget = process.env.VITE_BACKEND_URL || "http://localhost:8080";

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Bind on IPv6 any-address so localhost can resolve to either ::1 or 127.0.0.1.
    host: "::",
    proxy: {
      "/api": backendTarget,
      "/debug": backendTarget,
      "/chat/stream": backendTarget
    }
  }
});
