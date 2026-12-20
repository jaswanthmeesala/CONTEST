import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
export default defineConfig(({ mode }) => ({
  plugins: [react(), tailwindcss()],
  server: {
    host: "localhost",
    port: mode === "e2e" ? 15176 : 5176,
    strictPort: true,
    proxy: {
      "/api":
        mode === "e2e" ? "http://127.0.0.1:18083" : "http://127.0.0.1:8083",
    },
  },
}));
