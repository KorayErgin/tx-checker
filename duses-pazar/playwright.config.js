import { defineConfig } from '@playwright/test'

export default defineConfig({
  testMatch: '**/*.spec.js',
  timeout: 60000,
  use: {
    channel: process.env.CHROME_CHANNEL || undefined,
    launchOptions: {args:['--enable-unsafe-swiftshader']},
    baseURL: 'http://127.0.0.1:5173',
    viewport: {width:960,height:600},
  },
  webServer: {
    command:'npm run dev -- --host 127.0.0.1 --strictPort',
    url:'http://127.0.0.1:5173',
    reuseExistingServer: true,
  },
})
