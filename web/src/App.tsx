import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { AppleText, LiquidGlassColors, LiquidGlassPanel } from './liquidglass';
import { LibraryView } from './components/LibraryView';
import { ReaderView } from './components/ReaderView';
import { SettingsView } from './components/SettingsView';
import { importPdfFile } from './storage/pdfImporter';
import { deleteBookById, listAllBooks } from './storage/previewDb';
import { getStrings, loadSettings, saveSettings } from './storage/settings';
import { BookMeta, LibrarySection, PreviewSettings } from './storage/types';
import './preview.css';

// Eagerly kick off IndexedDB book listing at module load time so data is ready as soon as the app opens.
const initialBooksPromise: Promise<BookMeta[]> =
  typeof indexedDB !== 'undefined' ? listAllBooks().catch(() => []) : Promise.resolve([]);

export const App: React.FC = () => {
  const [settings, setSettings] = useState<PreviewSettings>(() => loadSettings());
  const [systemDark, setSystemDark] = useState<boolean>(() =>
    typeof window !== 'undefined' ? window.matchMedia('(prefers-color-scheme: dark)').matches : false,
  );
  const [isWide, setIsWide] = useState<boolean>(() =>
    typeof window !== 'undefined' ? window.innerWidth >= 840 : true,
  );

  const [books, setBooks] = useState<BookMeta[]>([]);
  const [isLibraryLoaded, setIsLibraryLoaded] = useState<boolean>(false);
  const [section, setSection] = useState<LibrarySection>(() => loadSettings().startupHomeTab);
  const [activeBookId, setActiveBookId] = useState<string | null>(null);
  const [showSettings, setShowSettings] = useState(false);
  const [isImporting, setIsImporting] = useState(false);
  const [isDragOver, setIsDragOver] = useState(false);

  const darkTheme = settings.theme === 'dark' || (settings.theme === 'system' && systemDark);
  const strings = useMemo(() => getStrings(settings.language), [settings.language]);

  useEffect(() => {
    let cancelled = false;
    initialBooksPromise
      .then((loaded) => {
        if (cancelled) return;
        setBooks((prev) => {
          if (prev.length === 0) return loaded;
          const prevIds = new Set(prev.map((b) => b.id));
          return [...prev, ...loaded.filter((b) => !prevIds.has(b.id))];
        });
      })
      .finally(() => {
        if (!cancelled) setIsLibraryLoaded(true);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    const onChange = (e: MediaQueryListEvent) => setSystemDark(e.matches);
    mq.addEventListener('change', onChange);
    return () => mq.removeEventListener('change', onChange);
  }, []);

  useEffect(() => {
    const onResize = () => setIsWide(window.innerWidth >= 840);
    window.addEventListener('resize', onResize);
    return () => window.removeEventListener('resize', onResize);
  }, []);

  const updateSettings = useCallback((patch: Partial<PreviewSettings>) => {
    setSettings((prev) => {
      const next = { ...prev, ...patch };
      saveSettings(next);
      return next;
    });
  }, []);

  const handleImportFiles = useCallback(async (files: FileList | File[]) => {
    const pdfFiles = Array.from(files).filter(
      (f) => f.type === 'application/pdf' || f.name.toLowerCase().endsWith('.pdf'),
    );
    if (pdfFiles.length === 0) return;

    setIsImporting(true);
    try {
      let lastImported: BookMeta | null = null;
      for (const file of pdfFiles) {
        const meta = await importPdfFile(file);
        lastImported = meta;
        setBooks((prev) => [meta, ...prev.filter((b) => b.id !== meta.id)]);
      }
      if (lastImported && pdfFiles.length === 1) {
        setActiveBookId(lastImported.id);
      }
    } finally {
      setIsImporting(false);
    }
  }, []);

  const handleBookMutated = useCallback((updated: BookMeta) => {
    setBooks((prev) => prev.map((b) => (b.id === updated.id ? updated : b)));
  }, []);

  const handleDeleteBook = useCallback(async (id: string) => {
    await deleteBookById(id);
    setBooks((prev) => prev.filter((b) => b.id !== id));
    setActiveBookId((cur) => (cur === id ? null : cur));
  }, []);

  const activeBook = useMemo(() => books.find((b) => b.id === activeBookId) ?? null, [books, activeBookId]);

  const themeVars = useMemo(
    () =>
      ({
        '--pv-sidebar-bg': darkTheme ? '#1E1E20' : '#F3F3F5',
        '--pv-sidebar-hover': darkTheme ? 'rgba(255,255,255,0.07)' : 'rgba(0,0,0,0.045)',
        '--pv-sidebar-active': darkTheme ? 'rgba(255,255,255,0.14)' : 'rgba(0,0,0,0.078)',
        '--pv-sidebar-active-shadow': 'none',
        '--pv-divider': darkTheme ? LiquidGlassColors.dividerDark : LiquidGlassColors.dividerLight,
        '--pv-text-primary': darkTheme ? LiquidGlassColors.textPrimaryDark : LiquidGlassColors.textPrimaryLight,
        '--pv-paper-border': darkTheme ? 'rgba(255,255,255,0.16)' : 'rgba(0,0,0,0.10)',
        '--pv-paper-shadow': darkTheme ? 'rgba(0,0,0,0.44)' : 'rgba(0,0,0,0.09)',
        '--pv-paper-shadow-hover': darkTheme ? 'rgba(0,0,0,0.58)' : 'rgba(0,0,0,0.15)',
        '--pv-row-hover': darkTheme ? 'rgba(255,255,255,0.08)' : 'rgba(0,0,0,0.045)',
        '--pv-card-bg': darkTheme ? '#232326' : '#FFFFFF',
        '--pv-card-border': darkTheme ? 'rgba(255,255,255,0.10)' : 'rgba(0,0,0,0.07)',
        '--pv-placeholder': darkTheme ? 'rgba(235,235,245,0.54)' : 'rgba(60,60,67,0.56)',
      }) as React.CSSProperties,
    [darkTheme],
  );

  return (
    <div
      style={{
        ...themeVars,
        width: '100%',
        height: '100%',
        zoom: settings.uiFontScale,
      }}
      onDragOver={(e) => {
        e.preventDefault();
        if (!isDragOver) setIsDragOver(true);
      }}
      onDragLeave={(e) => {
        if (e.currentTarget === e.target) setIsDragOver(false);
      }}
      onDrop={(e) => {
        e.preventDefault();
        setIsDragOver(false);
        if (e.dataTransfer.files && e.dataTransfer.files.length > 0) {
          handleImportFiles(e.dataTransfer.files);
        }
      }}
    >
      {activeBook ? (
        <ReaderView
          book={activeBook}
          settings={settings}
          strings={strings}
          darkTheme={darkTheme}
          isWide={isWide}
          onUpdateSettings={updateSettings}
          onBookMutated={handleBookMutated}
          onExit={() => setActiveBookId(null)}
        />
      ) : (
        <LibraryView
          books={books}
          isLibraryLoaded={isLibraryLoaded}
          settings={settings}
          strings={strings}
          darkTheme={darkTheme}
          isWide={isWide}
          isImporting={isImporting}
          section={section}
          onSelectSection={setSection}
          onOpenBook={(book) => setActiveBookId(book.id)}
          onImportFiles={handleImportFiles}
          onDeleteBook={handleDeleteBook}
          onOpenSettings={() => setShowSettings(true)}
        />
      )}

      {showSettings && (
        <SettingsView
          settings={settings}
          strings={strings}
          darkTheme={darkTheme}
          onUpdate={updateSettings}
          onBack={() => setShowSettings(false)}
        />
      )}

      {isDragOver && (
        <div className="pv-drop-overlay">
          <LiquidGlassPanel darkTheme={darkTheme} cornerRadius={24} style={{ padding: '26px 36px' }}>
            <AppleText size={17} weight={600} color={darkTheme ? '#FFFFFF' : '#1D1D1F'}>
              {strings.isEn ? 'Drop PDF to open in Preview' : '松开即可在「预览」中打开 PDF'}
            </AppleText>
          </LiquidGlassPanel>
        </div>
      )}
    </div>
  );
};
