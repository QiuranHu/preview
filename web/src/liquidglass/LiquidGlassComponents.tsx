import React, { useMemo, useState } from 'react';
import { LiquidGlassSurface } from './LiquidGlassSurface';
import { LiquidGlassColors, LiquidGlassPresets } from './tokens';

export interface LiquidGlassPillProps {
  children?: React.ReactNode;
  darkTheme?: boolean;
  height?: number;
  horizontalPadding?: number;
  className?: string;
  style?: React.CSSProperties;
  enableRefraction?: boolean;
  onClick?: React.MouseEventHandler<HTMLDivElement>;
}

export const LiquidGlassPill: React.FC<LiquidGlassPillProps> = ({
  children,
  darkTheme = false,
  height = 38,
  horizontalPadding = 4,
  className = '',
  style,
  enableRefraction = true,
  onClick,
}) => {
  const glassStyle = useMemo(
    () => (darkTheme ? LiquidGlassPresets.darkPill(height / 2) : LiquidGlassPresets.lightPill(height / 2)),
    [darkTheme, height],
  );

  return (
    <LiquidGlassSurface
      style={glassStyle}
      className={className}
      enableRefraction={enableRefraction}
      onClick={onClick}
      inlineStyle={{
        height: `${height}px`,
        ...style,
      }}
    >
      <div
        className="lg-pill-inner"
        style={{ paddingLeft: `${horizontalPadding}px`, paddingRight: `${horizontalPadding}px` }}
      >
        {children}
      </div>
    </LiquidGlassSurface>
  );
};

export interface LiquidGlassCircleButtonProps {
  onClick?: () => void;
  children?: React.ReactNode;
  darkTheme?: boolean;
  size?: number;
  active?: boolean;
  disabled?: boolean;
  title?: string;
  className?: string;
  enableRefraction?: boolean;
}

export const LiquidGlassCircleButton: React.FC<LiquidGlassCircleButtonProps> = ({
  onClick,
  children,
  darkTheme = false,
  size = 38,
  active = false,
  disabled = false,
  title,
  className = '',
  enableRefraction = true,
}) => {
  const [pressed, setPressed] = useState(false);

  const glassStyle = useMemo(() => {
    const base = darkTheme ? LiquidGlassPresets.darkPill(size / 2) : LiquidGlassPresets.lightPill(size / 2);
    return active ? { ...base, tintColor: 'rgba(0, 122, 255, 0.90)' } : base;
  }, [darkTheme, size, active]);

  return (
    <LiquidGlassSurface
      role="button"
      tabIndex={disabled ? -1 : 0}
      aria-label={title}
      style={glassStyle}
      pressLens={pressed ? 1 : 0}
      enableRefraction={enableRefraction}
      className={`lg-circle-btn ${className}`}
      inlineStyle={{
        width: `${size}px`,
        height: `${size}px`,
        transform: pressed ? 'scale(0.93)' : undefined,
        opacity: disabled ? 0.42 : 1,
        pointerEvents: disabled ? 'none' : undefined,
      }}
      onKeyDown={(e) => {
        if (!disabled && (e.key === 'Enter' || e.key === ' ')) {
          e.preventDefault();
          onClick?.();
        }
      }}
      onPointerDown={() => !disabled && setPressed(true)}
      onPointerUp={() => setPressed(false)}
      onPointerLeave={() => setPressed(false)}
      onPointerCancel={() => setPressed(false)}
      onClick={() => {
        if (!disabled) onClick?.();
      }}
    >
      <span
        title={title}
        style={{
          display: 'inline-flex',
          alignItems: 'center',
          justifyContent: 'center',
          pointerEvents: 'none',
          color: active ? '#FFFFFF' : darkTheme ? LiquidGlassColors.textPrimaryDark : LiquidGlassColors.textPrimaryLight,
        }}
      >
        {children}
      </span>
    </LiquidGlassSurface>
  );
};

export interface LiquidGlassSegmentButtonProps {
  onClick?: () => void;
  children?: React.ReactNode;
  disabled?: boolean;
  selected?: boolean;
  darkTheme?: boolean;
  horizontalPadding?: number;
  title?: string;
  className?: string;
}

export const LiquidGlassSegmentButton: React.FC<LiquidGlassSegmentButtonProps> = ({
  onClick,
  children,
  disabled = false,
  selected = false,
  darkTheme = false,
  horizontalPadding = 7,
  title,
  className = '',
}) => {
  return (
    <button
      type="button"
      title={title}
      aria-label={title}
      disabled={disabled}
      onClick={onClick}
      className={`lg-seg-btn ${darkTheme ? 'lg-dark' : 'lg-light'} ${selected ? 'lg-selected' : ''} ${className}`}
      style={{
        paddingLeft: `${horizontalPadding}px`,
        paddingRight: `${horizontalPadding}px`,
      }}
    >
      {children}
    </button>
  );
};

export const LiquidGlassPillDivider: React.FC<{ darkTheme?: boolean }> = ({ darkTheme = false }) => (
  <div
    className="lg-pill-divider"
    style={{
      backgroundColor: darkTheme ? LiquidGlassColors.dividerDark : 'rgba(0, 0, 0, 0.16)',
    }}
  />
);

export interface LiquidGlassPanelProps {
  children?: React.ReactNode;
  darkTheme?: boolean;
  cornerRadius?: number;
  className?: string;
  style?: React.CSSProperties;
  enableRefraction?: boolean;
  onClick?: React.MouseEventHandler<HTMLDivElement>;
}

export const LiquidGlassPanel: React.FC<LiquidGlassPanelProps> = ({
  children,
  darkTheme = false,
  cornerRadius = 22,
  className = '',
  style,
  enableRefraction = true,
  onClick,
}) => {
  const glassStyle = useMemo(
    () => (darkTheme ? LiquidGlassPresets.darkPanel(cornerRadius) : LiquidGlassPresets.lightPanel(cornerRadius)),
    [darkTheme, cornerRadius],
  );

  return (
    <LiquidGlassSurface
      style={glassStyle}
      className={className}
      inlineStyle={style}
      enableRefraction={enableRefraction}
      onClick={onClick}
    >
      {children}
    </LiquidGlassSurface>
  );
};

export interface LiquidGlassSidebarProps {
  children?: React.ReactNode;
  darkTheme?: boolean;
  width?: number;
  cornerRadius?: number;
  className?: string;
  style?: React.CSSProperties;
  enableRefraction?: boolean;
}

/**
 * Authentic macOS 26 Tahoe / iPadOS 26 Floating Rounded Liquid Glass Sidebar Sheet.
 */
export const LiquidGlassSidebar: React.FC<LiquidGlassSidebarProps> = ({
  children,
  darkTheme = false,
  width = 216,
  cornerRadius = 22,
  className = '',
  style,
  enableRefraction = true,
}) => {
  const glassStyle = useMemo(
    () => (darkTheme ? LiquidGlassPresets.darkSidebar(cornerRadius) : LiquidGlassPresets.lightSidebar(cornerRadius)),
    [darkTheme, cornerRadius],
  );

  return (
    <LiquidGlassSurface
      style={glassStyle}
      className={`lg-sidebar-sheet ${className}`}
      enableRefraction={enableRefraction}
      inlineStyle={{
        width: `${width}px`,
        height: '100%',
        display: 'flex',
        flexDirection: 'column',
        alignItems: 'stretch',
        justifyContent: 'flex-start',
        ...style,
      }}
    >
      <div style={{ width: '100%', height: '100%', display: 'flex', flexDirection: 'column' }}>
        {children}
      </div>
    </LiquidGlassSurface>
  );
};

export interface LiquidGlassTabItem<T extends string = string> {
  id: T;
  label: string;
  icon: React.ReactNode;
}

export interface LiquidGlassTabBarProps<T extends string = string> {
  items: LiquidGlassTabItem<T>[];
  selectedId: T;
  onSelect: (id: T) => void;
  darkTheme?: boolean;
  tabWidth?: number;
  className?: string;
  style?: React.CSSProperties;
}

/**
 * Floating iOS 26 / iPadOS 26 Liquid Glass Tab Bar with spring-animated inner lens capsule.
 */
export function LiquidGlassTabBar<T extends string = string>({
  items,
  selectedId,
  onSelect,
  darkTheme = false,
  tabWidth = 104,
  className = '',
  style,
}: LiquidGlassTabBarProps<T>) {
  if (items.length === 0) return null;
  const selectedIdx = Math.max(0, items.findIndex((item) => item.id === selectedId));
  const activeTint = darkTheme ? '#FFFFFF' : '#1D1D1F';
  const inactiveTint = darkTheme ? '#9A9AA0' : '#6E6E73';

  return (
    <LiquidGlassPill
      darkTheme={darkTheme}
      height={62}
      horizontalPadding={4}
      className={className}
      style={style}
    >
      <div className="lg-tabbar-track" style={{ width: `${tabWidth * items.length}px` }}>
        <div
          className={`lg-tabbar-lens ${darkTheme ? 'lg-dark' : 'lg-light'}`}
          style={{
            width: `${tabWidth}px`,
            transform: `translateX(${selectedIdx * tabWidth}px)`,
          }}
        />
        {items.map((item) => {
          const selected = item.id === selectedId;
          return (
            <button
              key={item.id}
              type="button"
              className="lg-tabbar-btn"
              style={{
                width: `${tabWidth}px`,
                color: selected ? activeTint : inactiveTint,
              }}
              onClick={() => onSelect(item.id)}
            >
              <span style={{ display: 'inline-flex', width: 23, height: 23, alignItems: 'center', justifyContent: 'center' }}>
                {item.icon}
              </span>
              <span
                style={{
                  fontSize: '11px',
                  lineHeight: '12px',
                  fontWeight: selected ? 600 : 500,
                  letterSpacing: '-0.01em',
                }}
              >
                {item.label}
              </span>
            </button>
          );
        })}
      </div>
    </LiquidGlassPill>
  );
}
