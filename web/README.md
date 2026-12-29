# Preview Web

Web version of **Preview**, built with React + TypeScript + Vite, Mozilla **PDF.js** (offline bundled worker), IndexedDB persistence, and the **Liquid Glass** optical component library ported from [`uicomponents/liquid-glass/web-react`](https://github.com/QiuranHu/uicomponents).

## Features

- **Liquid Glass UI**: Live Chromium SDF curved-bevel optical refraction + RGB chromatic dispersion, with smooth optical frosted + specular rim fallback on Safari/Firefox.
- **Document Library**: Docked collapsible macOS 27 sidebar (wide viewports) & floating iOS 26 Liquid Glass bottom tab bar (narrow viewports), Recents + On This Device (File System Access API local folder browser), Grid/List views, Sort, Live Search, and Drag & Drop PDF import.
- **PDF Reader**: Continuous Scroll / Single Page / Two-Page spread, Retina-sharp lazy canvas rendering, Zoom controls, Thumbnails / Table of Contents / Bookmarks sidebar, Full-text in-document search, Highlighter & Freehand Pen markup persisted to IndexedDB, Dark Mode PDF Invert, and Inspector Popover.
- **Settings**: Light/Dark/System Appearance, Chinese/English language switch, Interface Text Size scaling, Reading Progress Bar, Tap to Full Screen, and SDF Refraction toggle.

## Run Locally

```bash
npm install
npm run dev
```

## Build

```bash
npm run build
```
