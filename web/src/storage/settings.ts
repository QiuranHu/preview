import { AppLanguage, DEFAULT_SETTINGS, PreviewSettings } from './types';

const STORAGE_KEY = 'preview_web_settings_v1';

export function loadSettings(): PreviewSettings {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_SETTINGS;
    const parsed = JSON.parse(raw) as Partial<PreviewSettings>;
    return {
      ...DEFAULT_SETTINGS,
      ...parsed,
      startupHomeTab: parsed.startupHomeTab === 'on_device' ? 'on_device' : 'recents',
    };
  } catch {
    return DEFAULT_SETTINGS;
  }
}

export function saveSettings(next: PreviewSettings): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
  } catch {
    // ignore quota errors
  }
}

export interface PreviewStrings {
  isEn: boolean;
  appName: string;
  locations: string;
  documentsGroup: string;
  recents: string;
  onDevice: string;
  openDocument: string;
  settings: string;
  previewSettings: string;
  search: string;
  searchInDoc: string;
  sortRecent: string;
  sortName: string;
  sortSize: string;
  noDocuments: string;
  noDocumentsHint: string;
  openPdf: string;
  removeFromRecents: string;
  pdfKind: string;
  colName: string;
  colKind: string;
  colPages: string;
  colSize: string;
  today: string;
  yesterday: string;
  thumbnails: string;
  toc: string;
  bookmarks: string;
  noToc: string;
  noBookmarks: string;
  continuousScroll: string;
  singlePage: string;
  twoPages: string;
  inspector: string;
  markup: string;
  highlight: string;
  inkPen: string;
  undo: string;
  clearPageInk: string;
  darkPdfInvert: string;
  appearance: string;
  system: string;
  light: string;
  dark: string;
  language: string;
  readingProgressBar: string;
  startupDefaultView: string;
  showSidebarOnLaunch: string;
  tapFullScreen: string;
  uiFontSize: string;
  liquidRefraction: string;
  pickLocalFolder: string;
  localFolderHint: string;
  localFolderUnsupported: string;
  upFolder: string;
  emptyFolder: string;
  done: string;
  pagesLabel: (count: number) => string;
}

export function getStrings(lang: AppLanguage): PreviewStrings {
  const isEn =
    lang === 'en' ||
    (lang === 'system' && typeof navigator !== 'undefined' && !navigator.language.toLowerCase().startsWith('zh'));

  if (isEn) {
    return {
      isEn: true,
      appName: 'Preview',
      locations: 'Locations',
      documentsGroup: 'Documents',
      recents: 'Recents',
      onDevice: 'On This Device',
      openDocument: 'Open PDF…',
      settings: 'Settings',
      previewSettings: 'Preview Settings',
      search: 'Search',
      searchInDoc: 'Find in document…',
      sortRecent: 'Sort by Date Opened',
      sortName: 'Sort by Name',
      sortSize: 'Sort by Size',
      noDocuments: 'No Documents',
      noDocumentsHint: 'Open or drag & drop a PDF document anywhere to start reading',
      openPdf: 'Open PDF',
      removeFromRecents: 'Remove from Recents',
      pdfKind: 'PDF Document',
      colName: 'Name',
      colKind: 'Kind',
      colPages: 'Pages',
      colSize: 'Size',
      today: 'Today',
      yesterday: 'Yesterday',
      thumbnails: 'Thumbnails',
      toc: 'Contents',
      bookmarks: 'Bookmarks',
      noToc: 'No Table of Contents',
      noBookmarks: 'No bookmarks yet. Tap the bookmark button to save a page.',
      continuousScroll: 'Continuous Scroll',
      singlePage: 'Single Page',
      twoPages: 'Two Pages',
      inspector: 'Inspector',
      markup: 'Markup',
      highlight: 'Highlight',
      inkPen: 'Pen',
      undo: 'Undo',
      clearPageInk: 'Clear Page',
      darkPdfInvert: 'Dark Mode Page Invert',
      appearance: 'Appearance',
      system: 'System',
      light: 'Light',
      dark: 'Dark',
      language: 'Language',
      readingProgressBar: 'Reading Progress Bar',
      startupDefaultView: 'Default Launch View',
      showSidebarOnLaunch: 'Show Sidebar on Launch',
      tapFullScreen: 'Tap to Enter Full Screen',
      uiFontSize: 'Interface Text Size',
      liquidRefraction: 'SDF Optical Refraction',
      pickLocalFolder: 'Choose Local Folder',
      localFolderHint: 'Select a local folder on this computer to browse and open PDFs directly (powered by File System Access API).',
      localFolderUnsupported: 'Your browser does not support direct local folder browsing. You can still open or drag & drop PDF files directly.',
      upFolder: 'Up',
      emptyFolder: 'No PDF documents in this folder',
      done: 'Done',
      pagesLabel: (n) => (n === 1 ? '1 page' : `${n} pages`),
    };
  }

  return {
    isEn: false,
    appName: '预览',
    locations: '位置',
    documentsGroup: '文稿',
    recents: '最近项目',
    onDevice: '此设备',
    openDocument: '打开 PDF 文稿',
    settings: '设置',
    previewSettings: '预览设置',
    search: '搜索',
    searchInDoc: '在文稿中查找…',
    sortRecent: '按最近打开排序',
    sortName: '按名称排序',
    sortSize: '按文件大小排序',
    noDocuments: '暂无文稿',
    noDocumentsHint: '打开 PDF 文稿，或直接将 PDF 拖入窗口即可开始阅读',
    openPdf: '打开 PDF',
    removeFromRecents: '从最近项目中移除',
    pdfKind: 'PDF 文稿',
    colName: '名称',
    colKind: '种类',
    colPages: '页数',
    colSize: '大小',
    today: '今天',
    yesterday: '昨天',
    thumbnails: '缩略图',
    toc: '目录',
    bookmarks: '书签',
    noToc: '此文稿无目录',
    noBookmarks: '暂无书签，点击顶部书签图标即可收藏当前页。',
    continuousScroll: '连续滚动',
    singlePage: '单页',
    twoPages: '双页并排',
    inspector: '检查器',
    markup: '标记',
    highlight: '高亮荧光笔',
    inkPen: '自由画笔',
    undo: '撤销',
    clearPageInk: '清空本页',
    darkPdfInvert: '深色模式页面反色',
    appearance: '外观模式',
    system: '跟随系统',
    light: '浅色',
    dark: '深色',
    language: '界面语言',
    readingProgressBar: '封面阅读进度条',
    startupDefaultView: '启动默认页面',
    showSidebarOnLaunch: '启动时展开首页侧边栏',
    tapFullScreen: '单击页面切换沉浸全屏',
    uiFontSize: '界面文字大小',
    liquidRefraction: 'SDF 光学曲边折射',
    pickLocalFolder: '选择本地文件夹',
    localFolderHint: '授权选择一个本机文件夹，即可像桌面版一样浏览并打开其中的 PDF 文稿。',
    localFolderUnsupported: '当前浏览器不支持直接访问本地目录，你可以直接点击「打开 PDF」或拖拽文件到窗口中。',
    upFolder: '上一级',
    emptyFolder: '当前文件夹内没有 PDF 文稿',
    done: '完成',
    pagesLabel: (n) => `${n} 页`,
  };
}
