import React, { useEffect, useId, useMemo, useRef, useState } from 'react';
import { getOpticalMaps, supportsBackdropSvgFilter } from './refractionMap';
import { LiquidGlassPresets, LiquidGlassStyle } from './tokens';

export interface LiquidGlassSurfaceProps {
  children?: React.ReactNode;
  style?: LiquidGlassStyle;
  pressLens?: number;
  className?: string;
  inlineStyle?: React.CSSProperties;
  enableRefraction?: boolean;
  onClick?: React.MouseEventHandler<HTMLDivElement>;
  onPointerDown?: React.PointerEventHandler<HTMLDivElement>;
  onPointerUp?: React.PointerEventHandler<HTMLDivElement>;
  onPointerLeave?: React.PointerEventHandler<HTMLDivElement>;
  onPointerCancel?: React.PointerEventHandler<HTMLDivElement>;
  role?: string;
  tabIndex?: number;
  onKeyDown?: React.KeyboardEventHandler<HTMLDivElement>;
  'aria-label'?: string;
}

/**
 * Liquid Glass v3 Surface:
 * - Lossless RGB chromatic dispersion + strong inward Snell SDF bevel refraction via Chromium SVG <filter>
 *   (no internal SVG blur => zero black-edge darkening; pure white stays 100% luminous white!)
 * - Chained with ultra-clean low hardware blur + vibrancy lift so underlying colors visibly bend through the glass lip.
 * - Opposing 135° prismatic specular rim, glass thickness inner bevel, and live cursor sheen.
 */
export const LiquidGlassSurface: React.FC<LiquidGlassSurfaceProps> = ({
  children,
  style = LiquidGlassPresets.lightPill(),
  pressLens = 0,
  className = '',
  inlineStyle,
  enableRefraction = true,
  onClick,
  onPointerDown,
  onPointerUp,
  onPointerLeave,
  onPointerCancel,
  role,
  tabIndex,
  onKeyDown,
  'aria-label': ariaLabel,
}) => {
  const rawId = useId();
  const filterId = `lg-v3-${rawId.replace(/[^a-zA-Z0-9_-]/g, '')}`;
  const containerRef = useRef<HTMLDivElement | null>(null);
  const [size, setSize] = useState<{ w: number; h: number }>({ w: 0, h: 0 });

  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;

    const update = () => {
      const rect = el.getBoundingClientRect();
      const w = Math.round(rect.width);
      const h = Math.round(rect.height);
      setSize((prev) => (prev.w === w && prev.h === h ? prev : { w, h }));
    };

    update();
    if (typeof ResizeObserver !== 'undefined') {
      const observer = new ResizeObserver(update);
      observer.observe(el);
      return () => observer.disconnect();
    }
  }, []);

  const maps = useMemo(() => {
    if (size.w < 6 || size.h < 6) return null;
    return getOpticalMaps(
      size.w,
      size.h,
      style.cornerRadius,
      style.bezelWidth,
      style.specularIntensity,
      style.isDark,
    );
  }, [size.w, size.h, style.cornerRadius, style.bezelWidth, style.specularIntensity, style.isDark]);

  const useSvgBackdrop = enableRefraction && supportsBackdropSvgFilter() && maps !== null;
  const effectiveScale = style.refractionStrength * (1 + pressLens * 0.45);
  const ca = style.chromaticAberration * (1 + pressLens * 0.35);
  const satPct = Math.round((1 + style.vibrancyBoost) * 100);
  const brightnessVal = style.isDark ? 1.1 : 1.035;

  const shadowCss = style.isDark
    ? `0 0 0 0.5px rgba(255, 255, 255, 0.14), 0 1px 3px rgba(0, 0, 0, 0.36), 0 ${Math.round(style.shadowElevation * 0.7)}px ${Math.round(style.shadowElevation * 1.9)}px rgba(0, 0, 0, 0.42)`
    : `0 0 0 0.5px rgba(0, 0, 0, 0.08), 0 1px 2px rgba(0, 0, 0, 0.04), 0 ${Math.round(style.shadowElevation * 0.55)}px ${Math.round(style.shadowElevation * 1.65)}px rgba(0, 0, 0, 0.045)`;

  const backdropFilterValue = useSvgBackdrop
    ? `url(#${filterId}) blur(${style.blurRadius}px) saturate(${satPct}%) contrast(1.02) brightness(${brightnessVal})`
    : `blur(${Math.max(style.blurRadius, 12)}px) saturate(${satPct}%) brightness(${brightnessVal})`;

  const handlePointerMove: React.PointerEventHandler<HTMLDivElement> = (e) => {
    const el = containerRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    const x = ((e.clientX - rect.left) / Math.max(1, rect.width)) * 100;
    const y = ((e.clientY - rect.top) / Math.max(1, rect.height)) * 100;
    el.style.setProperty('--lg-mx', `${x.toFixed(1)}%`);
    el.style.setProperty('--lg-my', `${y.toFixed(1)}%`);
  };

  return (
    <div
      ref={containerRef}
      role={role}
      tabIndex={tabIndex}
      aria-label={ariaLabel}
      className={`lg-surface ${style.isDark ? 'lg-dark' : 'lg-light'} ${className}`}
      style={{
        borderRadius: `${style.cornerRadius}px`,
        boxShadow: shadowCss,
        ...inlineStyle,
      }}
      onClick={onClick}
      onKeyDown={onKeyDown}
      onPointerMove={handlePointerMove}
      onPointerDown={onPointerDown}
      onPointerUp={onPointerUp}
      onPointerLeave={onPointerLeave}
      onPointerCancel={onPointerCancel}
    >
      {/* Lossless Snell Bevel Refraction + Prismatic RGB Edge Dispersion Filter */}
      {useSvgBackdrop && maps && (
        <svg className="lg-svg-defs" aria-hidden="true" focusable="false">
          <defs>
            <filter
              id={filterId}
              x="0%"
              y="0%"
              width="100%"
              height="100%"
              colorInterpolationFilters="sRGB"
            >
              <feImage
                href={maps.displacementUrl}
                x="0"
                y="0"
                width="100%"
                height="100%"
                preserveAspectRatio="none"
                result="dispMap"
              />
              {ca > 0.2 ? (
                <>
                  <feDisplacementMap
                    in="SourceGraphic"
                    in2="dispMap"
                    scale={effectiveScale + ca}
                    xChannelSelector="R"
                    yChannelSelector="G"
                    result="dispR"
                  />
                  <feColorMatrix
                    in="dispR"
                    type="matrix"
                    values="1 0 0 0 0  0 0 0 0 0  0 0 0 0 0  0 0 0 1 0"
                    result="chanR"
                  />
                  <feDisplacementMap
                    in="SourceGraphic"
                    in2="dispMap"
                    scale={effectiveScale}
                    xChannelSelector="R"
                    yChannelSelector="G"
                    result="dispG"
                  />
                  <feColorMatrix
                    in="dispG"
                    type="matrix"
                    values="0 0 0 0 0  0 1 0 0 0  0 0 0 0 0  0 0 0 1 0"
                    result="chanG"
                  />
                  <feDisplacementMap
                    in="SourceGraphic"
                    in2="dispMap"
                    scale={Math.max(0, effectiveScale - ca)}
                    xChannelSelector="R"
                    yChannelSelector="G"
                    result="dispB"
                  />
                  <feColorMatrix
                    in="dispB"
                    type="matrix"
                    values="0 0 0 0 0  0 0 0 0 0  0 0 1 0 0  0 0 0 1 0"
                    result="chanB"
                  />
                  <feBlend in="chanR" in2="chanG" mode="screen" result="rg" />
                  <feBlend in="rg" in2="chanB" mode="screen" />
                </>
              ) : (
                <feDisplacementMap
                  in="SourceGraphic"
                  in2="dispMap"
                  scale={effectiveScale}
                  xChannelSelector="R"
                  yChannelSelector="G"
                />
              )}
            </filter>
          </defs>
        </svg>
      )}

      {/* Crystal translucent refracted backdrop */}
      <div
        className="lg-backdrop-layer"
        style={{
          borderRadius: `${style.cornerRadius}px`,
          backgroundColor: style.tintColor,
          backdropFilter: backdropFilterValue,
          WebkitBackdropFilter: backdropFilterValue,
        }}
      />

      {/* Ultra-sheer convex liquid dome sheen (preserves crystal clarity instead of milky fog) */}
      <div
        className="lg-dome-layer"
        style={{ borderRadius: `${style.cornerRadius}px` }}
      />

      {/* Live cursor-following specular sheen */}
      <div
        className="lg-cursor-sheen"
        style={{ borderRadius: `${style.cornerRadius}px` }}
      />

      {/* SDF 135° opposing corner glint + inner bevel thickness */}
      {maps && (
        <div
          className="lg-specular-layer"
          style={{
            borderRadius: `${style.cornerRadius}px`,
            backgroundImage: `url(${maps.specularUrl})`,
          }}
        />
      )}

      {/* Masked 135° prismatic specular glass rim */}
      <div
        className="lg-rim-layer"
        style={{ borderRadius: `${style.cornerRadius}px` }}
      />

      {/* Foreground interactive children */}
      <div className="lg-content">{children}</div>
    </div>
  );
};
