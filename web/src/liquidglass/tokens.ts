export interface LiquidGlassStyle {
  cornerRadius: number;
  blurRadius: number;
  bezelWidth: number;
  refractionStrength: number;
  chromaticAberration: number;
  tintColor: string;
  rimLightColor: string;
  rimBorderColor: string;
  specularIntensity: number;
  vibrancyBoost: number;
  shadowElevation: number;
  isDark: boolean;
}

export const LiquidGlassPresets = {
  /**
   * Calibrated directly to macOS 27 Preview floating Liquid Glass pills:
   * - Crisp optical legibility over both pure white paper and vivid colors
   * - Subtle curved bevel refraction + refined chromatic edge glint + pure white specular rim
   */
  lightPill(cornerRadius = 18): LiquidGlassStyle {
    return {
      cornerRadius,
      blurRadius: 9,
      bezelWidth: 11,
      refractionStrength: 20,
      chromaticAberration: 1.6,
      tintColor: 'rgba(255, 255, 255, 0.56)',
      rimLightColor: 'rgba(255, 255, 255, 0.99)',
      rimBorderColor: 'rgba(0, 0, 0, 0.07)',
      specularIntensity: 0.92,
      vibrancyBoost: 0.72,
      shadowElevation: 6,
      isDark: false,
    };
  },

  darkPill(cornerRadius = 18): LiquidGlassStyle {
    return {
      cornerRadius,
      blurRadius: 14,
      bezelWidth: 11,
      refractionStrength: 22,
      chromaticAberration: 1.8,
      tintColor: 'rgba(38, 38, 44, 0.62)',
      rimLightColor: 'rgba(255, 255, 255, 0.36)',
      rimBorderColor: 'rgba(255, 255, 255, 0.14)',
      specularIntensity: 0.72,
      vibrancyBoost: 0.85,
      shadowElevation: 10,
      isDark: true,
    };
  },

  /** Floating macOS 27 rounded Liquid Glass sidebar sheet */
  lightSidebar(cornerRadius = 20): LiquidGlassStyle {
    return {
      cornerRadius,
      blurRadius: 24,
      bezelWidth: 14,
      refractionStrength: 14,
      chromaticAberration: 1.2,
      tintColor: 'rgba(243, 243, 246, 0.92)',
      rimLightColor: 'rgba(255, 255, 255, 0.98)',
      rimBorderColor: 'rgba(0, 0, 0, 0.075)',
      specularIntensity: 0.88,
      vibrancyBoost: 0.65,
      shadowElevation: 12,
      isDark: false,
    };
  },

  darkSidebar(cornerRadius = 20): LiquidGlassStyle {
    return {
      cornerRadius,
      blurRadius: 26,
      bezelWidth: 14,
      refractionStrength: 12,
      chromaticAberration: 1.0,
      tintColor: 'rgba(38, 38, 42, 0.94)',
      rimLightColor: 'rgba(255, 255, 255, 0.18)',
      rimBorderColor: 'rgba(255, 255, 255, 0.10)',
      specularIntensity: 0.34,
      vibrancyBoost: 0.65,
      shadowElevation: 16,
      isDark: true,
    };
  },

  lightPanel(cornerRadius = 20): LiquidGlassStyle {
    return {
      cornerRadius,
      blurRadius: 28,
      bezelWidth: 14,
      refractionStrength: 12,
      chromaticAberration: 1.0,
      tintColor: 'rgba(253, 253, 255, 0.91)',
      rimLightColor: 'rgba(255, 255, 255, 1)',
      rimBorderColor: 'rgba(0, 0, 0, 0.08)',
      specularIntensity: 0.85,
      vibrancyBoost: 0.6,
      shadowElevation: 18,
      isDark: false,
    };
  },

  darkPanel(cornerRadius = 20): LiquidGlassStyle {
    return {
      cornerRadius,
      blurRadius: 28,
      bezelWidth: 14,
      refractionStrength: 12,
      chromaticAberration: 1.0,
      tintColor: 'rgba(30, 30, 36, 0.90)',
      rimLightColor: 'rgba(255, 255, 255, 0.22)',
      rimBorderColor: 'rgba(255, 255, 255, 0.12)',
      specularIntensity: 0.4,
      vibrancyBoost: 0.7,
      shadowElevation: 22,
      isDark: true,
    };
  },
} as const;

export const LiquidGlassColors = {
  appleBlue: '#007AFF',
  accentBlue: '#0070F5',
  systemGreen: '#34C759',
  destructiveRed: '#E53935',
  sidebarLightBg: '#EFEFEE',
  sidebarDarkBg: '#1E1E21',
  canvasLightBg: '#E6E6E9',
  canvasDarkBg: '#141416',
  dividerLight: 'rgba(0, 0, 0, 0.085)',
  dividerDark: 'rgba(255, 255, 255, 0.12)',
  textPrimaryLight: '#1D1D1F',
  textTitleLight: '#3E3E40',
  textSecondaryLight: '#86868B',
  textPrimaryDark: '#F5F5F7',
  textSecondaryDark: '#98989D',
  highlightYellow: '#FFE140',
  highlightGreen: '#64D86B',
  highlightBlue: '#60B8FF',
  highlightPink: '#FF7AA2',
  highlightPurple: '#C185FF',
} as const;

export const LiquidGlassMotion = {
  appleSpring: 'cubic-bezier(0.22, 1.12, 0.36, 1)',
  tactileSpring: 'cubic-bezier(0.24, 1.32, 0.38, 1)',
  appleSpringMs: 360,
  tactileSpringMs: 260,
} as const;
