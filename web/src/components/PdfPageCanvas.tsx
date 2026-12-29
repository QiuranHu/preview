import React, { useEffect, useRef, useState } from 'react';
import type { PDFDocumentProxy } from 'pdfjs-dist';
import { InkStroke, MarkupTool } from '../storage/types';

interface PdfPageCanvasProps {
  pdfDoc: PDFDocumentProxy;
  pageNumber: number; // 1-based
  zoom: number;
  rotation?: number;
  baseWidth: number;
  darkInvert: boolean;
  strokes: InkStroke[];
  markupTool: MarkupTool;
  markupColor: string;
  onAddStroke: (stroke: InkStroke) => void;
  onPageVisible?: (pageNumber: number) => void;
  onPageTap?: () => void;
}

export const PdfPageCanvas: React.FC<PdfPageCanvasProps> = ({
  pdfDoc,
  pageNumber,
  zoom,
  rotation = 0,
  baseWidth,
  darkInvert,
  strokes,
  markupTool,
  markupColor,
  onAddStroke,
  onPageVisible,
  onPageTap,
}) => {
  const shellRef = useRef<HTMLDivElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [inView, setInView] = useState(pageNumber <= 3);
  const [dimensions, setDimensions] = useState<{ w: number; h: number }>({
    w: Math.round(baseWidth * zoom),
    h: Math.round(baseWidth * zoom * 1.414),
  });
  const [draftPoints, setDraftPoints] = useState<Array<{ x: number; y: number }> | null>(null);

  // Lazy visibility observer
  useEffect(() => {
    const el = shellRef.current;
    if (!el || typeof IntersectionObserver === 'undefined') {
      setInView(true);
      return;
    }
    const loadObs = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting) setInView(true);
      },
      { rootMargin: '600px 0px' },
    );
    loadObs.observe(el);

    const activeObs = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting && entries[0].intersectionRatio > 0.35) {
          onPageVisible?.(pageNumber);
        }
      },
      { threshold: [0.35, 0.65] },
    );
    activeObs.observe(el);

    return () => {
      loadObs.disconnect();
      activeObs.disconnect();
    };
  }, [pageNumber, onPageVisible]);

  // High-DPI PDF.js Canvas render
  useEffect(() => {
    if (!inView) return;
    let cancelled = false;
    let renderTask: { cancel(): void; promise: Promise<void> } | null = null;

    (async () => {
      try {
        const page = await pdfDoc.getPage(pageNumber);
        if (cancelled) return;
        const effectiveRot = (page.rotate + rotation) % 360;
        const unscaled = page.getViewport({ scale: 1, rotation: effectiveRot });
        const cssScale = (baseWidth * zoom) / Math.max(1, unscaled.width);
        const cssViewport = page.getViewport({ scale: cssScale, rotation: effectiveRot });
        const cssW = Math.round(cssViewport.width);
        const cssH = Math.round(cssViewport.height);
        setDimensions((prev) => (prev.w === cssW && prev.h === cssH ? prev : { w: cssW, h: cssH }));

        const canvas = canvasRef.current;
        if (!canvas || cancelled) return;
        const dpr = Math.min(window.devicePixelRatio || 1, 2.5);
        canvas.width = Math.round(cssW * dpr);
        canvas.height = Math.round(cssH * dpr);
        const ctx = canvas.getContext('2d');
        if (!ctx) return;

        ctx.save();
        ctx.fillStyle = '#FFFFFF';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        ctx.restore();

        const renderViewport = page.getViewport({ scale: cssScale * dpr, rotation: effectiveRot });
        renderTask = page.render({ canvasContext: ctx, viewport: renderViewport });
        await renderTask.promise;
      } catch {
        // Ignore expected render cancellation when zoom/scroll changes rapidly
      }
    })();

    return () => {
      cancelled = true;
      try {
        renderTask?.cancel();
      } catch {
        // ignore
      }
    };
  }, [pdfDoc, pageNumber, zoom, rotation, baseWidth, inView]);

  const toNormPoint = (e: React.PointerEvent<SVGSVGElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    return {
      x: Math.max(0, Math.min(1, (e.clientX - rect.left) / Math.max(1, rect.width))),
      y: Math.max(0, Math.min(1, (e.clientY - rect.top) / Math.max(1, rect.height))),
    };
  };

  const handlePointerDown = (e: React.PointerEvent<SVGSVGElement>) => {
    if (markupTool === 'none') return;
    e.stopPropagation();
    e.currentTarget.setPointerCapture(e.pointerId);
    setDraftPoints([toNormPoint(e)]);
  };

  const handlePointerMove = (e: React.PointerEvent<SVGSVGElement>) => {
    if (!draftPoints || markupTool === 'none') return;
    e.stopPropagation();
    const pt = toNormPoint(e);
    setDraftPoints((prev) => (prev ? [...prev, pt] : [pt]));
  };

  const finishStroke = () => {
    if (!draftPoints || draftPoints.length < 2) {
      setDraftPoints(null);
      return;
    }
    const stroke: InkStroke = {
      id: `st_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
      pageNumber,
      color: markupColor,
      width: markupTool === 'highlight' ? 18 : 2.6,
      isHighlighter: markupTool === 'highlight',
      points: draftPoints,
    };
    setDraftPoints(null);
    onAddStroke(stroke);
  };

  const renderPathD = (pts: Array<{ x: number; y: number }>) => {
    if (pts.length === 0) return '';
    return pts
      .map((p, idx) => `${idx === 0 ? 'M' : 'L'} ${(p.x * dimensions.w).toFixed(1)} ${(p.y * dimensions.h).toFixed(1)}`)
      .join(' ');
  };

  return (
    <div
      ref={shellRef}
      id={`pv-page-${pageNumber}`}
      className={`pv-pdf-page-shell ${darkInvert ? 'pv-pdf-invert' : ''}`}
      onClick={() => {
        if (markupTool === 'none') onPageTap?.();
      }}
      style={{
        width: `${dimensions.w}px`,
        height: `${dimensions.h}px`,
      }}
    >
      <canvas
        ref={canvasRef}
        className="pv-pdf-canvas"
        style={{
          width: `${dimensions.w}px`,
          height: `${dimensions.h}px`,
          display: 'block',
        }}
      />

      {/* Interactive SVG Markup Layer (Highlight & Freehand Pen) */}
      <svg
        width={dimensions.w}
        height={dimensions.h}
        viewBox={`0 0 ${dimensions.w} ${dimensions.h}`}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={finishStroke}
        onPointerCancel={finishStroke}
        style={{
          position: 'absolute',
          inset: 0,
          pointerEvents: markupTool === 'none' ? 'none' : 'auto',
          cursor: markupTool === 'none' ? 'default' : 'crosshair',
          touchAction: markupTool === 'none' ? 'auto' : 'none',
        }}
      >
        {strokes.map((st) => (
          <path
            key={st.id}
            d={renderPathD(st.points)}
            fill="none"
            stroke={st.color}
            strokeWidth={st.width * zoom}
            strokeLinecap="round"
            strokeLinejoin="round"
            style={{
              mixBlendMode: st.isHighlighter ? (darkInvert ? 'screen' : 'multiply') : 'normal',
              opacity: st.isHighlighter ? (darkInvert ? 0.44 : 0.55) : 0.92,
            }}
          />
        ))}
        {draftPoints && draftPoints.length > 1 && (
          <path
            d={renderPathD(draftPoints)}
            fill="none"
            stroke={markupColor}
            strokeWidth={(markupTool === 'highlight' ? 18 : 2.6) * zoom}
            strokeLinecap="round"
            strokeLinejoin="round"
            style={{
              mixBlendMode: markupTool === 'highlight' ? (darkInvert ? 'screen' : 'multiply') : 'normal',
              opacity: markupTool === 'highlight' ? (darkInvert ? 0.44 : 0.55) : 0.92,
            }}
          />
        )}
      </svg>
    </div>
  );
};
