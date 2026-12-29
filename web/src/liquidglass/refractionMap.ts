/**
 * Liquid Glass v3 — Physically-calibrated Snell Convex Bevel SDF Displacement & Specular Caustic Map.
 *
 * All displacement vectors point strictly inward along `-sdfNormal`, so Chromium's <feDisplacementMap>
 * produces vivid water-droplet edge curvature & magnification with ZERO out-of-bounds black bleed.
 */

export interface OpticalMaps {
  displacementUrl: string;
  specularUrl: string;
  width: number;
  height: number;
}

const mapCache = new Map<string, OpticalMaps>();
const MAX_CACHE_ENTRIES = 80;

function sdRoundedBox(px: number, py: number, bx: number, by: number, r: number): number {
  const qx = Math.abs(px) - bx + r;
  const qy = Math.abs(py) - by + r;
  const mx = Math.max(qx, 0);
  const my = Math.max(qy, 0);
  return Math.min(Math.max(qx, qy), 0) + Math.hypot(mx, my) - r;
}

function sdfNormal(px: number, py: number, bx: number, by: number, r: number): [number, number] {
  const eps = 1.0;
  const dx = sdRoundedBox(px + eps, py, bx, by, r) - sdRoundedBox(px - eps, py, bx, by, r);
  const dy = sdRoundedBox(px, py + eps, bx, by, r) - sdRoundedBox(px, py - eps, bx, by, r);
  const len = Math.max(Math.hypot(dx, dy), 0.0001);
  return [dx / len, dy / len];
}

function clamp(v: number, min: number, max: number): number {
  return v < min ? min : v > max ? max : v;
}

function smoothstep(edge0: number, edge1: number, x: number): number {
  const t = clamp((x - edge0) / (edge1 - edge0), 0, 1);
  return t * t * (3 - 2 * t);
}

export function getOpticalMaps(
  rawWidth: number,
  rawHeight: number,
  cornerRadius: number,
  bezelWidth: number,
  specularIntensity: number,
  isDark: boolean,
): OpticalMaps | null {
  if (typeof document === 'undefined') return null;

  // Cap offscreen map resolution for large panels/sidebars while keeping pills 1:1 sharp
  const scaleFactor = Math.min(1, 360 / Math.max(rawWidth, rawHeight, 1));
  const qW = Math.max(8, Math.round((rawWidth * scaleFactor) / 2) * 2);
  const qH = Math.max(8, Math.round((rawHeight * scaleFactor) / 2) * 2);
  const rScaled = cornerRadius * scaleFactor;
  const bScaled = bezelWidth * scaleFactor;

  const key = `v3_${qW}x${qH}_r${Math.round(rScaled)}_b${Math.round(bScaled)}_s${Math.round(specularIntensity * 100)}_d${isDark ? 1 : 0}`;
  const cached = mapCache.get(key);
  if (cached) return cached;

  const dispCanvas = document.createElement('canvas');
  dispCanvas.width = qW;
  dispCanvas.height = qH;
  const dispCtx = dispCanvas.getContext('2d');

  const specCanvas = document.createElement('canvas');
  specCanvas.width = qW;
  specCanvas.height = qH;
  const specCtx = specCanvas.getContext('2d');

  if (!dispCtx || !specCtx) return null;

  const dispImg = dispCtx.createImageData(qW, qH);
  const specImg = specCtx.createImageData(qW, qH);
  const dData = dispImg.data;
  const sData = specImg.data;

  const halfW = qW * 0.5;
  const halfH = qH * 0.5;
  const r = Math.min(rScaled, Math.min(halfW, halfH));
  const effBezel = Math.max(4, Math.min(bScaled, Math.min(halfW, halfH) * 0.92));

  // Diagonal 135° opposing specular light vectors (Apple iOS 26 / macOS 26 Tahoe signature)
  const tlLen = Math.hypot(-0.64, -0.77);
  const tlX = -0.64 / tlLen;
  const tlY = -0.77 / tlLen;
  const brLen = Math.hypot(0.64, 0.77);
  const brX = 0.64 / brLen;
  const brY = 0.77 / brLen;

  for (let y = 0; y < qH; y++) {
    const py = y + 0.5 - halfH;
    const ny = clamp((y + 0.5) / qH, 0, 1);
    const lowerCaustic = smoothstep(0.58, 0.93, ny) * smoothstep(1.0, 0.9, ny);

    for (let x = 0; x < qW; x++) {
      const idx = (y * qW + x) * 4;
      const px = x + 0.5 - halfW;
      const dist = sdRoundedBox(px, py, halfW, halfH, r);

      if (dist >= 0) {
        dData[idx] = 128;
        dData[idx + 1] = 128;
        dData[idx + 2] = 128;
        dData[idx + 3] = 255;

        sData[idx] = 0;
        sData[idx + 1] = 0;
        sData[idx + 2] = 0;
        sData[idx + 3] = 0;
        continue;
      }

      const depth = -dist;
      const t = clamp(depth / effBezel, 0, 1);
      // Snell convex water-drop curvature: steep near the glass bevel, smooth flat optical core
      const outerGuard = smoothstep(0.0, 1.0, depth);
      const u = 1 - t;
      const snellSlope = (u * u * (0.55 + 0.45 * u)) / Math.sqrt(Math.max(0.14, 1 - u * u * 0.86));
      const bevelMag = clamp(snellSlope * 0.78, 0, 1) * outerGuard;

      const [nx, nyNorm] = sdfNormal(px, py, halfW, halfH, r);

      // Strictly inward optical displacement (bends & magnifies underlying edges cleanly around the rim)
      const dx = -nx * bevelMag;
      const dy = -nyNorm * bevelMag;
      dData[idx] = Math.round(clamp(128 + dx * 127, 0, 255));
      dData[idx + 1] = Math.round(clamp(128 + dy * 127, 0, 255));
      dData[idx + 2] = 128;
      dData[idx + 3] = 255;

      // Crisp jewel-like inner specular arc + opposing 135° highlight glints
      const razorRim = smoothstep(3.2, 0.5, depth) * smoothstep(0.0, 0.7, depth);
      const innerBloom = smoothstep(effBezel * 0.9, 1.5, depth) * smoothstep(0.7, 2.8, depth);
      const topLeft = Math.pow(clamp(nx * tlX + nyNorm * tlY, 0, 1), 1.5);
      const botRight = Math.pow(clamp(nx * brX + nyNorm * brY, 0, 1), 1.6);

      const glow = !isDark
        ? (topLeft * 0.85 + botRight * 0.52) * razorRim * specularIntensity +
          (topLeft * 0.28 + botRight * 0.16) * innerBloom * specularIntensity +
          lowerCaustic * 0.14
        : (topLeft * 0.30 + botRight * 0.14) * razorRim * specularIntensity +
          (topLeft * 0.08 + botRight * 0.04) * innerBloom * specularIntensity;

      sData[idx] = 255;
      sData[idx + 1] = 255;
      sData[idx + 2] = 255;
      sData[idx + 3] = Math.round(clamp(glow, 0, 0.94) * 255);
    }
  }

  dispCtx.putImageData(dispImg, 0, 0);
  specCtx.putImageData(specImg, 0, 0);

  const result: OpticalMaps = {
    displacementUrl: dispCanvas.toDataURL('image/png'),
    specularUrl: specCanvas.toDataURL('image/png'),
    width: qW,
    height: qH,
  };

  if (mapCache.size >= MAX_CACHE_ENTRIES) {
    const oldestKey = mapCache.keys().next().value;
    if (oldestKey) mapCache.delete(oldestKey);
  }
  mapCache.set(key, result);
  return result;
}

let cachedSvgBackdropSupport: boolean | null = null;

export function supportsBackdropSvgFilter(): boolean {
  if (cachedSvgBackdropSupport !== null) return cachedSvgBackdropSupport;
  if (typeof navigator === 'undefined') return false;
  const ua = navigator.userAgent;
  const isChromium = /Chrome|Chromium|Edg|OPR/.test(ua) && !/Firefox/.test(ua);
  cachedSvgBackdropSupport = isChromium;
  return isChromium;
}
