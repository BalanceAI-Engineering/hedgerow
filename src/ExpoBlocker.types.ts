export interface BlockerState {
  isBlocking: boolean;
  blockedApps: string[];
  blockAll: boolean;
  scheduledTime: string | null;
  scheduledAtMillis: number | null;
  scheduleActivated: boolean;
  excludeApps: string[];
  pausedUntilMillis: number | null;
  windows: BlockWindow[];
  windowsPausedUntilMillis: number | null;
}

// Minutes after local midnight; endMinute is exclusive and 1440 is midnight.
export interface BlockWindow {
  startMinute: number;
  endMinute: number;
}

export interface PermissionStatus {
  usageStats: boolean;
  overlay: boolean;
}

export interface OverlayConfig {
  title?: string;
  message?: string;
  description?: string;
  backgroundColor?: string;
  textColor?: string;
  titleTextSize?: number;
  messageTextSize?: number;
  descriptionTextSize?: number;
  showAppIcon?: boolean;
  // A local image file (absolute path or file:// URI), or the name of a
  // drawable resource in the host app, shown instead of the blocked app's icon
  // when showAppIcon is on. An unreadable image falls back to the app's icon.
  iconPath?: string;
  // In pixels. Default: 180.
  iconSize?: number;
  showAppName?: boolean;
  showUsageStats?: boolean;
  showTodayUsage?: boolean;
  blockerAppName?: string;
  buttonText?: string;
  buttonLink?: string;
  buttonColor?: string;
  buttonTextColor?: string;
  buttonBorderRadius?: number;
  buttonWidth?: number;
  buttonHeight?: number;
  buttonMarginTop?: number;
  showCloseButton?: boolean;
  closeButtonColor?: string;
  closeButtonText?: string;
  // The foreground service's notification, including while apps are unlocked.
  notificationTitle?: string;
  notificationText?: string;
  notificationTextUnlocked?: string;
  notificationTextUnlockedFocus?: string;
  notificationChannelName?: string;
}

export interface AppUsageStat {
  packageName: string;
  appName: string;
  iconBase64: string | null;
  usageTime: number;
  lastTimeUsed: number;
  usageTimeFormatted: string;
}

// Epoch millisecond bounds of a screen-on period; one still on ends at the
// query's end or now.
export interface ScreenSession {
  start: number;
  end: number;
}

export interface AppUsageTime {
  usageTime: number;
  usageTimeFormatted: string;
}

export type ButtonClickedEvent = {
  packageName: string;
  action: string;
};

export type ExpoBlockerModuleEvents = {
  onButtonClicked?: (event: ButtonClickedEvent) => void;
};
