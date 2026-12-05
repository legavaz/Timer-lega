import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  cacheComponents: false,
  agentRules: false,
  serverExternalPackages: ["sharp"],
  experimental: {
    agentUpgrade: false,
    serverActions: {
      bodySizeLimit: "12mb",
    },
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
