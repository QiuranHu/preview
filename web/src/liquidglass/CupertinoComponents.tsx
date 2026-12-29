import React, { useEffect, useRef } from 'react';
import { LiquidGlassPanel } from './LiquidGlassComponents';
import { LiquidGlassColors } from './tokens';

export interface AppleTextProps {
  children: React.ReactNode;
  color?: string;
  size?: number;
  weight?: 400 | 500 | 600 | 700;
  lineHeight?: number | string;
  align?: React.CSSProperties['textAlign'];
  truncate?: boolean;
  tabularNums?: boolean;
  className?: string;
  style?: React.CSSProperties;
}

export const AppleText: React.FC<AppleTextProps> = ({
  children,
  color,
  size = 14,
  weight = 400,
  lineHeight,
  align,
  truncate = false,
  tabularNums = false,
  className = '',
  style,
}) => (
  <span
    className={`lg-text ${className}`}
    style={{
      color,
      fontSize: `${size}px`,
      fontWeight: weight,
      lineHeight: typeof lineHeight === 'number' ? `${lineHeight}px` : lineHeight,
      textAlign: align,
      fontVariantNumeric: tabularNums ? 'tabular-nums' : undefined,
      ...(truncate
        ? {
            overflow: 'hidden',
            textOverflow: 'ellipsis',
            whiteSpace: 'nowrap',
            display: 'block',
          }
        : undefined),
      ...style,
    }}
  >
    {children}
  </span>
);

export const AppleHairlineDivider: React.FC<{
  darkTheme?: boolean;
  style?: React.CSSProperties;
}> = ({ darkTheme = false, style }) => (
  <div
    style={{
      height: '1px',
      transform: 'scaleY(0.65)',
      transformOrigin: 'top',
      backgroundColor: darkTheme ? LiquidGlassColors.dividerDark : LiquidGlassColors.dividerLight,
      ...style,
    }}
  />
);

export interface AppleSwitchProps {
  checked: boolean;
  onCheckedChange: (checked: boolean) => void;
  darkTheme?: boolean;
  ariaLabel?: string;
}

export const AppleSwitch: React.FC<AppleSwitchProps> = ({
  checked,
  onCheckedChange,
  darkTheme = false,
  ariaLabel,
}) => (
  <button
    type="button"
    role="switch"
    aria-checked={checked}
    aria-label={ariaLabel}
    className="lg-switch"
    onClick={() => onCheckedChange(!checked)}
    style={{
      backgroundColor: checked
        ? LiquidGlassColors.systemGreen
        : darkTheme
          ? 'rgba(255, 255, 255, 0.24)'
          : 'rgba(0, 0, 0, 0.14)',
      borderColor: checked
        ? 'transparent'
        : darkTheme
          ? 'rgba(255, 255, 255, 0.14)'
          : 'rgba(0, 0, 0, 0.08)',
    }}
  >
    <span
      className="lg-switch-thumb"
      style={{
        transform: `translateX(${checked ? 20 : 0}px)`,
      }}
    />
  </button>
);

export interface AppleSegmentedControlProps<T extends string = string> {
  options: Array<{ value: T; label: string }>;
  selected: T;
  onSelect: (value: T) => void;
  darkTheme?: boolean;
  className?: string;
}

export function AppleSegmentedControl<T extends string = string>({
  options,
  selected,
  onSelect,
  darkTheme = false,
  className = '',
}: AppleSegmentedControlProps<T>) {
  const secondaryText = darkTheme ? LiquidGlassColors.textSecondaryDark : LiquidGlassColors.textSecondaryLight;

  return (
    <div className={`lg-segmented ${darkTheme ? 'lg-dark' : 'lg-light'} ${className}`}>
      {options.map((opt) => {
        const active = opt.value === selected;
        return (
          <button
            key={opt.value}
            type="button"
            className={`lg-segmented-item ${active ? 'lg-active' : ''}`}
            style={{
              color: active ? (darkTheme ? '#FFFFFF' : '#1D1D1F') : secondaryText,
              fontWeight: active ? 600 : 400,
            }}
            onClick={() => onSelect(opt.value)}
          >
            {opt.label}
          </button>
        );
      })}
    </div>
  );
}

/** Authentic 12-petal macOS / iOS radial Activity Indicator */
export const AppleSpinner: React.FC<{ size?: number; color?: string }> = ({
  size = 22,
  color = LiquidGlassColors.textSecondaryLight,
}) => (
  <svg width={size} height={size} viewBox="0 0 24 24" aria-label="Loading">
    {Array.from({ length: 12 }, (_, i) => {
      const deg = i * 30;
      const delay = `${(-1 + i / 12) * 0.9}s`;
      return (
        <line
          key={i}
          x1="12"
          y1="2.2"
          x2="12"
          y2="6.8"
          stroke={color}
          strokeWidth="2.1"
          strokeLinecap="round"
          transform={`rotate(${deg} 12 12)`}
          style={{
            animation: `lg-spinner-fade 0.9s linear ${delay} infinite`,
          }}
        />
      );
    })}
  </svg>
);

export const AppleProgressBar: React.FC<{
  progress: number;
  darkTheme?: boolean;
  style?: React.CSSProperties;
}> = ({ progress, darkTheme = false, style }) => {
  const pct = Math.max(0, Math.min(1, progress)) * 100;
  return (
    <div
      style={{
        width: '100%',
        height: '2.5px',
        borderRadius: '999px',
        overflow: 'hidden',
        backgroundColor: darkTheme ? 'rgba(255,255,255,0.16)' : 'rgba(0,0,0,0.10)',
        ...style,
      }}
    >
      <div
        style={{
          width: `${pct}%`,
          height: '100%',
          borderRadius: '999px',
          backgroundColor: LiquidGlassColors.appleBlue,
          transition: 'width 200ms ease',
        }}
      />
    </div>
  );
};

export interface LiquidGlassDropdownMenuProps {
  expanded: boolean;
  onDismiss: () => void;
  darkTheme?: boolean;
  align?: 'left' | 'right' | 'center';
  topOffset?: number;
  children: React.ReactNode;
}

export const LiquidGlassDropdownMenu: React.FC<LiquidGlassDropdownMenuProps> = ({
  expanded,
  onDismiss,
  darkTheme = false,
  align = 'left',
  topOffset = 44,
  children,
}) => {
  const menuRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!expanded) return;
    const onPointerDown = (e: PointerEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        onDismiss();
      }
    };
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDismiss();
    };
    window.addEventListener('pointerdown', onPointerDown, true);
    window.addEventListener('keydown', onKeyDown);
    return () => {
      window.removeEventListener('pointerdown', onPointerDown, true);
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [expanded, onDismiss]);

  if (!expanded) return null;

  const posStyle: React.CSSProperties =
    align === 'right'
      ? { top: `${topOffset}px`, right: 0 }
      : align === 'center'
        ? { top: `${topOffset}px`, left: '50%', transform: 'translateX(-50%)' }
        : { top: `${topOffset}px`, left: 0 };

  return (
    <div
      ref={menuRef}
      className={`lg-dropdown-menu ${darkTheme ? 'lg-dark' : 'lg-light'}`}
      style={posStyle}
      role="menu"
    >
      {children}
    </div>
  );
};

export interface AppleMenuItemProps {
  text: string;
  onClick: () => void;
  darkTheme?: boolean;
  leadingIcon?: React.ReactNode;
  checked?: boolean;
  reserveCheckSlot?: boolean;
  destructive?: boolean;
}

export const AppleMenuItem: React.FC<AppleMenuItemProps> = ({
  text,
  onClick,
  darkTheme = false,
  leadingIcon,
  checked = false,
  reserveCheckSlot = false,
  destructive = false,
}) => {
  const color = destructive
    ? LiquidGlassColors.destructiveRed
    : darkTheme
      ? LiquidGlassColors.textPrimaryDark
      : LiquidGlassColors.textPrimaryLight;

  return (
    <button type="button" role="menuitem" className="lg-menu-item" style={{ color }} onClick={onClick}>
      {leadingIcon ? (
        <span style={{ display: 'inline-flex', width: 18, height: 18, alignItems: 'center', justifyContent: 'center' }}>
          {leadingIcon}
        </span>
      ) : reserveCheckSlot || checked ? (
        <span style={{ display: 'inline-flex', width: 16, height: 16, alignItems: 'center', justifyContent: 'center' }}>
          {checked && (
            <svg width="13" height="13" viewBox="0 0 14 14" fill="none">
              <path
                d="M2.2 7.5L5.6 10.9L12 3.3"
                stroke={LiquidGlassColors.appleBlue}
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
          )}
        </span>
      ) : null}
      <span style={{ flex: 1, fontWeight: checked ? 600 : 400, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
        {text}
      </span>
      {leadingIcon && checked && (
        <span style={{ display: 'inline-flex', width: 16, height: 16, alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
          <svg width="13" height="13" viewBox="0 0 14 14" fill="none">
            <path
              d="M2.2 7.5L5.6 10.9L12 3.3"
              stroke={LiquidGlassColors.appleBlue}
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
        </span>
      )}
    </button>
  );
};

export interface AppleTextFieldProps {
  value: string;
  onChange: (value: string) => void;
  placeholder?: string;
  darkTheme?: boolean;
  multiline?: boolean;
  rows?: number;
  autoFocus?: boolean;
  onEnter?: () => void;
  style?: React.CSSProperties;
}

export const AppleTextField: React.FC<AppleTextFieldProps> = ({
  value,
  onChange,
  placeholder,
  darkTheme = false,
  multiline = false,
  rows = 3,
  autoFocus = false,
  onEnter,
  style,
}) => {
  const cls = `lg-textfield ${darkTheme ? 'lg-dark' : 'lg-light'}`;
  if (multiline) {
    return (
      <textarea
        className={cls}
        value={value}
        rows={rows}
        autoFocus={autoFocus}
        placeholder={placeholder}
        onChange={(e) => onChange(e.target.value)}
        style={{ resize: 'vertical', ...style }}
      />
    );
  }
  return (
    <input
      type="text"
      className={cls}
      value={value}
      autoFocus={autoFocus}
      placeholder={placeholder}
      onChange={(e) => onChange(e.target.value)}
      onKeyDown={(e) => {
        if (e.key === 'Enter') onEnter?.();
      }}
      style={style}
    />
  );
};

export interface AppleActionButtonProps {
  text: string;
  onClick: () => void;
  primary?: boolean;
  destructive?: boolean;
  darkTheme?: boolean;
  style?: React.CSSProperties;
}

export const AppleActionButton: React.FC<AppleActionButtonProps> = ({
  text,
  onClick,
  primary = false,
  destructive = false,
  darkTheme = false,
  style,
}) => {
  const background = primary
    ? 'linear-gradient(180deg, #1A8CFF, #007AFF)'
    : destructive
      ? 'linear-gradient(180deg, rgba(229, 57, 53, 0.16), rgba(229, 57, 53, 0.11))'
      : darkTheme
        ? 'linear-gradient(180deg, rgba(255,255,255,0.19), rgba(255,255,255,0.11))'
        : 'linear-gradient(180deg, rgba(255,255,255,0.82), rgba(236,236,240,0.68))';

  const border = primary
    ? '0.75px solid rgba(255,255,255,0.36)'
    : darkTheme
      ? '0.75px solid rgba(255,255,255,0.22)'
      : '0.75px solid rgba(0,0,0,0.12)';

  const color = primary
    ? '#FFFFFF'
    : destructive
      ? LiquidGlassColors.destructiveRed
      : darkTheme
        ? LiquidGlassColors.textPrimaryDark
        : LiquidGlassColors.textPrimaryLight;

  const boxShadow = primary
    ? '0 4px 12px rgba(0, 122, 255, 0.34)'
    : '0 1px 4px rgba(0, 0, 0, 0.08)';

  return (
    <button
      type="button"
      className="lg-action-btn"
      onClick={onClick}
      style={{ background, border, color, boxShadow, ...style }}
    >
      {text}
    </button>
  );
};

export interface AppleModalDialogProps {
  open: boolean;
  title: string;
  darkTheme?: boolean;
  onDismiss: () => void;
  actions?: React.ReactNode;
  children: React.ReactNode;
}

export const AppleModalDialog: React.FC<AppleModalDialogProps> = ({
  open,
  title,
  darkTheme = false,
  onDismiss,
  actions,
  children,
}) => {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDismiss();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onDismiss]);

  if (!open) return null;

  const primaryText = darkTheme ? LiquidGlassColors.textPrimaryDark : LiquidGlassColors.textPrimaryLight;

  return (
    <div className="lg-modal-scrim" onClick={onDismiss} role="dialog" aria-modal="true" aria-label={title}>
      <LiquidGlassPanel
        darkTheme={darkTheme}
        cornerRadius={22}
        className="lg-modal-card"
        onClick={(e) => e.stopPropagation()}
      >
        <div style={{ width: '100%', padding: '22px', display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <AppleText size={16.5} weight={600} color={primaryText}>
            {title}
          </AppleText>
          <div>{children}</div>
          {actions && (
            <div style={{ display: 'flex', justifyContent: 'flex-end', alignItems: 'center', gap: '8px', marginTop: '4px' }}>
              {actions}
            </div>
          )}
        </div>
      </LiquidGlassPanel>
    </div>
  );
};

export interface AppleGlassPopoverPanelProps {
  open: boolean;
  title: string;
  darkTheme?: boolean;
  alignment?: 'top-right' | 'top-left' | 'top-center';
  topMargin?: number;
  horizontalMargin?: number;
  minWidth?: number;
  maxWidth?: number;
  onDismiss: () => void;
  actions?: React.ReactNode;
  children: React.ReactNode;
}

export const AppleGlassPopoverPanel: React.FC<AppleGlassPopoverPanelProps> = ({
  open,
  title,
  darkTheme = false,
  alignment = 'top-right',
  topMargin = 58,
  horizontalMargin = 14,
  minWidth = 292,
  maxWidth = 348,
  onDismiss,
  actions,
  children,
}) => {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDismiss();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onDismiss]);

  if (!open) return null;

  const primaryText = darkTheme ? LiquidGlassColors.textPrimaryDark : LiquidGlassColors.textPrimaryLight;
  const justifyContent =
    alignment === 'top-left' ? 'flex-start' : alignment === 'top-center' ? 'center' : 'flex-end';

  return (
    <div
      className="lg-popover-scrim"
      onClick={onDismiss}
      style={{
        alignItems: 'flex-start',
        justifyContent,
        padding: `${topMargin}px ${horizontalMargin}px 16px`,
      }}
    >
      <LiquidGlassPanel
        darkTheme={darkTheme}
        cornerRadius={20}
        className="lg-popover-card"
        onClick={(e) => e.stopPropagation()}
        style={{
          minWidth: `${minWidth}px`,
          maxWidth: `${maxWidth}px`,
          maxHeight: 'calc(100vh - 90px)',
        }}
      >
        <div
          style={{
            width: '100%',
            padding: '16px 18px',
            display: 'flex',
            flexDirection: 'column',
            gap: '11px',
            maxHeight: 'calc(100vh - 90px)',
          }}
        >
          <AppleText size={15} weight={600} color={primaryText} style={{ letterSpacing: '-0.015em' }}>
            {title}
          </AppleText>
          <div style={{ overflowY: 'auto', flex: '1 1 auto' }}>{children}</div>
          {actions && (
            <div style={{ display: 'flex', justifyContent: 'flex-end', alignItems: 'center', gap: '8px', marginTop: '2px' }}>
              {actions}
            </div>
          )}
        </div>
      </LiquidGlassPanel>
    </div>
  );
};
