import { defineConfig, mergeConfig } from 'vitest/config'
import viteConfig from './vite.config'

export default mergeConfig(viteConfig, defineConfig({
  test: {
    environment: 'happy-dom',
    include: ['tests/**/*.test.js'],
    // 让 Element Plus 的 async-validator 沿用 Vite 的 CJS 互操作方式。
    server: { deps: { inline: ['element-plus'] } },
    clearMocks: true,
    restoreMocks: true
  }
}))
