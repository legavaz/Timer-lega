import type { NextConfig } from "next";

const serverActionOrigins = (process.env.SERVER_ACTION_ORIGINS || "")
  .split(",")
  .map((origin) => origin.trim())
  .filter(Boolean);

const nextConfig: NextConfig = {
  output: "standalone",
  cacheComponents: false,
  agentRules: false,
  serverExternalPackages: ["sharp"],
  outputFileTracingIncludes: {
    "/**/*": [
      "./node_modules/.prisma/client/**/*",
      "./node_modules/@prisma/client/**/*",
    ],
  },
  experimental: {
    agentUpgrade: false,
    serverActions: {
      bodySizeLimit: "12mb",
      ...(serverActionOrigins.length ? { allowedOrigins: serverActionOrigins } : {}),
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
