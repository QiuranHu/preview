import React, { useMemo, useState } from 'react';
import {
  AppleActionButton,
  AppleHairlineDivider,
  AppleMenuItem,
  AppleProgressBar,
  AppleSpinner,
  AppleText,
  LiquidGlassCircleButton,
  LiquidGlassColors,
  LiquidGlassDropdownMenu,
  LiquidGlassPill,
  LiquidGlassSegmentButton,
  LiquidGlassSidebar,
  LiquidGlassTabBar,
} from '../liquidglass';
import { PreviewStrings } from '../storage/settings';
import { BookMeta, LibrarySection, LibrarySort, PreviewSettings } from '../storage/types';
import {
  ClockIcon,
  CloseIcon,
  DeviceIcon,
  DocIcon,
  FinderFolderColorIcon,
  FinderPdfColorIcon,
  FolderIcon,
  GearIcon,
  GridIcon,
  ListIcon,
  PlusIcon,
  PreviewBrandIcon,
  SearchIcon,
  SidebarLeftIcon,
  SortIcon,
  TabClockIcon,
  TabDeviceIcon,
  TrashIcon,
} from './Icons';

interface LocalFsEntry {
  name: string;
  kind: 'file' | 'directory';
  handle: FileSystemHandle;
  sizeBytes?: number;
}

interface LibraryViewProps {
  books: BookMeta[];
  isLibraryLoaded: boolean;
  settings: PreviewSettings;
  strings: PreviewStrings;
  darkTheme: boolean;
  isWide: boolean;
  isImporting: boolean;
  section: LibrarySection;
  onSelectSection: (section: LibrarySection) => void;
  onOpenBook: (book: BookMeta) => void;
  onImportFiles: (files: FileList | File[]) => void;
  onDeleteBook: (id: string) => void;
  onOpenSettings: () => void;
}

declare global {
  interface Window {
    showDirectoryPicker?: () => Promise<FileSystemDirectoryHandle>;
  }
}

export const LibraryView: React.FC<LibraryViewProps> = ({
  books,
  isLibraryLoaded,
  settings,
  strings: s,
  darkTheme,
  isWide,
  isImporting,
  section,
  onSelectSection,
  onOpenBook,
  onImportFiles,
  onDeleteBook,
  onOpenSettings,
}) => {
  const [sidebarOpen, setSidebarOpen] = useState(settings.homeSidebarDefaultOpen);
  const [isGridView, setIsGridView] = useState(true);
  const [sort, setSort] = useState<LibrarySort>('recent');
  const [searchQuery, setSearchQuery] = useState('');
  const [mobileSearchOpen, setMobileSearchOpen] = useState(false);
  const [sortMenuOpen, setSortMenuOpen] = useState(false);
  const [contextBookId, setContextBookId] = useState<string | null>(null);

  // "On This Device" local directory browser state (File System Access API)
  const [dirStack, setDirStack] = useState<FileSystemDirectoryHandle[]>([]);
  const [localEntries, setLocalEntries] = useState<LocalFsEntry[]>([]);
  const [localLoading, setLocalLoading] = useState(false);

  const primaryText = darkTheme ? LiquidGlassColors.textPrimaryDark : LiquidGlassColors.textPrimaryLight;
  const secondaryText = darkTheme ? LiquidGlassColors.textSecondaryDark : LiquidGlassColors.textSecondaryLight;
  const showDockedSidebar = isWide && sidebarOpen;
  const supportsDirectoryPicker = typeof window !== 'undefined' && typeof window.showDirectoryPicker === 'function';

  const filteredBooks = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const base = q ? books.filter((b) => b.title.toLowerCase().includes(q)) : books;
    return [...base].sort((a, b) => {
      if (sort === 'title') return a.title.localeCompare(b.title);
      if (sort === 'size') return b.fileSizeBytes - a.fileSizeBytes;
      return b.lastOpenedAt - a.lastOpenedAt;
    });
  }, [books, searchQuery, sort]);

  const filteredLocalEntries = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const base = q ? localEntries.filter((e) => e.name.toLowerCase().includes(q)) : localEntries;
    return [...base].sort((a, b) => {
      if (a.kind !== b.kind) return a.kind === 'directory' ? -1 : 1;
      if (sort === 'size') return (b.sizeBytes ?? 0) - (a.sizeBytes ?? 0);
      return a.name.localeCompare(b.name);
    });
  }, [localEntries, searchQuery, sort]);

  const loadDirectoryEntries = async (dirHandle: FileSystemDirectoryHandle) => {
    setLocalLoading(true);
    try {
      const items: LocalFsEntry[] = [];
      const iterable = dirHandle as unknown as {
        values(): AsyncIterableIterator<FileSystemHandle>;
      };
      for await (const entry of iterable.values()) {
        if (entry.name.startsWith('.')) continue;
        if (entry.kind === 'directory') {
          items.push({ name: entry.name, kind: 'directory', handle: entry });
        } else if (entry.kind === 'file' && entry.name.toLowerCase().endsWith('.pdf')) {
          let sizeBytes = 0;
          try {
            const f = await (entry as FileSystemFileHandle).getFile();
            sizeBytes = f.size;
          } catch {
            // ignore stat errors
          }
          items.push({ name: entry.name, kind: 'file', handle: entry, sizeBytes });
        }
      }
      setLocalEntries(items);
    } finally {
      setLocalLoading(false);
    }
  };

  const handlePickLocalFolder = async () => {
    if (!window.showDirectoryPicker) return;
    try {
      const rootHandle = await window.showDirectoryPicker();
      setDirStack([rootHandle]);
      await loadDirectoryEntries(rootHandle);
    } catch {
      // User cancelled picker
    }
  };

  const handleEnterLocalDir = async (dirHandle: FileSystemDirectoryHandle) => {
    setDirStack((prev) => [...prev, dirHandle]);
    await loadDirectoryEntries(dirHandle);
  };

  const handleLocalUp = async () => {
    if (dirStack.length <= 1) return;
    const nextStack = dirStack.slice(0, -1);
    setDirStack(nextStack);
    await loadDirectoryEntries(nextStack[nextStack.length - 1]);
  };

  const handleOpenLocalPdf = async (fileHandle: FileSystemFileHandle) => {
    const file = await fileHandle.getFile();
    onImportFiles([file]);
  };

  const triggerFilePicker = () => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'application/pdf,.pdf';
    input.multiple = true;
    input.onchange = () => {
      if (input.files && input.files.length > 0) {
        onImportFiles(input.files);
      }
    };
    input.click();
  };

  const sectionTitle = section === 'recents' ? s.recents : s.onDevice;

  return (
    <div
      className="pv-app"
      style={{
        background: darkTheme ? '#1C1C1E' : '#FFFFFF',
      }}
    >
      {/* Floating macOS 26 Tahoe Rounded Liquid Glass Sidebar */}
      {showDockedSidebar && (
        <div className="pv-sidebar-slot">
          <LiquidGlassSidebar
            darkTheme={darkTheme}
            width={204}
            cornerRadius={20}
            enableRefraction={settings.enableRefraction}
          >
            {/* Sidebar top header */}
            <div
              style={{
                height: '54px',
                padding: '8px 10px 0 14px',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                flexShrink: 0,
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <PreviewBrandIcon size={28} />
                <AppleText size={14.5} weight={600} color={primaryText}>
                  {s.appName}
                </AppleText>
              </div>
              <LiquidGlassCircleButton
                darkTheme={darkTheme}
                size={34}
                enableRefraction={settings.enableRefraction}
                title={s.isEn ? 'Hide Sidebar' : '隐藏侧边栏'}
                onClick={() => setSidebarOpen(false)}
              >
                <SidebarLeftIcon size={17} color={primaryText} />
              </LiquidGlassCircleButton>
            </div>

            <div style={{ flex: 1, padding: '12px 10px 14px', display: 'flex', flexDirection: 'column', gap: '2px' }}>
              <div style={{ padding: '4px 10px 4px' }}>
                <AppleText size={11.5} weight={600} color={secondaryText}>
                  {s.locations}
                </AppleText>
              </div>
              <button
                type="button"
                className={`pv-sidebar-row ${section === 'recents' ? 'pv-active' : ''}`}
                onClick={() => onSelectSection('recents')}
              >
                <ClockIcon size={18} color={section === 'recents' ? primaryText : secondaryText} />
                <span>{s.recents}</span>
              </button>
              <button
                type="button"
                className={`pv-sidebar-row ${section === 'on_device' ? 'pv-active' : ''}`}
                onClick={() => onSelectSection('on_device')}
              >
                <DeviceIcon size={18} color={section === 'on_device' ? primaryText : secondaryText} />
                <span>{s.onDevice}</span>
              </button>

              <div style={{ height: '16px' }} />
              <div style={{ padding: '4px 10px 4px' }}>
                <AppleText size={11.5} weight={600} color={secondaryText}>
                  {s.documentsGroup}
                </AppleText>
              </div>
              <button type="button" className="pv-sidebar-row" onClick={triggerFilePicker}>
                <DocIcon size={18} color={secondaryText} />
                <span>{s.openDocument}</span>
              </button>
            </div>
          </LiquidGlassSidebar>
        </div>
      )}

      {/* Main Document Browser Canvas */}
      <div style={{ flex: 1, display: 'flex', flexDirection: 'column', height: '100%', position: 'relative', minWidth: 0 }}>
        {/* Truly Floating macOS 26 Liquid Glass Top Toolbar */}
        <header
          style={{
            position: 'absolute',
            top: 0,
            left: 0,
            right: 0,
            zIndex: 30,
            height: '62px',
            padding: isWide ? '12px 18px 0' : '12px 14px 0',
            display: 'flex',
            alignItems: 'center',
            gap: '10px',
            pointerEvents: 'none',
          }}
        >
          <div
            aria-hidden="true"
            style={{
              position: 'absolute',
              top: 0,
              left: 0,
              right: 0,
              height: '84px',
              backdropFilter: 'blur(22px) saturate(165%)',
              WebkitBackdropFilter: 'blur(22px) saturate(165%)',
              maskImage: 'linear-gradient(180deg, #000 0%, #000 58%, rgba(0, 0, 0, 0.48) 78%, transparent 100%)',
              WebkitMaskImage: 'linear-gradient(180deg, #000 0%, #000 58%, rgba(0, 0, 0, 0.48) 78%, transparent 100%)',
              pointerEvents: 'none',
              zIndex: 0,
            }}
          />
          <div
            aria-hidden="true"
            style={{
              position: 'absolute',
              top: 0,
              left: 0,
              right: 0,
              height: '84px',
              background: darkTheme
                ? 'linear-gradient(180deg, rgba(28, 28, 30, 0.96) 0%, rgba(28, 28, 30, 0.88) 54%, rgba(28, 28, 30, 0.44) 78%, rgba(28, 28, 30, 0) 100%)'
                : 'linear-gradient(180deg, rgba(255, 255, 255, 0.96) 0%, rgba(255, 255, 255, 0.88) 54%, rgba(255, 255, 255, 0.44) 78%, rgba(255, 255, 255, 0) 100%)',
              pointerEvents: 'none',
              zIndex: 0,
            }}
          />
          <div style={{ position: 'relative', zIndex: 1, display: 'flex', alignItems: 'center', gap: '10px', pointerEvents: 'auto' }}>
          {isWide ? (
            <>
              {!sidebarOpen && (
                <LiquidGlassCircleButton
                  darkTheme={darkTheme}
                  size={36}
                  enableRefraction={settings.enableRefraction}
                  title={s.isEn ? 'Show Sidebar' : '显示侧边栏'}
                  onClick={() => setSidebarOpen(true)}
                >
                  <SidebarLeftIcon size={17} color={primaryText} />
                </LiquidGlassCircleButton>
              )}
              <AppleText size={16} weight={700} color={primaryText} style={{ letterSpacing: '-0.02em' }}>
                {sectionTitle}
              </AppleText>
            </>
          ) : !mobileSearchOpen && !searchQuery ? (
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <PreviewBrandIcon size={28} />
              <AppleText size={16} weight={600} color={primaryText}>
                {s.appName}
              </AppleText>
            </div>
          ) : null}
          </div>

          {!isWide && (mobileSearchOpen || searchQuery) ? (
            <div style={{ position: 'relative', zIndex: 1, flex: 1, pointerEvents: 'auto' }}>
              <LiquidGlassPill
                darkTheme={darkTheme}
                height={36}
                horizontalPadding={11}
                enableRefraction={settings.enableRefraction}
                style={{ width: '100%' }}
              >
                <div style={{ display: 'flex', alignItems: 'center', gap: '6px', width: '100%' }}>
                  <SearchIcon size={15} color={secondaryText} />
                  <input
                    type="text"
                    autoFocus
                    className="pv-search-input"
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                    placeholder={s.search}
                    style={{
                      flex: 1,
                      border: 'none',
                      outline: 'none',
                      background: 'transparent',
                      color: primaryText,
                      fontSize: '13.5px',
                      minWidth: 0,
                    }}
                  />
                  <button
                    type="button"
                    aria-label={s.isEn ? 'Close Search' : '关闭搜索'}
                    onClick={() => {
                      setSearchQuery('');
                      setMobileSearchOpen(false);
                    }}
                    style={{ border: 'none', background: 'transparent', cursor: 'pointer', display: 'inline-flex', padding: 0 }}
                  >
                    <CloseIcon size={14} color={secondaryText} />
                  </button>
                </div>
              </LiquidGlassPill>
            </div>
          ) : (
            <div style={{ flex: 1 }} />
          )}

          {(isWide || (!mobileSearchOpen && !searchQuery)) && (
          <div style={{ position: 'relative', zIndex: 1, display: 'flex', alignItems: 'center', gap: '8px', pointerEvents: 'auto' }}>
          {!isWide && (
            <LiquidGlassCircleButton
              darkTheme={darkTheme}
              size={36}
              enableRefraction={settings.enableRefraction}
              title={s.search}
              onClick={() => setMobileSearchOpen(true)}
            >
              <SearchIcon size={15} color={primaryText} />
            </LiquidGlassCircleButton>
          )}
          {/* Sliding Liquid Glass Grid / List Toggle Pill */}
          <LiquidGlassPill
            darkTheme={darkTheme}
            height={36}
            horizontalPadding={3}
            enableRefraction={settings.enableRefraction}
          >
            <div style={{ position: 'relative', display: 'flex', width: '72px', height: '30px', alignItems: 'center' }}>
              <div
                style={{
                  position: 'absolute',
                  top: 0,
                  left: 0,
                  width: '36px',
                  height: '30px',
                  borderRadius: '999px',
                  background: darkTheme ? 'rgba(255, 255, 255, 0.22)' : 'rgba(0, 0, 0, 0.075)',
                  transform: `translateX(${isGridView ? 0 : 36}px)`,
                  transition: 'transform 340ms var(--lg-spring)',
                  pointerEvents: 'none',
                }}
              />
              <button
                type="button"
                title={s.isEn ? 'Icon View' : '图标视图'}
                aria-label={s.isEn ? 'Icon View' : '图标视图'}
                onClick={() => setIsGridView(true)}
                style={{
                  position: 'relative',
                  zIndex: 1,
                  flex: 1,
                  height: '100%',
                  border: 'none',
                  outline: 'none',
                  background: 'transparent',
                  cursor: 'pointer',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                }}
              >
                <GridIcon size={17} color={isGridView ? primaryText : secondaryText} />
              </button>
              <button
                type="button"
                title={s.isEn ? 'List View' : '列表视图'}
                aria-label={s.isEn ? 'List View' : '列表视图'}
                onClick={() => setIsGridView(false)}
                style={{
                  position: 'relative',
                  zIndex: 1,
                  flex: 1,
                  height: '100%',
                  border: 'none',
                  outline: 'none',
                  background: 'transparent',
                  cursor: 'pointer',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                }}
              >
                <ListIcon size={17} color={!isGridView ? primaryText : secondaryText} />
              </button>
            </div>
          </LiquidGlassPill>

          {/* Unified macOS 27 Liquid Glass Action Capsule: [ Sort  +  Settings ] (clean peer spacing without divider bars) */}
          <div style={{ position: 'relative' }}>
            <LiquidGlassPill
              darkTheme={darkTheme}
              height={36}
              horizontalPadding={4}
              enableRefraction={settings.enableRefraction}
            >
              <LiquidGlassSegmentButton
                darkTheme={darkTheme}
                selected={sortMenuOpen}
                horizontalPadding={6}
                title={s.isEn ? 'Sort' : '排序'}
                onClick={() => setSortMenuOpen((v) => !v)}
              >
                <SortIcon size={17} color={primaryText} />
              </LiquidGlassSegmentButton>
              <LiquidGlassSegmentButton
                darkTheme={darkTheme}
                horizontalPadding={6}
                title={s.openDocument}
                onClick={triggerFilePicker}
              >
                {isImporting ? <AppleSpinner size={16} color={LiquidGlassColors.appleBlue} /> : <PlusIcon size={16} color={primaryText} />}
              </LiquidGlassSegmentButton>
              <LiquidGlassSegmentButton
                darkTheme={darkTheme}
                horizontalPadding={6}
                title={s.settings}
                onClick={onOpenSettings}
              >
                <GearIcon size={17} color={primaryText} />
              </LiquidGlassSegmentButton>
            </LiquidGlassPill>
            <LiquidGlassDropdownMenu
              expanded={sortMenuOpen}
              onDismiss={() => setSortMenuOpen(false)}
              darkTheme={darkTheme}
              align="left"
              topOffset={42}
            >
              <AppleMenuItem
                text={s.sortRecent}
                checked={sort === 'recent'}
                reserveCheckSlot
                darkTheme={darkTheme}
                onClick={() => {
                  setSort('recent');
                  setSortMenuOpen(false);
                }}
              />
              <AppleMenuItem
                text={s.sortName}
                checked={sort === 'title'}
                reserveCheckSlot
                darkTheme={darkTheme}
                onClick={() => {
                  setSort('title');
                  setSortMenuOpen(false);
                }}
              />
              <AppleMenuItem
                text={s.sortSize}
                checked={sort === 'size'}
                reserveCheckSlot
                darkTheme={darkTheme}
                onClick={() => {
                  setSort('size');
                  setSortMenuOpen(false);
                }}
              />
            </LiquidGlassDropdownMenu>
          </div>

          {/* Wide Search Pill */}
          {isWide && (
            <LiquidGlassPill
              darkTheme={darkTheme}
              height={36}
              horizontalPadding={11}
              enableRefraction={settings.enableRefraction}
              style={{ width: 'clamp(160px, 20vw, 232px)' }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '6px', width: '100%' }}>
                <SearchIcon size={15} color={secondaryText} />
                <input
                  type="text"
                  className="pv-search-input"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder={s.search}
                  style={{
                    flex: 1,
                    border: 'none',
                    outline: 'none',
                    background: 'transparent',
                    color: primaryText,
                    fontSize: '13px',
                    minWidth: 0,
                  }}
                />
                {searchQuery && (
                  <button
                    type="button"
                    onClick={() => setSearchQuery('')}
                    style={{ border: 'none', background: 'transparent', cursor: 'pointer', display: 'inline-flex', padding: 0 }}
                  >
                    <CloseIcon size={14} color={secondaryText} />
                  </button>
                )}
              </div>
            </LiquidGlassPill>
          )}
          </div>
          )}
        </header>

        {/* Scrollable Content (scrolls right underneath the floating Liquid Glass toolbar!) */}
        <div
          style={{
            flex: 1,
            overflowY: 'auto',
            padding: isWide ? '76px 30px 44px' : '70px 20px 104px',
          }}
        >
          {!isWide && (
            <div style={{ marginBottom: '16px' }}>
              <AppleText size={29} weight={700} color={primaryText} style={{ letterSpacing: '-0.02em' }}>
                {sectionTitle}
              </AppleText>
            </div>
          )}

          {section === 'on_device' ? (
            /* On This Device — Local Directory Browser */
            <div>
              {dirStack.length === 0 ? (
                <div
                  style={{
                    minHeight: '55vh',
                    display: 'flex',
                    flexDirection: 'column',
                    alignItems: 'center',
                    justifyContent: 'center',
                    textAlign: 'center',
                    gap: '12px',
                    maxWidth: '480px',
                    margin: '0 auto',
                  }}
                >
                  <FolderIcon size={52} color={secondaryText} />
                  <AppleText size={18} weight={600} color={primaryText}>
                    {s.onDevice}
                  </AppleText>
                  <AppleText size={13.5} color={secondaryText} lineHeight={20}>
                    {supportsDirectoryPicker ? s.localFolderHint : s.localFolderUnsupported}
                  </AppleText>
                  <div style={{ display: 'flex', gap: '10px', marginTop: '6px' }}>
                    {supportsDirectoryPicker && (
                      <AppleActionButton text={s.pickLocalFolder} primary onClick={handlePickLocalFolder} />
                    )}
                    <AppleActionButton text={s.openPdf} darkTheme={darkTheme} onClick={triggerFilePicker} />
                  </div>
                </div>
              ) : (
                <div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '10px', marginBottom: '16px', flexWrap: 'wrap' }}>
                    {dirStack.length > 1 && (
                      <AppleActionButton text={`← ${s.upFolder}`} darkTheme={darkTheme} onClick={handleLocalUp} />
                    )}
                    <AppleText size={13.5} weight={600} color={secondaryText}>
                      {dirStack.map((d) => d.name).join(' / ')}
                    </AppleText>
                    <div style={{ flex: 1 }} />
                    <AppleActionButton text={s.pickLocalFolder} darkTheme={darkTheme} onClick={handlePickLocalFolder} />
                  </div>

                  {localLoading ? (
                    <div style={{ display: 'flex', justifyContent: 'center', padding: '60px 0' }}>
                      <AppleSpinner size={26} color={secondaryText} />
                    </div>
                  ) : filteredLocalEntries.length === 0 ? (
                    <div style={{ textAlign: 'center', padding: '64px 0' }}>
                      <AppleText size={14} color={secondaryText}>{s.emptyFolder}</AppleText>
                    </div>
                  ) : (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '2px' }}>
                      {filteredLocalEntries.map((entry) => (
                        <button
                          key={entry.name}
                          type="button"
                          className="pv-list-row"
                          onClick={() => {
                            if (entry.kind === 'directory') {
                              handleEnterLocalDir(entry.handle as FileSystemDirectoryHandle);
                            } else {
                              handleOpenLocalPdf(entry.handle as FileSystemFileHandle);
                            }
                          }}
                        >
                          <span style={{ display: 'inline-flex', width: 28, alignItems: 'center', justifyContent: 'center', marginRight: 10 }}>
                            {entry.kind === 'directory' ? (
                              <FinderFolderColorIcon size={24} />
                            ) : (
                              <FinderPdfColorIcon size={24} />
                            )}
                          </span>
                          <AppleText size={14} weight={500} color={primaryText} truncate style={{ flex: 1 }}>
                            {entry.name}
                          </AppleText>
                          {entry.kind === 'file' && entry.sizeBytes ? (
                            <AppleText size={12.5} color={secondaryText} tabularNums>
                              {formatBytes(entry.sizeBytes)}
                            </AppleText>
                          ) : null}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </div>
          ) : !isLibraryLoaded && filteredBooks.length === 0 ? (
            /* Initial Library Loading State — avoid flashing empty state before IndexedDB responds */
            <div
              style={{
                minHeight: '60vh',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
              }}
            >
              <AppleSpinner size={24} color={secondaryText} />
            </div>
          ) : filteredBooks.length === 0 && !isImporting ? (
            /* Empty Library View */
            <div
              style={{
                minHeight: '60vh',
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                justifyContent: 'center',
                gap: '10px',
                textAlign: 'center',
              }}
            >
              <DocIcon size={54} color={secondaryText} />
              <AppleText size={19} weight={600} color={primaryText}>
                {s.noDocuments}
              </AppleText>
              <AppleText size={13.5} color={secondaryText}>
                {s.noDocumentsHint}
              </AppleText>
              <div style={{ marginTop: '10px' }}>
                <LiquidGlassPill
                  darkTheme={darkTheme}
                  height={40}
                  horizontalPadding={18}
                  enableRefraction={settings.enableRefraction}
                  onClick={triggerFilePicker}
                  style={{ cursor: 'pointer' }}
                >
                  <PlusIcon size={16} color={LiquidGlassColors.appleBlue} />
                  <span style={{ width: '6px' }} />
                  <AppleText size={14} weight={500} color={LiquidGlassColors.appleBlue}>
                    {s.openPdf}
                  </AppleText>
                </LiquidGlassPill>
              </div>
            </div>
          ) : isGridView ? (
            /* Icon Grid View */
            <div
              style={{
                display: 'grid',
                gridTemplateColumns: isWide ? 'repeat(auto-fill, minmax(168px, 1fr))' : 'repeat(auto-fill, minmax(140px, 1fr))',
                gap: isWide ? '28px' : '20px',
              }}
            >
              {filteredBooks.map((book) => {
                const progress = book.pageCount > 1 && book.lastPageNumber > 1 ? book.lastPageNumber / book.pageCount : 0;
                const dateLabel = formatRelativeDate(book.lastOpenedAt, s.today, s.yesterday, s.isEn);
                return (
                  <div
                    key={book.id}
                    className="pv-book-card"
                    onClick={() => onOpenBook(book)}
                    onContextMenu={(e) => {
                      e.preventDefault();
                      setContextBookId(book.id);
                    }}
                  >
                    <div className="pv-paper-cover">
                      {book.coverDataUrl ? (
                        <img
                          src={book.coverDataUrl}
                          alt={book.title}
                          style={{ width: '100%', height: '100%', objectFit: 'cover', display: 'block' }}
                        />
                      ) : (
                        <div style={{ width: '100%', height: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                          <DocIcon size={40} color="#C7C7CC" />
                        </div>
                      )}
                      {settings.showReadingProgressBar && progress > 0 && (
                        <div style={{ position: 'absolute', left: 0, right: 0, bottom: 0 }}>
                          <AppleProgressBar progress={progress} darkTheme={darkTheme} />
                        </div>
                      )}
                    </div>
                    <div style={{ marginTop: '10px', width: '100%', textAlign: 'center' }}>
                      <AppleText
                        size={13}
                        weight={500}
                        color={primaryText}
                        lineHeight={16.5}
                        style={{
                          display: '-webkit-box',
                          WebkitLineClamp: 2,
                          WebkitBoxOrient: 'vertical',
                          overflow: 'hidden',
                        }}
                      >
                        {book.title}
                      </AppleText>
                    </div>
                    <div style={{ marginTop: '2px', maxWidth: '100%' }}>
                      <AppleText size={11} color={secondaryText} tabularNums truncate>
                        {[
                          dateLabel,
                          book.pageCount > 0
                            ? book.lastPageNumber > 1
                              ? s.isEn
                                ? `p.${book.lastPageNumber}/${book.pageCount}`
                                : `第 ${book.lastPageNumber}/${book.pageCount} 页`
                              : s.pagesLabel(book.pageCount)
                            : '',
                          formatBytes(book.fileSizeBytes),
                        ]
                          .filter(Boolean)
                          .join(' · ')}
                      </AppleText>
                    </div>
                    <LiquidGlassDropdownMenu
                      expanded={contextBookId === book.id}
                      onDismiss={() => setContextBookId(null)}
                      darkTheme={darkTheme}
                      align="center"
                      topOffset={48}
                    >
                      <AppleMenuItem
                        text={s.openDocument}
                        leadingIcon={<DocIcon size={16} color={primaryText} />}
                        darkTheme={darkTheme}
                        onClick={() => {
                          setContextBookId(null);
                          onOpenBook(book);
                        }}
                      />
                      <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '3px 0' }} />
                      <AppleMenuItem
                        text={s.removeFromRecents}
                        leadingIcon={<TrashIcon size={16} color={LiquidGlassColors.destructiveRed} />}
                        destructive
                        darkTheme={darkTheme}
                        onClick={() => {
                          setContextBookId(null);
                          onDeleteBook(book.id);
                        }}
                      />
                    </LiquidGlassDropdownMenu>
                  </div>
                );
              })}
            </div>
          ) : (
            /* Finder List View */
            <div>
              {isWide && (
                <>
                  <div style={{ display: 'flex', alignItems: 'center', padding: '6px 12px' }}>
                    <AppleText size={11.5} weight={600} color={secondaryText} style={{ flex: 1 }}>{s.colName}</AppleText>
                    <AppleText size={11.5} weight={500} color={secondaryText} style={{ width: '110px' }}>{s.colKind}</AppleText>
                    <AppleText size={11.5} weight={500} color={secondaryText} align="right" style={{ width: '110px' }}>{s.colPages}</AppleText>
                    <AppleText size={11.5} weight={500} color={secondaryText} align="right" style={{ width: '90px' }}>{s.colSize}</AppleText>
                    <div style={{ width: '36px' }} />
                  </div>
                  <AppleHairlineDivider darkTheme={darkTheme} />
                </>
              )}
              {filteredBooks.map((book) => (
                <div key={book.id}>
                  <div className="pv-list-row" onClick={() => onOpenBook(book)}>
                    <div
                      style={{
                        width: isWide ? '26px' : '32px',
                        height: isWide ? '34px' : '42px',
                        borderRadius: '4px',
                        overflow: 'hidden',
                        background: '#FFFFFF',
                        border: '0.5px solid rgba(0,0,0,0.16)',
                        flexShrink: 0,
                        marginRight: '12px',
                      }}
                    >
                      {book.coverDataUrl && (
                        <img src={book.coverDataUrl} alt="" style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
                      )}
                    </div>
                    {isWide ? (
                      <>
                        <AppleText size={13.5} weight={500} color={primaryText} truncate style={{ flex: 1, paddingRight: '12px' }}>
                          {book.title}
                        </AppleText>
                        <AppleText size={12.5} color={secondaryText} style={{ width: '110px' }}>
                          {s.pdfKind}
                        </AppleText>
                        <AppleText size={12.5} color={secondaryText} align="right" tabularNums style={{ width: '110px' }}>
                          {book.lastPageNumber > 1
                            ? s.isEn
                              ? `p.${book.lastPageNumber}/${book.pageCount}`
                              : `第 ${book.lastPageNumber}/${book.pageCount} 页`
                            : s.pagesLabel(Math.max(1, book.pageCount))}
                        </AppleText>
                        <AppleText size={12.5} color={secondaryText} align="right" tabularNums style={{ width: '90px' }}>
                          {formatBytes(book.fileSizeBytes)}
                        </AppleText>
                      </>
                    ) : (
                      <div style={{ flex: 1, minWidth: 0 }}>
                        <AppleText size={14.5} weight={500} color={primaryText} truncate>
                          {book.title}
                        </AppleText>
                        <AppleText size={12} color={secondaryText} tabularNums>
                          {`${s.pdfKind} · ${s.pagesLabel(Math.max(1, book.pageCount))} · ${formatBytes(book.fileSizeBytes)}`}
                        </AppleText>
                      </div>
                    )}
                    <button
                      type="button"
                      title={s.removeFromRecents}
                      onClick={(e) => {
                        e.stopPropagation();
                        onDeleteBook(book.id);
                      }}
                      style={{
                        border: 'none',
                        background: 'transparent',
                        cursor: 'pointer',
                        padding: '6px',
                        display: 'inline-flex',
                        marginLeft: '4px',
                        opacity: 0.65,
                      }}
                    >
                      <TrashIcon size={15} color={secondaryText} />
                    </button>
                  </div>
                  <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '0 12px' }} />
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Floating iOS 26 Bottom Tab Bar (narrow / portrait viewports) */}
        {!isWide && (
          <div style={{ position: 'fixed', bottom: '16px', left: '50%', transform: 'translateX(-50%)', zIndex: 40 }}>
            <LiquidGlassTabBar<LibrarySection>
              darkTheme={darkTheme}
              selectedId={section}
              onSelect={onSelectSection}
              tabWidth={108}
              items={[
                { id: 'recents', label: s.recents, icon: <TabClockIcon size={22} /> },
                { id: 'on_device', label: s.onDevice, icon: <TabDeviceIcon size={22} /> },
              ]}
            />
          </div>
        )}
      </div>
    </div>
  );
};

function formatRelativeDate(epochMs: number, today: string, yesterday: string, isEn: boolean): string {
  if (!epochMs) return '';
  const diff = Date.now() - epochMs;
  const dayMs = 24 * 3600 * 1000;
  if (diff < dayMs) return today;
  if (diff < 2 * dayMs) return yesterday;
  const d = new Date(epochMs);
  return isEn
    ? d.toLocaleDateString('en-US', { month: 'short', day: 'numeric' })
    : `${d.getMonth() + 1}月${d.getDate()}日`;
}

function formatBytes(bytes: number): string {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  if (bytes >= 1024) return `${Math.round(bytes / 1024)} KB`;
  if (bytes > 0) return `${bytes} B`;
  return 'PDF';
}
