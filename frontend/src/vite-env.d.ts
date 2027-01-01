/// <reference types="vite/client" />

interface SpotElectronBridge {
  getAppInfo: () => Promise<{ name: string; version: string; platform: string; isElectron: boolean }>;
  openExternal: (url: string) => Promise<void>;
}

interface Window {
  spotElectron?: SpotElectronBridge;
}
