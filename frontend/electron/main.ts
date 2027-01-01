import { app, BrowserWindow, ipcMain, Menu, nativeImage, shell, Tray } from 'electron';
import * as path from 'path';
import * as fs from 'fs';

let mainWindow: BrowserWindow | null = null;
let tray: Tray | null = null;

const isDev = Boolean(process.env.VITE_DEV_SERVER_URL);

function resolveBrandAsset(filename: string): string {
  const candidates = [
    path.join(__dirname, '..', 'src', 'assets', 'brand', filename),
    path.join(__dirname, '..', 'dist', 'assets', 'brand', filename),
    path.join(process.resourcesPath || '', 'brand', filename),
  ];
  for (const candidate of candidates) {
    if (fs.existsSync(candidate)) {
      return candidate;
    }
  }
  return candidates[0];
}

function createWindow(): void {
  mainWindow = new BrowserWindow({
    width: 1420,
    height: 900,
    minWidth: 1080,
    minHeight: 700,
    title: 'Libream Spot — Diagnostics & Intelligence',
    backgroundColor: '#FAF7F2',
    icon: resolveBrandAsset('app-logo.png'),
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  if (isDev && process.env.VITE_DEV_SERVER_URL) {
    mainWindow.loadURL(process.env.VITE_DEV_SERVER_URL);
  } else {
    mainWindow.loadFile(path.join(__dirname, '..', 'dist', 'index.html'));
  }

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith('http://') || url.startsWith('https://')) {
      shell.openExternal(url);
    }
    return { action: 'deny' };
  });

  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

function createTray(): void {
  try {
    const iconPath = resolveBrandAsset('tray-icon.png');
    const icon = nativeImage.createFromPath(iconPath);
    if (icon.isEmpty()) return;

    tray = new Tray(icon.resize({ width: 16, height: 16 }));
    tray.setToolTip('Libream Spot — Diagnostics & Intelligence');
    tray.setContextMenu(
      Menu.buildFromTemplate([
        {
          label: 'Open Spot',
          click: () => {
            if (mainWindow) {
              mainWindow.show();
              mainWindow.focus();
            } else {
              createWindow();
            }
          },
        },
        { type: 'separator' },
        { label: 'Quit', click: () => app.quit() },
      ])
    );
  } catch {
    // Tray icons may be unavailable on some headless Linux environments
  }
}

ipcMain.handle('spot:get-app-info', () => ({
  name: 'Spot',
  version: app.getVersion(),
  platform: process.platform,
  isElectron: true,
}));

ipcMain.handle('spot:open-external', async (_event, url: string) => {
  if (typeof url === 'string' && (url.startsWith('http://') || url.startsWith('https://'))) {
    await shell.openExternal(url);
  }
});

app.whenReady().then(() => {
  createWindow();
  createTray();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createWindow();
    }
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});
