export type LibrarySection = 'recents' | 'on_device';
export type LibrarySort = 'recent' | 'title' | 'size';
export type ViewMode = 'continuous' | 'single' | 'two_page';
export type AppLanguage = 'system' | 'zh' | 'en';
export type ThemePreference = 'system' | 'light' | 'dark';
export type SidebarTab = 'thumbnails' | 'toc' | 'bookmarks';
export type MarkupTool = 'none' | 'highlight' | 'ink';

export interface InkStroke {
  id: string;
  pageNumber: number; // 1-based
  color: string;
  width: number;
  isHighlighter: boolean;
  /** Normalized 0..1 coordinates relative to page width/height */
  points: Array<{ x: number; y: number }>;
}

export interface BookMeta {
  id: string;
  title: string;
  fileName: string;
  fileSizeBytes: number;
  pageCount: number;
  lastPageNumber: number; // 1-based
  lastOpenedAt: number;
  addedAt: number;
  coverDataUrl?: string;
  bookmarks: number[]; // 1-based page numbers
  strokes: InkStroke[];
}

export interface StoredBook extends BookMeta {
  pdfData: ArrayBuffer;
}

export interface PreviewSettings {
  language: AppLanguage;
  theme: ThemePreference;
  showReadingProgressBar: boolean;
  homeSidebarDefaultOpen: boolean;
  startupHomeTab: LibrarySection;
  tapToToggleFullScreen: boolean;
  darkModePdfInvert: boolean;
  uiFontScale: number; // 0.85, 0.92, 1.0, 1.12, 1.25
  enableRefraction: boolean;
}

export const DEFAULT_SETTINGS: PreviewSettings = {
  language: 'system',
  theme: 'system',
  showReadingProgressBar: false,
  homeSidebarDefaultOpen: true,
  startupHomeTab: 'recents',
  tapToToggleFullScreen: false,
  darkModePdfInvert: false,
  uiFontScale: 1.0,
  enableRefraction: true,
};
