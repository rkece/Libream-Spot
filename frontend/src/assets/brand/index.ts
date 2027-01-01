/**
 * Centralized brand asset exports for Libream Spot.
 * Drop your custom logo, sidebar icon, tray icon, banner, or empty-state
 * illustrations into this directory to rebrand without touching UI components.
 */
import appLogo from './app-logo.png';
import sidebarIcon from './sidebar-icon.png';
import trayIcon from './tray-icon.png';
import brandBanner from './brand-banner.jpg';
import emptyProjectsIllustration from './empty-projects.svg';
import emptyScansIllustration from './empty-scans.svg';

export const brandAssets = {
  appLogo,
  sidebarIcon,
  trayIcon,
  brandBanner,
  emptyProjectsIllustration,
  emptyScansIllustration,
} as const;
