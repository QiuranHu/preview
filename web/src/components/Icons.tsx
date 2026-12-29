import React from 'react';

interface IconProps {
  size?: number;
  color?: string;
}

/**
 * Renders 100% authentic macOS 27 AppKit @4x Retina SF Symbol PNGs via CSS mask-image
 * so monochrome tinting (light / dark / Apple Blue / white) matches native AppKit pixel-for-pixel.
 *
 * AppKit 128x128 exports include native optical margins; `opticalScale` maps nominal icon size
 * to exact macOS 27 toolbar/sidebar glyph scale (matching Android PreviewTopToolbar 26-28dp).
 */
const SfSymbol: React.FC<{
  file: string;
  size: number;
  color?: string;
  opticalScale?: number;
}> = ({ file, size, color = 'currentColor', opticalScale = 1.48 }) => {
  const px = Math.round(size * opticalScale);
  const url = `url(/icons/${file}.png)`;
  return (
    <span
      aria-hidden="true"
      style={{
        display: 'inline-block',
        width: `${px}px`,
        height: `${px}px`,
        flexShrink: 0,
        backgroundColor: color,
        WebkitMaskImage: url,
        maskImage: url,
        WebkitMaskRepeat: 'no-repeat',
        maskRepeat: 'no-repeat',
        WebkitMaskPosition: 'center',
        maskPosition: 'center',
        WebkitMaskSize: 'contain',
        maskSize: 'contain',
      }}
    />
  );
};

/** Authentic macOS 27 Preview App Icon (exported directly from macOS Preview.app) */
export const PreviewBrandIcon: React.FC<{ size?: number }> = ({ size = 24 }) => (
  <img
    src="/icons/ic_preview_brand.png"
    alt="Preview"
    width={size}
    height={size}
    draggable={false}
    style={{ width: `${size}px`, height: `${size}px`, objectFit: 'contain', display: 'block', flexShrink: 0 }}
  />
);

/** Authentic macOS Finder Folder icon (full color) */
export const FinderFolderColorIcon: React.FC<{ size?: number }> = ({ size = 22 }) => (
  <img
    src="/icons/macos_finder_folder.png"
    alt=""
    width={size}
    height={size}
    draggable={false}
    style={{ width: `${size}px`, height: `${size}px`, objectFit: 'contain', display: 'block', flexShrink: 0 }}
  />
);

/** Authentic macOS Finder PDF icon (full color) */
export const FinderPdfColorIcon: React.FC<{ size?: number }> = ({ size = 22 }) => (
  <img
    src="/icons/macos_finder_pdf.png"
    alt=""
    width={size}
    height={size}
    draggable={false}
    style={{ width: `${size}px`, height: `${size}px`, objectFit: 'contain', display: 'block', flexShrink: 0 }}
  />
);

export const SidebarLeftIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_sidebar_left" size={size} color={color} />
);

export const ChevronDownIcon: React.FC<IconProps> = ({ size = 12, color }) => (
  <SfSymbol file="sf_chevron_down" size={size} color={color} opticalScale={1.55} />
);

export const ChevronLeftIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_chevron_back" size={size} color={color} />
);

export const ChevronRightIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_chevron_right" size={size} color={color} />
);

export const ClockIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_clock" size={size} color={color} />
);

export const TabClockIcon: React.FC<IconProps> = ({ size = 22, color }) => (
  <SfSymbol file="sf_tab_clock" size={size} color={color} opticalScale={1.0} />
);

export const DeviceIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_ipad" size={size} color={color} />
);

export const TabDeviceIcon: React.FC<IconProps> = ({ size = 22, color }) => (
  <SfSymbol file="sf_tab_ipad" size={size} color={color} opticalScale={1.0} />
);

export const DocIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_doc" size={size} color={color} />
);

export const FolderIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_folder" size={size} color={color} />
);

export const GridIcon: React.FC<IconProps> = ({ size = 17, color }) => (
  <SfSymbol file="sf_grid" size={size} color={color} />
);

export const ListIcon: React.FC<IconProps> = ({ size = 17, color }) => (
  <SfSymbol file="sf_list" size={size} color={color} />
);

export const SortIcon: React.FC<IconProps> = ({ size = 17, color }) => (
  <SfSymbol file="sf_sort" size={size} color={color} />
);

export const PlusIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_plus" size={size} color={color} />
);

export const GearIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_gearshape" size={size} color={color} />
);

export const SearchIcon: React.FC<IconProps> = ({ size = 15, color }) => (
  <SfSymbol file="sf_search" size={size} color={color} />
);

export const ZoomInIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_zoom_in" size={size} color={color} opticalScale={1.52} />
);

export const ZoomOutIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_zoom_out" size={size} color={color} opticalScale={1.52} />
);

export const ZoomActualIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_zoom_actual" size={size} color={color} opticalScale={1.52} />
);

export const HighlighterIcon: React.FC<IconProps & { swatch?: string }> = ({ size = 18, color, swatch }) => (
  <span style={{ position: 'relative', display: 'inline-flex', alignItems: 'center', justifyContent: 'center' }}>
    <SfSymbol file="sf_highlighter" size={size} color={color} opticalScale={1.5} />
    {swatch && (
      <span
        style={{
          position: 'absolute',
          bottom: '2px',
          left: '50%',
          transform: 'translateX(-50%)',
          width: '12px',
          height: '2.5px',
          borderRadius: '999px',
          backgroundColor: swatch,
          boxShadow: '0 0 0 0.5px rgba(0,0,0,0.16)',
        }}
      />
    )}
  </span>
);

export const RotateLeftIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_rotate_left" size={size} color={color} opticalScale={1.5} />
);

export const MarkupTipCircleIcon: React.FC<IconProps> = ({ size = 19, color }) => (
  <SfSymbol file="sf_markup_circle" size={size} color={color} opticalScale={1.5} />
);

export const ShareIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_share" size={size} color={color} opticalScale={1.5} />
);

export const BookmarkIcon: React.FC<IconProps & { filled?: boolean }> = ({ size = 17, color, filled = false }) => (
  <SfSymbol file={filled ? 'sf_bookmark_fill' : 'sf_bookmark'} size={size} color={color} />
);

export const MarkupIcon: React.FC<IconProps> = ({ size = 17, color }) => (
  <SfSymbol file="sf_pen" size={size} color={color} />
);

export const InfoIcon: React.FC<IconProps> = ({ size = 18, color }) => (
  <SfSymbol file="sf_inspector_i" size={size} color={color} opticalScale={1.5} />
);

export const TrashIcon: React.FC<IconProps> = ({ size = 16, color }) => (
  <SfSymbol file="sf_trash" size={size} color={color} />
);

export const CloseIcon: React.FC<IconProps> = ({ size = 13, color }) => (
  <SfSymbol file="sf_close" size={size} color={color} opticalScale={1.45} />
);

export const PagesIcon: React.FC<IconProps> = ({ size = 17, color }) => (
  <SfSymbol file="sf_seg_grid" size={size} color={color} opticalScale={1.0} />
);
