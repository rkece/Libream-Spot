import { contextBridge, ipcRenderer } from 'electron';

export interface SpotElectronBridge {
  getAppInfo: () => Promise<{ name: string; version: string; platform: string; isElectron: boolean }>;
  openExternal: (url: string) => Promise<void>;
}

const bridge: SpotElectronBridge = {
  getAppInfo: () => ipcRenderer.invoke('spot:get-app-info'),
  openExternal: (url: string) => ipcRenderer.invoke('spot:open-external', url),
};

contextBridge.exposeInMainWorld('spotElectron', bridge);
