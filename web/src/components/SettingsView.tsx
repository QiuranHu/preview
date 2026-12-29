import React from 'react';
import {
  AppleHairlineDivider,
  AppleSegmentedControl,
  AppleSwitch,
  AppleText,
  LiquidGlassCircleButton,
  LiquidGlassColors,
} from '../liquidglass';
import { PreviewStrings } from '../storage/settings';
import { AppLanguage, LibrarySection, PreviewSettings, ThemePreference } from '../storage/types';
import { ChevronLeftIcon } from './Icons';

interface SettingsViewProps {
  settings: PreviewSettings;
  strings: PreviewStrings;
  darkTheme: boolean;
  onUpdate: (patch: Partial<PreviewSettings>) => void;
  onBack: () => void;
}

const FONT_SCALE_OPTIONS = [
  { value: '0.85', label: '85%' },
  { value: '0.92', label: '92%' },
  { value: '1', label: '100%' },
  { value: '1.12', label: '112%' },
  { value: '1.25', label: '125%' },
];

export const SettingsView: React.FC<SettingsViewProps> = ({
  settings,
  strings: s,
  darkTheme,
  onUpdate,
  onBack,
}) => {
  const primaryText = darkTheme ? LiquidGlassColors.textPrimaryDark : LiquidGlassColors.textPrimaryLight;
  const secondaryText = darkTheme ? LiquidGlassColors.textSecondaryDark : LiquidGlassColors.textSecondaryLight;

  return (
    <div
      style={{
        position: 'fixed',
        inset: 0,
        zIndex: 90,
        background: darkTheme ? '#161618' : '#F4F4F6',
        display: 'flex',
        flexDirection: 'column',
        overflow: 'hidden',
      }}
    >
      {/* Top Bar */}
      <header
        style={{
          height: '56px',
          display: 'flex',
          alignItems: 'center',
          gap: '12px',
          padding: '0 20px',
          borderBottom: `0.75px solid ${darkTheme ? LiquidGlassColors.dividerDark : LiquidGlassColors.dividerLight}`,
          background: darkTheme ? 'rgba(28,28,30,0.92)' : 'rgba(255,255,255,0.92)',
          backdropFilter: 'blur(20px)',
          WebkitBackdropFilter: 'blur(20px)',
          flexShrink: 0,
        }}
      >
        <LiquidGlassCircleButton
          darkTheme={darkTheme}
          size={36}
          enableRefraction={settings.enableRefraction}
          title={s.isEn ? 'Back' : '返回'}
          onClick={onBack}
        >
          <ChevronLeftIcon size={18} />
        </LiquidGlassCircleButton>
        <AppleText size={16} weight={600} color={primaryText}>
          {s.previewSettings}
        </AppleText>
      </header>

      <div style={{ flex: 1, overflowY: 'auto', padding: '24px 20px 64px' }}>
        <div style={{ maxWidth: '720px', margin: '0 auto', display: 'flex', flexDirection: 'column', gap: '20px' }}>
          {/* Appearance & Language */}
          <div className="pv-settings-card">
            <div className="pv-settings-row">
              <div>
                <AppleText size={14} weight={500} color={primaryText}>{s.appearance}</AppleText>
              </div>
              <AppleSegmentedControl<ThemePreference>
                darkTheme={darkTheme}
                selected={settings.theme}
                onSelect={(theme) => onUpdate({ theme })}
                options={[
                  { value: 'system', label: s.system },
                  { value: 'light', label: s.light },
                  { value: 'dark', label: s.dark },
                ]}
              />
            </div>

            <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '0 18px' }} />

            <div className="pv-settings-row">
              <div>
                <AppleText size={14} weight={500} color={primaryText}>{s.language}</AppleText>
              </div>
              <AppleSegmentedControl<AppLanguage>
                darkTheme={darkTheme}
                selected={settings.language}
                onSelect={(language) => onUpdate({ language })}
                options={[
                  { value: 'system', label: s.system },
                  { value: 'zh', label: '中文' },
                  { value: 'en', label: 'English' },
                ]}
              />
            </div>

            <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '0 18px' }} />

            <div className="pv-settings-row">
              <div>
                <AppleText size={14} weight={500} color={primaryText}>{s.uiFontSize}</AppleText>
              </div>
              <AppleSegmentedControl
                darkTheme={darkTheme}
                selected={String(settings.uiFontScale)}
                onSelect={(val) => onUpdate({ uiFontScale: Number(val) })}
                options={FONT_SCALE_OPTIONS}
              />
            </div>

            <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '0 18px' }} />

            <div className="pv-settings-row">
              <div>
                <AppleText size={14} weight={500} color={primaryText}>{s.liquidRefraction}</AppleText>
                <div style={{ marginTop: '2px' }}>
                  <AppleText size={12} color={secondaryText}>
                    {s.isEn ? 'Live curved-bevel SDF displacement + chromatic dispersion (Chromium)' : '实时 SDF 曲边折射与色散滤镜（Chromium 内核生效）'}
                  </AppleText>
                </div>
              </div>
              <AppleSwitch
                checked={settings.enableRefraction}
                onCheckedChange={(enableRefraction) => onUpdate({ enableRefraction })}
                darkTheme={darkTheme}
              />
            </div>
          </div>

          {/* Library & Reader Behavior */}
          <div className="pv-settings-card">
            <div className="pv-settings-row">
              <div>
                <AppleText size={14} weight={500} color={primaryText}>{s.startupDefaultView}</AppleText>
              </div>
              <AppleSegmentedControl<LibrarySection>
                darkTheme={darkTheme}
                selected={settings.startupHomeTab}
                onSelect={(startupHomeTab) => onUpdate({ startupHomeTab })}
                options={[
                  { value: 'recents', label: s.recents },
                  { value: 'on_device', label: s.onDevice },
                ]}
              />
            </div>

            <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '0 18px' }} />

            <div className="pv-settings-row">
              <AppleText size={14} weight={500} color={primaryText}>{s.showSidebarOnLaunch}</AppleText>
              <AppleSwitch
                checked={settings.homeSidebarDefaultOpen}
                onCheckedChange={(homeSidebarDefaultOpen) => onUpdate({ homeSidebarDefaultOpen })}
                darkTheme={darkTheme}
              />
            </div>

            <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '0 18px' }} />

            <div className="pv-settings-row">
              <AppleText size={14} weight={500} color={primaryText}>{s.readingProgressBar}</AppleText>
              <AppleSwitch
                checked={settings.showReadingProgressBar}
                onCheckedChange={(showReadingProgressBar) => onUpdate({ showReadingProgressBar })}
                darkTheme={darkTheme}
              />
            </div>

            <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '0 18px' }} />

            <div className="pv-settings-row">
              <AppleText size={14} weight={500} color={primaryText}>{s.tapFullScreen}</AppleText>
              <AppleSwitch
                checked={settings.tapToToggleFullScreen}
                onCheckedChange={(tapToToggleFullScreen) => onUpdate({ tapToToggleFullScreen })}
                darkTheme={darkTheme}
              />
            </div>

            <AppleHairlineDivider darkTheme={darkTheme} style={{ margin: '0 18px' }} />

            <div className="pv-settings-row">
              <AppleText size={14} weight={500} color={primaryText}>{s.darkPdfInvert}</AppleText>
              <AppleSwitch
                checked={settings.darkModePdfInvert}
                onCheckedChange={(darkModePdfInvert) => onUpdate({ darkModePdfInvert })}
                darkTheme={darkTheme}
              />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
