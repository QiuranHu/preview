import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { PDFDocumentProxy } from 'pdfjs-dist';
import {
  AppleActionButton,
  AppleGlassPopoverPanel,
  AppleHairlineDivider,
  AppleMenuItem,
  AppleModalDialog,
  AppleSegmentedControl,
  AppleSpinner,
  AppleSwitch,
  AppleText,
  AppleTextField,
  LiquidGlassCircleButton,
  LiquidGlassColors,
  LiquidGlassDropdownMenu,
  LiquidGlassPill,
  LiquidGlassPillDivider,
  LiquidGlassSegmentButton,
  LiquidGlassSidebar,
} from '../liquidglass';
import { pdfjsLib } from '../storage/pdfImporter';
import { getStoredBook, updateBookProgress, updateBookStrokes } from '../storage/previewDb';
import { PreviewStrings } from '../storage/settings';
import { BookMeta, InkStroke, MarkupTool, PreviewSettings, SidebarTab, ViewMode } from '../storage/types';
import {
  BookmarkIcon,
  ChevronDownIcon,
  ChevronLeftIcon,
  ChevronRightIcon,
  CloseIcon,
  GridIcon,
  HighlighterIcon,
  InfoIcon,
  ListIcon,
  MarkupTipCircleIcon,
  RotateLeftIcon,
  SearchIcon,
  ShareIcon,
  SidebarLeftIcon,
  ZoomActualIcon,
  ZoomInIcon,
  ZoomOutIcon,
} from './Icons';
import { PdfPageCanvas } from './PdfPageCanvas';

interface TocNode {
  title: string;
  pageNumber: number | null;
  level: number;
}

interface SearchHit {
  pageNumber: number;
  snippet: string;
}

interface ReaderViewProps {
  book: BookMeta;
  settings: PreviewSettings;
  strings: PreviewStrings;
  darkTheme: boolean;
  isWide: boolean;
  onUpdateSettings: (patch: Partial<PreviewSettings>) => void;
  onBookMutated: (updated: BookMeta) => void;
  onExit: () => void;
}

const HIGHLIGHT_COLORS = [
  { id: 'yellow', labelZh: '黄色', labelEn: 'Yellow', hex: '#FFE140' },
  { id: 'green', labelZh: '绿色', labelEn: 'Green', hex: '#64D86B' },
  { id: 'blue', labelZh: '蓝色', labelEn: 'Blue', hex: '#60B8FF' },
  { id: 'pink', labelZh: '粉色', labelEn: 'Pink', hex: '#FF7AA2' },
  { id: 'purple', labelZh: '紫色', labelEn: 'Purple', hex: '#C185FF' },
];

export const ReaderView: React.FC<ReaderViewProps> = ({
  book,
  settings,
  strings: s,
  darkTheme,
  isWide,
  onUpdateSettings,
  onBookMutated,
  onExit,
}) => {
  const [pdfDoc, setPdfDoc] = useState<PDFDocumentProxy | null>(null);
  const [pdfRawBuffer, setPdfRawBuffer] = useState<ArrayBuffer | null>(null);
  const [loading, setLoading] = useState(true);
  const [pageCount, setPageCount] = useState(book.pageCount);
  const [currentPage, setCurrentPage] = useState(Math.max(1, book.lastPageNumber || 1));
  const [viewMode, setViewMode] = useState<ViewMode>('continuous');
  const [zoom, setZoom] = useState(1);
  const [rotation, setRotation] = useState(0);
  const [sidebarOpen, setSidebarOpen] = useState(isWide);
  const [sidebarTab, setSidebarTab] = useState<SidebarTab>('thumbnails');
  const [sidebarFocused, setSidebarFocused] = useState(true);

  // Menus & Dialogs matching native macOS 27 Preview
  const [sidebarMenuOpen, setSidebarMenuOpen] = useState(false);
  const [zoomMenuOpen, setZoomMenuOpen] = useState(false);
  const [highlightMenuOpen, setHighlightMenuOpen] = useState(false);
  const [inspectorOpen, setInspectorOpen] = useState(false);
  const [jumpDialogOpen, setJumpDialogOpen] = useState(false);
  const [jumpInput, setJumpInput] = useState('');
  const [fullScreenChromeHidden, setFullScreenChromeHidden] = useState(false);

  // TOC, Bookmarks, Markup, Search
  const [tocItems, setTocItems] = useState<TocNode[]>([]);
  const [bookmarks, setBookmarks] = useState<number[]>(book.bookmarks ?? []);
  const [strokes, setStrokes] = useState<InkStroke[]>(book.strokes ?? []);
  const [markupBarOpen, setMarkupBarOpen] = useState(false);
  const [markupTool, setMarkupTool] = useState<MarkupTool>('none');
  const [markupColor, setMarkupColor] = useState(HIGHLIGHT_COLORS[0].hex);

  const [searchQuery, setSearchQuery] = useState('');
  const [searchFocused, setSearchFocused] = useState(false);
  const [portraitSearchOpen, setPortraitSearchOpen] = useState(false);
  const [searchHits, setSearchHits] = useState<SearchHit[]>([]);
  const [searchCursor, setSearchCursor] = useState(0);
  const [searching, setSearching] = useState(false);
  const searchInputRef = useRef<HTMLInputElement | null>(null);
  const viewportRef = useRef<HTMLDivElement | null>(null);
  const [viewportWidth, setViewportWidth] = useState<number>(800);

  useEffect(() => {
    const el = viewportRef.current;
    if (!el) return;
    const sync = () => setViewportWidth(Math.max(320, el.clientWidth));
    sync();
    if (typeof ResizeObserver !== 'undefined') {
      const obs = new ResizeObserver(sync);
      obs.observe(el);
      return () => obs.disconnect();
    }
  }, [sidebarOpen, isWide]);

  const pillH = isWide ? 36 : 40;
  const topBarH = isWide ? 62 : 56;
  const sidebarW = 204;

  const effectiveSidebarDark = darkTheme || (darkTheme && settings.darkModePdfInvert);
  const primaryText = darkTheme ? LiquidGlassColors.textPrimaryDark : LiquidGlassColors.textPrimaryLight;
  const titleText = darkTheme ? LiquidGlassColors.textPrimaryDark : LiquidGlassColors.textTitleLight;
  const secondaryText = darkTheme ? LiquidGlassColors.textSecondaryDark : LiquidGlassColors.textSecondaryLight;
  const canvasBg = darkTheme ? '#1C1C1E' : '#FFFFFF';
  const topBarVeilBg = darkTheme
    ? 'linear-gradient(180deg, rgba(28, 28, 30, 0.96) 0%, rgba(28, 28, 30, 0.88) 54%, rgba(28, 28, 30, 0.44) 78%, rgba(28, 28, 30, 0) 100%)'
    : 'linear-gradient(180deg, rgba(255, 255, 255, 0.96) 0%, rgba(255, 255, 255, 0.88) 54%, rgba(255, 255, 255, 0.44) 78%, rgba(255, 255, 255, 0) 100%)';

  // Load PDF binary from IndexedDB
  useEffect(() => {
    let active = true;
    let docRef: PDFDocumentProxy | null = null;
    setLoading(true);

    (async () => {
      const stored = await getStoredBook(book.id);
      if (!stored || !active) {
        setLoading(false);
        return;
      }
      setPdfRawBuffer(stored.pdfData);
      const bytes = new Uint8Array(stored.pdfData.slice(0));
      const doc = await pdfjsLib.getDocument({ data: bytes }).promise;
      if (!active) {
        await doc.destroy();
        return;
      }
      docRef = doc;
      setPdfDoc(doc);
      setPageCount(doc.numPages);
      setBookmarks(stored.bookmarks ?? []);
      setStrokes(stored.strokes ?? []);
      setLoading(false);

      // Extract PDF outline (TOC)
      try {
        const outline = await doc.getOutline();
        if (outline && active) {
          const flat: TocNode[] = [];
          const walk = async (nodes: typeof outline, level: number) => {
            for (const item of nodes) {
              let pageNumber: number | null = null;
              try {
                let dest = item.dest;
                if (typeof dest === 'string') {
                  dest = await doc.getDestination(dest);
                }
                if (Array.isArray(dest) && dest[0]) {
                  const idx = await doc.getPageIndex(dest[0]);
                  pageNumber = idx + 1;
                }
              } catch {
                // ignore
              }
              flat.push({ title: item.title, pageNumber, level });
              if (item.items && item.items.length > 0) {
                await walk(item.items, level + 1);
              }
            }
          };
          await walk(outline, 0);
          if (active) setTocItems(flat);
        }
      } catch {
        // ignore outline errors
      }
    })();

    return () => {
      active = false;
      docRef?.destroy();
    };
  }, [book.id]);

  // Debounced reading progress persistence
  useEffect(() => {
    if (!pdfDoc) return;
    const t = window.setTimeout(async () => {
      const updated = await updateBookProgress(book.id, {
        lastPageNumber: currentPage,
        lastOpenedAt: Date.now(),
        pageCount,
      });
      if (updated) onBookMutated(updated);
    }, 350);
    return () => window.clearTimeout(t);
  }, [book.id, currentPage, pageCount, pdfDoc, onBookMutated]);

  const jumpToPage = useCallback(
    (target: number) => {
      const clamped = Math.max(1, Math.min(pageCount || 1, target));
      setCurrentPage(clamped);
      if (viewMode === 'continuous') {
        const el = document.getElementById(`pv-page-${clamped}`);
        el?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    },
    [pageCount, viewMode],
  );

  // Full-text PDF search with contextual snippets (native macOS Preview Search Sidebar)
  useEffect(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!pdfDoc || !q) {
      setSearchHits([]);
      setSearchCursor(0);
      setSearching(false);
      return;
    }
    let cancelled = false;
    setSearching(true);
    const timer = window.setTimeout(async () => {
      const hits: SearchHit[] = [];
      for (let p = 1; p <= pdfDoc.numPages; p++) {
        if (cancelled) return;
        try {
          const page = await pdfDoc.getPage(p);
          const content = await page.getTextContent();
          const raw = content.items.map((it) => ('str' in it ? it.str : '')).join(' ');
          const idx = raw.toLowerCase().indexOf(q);
          if (idx >= 0) {
            const start = Math.max(0, idx - 26);
            const end = Math.min(raw.length, idx + q.length + 52);
            const prefix = start > 0 ? '…' : '';
            const suffix = end < raw.length ? '…' : '';
            hits.push({
              pageNumber: p,
              snippet: `${prefix}${raw.slice(start, end).trim()}${suffix}`,
            });
          }
        } catch {
          // ignore
        }
      }
      if (!cancelled) {
        setSearchHits(hits);
        setSearchCursor(0);
        setSearching(false);
        if (hits.length > 0) {
          if (isWide && !sidebarOpen) setSidebarOpen(true);
          jumpToPage(hits[0].pageNumber);
        }
      }
    }, 220);
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
  }, [pdfDoc, searchQuery, jumpToPage, isWide, sidebarOpen]);

  // Keyboard shortcuts matching macOS Preview
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'f') {
        e.preventDefault();
        setFullScreenChromeHidden(false);
        searchInputRef.current?.focus();
        return;
      }
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return;
      if (e.key === 'ArrowRight' || e.key === 'PageDown') {
        jumpToPage(currentPage + (viewMode === 'two_page' ? 2 : 1));
      } else if (e.key === 'ArrowLeft' || e.key === 'PageUp') {
        jumpToPage(currentPage - (viewMode === 'two_page' ? 2 : 1));
      } else if (e.key === '=' || e.key === '+') {
        setZoom((z) => Math.min(2.5, +(z + 0.15).toFixed(2)));
      } else if (e.key === '-') {
        setZoom((z) => Math.max(0.5, +(z - 0.15).toFixed(2)));
      } else if (e.key === 'Escape') {
        setInspectorOpen(false);
        setSidebarMenuOpen(false);
        setZoomMenuOpen(false);
        setHighlightMenuOpen(false);
        setJumpDialogOpen(false);
        setFullScreenChromeHidden(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [currentPage, viewMode, jumpToPage]);

  const isBookmarked = bookmarks.includes(currentPage);

  const toggleBookmark = async () => {
    const next = isBookmarked
      ? bookmarks.filter((p) => p !== currentPage)
      : [...bookmarks, currentPage].sort((a, b) => a - b);
    setBookmarks(next);
    const updated = await updateBookProgress(book.id, { bookmarks: next });
    if (updated) onBookMutated(updated);
  };

  const handleAddStroke = useCallback(
    async (stroke: InkStroke) => {
      const next = [...strokes, stroke];
      setStrokes(next);
      const updated = await updateBookStrokes(book.id, next);
      if (updated) onBookMutated(updated);
    },
    [book.id, strokes, onBookMutated],
  );

  const handleUndoStroke = async () => {
    if (strokes.length === 0) return;
    const next = strokes.slice(0, -1);
    setStrokes(next);
    const updated = await updateBookStrokes(book.id, next);
    if (updated) onBookMutated(updated);
  };

  const handleClearCurrentPageStrokes = async () => {
    const next = strokes.filter((st) => st.pageNumber !== currentPage);
    setStrokes(next);
    const updated = await updateBookStrokes(book.id, next);
    if (updated) onBookMutated(updated);
  };

  const handleDownloadPdf = () => {
    if (!pdfRawBuffer) return;
    const blob = new Blob([pdfRawBuffer], { type: 'application/pdf' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = book.fileName || `${book.title}.pdf`;
    a.click();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  const visiblePageNumbers = useMemo(() => {
    const total = Math.max(0, pageCount);
    if (total === 0) return [];
    if (viewMode === 'continuous') {
      return Array.from({ length: total }, (_, i) => i + 1);
    }
    if (viewMode === 'single') {
      return [Math.min(total, currentPage)];
    }
    const left = currentPage % 2 === 1 ? currentPage : Math.max(1, currentPage - 1);
    return left + 1 <= total ? [left, left + 1] : [left];
  }, [pageCount, viewMode, currentPage]);

  const strokesByPage = useMemo(() => {
    const map = new Map<number, InkStroke[]>();
    for (const st of strokes) {
      const arr = map.get(st.pageNumber);
      if (arr) arr.push(st);
      else map.set(st.pageNumber, [st]);
    }
    return map;
  }, [strokes]);

  const basePageWidth =
    viewMode === 'two_page'
      ? Math.max(240, Math.min(440, Math.floor((viewportWidth - 68) / 2)))
      : Math.max(280, Math.min(760, viewportWidth - 56));

  const pageCounterText = s.isEn
    ? `Page ${currentPage} of ${Math.max(1, pageCount)}`
    : `第 ${currentPage} 页，共 ${Math.max(1, pageCount)} 页`;

  const atActualZoom = Math.abs(zoom - 1) <= 0.02;
  const darkInvertActive = darkTheme && settings.darkModePdfInvert;

  const sidebarListContent = (
    <div style={{ flex: 1, overflowY: 'auto', padding: isWide ? '10px 11px 28px' : '6px 10px 24px' }}>
      {searchQuery.trim() ? (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
          <div style={{ padding: '4px 6px 6px' }}>
            <AppleText size={11.5} weight={600} color={secondaryText} tabularNums>
              {searching
                ? s.isEn
                  ? 'Searching…'
                  : '正在搜索…'
                : s.isEn
                  ? `${searchHits.length} results`
                  : `找到 ${searchHits.length} 处匹配`}
            </AppleText>
          </div>
          {searchHits.map((hit, idx) => (
            <button
              key={`${hit.pageNumber}_${idx}`}
              type="button"
              className={`pv-sidebar-row ${idx === searchCursor ? 'pv-active' : ''}`}
              style={{
                height: 'auto',
                flexDirection: 'column',
                alignItems: 'flex-start',
                gap: '3px',
                padding: '8px 10px',
              }}
              onClick={() => {
                setSidebarFocused(true);
                setSearchCursor(idx);
                jumpToPage(hit.pageNumber);
              }}
            >
              <AppleText size={11.5} weight={600} color={LiquidGlassColors.appleBlue} tabularNums>
                {s.isEn ? `Page ${hit.pageNumber}` : `第 ${hit.pageNumber} 页`}
              </AppleText>
              <AppleText
                size={12}
                color={primaryText}
                lineHeight={16}
                style={{
                  textAlign: 'left',
                  display: '-webkit-box',
                  WebkitLineClamp: 2,
                  WebkitBoxOrient: 'vertical',
                  overflow: 'hidden',
                }}
              >
                {hit.snippet}
              </AppleText>
            </button>
          ))}
        </div>
      ) : (
        <>
          {sidebarTab === 'thumbnails' && pdfDoc && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {Array.from({ length: pageCount }, (_, i) => i + 1).map((p) => (
                <ThumbnailRow
                  key={p}
                  pdfDoc={pdfDoc}
                  pageNumber={p}
                  rotation={rotation}
                  selected={p === currentPage}
                  sidebarFocused={sidebarFocused}
                  darkTheme={effectiveSidebarDark}
                  darkInvert={darkInvertActive}
                  onClick={() => {
                    setSidebarFocused(true);
                    jumpToPage(p);
                    if (!isWide) setSidebarOpen(false);
                  }}
                />
              ))}
            </div>
          )}

          {sidebarTab === 'toc' &&
            (tocItems.length === 0 ? (
              <div style={{ padding: '28px 12px', textAlign: 'center' }}>
                <AppleText size={13} color={secondaryText}>
                  {s.noToc}
                </AppleText>
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '2px' }}>
                {tocItems.map((node, idx) => (
                  <button
                    key={`${node.title}_${idx}`}
                    type="button"
                    className={`pv-sidebar-row ${node.pageNumber === currentPage ? 'pv-active' : ''}`}
                    style={{
                      paddingLeft: `${10 + Math.min(node.level, 3) * 14}px`,
                      height: 'auto',
                      minHeight: '32px',
                      paddingTop: '5px',
                      paddingBottom: '5px',
                    }}
                    onClick={() => {
                      setSidebarFocused(true);
                      if (node.pageNumber) jumpToPage(node.pageNumber);
                      if (!isWide) setSidebarOpen(false);
                    }}
                  >
                    <AppleText size={13} color={primaryText} truncate style={{ flex: 1, textAlign: 'left' }}>
                      {node.title}
                    </AppleText>
                    {node.pageNumber && (
                      <AppleText size={11.5} color={secondaryText} tabularNums>
                        {node.pageNumber}
                      </AppleText>
                    )}
                  </button>
                ))}
              </div>
            ))}

          {sidebarTab === 'bookmarks' &&
            (bookmarks.length === 0 ? (
              <div style={{ padding: '28px 12px', textAlign: 'center' }}>
                <AppleText size={13} color={secondaryText} lineHeight={19}>
                  {s.noBookmarks}
                </AppleText>
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '3px' }}>
                {bookmarks.map((p) => (
                  <button
                    key={p}
                    type="button"
                    className={`pv-sidebar-row ${p === currentPage ? 'pv-active' : ''}`}
                    onClick={() => {
                      setSidebarFocused(true);
                      jumpToPage(p);
                      if (!isWide) setSidebarOpen(false);
                    }}
                  >
                    <BookmarkIcon size={15} filled color={LiquidGlassColors.appleBlue} />
                    <span>{s.isEn ? `Page ${p}` : `第 ${p} 页`}</span>
                  </button>
                ))}
              </div>
            ))}
        </>
      )}
    </div>
  );

  return (
    <div className="pv-app" style={{ background: canvasBg }}>
      {/* === DESKTOP: Exact macOS 27 Floating Rounded Liquid Glass Sidebar (100% same component & color as Main!) === */}
      {isWide && sidebarOpen && !fullScreenChromeHidden && (
        <aside
          className="pv-sidebar-slot"
          onClick={() => setSidebarFocused(true)}
          style={{ userSelect: 'none' }}
        >
          <LiquidGlassSidebar
            darkTheme={effectiveSidebarDark}
            width={sidebarW}
            cornerRadius={20}
            enableRefraction={settings.enableRefraction}
          >
            {/* Header spacer matching Main sidebar's 54px top header (hosts floating [ < ] & [ ◧ ∨ ] controls) */}
            <div style={{ height: '54px', flexShrink: 0 }} />
            {sidebarListContent}
          </LiquidGlassSidebar>
        </aside>
      )}

      {/* === PORTRAIT / NARROW: Floating Liquid Glass Drawer Sidebar with Scrim (same sidebar preset as Main!) === */}
      {!isWide && sidebarOpen && !fullScreenChromeHidden && (
        <div
          onClick={() => setSidebarOpen(false)}
          style={{
            position: 'fixed',
            inset: 0,
            zIndex: 55,
            background: 'rgba(0, 0, 0, 0.20)',
            display: 'flex',
            padding: `${topBarH + 8}px 0 14px 12px`,
          }}
        >
          <aside
            role="complementary"
            aria-label={s.thumbnails}
            onClick={(e) => e.stopPropagation()}
            style={{ width: '232px', height: '100%' }}
          >
            <LiquidGlassSidebar
              darkTheme={effectiveSidebarDark}
              width={232}
              cornerRadius={20}
              enableRefraction={settings.enableRefraction}
              style={{ height: '100%' }}
            >
              <div style={{ width: '100%', height: '100%', display: 'flex', flexDirection: 'column' }}>
                <div style={{ padding: '10px 10px 8px', display: 'flex', justifyContent: 'center' }}>
                  <AppleSegmentedControl<SidebarTab>
                    darkTheme={effectiveSidebarDark}
                    selected={sidebarTab}
                    onSelect={setSidebarTab}
                    options={[
                      { value: 'thumbnails', label: s.thumbnails },
                      { value: 'toc', label: s.toc },
                      { value: 'bookmarks', label: s.bookmarks },
                    ]}
                  />
                </div>
                <AppleHairlineDivider darkTheme={effectiveSidebarDark} />
                {sidebarListContent}
              </div>
            </LiquidGlassSidebar>
          </aside>
        </div>
      )}

      {/* === FLOATING MACOS 27 LIQUID GLASS TOP TOOLBAR (aligned seamlessly with Main!) === */}
      {!fullScreenChromeHidden && (
        <header
          style={{
            position: 'fixed',
            top: 0,
            left: 0,
            right: 0,
            height: `${topBarH}px`,
            zIndex: 45,
            display: 'flex',
            alignItems: 'center',
            paddingTop: isWide ? '12px' : '8px',
            pointerEvents: 'none',
          }}
        >
          {/* Native macOS 27 Progressive Variable Backdrop Blur + Soft Frosted Veil over scrolling PDF content */}
          <div
            aria-hidden="true"
            style={{
              position: 'absolute',
              top: 0,
              height: `${topBarH + 22}px`,
              left: isWide && sidebarOpen ? `${sidebarW + 10}px` : 0,
              right: 0,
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
              height: `${topBarH + 22}px`,
              left: isWide && sidebarOpen ? `${sidebarW + 10}px` : 0,
              right: 0,
              background: topBarVeilBg,
              pointerEvents: 'none',
              zIndex: 0,
            }}
          />

          {/* Interactive Foreground Toolbar Row */}
          <div
            style={{
              position: 'relative',
              zIndex: 1,
              width: '100%',
              height: '100%',
              display: 'flex',
              alignItems: 'center',
              paddingRight: isWide ? '16px' : '14px',
              paddingLeft: isWide && sidebarOpen ? '10px' : '14px',
              gap: isWide ? '14px' : '8px',
              pointerEvents: 'none',
            }}
          >
            {/* Left Group: pixel-centered inside the top 54px header of the 204px floating LiquidGlassSidebar! */}
            <div
              style={{
                width: isWide && sidebarOpen ? `${sidebarW}px` : 'auto',
                paddingLeft: isWide && sidebarOpen ? '10px' : '0px',
                paddingRight: isWide && sidebarOpen ? '10px' : '0px',
                display: 'flex',
                alignItems: 'center',
                justifyContent: isWide && sidebarOpen ? 'space-between' : 'flex-start',
                gap: '8px',
                flexShrink: 0,
                pointerEvents: 'auto',
              }}
            >
              <LiquidGlassCircleButton
                darkTheme={darkTheme}
                size={pillH}
                enableRefraction={settings.enableRefraction}
                title={s.isEn ? 'Back to Library' : '返回文稿列表'}
                onClick={onExit}
              >
                <ChevronLeftIcon size={18} color={primaryText} />
              </LiquidGlassCircleButton>

              {/* Authentic macOS 27 ultra-compact [ sidebar.left ∨ ] Liquid Glass pill */}
              <div style={{ position: 'relative' }}>
                <LiquidGlassPill
                  darkTheme={darkTheme}
                  height={pillH}
                  horizontalPadding={2}
                  enableRefraction={settings.enableRefraction}
                >
                  <LiquidGlassSegmentButton
                    darkTheme={darkTheme}
                    horizontalPadding={4}
                    title={s.isEn ? 'Toggle Sidebar' : '显示/隐藏侧边栏'}
                    onClick={() => setSidebarOpen((v) => !v)}
                  >
                    <SidebarLeftIcon size={18} color={primaryText} />
                  </LiquidGlassSegmentButton>
                  <LiquidGlassSegmentButton
                    darkTheme={darkTheme}
                    horizontalPadding={2}
                    title={s.isEn ? 'Sidebar View' : '侧边栏视图'}
                    onClick={() => setSidebarMenuOpen((v) => !v)}
                  >
                    <ChevronDownIcon size={12} color={primaryText} />
                  </LiquidGlassSegmentButton>
                </LiquidGlassPill>

                <LiquidGlassDropdownMenu
                  expanded={sidebarMenuOpen}
                  onDismiss={() => setSidebarMenuOpen(false)}
                  darkTheme={darkTheme}
                  align="left"
                  topOffset={pillH + 6}
                >
                  <AppleMenuItem
                    text={s.thumbnails}
                    leadingIcon={<GridIcon size={15} color={sidebarTab === 'thumbnails' ? LiquidGlassColors.appleBlue : primaryText} />}
                    checked={sidebarTab === 'thumbnails'}
                    darkTheme={darkTheme}
                    onClick={() => {
                      setSidebarTab('thumbnails');
                      setSidebarOpen(true);
                      setSidebarMenuOpen(false);
                    }}
                  />
                  <AppleMenuItem
                    text={`${s.toc} (${tocItems.length})`}
                    leadingIcon={<ListIcon size={15} color={sidebarTab === 'toc' ? LiquidGlassColors.appleBlue : primaryText} />}
                    checked={sidebarTab === 'toc'}
                    darkTheme={darkTheme}
                    onClick={() => {
                      setSidebarTab('toc');
                      setSidebarOpen(true);
                      setSidebarMenuOpen(false);
                    }}
                  />
                  <AppleMenuItem
                    text={`${s.bookmarks} (${bookmarks.length})`}
                    leadingIcon={<BookmarkIcon size={15} color={sidebarTab === 'bookmarks' ? LiquidGlassColors.appleBlue : primaryText} />}
                    checked={sidebarTab === 'bookmarks'}
                    darkTheme={darkTheme}
                    onClick={() => {
                      setSidebarTab('bookmarks');
                      setSidebarOpen(true);
                      setSidebarMenuOpen(false);
                    }}
                  />
                  <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '3px 0' }} />
                  <AppleMenuItem
                    text={s.continuousScroll}
                    checked={viewMode === 'continuous'}
                    reserveCheckSlot
                    darkTheme={darkTheme}
                    onClick={() => {
                      setViewMode('continuous');
                      setSidebarMenuOpen(false);
                    }}
                  />
                  <AppleMenuItem
                    text={s.singlePage}
                    checked={viewMode === 'single'}
                    reserveCheckSlot
                    darkTheme={darkTheme}
                    onClick={() => {
                      setViewMode('single');
                      setSidebarMenuOpen(false);
                    }}
                  />
                  <AppleMenuItem
                    text={s.twoPages}
                    checked={viewMode === 'two_page'}
                    reserveCheckSlot
                    darkTheme={darkTheme}
                    onClick={() => {
                      setViewMode('two_page');
                      setSidebarMenuOpen(false);
                    }}
                  />
                  <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '3px 0' }} />
                  <AppleMenuItem
                    text={isBookmarked ? (s.isEn ? 'Remove Bookmark' : '移除书签') : s.isEn ? 'Add Bookmark' : '添加书签'}
                    leadingIcon={<BookmarkIcon size={15} filled={isBookmarked} color={isBookmarked ? LiquidGlassColors.appleBlue : primaryText} />}
                    darkTheme={darkTheme}
                    onClick={() => {
                      toggleBookmark();
                      setSidebarMenuOpen(false);
                    }}
                  />
                </LiquidGlassDropdownMenu>
              </div>
            </div>

            {/* Bare Native macOS 27 Document Title + Page Counter */}
            <button
              type="button"
              onClick={() => {
                setJumpInput(String(currentPage));
                setJumpDialogOpen(true);
              }}
              style={{
                flex: '1 1 0%',
                minWidth: 0,
                border: 'none',
                outline: 'none',
                background: 'transparent',
                textAlign: 'left',
                padding: '2px 6px 2px 2px',
                cursor: 'pointer',
                display: 'flex',
                flexDirection: 'column',
                justifyContent: 'center',
                pointerEvents: 'auto',
              }}
            >
              <AppleText
                size={13.5}
                weight={700}
                color={titleText}
                lineHeight={16}
                truncate
                style={{ letterSpacing: '-0.015em' }}
              >
                {book.title}
              </AppleText>
              <AppleText size={11} color={secondaryText} lineHeight={13.5} tabularNums truncate>
                {pageCounterText}
              </AppleText>
            </button>

            {/* Right: EXACT 6 MACOS 27 PREVIEW LIQUID GLASS PILLS */}
            <div style={{ display: 'flex', alignItems: 'center', gap: '7px', flexShrink: 0, pointerEvents: 'auto' }}>
              {/* Pill 1: Zoom [ Q- | Q1 / % | Q+ ] */}
              {isWide && (
                <div style={{ position: 'relative' }}>
                  <LiquidGlassPill
                    darkTheme={darkTheme}
                    height={pillH}
                    horizontalPadding={3}
                    enableRefraction={settings.enableRefraction}
                  >
                    <LiquidGlassSegmentButton
                      darkTheme={darkTheme}
                      horizontalPadding={4}
                      onClick={() => setZoom((z) => Math.max(0.5, +(z - 0.15).toFixed(2)))}
                      title={s.isEn ? 'Zoom Out' : '缩小'}
                    >
                      <ZoomOutIcon size={17} color={primaryText} />
                    </LiquidGlassSegmentButton>
                    <LiquidGlassPillDivider darkTheme={darkTheme} />
                    <LiquidGlassSegmentButton
                      darkTheme={darkTheme}
                      horizontalPadding={4}
                      onClick={() => setZoomMenuOpen((v) => !v)}
                      title={s.isEn ? 'Zoom Options' : '缩放选项'}
                    >
                      {atActualZoom ? (
                        <ZoomActualIcon
                          size={17}
                          color={darkTheme ? 'rgba(245, 245, 247, 0.68)' : 'rgba(29, 29, 31, 0.54)'}
                        />
                      ) : (
                        <AppleText size={11.5} weight={500} color={primaryText} tabularNums>
                          {`${Math.round(zoom * 100)}%`}
                        </AppleText>
                      )}
                    </LiquidGlassSegmentButton>
                    <LiquidGlassPillDivider darkTheme={darkTheme} />
                    <LiquidGlassSegmentButton
                      darkTheme={darkTheme}
                      horizontalPadding={4}
                      onClick={() => setZoom((z) => Math.min(2.5, +(z + 0.15).toFixed(2)))}
                      title={s.isEn ? 'Zoom In' : '放大'}
                    >
                      <ZoomInIcon size={17} color={primaryText} />
                    </LiquidGlassSegmentButton>
                  </LiquidGlassPill>

                  <LiquidGlassDropdownMenu
                    expanded={zoomMenuOpen}
                    onDismiss={() => setZoomMenuOpen(false)}
                    darkTheme={darkTheme}
                    align="center"
                    topOffset={pillH + 6}
                  >
                    {[0.75, 1.0, 1.25, 1.5, 2.0].map((preset) => (
                      <AppleMenuItem
                        key={preset}
                        text={preset === 1 ? (s.isEn ? 'Actual Size (100%)' : '实际大小 (100%)') : `${preset * 100}%`}
                        checked={Math.abs(zoom - preset) <= 0.02}
                        reserveCheckSlot
                        darkTheme={darkTheme}
                        onClick={() => {
                          setZoom(preset);
                          setZoomMenuOpen(false);
                        }}
                      />
                    ))}
                  </LiquidGlassDropdownMenu>
                </div>
              )}

              {/* Pill 2: Highlight Split [ 🖍 | ∨ ] */}
              {isWide && (
                <div style={{ position: 'relative' }}>
                  <LiquidGlassPill
                    darkTheme={darkTheme}
                    height={pillH}
                    horizontalPadding={3}
                    enableRefraction={settings.enableRefraction}
                  >
                    <LiquidGlassSegmentButton
                      darkTheme={darkTheme}
                      selected={markupTool === 'highlight'}
                      horizontalPadding={5}
                      title={s.highlight}
                      onClick={() => {
                        if (markupTool === 'highlight') {
                          setMarkupTool('none');
                          setMarkupBarOpen(false);
                        } else {
                          setMarkupTool('highlight');
                        }
                      }}
                    >
                      <HighlighterIcon size={17} color={primaryText} swatch={markupColor} />
                    </LiquidGlassSegmentButton>
                    <LiquidGlassPillDivider darkTheme={darkTheme} />
                    <LiquidGlassSegmentButton
                      darkTheme={darkTheme}
                      horizontalPadding={2}
                      title={s.isEn ? 'Highlight Color' : '高亮颜色'}
                      onClick={() => setHighlightMenuOpen((v) => !v)}
                    >
                      <ChevronDownIcon size={12} color={primaryText} />
                    </LiquidGlassSegmentButton>
                  </LiquidGlassPill>

                  <LiquidGlassDropdownMenu
                    expanded={highlightMenuOpen}
                    onDismiss={() => setHighlightMenuOpen(false)}
                    darkTheme={darkTheme}
                    align="center"
                    topOffset={pillH + 6}
                  >
                    {HIGHLIGHT_COLORS.map((c) => (
                      <AppleMenuItem
                        key={c.id}
                        text={s.isEn ? c.labelEn : c.labelZh}
                        leadingIcon={
                          <span
                            style={{
                              width: 13,
                              height: 13,
                              borderRadius: '999px',
                              backgroundColor: c.hex,
                              border: '0.75px solid rgba(0,0,0,0.18)',
                            }}
                          />
                        }
                        checked={markupColor === c.hex}
                        darkTheme={darkTheme}
                        onClick={() => {
                          setMarkupColor(c.hex);
                          setMarkupTool('highlight');
                          setHighlightMenuOpen(false);
                        }}
                      />
                    ))}
                  </LiquidGlassDropdownMenu>
                </div>
              )}

              {/* Pill 3: Rotate Left & Bookmark */}
              {isWide && (
                <LiquidGlassPill
                  darkTheme={darkTheme}
                  height={pillH}
                  horizontalPadding={3}
                  enableRefraction={settings.enableRefraction}
                >
                  <LiquidGlassSegmentButton
                    darkTheme={darkTheme}
                    horizontalPadding={5}
                    title={s.isEn ? 'Rotate Left' : '向左旋转'}
                    onClick={() => setRotation((r) => (r + 270) % 360)}
                  >
                    <RotateLeftIcon size={17} color={primaryText} />
                  </LiquidGlassSegmentButton>
                  <LiquidGlassSegmentButton
                    darkTheme={darkTheme}
                    selected={isBookmarked}
                    horizontalPadding={5}
                    title={s.bookmarks}
                    onClick={toggleBookmark}
                  >
                    <BookmarkIcon size={16} filled={isBookmarked} color={isBookmarked ? LiquidGlassColors.appleBlue : primaryText} />
                  </LiquidGlassSegmentButton>
                </LiquidGlassPill>
              )}

              {/* Pill 4: Iconic macOS Preview Markup Circle (pencil.tip.crop.circle) */}
              <LiquidGlassCircleButton
                darkTheme={darkTheme}
                size={pillH}
                active={markupBarOpen}
                enableRefraction={settings.enableRefraction}
                title={s.markup}
                onClick={() => {
                  const next = !markupBarOpen;
                  setMarkupBarOpen(next);
                  setMarkupTool(next ? 'highlight' : 'none');
                }}
              >
                <MarkupTipCircleIcon size={19} color={markupBarOpen ? '#FFFFFF' : primaryText} />
              </LiquidGlassCircleButton>

              {/* Pill 5: Search (mobile only) + Inspector 'i' & Share/Download */}
              <LiquidGlassPill
                darkTheme={darkTheme}
                height={pillH}
                horizontalPadding={3}
                enableRefraction={settings.enableRefraction}
              >
                {!isWide && (
                  <LiquidGlassSegmentButton
                    darkTheme={darkTheme}
                    selected={portraitSearchOpen || searchQuery.length > 0}
                    horizontalPadding={5}
                    title={s.search}
                    onClick={() => {
                      if (portraitSearchOpen || searchQuery.length > 0) {
                        setSearchQuery('');
                        setPortraitSearchOpen(false);
                      } else {
                        setPortraitSearchOpen(true);
                      }
                    }}
                  >
                    <SearchIcon
                      size={15}
                      color={portraitSearchOpen || searchQuery.length > 0 ? LiquidGlassColors.appleBlue : primaryText}
                    />
                  </LiquidGlassSegmentButton>
                )}
                <LiquidGlassSegmentButton
                  darkTheme={darkTheme}
                  selected={inspectorOpen}
                  horizontalPadding={5}
                  title={s.inspector}
                  onClick={() => setInspectorOpen((v) => !v)}
                >
                  <InfoIcon size={17} color={inspectorOpen ? LiquidGlassColors.appleBlue : primaryText} />
                </LiquidGlassSegmentButton>
                <LiquidGlassSegmentButton
                  darkTheme={darkTheme}
                  horizontalPadding={5}
                  title={s.isEn ? 'Export PDF' : '导出 PDF'}
                  onClick={handleDownloadPdf}
                >
                  <ShareIcon size={17} color={primaryText} />
                </LiquidGlassSegmentButton>
              </LiquidGlassPill>

              {/* Pill 6: Search [ Q 搜索 ] with Previous & Next Match Controls */}
              {isWide && (
                <LiquidGlassPill
                  darkTheme={darkTheme}
                  height={pillH}
                  horizontalPadding={11}
                  enableRefraction={settings.enableRefraction}
                  style={{
                    width: searchFocused || searchQuery ? 'clamp(196px, 21vw, 252px)' : 'clamp(112px, 12vw, 152px)',
                    transition: 'width 240ms cubic-bezier(0.22, 1.12, 0.36, 1)',
                  }}
                >
                  <div style={{ display: 'flex', alignItems: 'center', gap: '5px', width: '100%' }}>
                    <SearchIcon size={14} color={secondaryText} />
                    <input
                      ref={searchInputRef}
                      type="text"
                      className="pv-search-input"
                      value={searchQuery}
                      onFocus={() => setSearchFocused(true)}
                      onBlur={() => setSearchFocused(false)}
                      onChange={(e) => setSearchQuery(e.target.value)}
                      placeholder={s.search}
                      style={{
                        flex: 1,
                        border: 'none',
                        outline: 'none',
                        background: 'transparent',
                        color: primaryText,
                        fontSize: '12.5px',
                        minWidth: 0,
                      }}
                    />
                    {searching ? (
                      <AppleSpinner size={13} color={secondaryText} />
                    ) : searchHits.length > 0 ? (
                      <div style={{ display: 'flex', alignItems: 'center', gap: '1px', flexShrink: 0 }}>
                        <AppleText size={11} color={secondaryText} tabularNums style={{ marginRight: '2px' }}>
                          {`${searchCursor + 1}/${searchHits.length}`}
                        </AppleText>
                        <button
                          type="button"
                          aria-label={s.isEn ? 'Previous Match' : '上一处'}
                          onClick={() => {
                            const prev = (searchCursor - 1 + searchHits.length) % searchHits.length;
                            setSearchCursor(prev);
                            jumpToPage(searchHits[prev].pageNumber);
                          }}
                          style={{ border: 'none', background: 'transparent', cursor: 'pointer', display: 'inline-flex', padding: '1px' }}
                        >
                          <ChevronLeftIcon size={12} color={primaryText} />
                        </button>
                        <button
                          type="button"
                          aria-label={s.isEn ? 'Next Match' : '下一处'}
                          onClick={() => {
                            const next = (searchCursor + 1) % searchHits.length;
                            setSearchCursor(next);
                            jumpToPage(searchHits[next].pageNumber);
                          }}
                          style={{ border: 'none', background: 'transparent', cursor: 'pointer', display: 'inline-flex', padding: '1px' }}
                        >
                          <ChevronRightIcon size={12} color={primaryText} />
                        </button>
                      </div>
                    ) : null}
                    {searchQuery && (
                      <button
                        type="button"
                        aria-label={s.isEn ? 'Clear Search' : '清除搜索'}
                        onClick={() => setSearchQuery('')}
                        style={{ border: 'none', background: 'transparent', cursor: 'pointer', display: 'inline-flex', padding: 0, flexShrink: 0 }}
                      >
                        <CloseIcon size={13} color={secondaryText} />
                      </button>
                    )}
                  </div>
                </LiquidGlassPill>
              )}
            </div>
          </div>
        </header>
      )}

      {/* Main Reader Scroll Viewport */}
      <div
        onPointerDown={() => setSidebarFocused(false)}
        style={{ flex: 1, position: 'relative', height: '100%', display: 'flex', flexDirection: 'column', minWidth: 0 }}
      >
        {/* Expandable Mobile Liquid Glass Search Bar (narrow viewports) */}
        {!isWide && (portraitSearchOpen || searchQuery.length > 0) && !fullScreenChromeHidden && (
          <div
            style={{
              position: 'absolute',
              top: `${topBarH + 8}px`,
              left: '14px',
              right: '14px',
              zIndex: 41,
            }}
          >
            <LiquidGlassPill
              darkTheme={darkTheme}
              height={38}
              horizontalPadding={12}
              enableRefraction={settings.enableRefraction}
              style={{ width: '100%' }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '6px', width: '100%' }}>
                <SearchIcon size={14} color={secondaryText} />
                <input
                  type="text"
                  autoFocus
                  className="pv-search-input"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && searchHits.length > 0) {
                      e.preventDefault();
                      e.stopPropagation();
                      const delta = e.shiftKey ? -1 : 1;
                      const next = (searchCursor + delta + searchHits.length) % searchHits.length;
                      setSearchCursor(next);
                      jumpToPage(searchHits[next].pageNumber);
                    } else if (e.key === 'Escape') {
                      e.preventDefault();
                      setSearchQuery('');
                      setPortraitSearchOpen(false);
                    }
                  }}
                  placeholder={s.searchInDoc}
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
                {searchHits.length > 0 && (
                  <div style={{ display: 'flex', alignItems: 'center', gap: '2px', flexShrink: 0 }}>
                    <AppleText size={11.5} color={secondaryText} tabularNums>
                      {`${searchCursor + 1}/${searchHits.length}`}
                    </AppleText>
                    <button
                      type="button"
                      aria-label={s.isEn ? 'Previous Match' : '上一处'}
                      onClick={() => {
                        const prev = (searchCursor - 1 + searchHits.length) % searchHits.length;
                        setSearchCursor(prev);
                        jumpToPage(searchHits[prev].pageNumber);
                      }}
                      style={{ border: 'none', background: 'transparent', cursor: 'pointer', display: 'inline-flex', padding: '2px' }}
                    >
                      <ChevronLeftIcon size={12} color={primaryText} />
                    </button>
                    <button
                      type="button"
                      aria-label={s.isEn ? 'Next Match' : '下一处'}
                      onClick={() => {
                        const next = (searchCursor + 1) % searchHits.length;
                        setSearchCursor(next);
                        jumpToPage(searchHits[next].pageNumber);
                      }}
                      style={{ border: 'none', background: 'transparent', cursor: 'pointer', display: 'inline-flex', padding: '2px' }}
                    >
                      <ChevronRightIcon size={12} color={primaryText} />
                    </button>
                  </div>
                )}
                <button
                  type="button"
                  aria-label={s.isEn ? 'Close Search' : '关闭搜索'}
                  onClick={() => {
                    setSearchQuery('');
                    setPortraitSearchOpen(false);
                  }}
                  style={{ border: 'none', background: 'transparent', cursor: 'pointer', display: 'inline-flex', padding: 0, flexShrink: 0 }}
                >
                  <CloseIcon size={13} color={secondaryText} />
                </button>
              </div>
            </LiquidGlassPill>
          </div>
        )}

        {/* Secondary Floating Markup Toolbar */}
        {markupBarOpen && !fullScreenChromeHidden && (
          <div
            style={{
              position: 'absolute',
              top: `${topBarH + (!isWide && (portraitSearchOpen || searchQuery.length > 0) ? 52 : 8)}px`,
              left: '50%',
              transform: 'translateX(-50%)',
              zIndex: 40,
              maxWidth: 'calc(100% - 24px)',
            }}
          >
            <LiquidGlassPill
              darkTheme={darkTheme}
              height={38}
              horizontalPadding={isWide ? 8 : 5}
              enableRefraction={settings.enableRefraction}
            >
              <LiquidGlassSegmentButton
                darkTheme={darkTheme}
                selected={markupTool === 'highlight'}
                horizontalPadding={isWide ? 8 : 6}
                onClick={() => setMarkupTool('highlight')}
              >
                <AppleText size={12.5} weight={500} color={primaryText} style={{ whiteSpace: 'nowrap' }}>
                  {isWide ? s.highlight : s.isEn ? 'Highlight' : '高亮'}
                </AppleText>
              </LiquidGlassSegmentButton>
              <LiquidGlassSegmentButton
                darkTheme={darkTheme}
                selected={markupTool === 'ink'}
                horizontalPadding={isWide ? 8 : 6}
                onClick={() => setMarkupTool('ink')}
              >
                <AppleText size={12.5} weight={500} color={primaryText} style={{ whiteSpace: 'nowrap' }}>
                  {isWide ? s.inkPen : s.isEn ? 'Pen' : '画笔'}
                </AppleText>
              </LiquidGlassSegmentButton>
              <LiquidGlassPillDivider darkTheme={darkTheme} />
              <div style={{ display: 'flex', alignItems: 'center', gap: isWide ? '6px' : '4px', padding: isWide ? '0 6px' : '0 4px', flexShrink: 0 }}>
                {HIGHLIGHT_COLORS.map((c) => (
                  <button
                    key={c.id}
                    type="button"
                    aria-label={s.isEn ? c.labelEn : c.labelZh}
                    onClick={() => setMarkupColor(c.hex)}
                    style={{
                      width: isWide ? '17px' : '15px',
                      height: isWide ? '17px' : '15px',
                      borderRadius: '999px',
                      backgroundColor: c.hex,
                      border: markupColor === c.hex ? `2px solid ${primaryText}` : '1px solid rgba(0,0,0,0.18)',
                      cursor: 'pointer',
                      padding: 0,
                      flexShrink: 0,
                    }}
                  />
                ))}
              </div>
              <LiquidGlassPillDivider darkTheme={darkTheme} />
              <LiquidGlassSegmentButton darkTheme={darkTheme} horizontalPadding={isWide ? 8 : 6} disabled={strokes.length === 0} onClick={handleUndoStroke}>
                <AppleText size={12.5} color={primaryText} style={{ whiteSpace: 'nowrap' }}>{s.undo}</AppleText>
              </LiquidGlassSegmentButton>
              <LiquidGlassSegmentButton
                darkTheme={darkTheme}
                horizontalPadding={isWide ? 8 : 6}
                disabled={(strokesByPage.get(currentPage)?.length ?? 0) === 0}
                onClick={handleClearCurrentPageStrokes}
              >
                <AppleText size={12.5} color={LiquidGlassColors.destructiveRed} style={{ whiteSpace: 'nowrap' }}>
                  {isWide ? s.clearPageInk : s.isEn ? 'Clear' : '清空'}
                </AppleText>
              </LiquidGlassSegmentButton>
            </LiquidGlassPill>
          </div>
        )}

        {/* PDF Pages Canvas (flush cleanly under macOS 27 0.5px topbar hairline!) */}
        <div
          ref={viewportRef}
          style={{
            flex: 1,
            overflow: 'auto',
            padding: `${fullScreenChromeHidden ? 24 : markupBarOpen ? topBarH + 58 : topBarH + 14}px 24px 86px`,
          }}
        >
          {loading || !pdfDoc ? (
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', minHeight: '60vh' }}>
              <AppleSpinner size={28} color={secondaryText} />
            </div>
          ) : (
            <div
              style={{
                minWidth: '100%',
                width: 'fit-content',
                margin: '0 auto',
                display: 'flex',
                flexDirection: viewMode === 'two_page' ? 'row' : 'column',
                alignItems: 'center',
                justifyContent: 'center',
                gap: viewMode === 'two_page' ? '14px' : '16px',
              }}
            >
              {visiblePageNumbers.map((p) => (
                <PdfPageCanvas
                  key={p}
                  pdfDoc={pdfDoc}
                  pageNumber={p}
                  zoom={zoom}
                  rotation={rotation}
                  baseWidth={basePageWidth}
                  darkInvert={darkInvertActive}
                  strokes={strokesByPage.get(p) ?? []}
                  markupTool={markupTool}
                  markupColor={markupColor}
                  onAddStroke={handleAddStroke}
                  onPageVisible={viewMode === 'continuous' ? setCurrentPage : undefined}
                  onPageTap={() => {
                    if (settings.tapToToggleFullScreen) {
                      setFullScreenChromeHidden((h) => !h);
                    }
                  }}
                />
              ))}
            </div>
          )}
        </div>

        {/* Bottom Floating Page Navigation Pill (Single / Two-Page modes) */}
        {viewMode !== 'continuous' && !fullScreenChromeHidden && pageCount > 1 && (
          <div style={{ position: 'absolute', bottom: '18px', left: '50%', transform: 'translateX(-50%)', zIndex: 35 }}>
            <LiquidGlassPill
              darkTheme={darkTheme}
              height={38}
              horizontalPadding={6}
              enableRefraction={settings.enableRefraction}
            >
              <LiquidGlassSegmentButton
                darkTheme={darkTheme}
                disabled={currentPage <= 1}
                onClick={() => jumpToPage(currentPage - (viewMode === 'two_page' ? 2 : 1))}
              >
                <ChevronLeftIcon size={17} color={primaryText} />
              </LiquidGlassSegmentButton>
              <AppleText size={13} weight={600} color={primaryText} tabularNums style={{ padding: '0 10px' }}>
                {`${currentPage} / ${pageCount}`}
              </AppleText>
              <LiquidGlassSegmentButton
                darkTheme={darkTheme}
                disabled={currentPage >= pageCount}
                onClick={() => jumpToPage(currentPage + (viewMode === 'two_page' ? 2 : 1))}
              >
                <ChevronRightIcon size={17} color={primaryText} />
              </LiquidGlassSegmentButton>
            </LiquidGlassPill>
          </div>
        )}

        {/* Inspector Floating Glass Popover */}
        <AppleGlassPopoverPanel
          open={inspectorOpen}
          title={s.inspector}
          darkTheme={darkTheme}
          topMargin={markupBarOpen ? topBarH + 54 : topBarH + 6}
          minWidth={324}
          onDismiss={() => setInspectorOpen(false)}
          actions={<AppleActionButton text={s.done} primary onClick={() => setInspectorOpen(false)} />}
        >
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <div>
              <AppleText size={13.5} weight={600} color={primaryText}>{book.title}</AppleText>
              <div style={{ marginTop: '2px' }}>
                <AppleText size={12} color={secondaryText} tabularNums>
                  {`${s.pdfKind} · ${s.pagesLabel(pageCount)} · ${formatReaderBytes(book.fileSizeBytes)}`}
                </AppleText>
              </div>
            </div>
            {!isWide && (
              <>
                <AppleHairlineDivider darkTheme={darkTheme} />
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
                  <AppleText size={13.5} weight={500} color={primaryText}>{s.isEn ? 'Zoom & Rotate' : '缩放与旋转'}</AppleText>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                    <AppleActionButton
                      text="−"
                      darkTheme={darkTheme}
                      onClick={() => setZoom((z) => Math.max(0.5, +(z - 0.15).toFixed(2)))}
                      style={{ padding: '4px 10px' }}
                    />
                    <AppleText size={12.5} weight={600} color={primaryText} tabularNums>
                      {`${Math.round(zoom * 100)}%`}
                    </AppleText>
                    <AppleActionButton
                      text="+"
                      darkTheme={darkTheme}
                      onClick={() => setZoom((z) => Math.min(2.5, +(z + 0.15).toFixed(2)))}
                      style={{ padding: '4px 10px' }}
                    />
                    <AppleActionButton
                      text="↺"
                      darkTheme={darkTheme}
                      onClick={() => setRotation((r) => (r + 270) % 360)}
                      style={{ padding: '4px 10px' }}
                    />
                  </div>
                </div>
              </>
            )}
            <AppleHairlineDivider darkTheme={darkTheme} />
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <AppleText size={13.5} weight={500} color={primaryText}>{s.darkPdfInvert}</AppleText>
              <AppleSwitch
                checked={settings.darkModePdfInvert}
                onCheckedChange={(darkModePdfInvert) => onUpdateSettings({ darkModePdfInvert })}
                darkTheme={darkTheme}
              />
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <AppleText size={13.5} weight={500} color={primaryText}>{s.liquidRefraction}</AppleText>
              <AppleSwitch
                checked={settings.enableRefraction}
                onCheckedChange={(enableRefraction) => onUpdateSettings({ enableRefraction })}
                darkTheme={darkTheme}
              />
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
              <AppleText size={13.5} weight={500} color={primaryText}>{s.appearance}</AppleText>
              <AppleSegmentedControl
                darkTheme={darkTheme}
                selected={settings.theme}
                onSelect={(theme) => onUpdateSettings({ theme })}
                options={[
                  { value: 'system', label: s.system },
                  { value: 'light', label: s.light },
                  { value: 'dark', label: s.dark },
                ]}
              />
            </div>
          </div>
        </AppleGlassPopoverPanel>

        {/* Native macOS Preview Jump-to-Page Modal */}
        <AppleModalDialog
          open={jumpDialogOpen}
          title={s.isEn ? 'Go to Page' : '前往页码'}
          darkTheme={darkTheme}
          onDismiss={() => setJumpDialogOpen(false)}
          actions={
            <>
              <AppleActionButton text={s.isEn ? 'Cancel' : '取消'} darkTheme={darkTheme} onClick={() => setJumpDialogOpen(false)} />
              <AppleActionButton
                text={s.isEn ? 'Go' : '前往'}
                primary
                onClick={() => {
                  const n = parseInt(jumpInput, 10);
                  if (!Number.isNaN(n)) jumpToPage(n);
                  setJumpDialogOpen(false);
                }}
              />
            </>
          }
        >
          <AppleTextField
            value={jumpInput}
            onChange={setJumpInput}
            placeholder={`1 – ${Math.max(1, pageCount)}`}
            darkTheme={darkTheme}
            autoFocus
            onEnter={() => {
              const n = parseInt(jumpInput, 10);
              if (!Number.isNaN(n)) jumpToPage(n);
              setJumpDialogOpen(false);
            }}
          />
        </AppleModalDialog>
      </div>
    </div>
  );
};

/* Exact macOS 27 Preview unified thumbnail selection card (PreviewSidebar.kt lines 385-430) */
const ThumbnailRow: React.FC<{
  pdfDoc: PDFDocumentProxy;
  pageNumber: number;
  rotation: number;
  selected: boolean;
  sidebarFocused: boolean;
  darkTheme: boolean;
  darkInvert: boolean;
  onClick: () => void;
}> = ({ pdfDoc, pageNumber, rotation, selected, sidebarFocused, darkTheme, darkInvert, onClick }) => {
  const ref = useRef<HTMLButtonElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [visible, setVisible] = useState(pageNumber <= 12);
  const [aspect, setAspect] = useState<number>(0.73);

  useEffect(() => {
    const el = ref.current;
    if (!el || visible || typeof IntersectionObserver === 'undefined') return;
    const obs = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting) {
          setVisible(true);
          obs.disconnect();
        }
      },
      { rootMargin: '240px 0px' },
    );
    obs.observe(el);
    return () => obs.disconnect();
  }, [visible]);

  useEffect(() => {
    if (!visible) return;
    let cancelled = false;
    (async () => {
      try {
        const page = await pdfDoc.getPage(pageNumber);
        if (cancelled) return;
        const effectiveRot = (page.rotate + rotation) % 360;
        const base = page.getViewport({ scale: 1, rotation: effectiveRot });
        const ratio = base.width / Math.max(1, base.height);
        setAspect(Math.max(0.45, Math.min(1.85, ratio)));
        const scale = 280 / Math.max(1, base.width);
        const viewport = page.getViewport({ scale, rotation: effectiveRot });
        const canvas = canvasRef.current;
        if (!canvas || cancelled) return;
        canvas.width = Math.round(viewport.width);
        canvas.height = Math.round(viewport.height);
        const ctx = canvas.getContext('2d');
        if (!ctx) return;
        ctx.fillStyle = '#FFFFFF';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        await page.render({ canvasContext: ctx, viewport }).promise;
      } catch {
        // ignore cancellation
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [pdfDoc, pageNumber, rotation, visible]);

  // Authentic macOS 27 Preview focus-aware card fill: #0070F5 focused / #AAB4C8 (light) or #565C6B (dark) unfocused!
  const cardBg = !selected
    ? 'transparent'
    : sidebarFocused
      ? darkTheme
        ? '#0A84FF'
        : '#0070F5'
      : darkTheme
        ? '#565C6B'
        : '#AAB4C8';

  const numberColor = selected
    ? sidebarFocused || darkTheme
      ? '#FFFFFF'
      : '#1D1D1F'
    : darkTheme
      ? '#AEAEB2'
      : '#6E6E73';

  return (
    <button ref={ref} type="button" className={`pv-thumb-item ${selected ? 'pv-selected' : ''}`} onClick={onClick}>
      <div className="pv-thumb-card" style={{ backgroundColor: cardBg }}>
        <div
          className={`pv-thumb-frame ${darkInvert ? 'pv-pdf-invert' : ''}`}
          style={{ aspectRatio: String(aspect) }}
        >
          <canvas
            ref={canvasRef}
            className="pv-pdf-canvas"
            style={{ width: '100%', height: '100%', objectFit: 'cover', display: 'block' }}
          />
        </div>
        <span
          style={{
            fontSize: '11.5px',
            lineHeight: '14px',
            fontWeight: selected ? 600 : 500,
            color: numberColor,
            fontVariantNumeric: 'tabular-nums',
          }}
        >
          {pageNumber}
        </span>
      </div>
    </button>
  );
};

function formatReaderBytes(bytes: number): string {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  if (bytes >= 1024) return `${Math.round(bytes / 1024)} KB`;
  if (bytes > 0) return `${bytes} B`;
  return 'PDF';
}
