<div align="center">
  <img src="docs/assets/logo.png" width="112" alt="Aurora Launcher isometric prism logo" />
  <h1>Aurora Launcher</h1>
  <p>A fast, zero-telemetry native Android home launcher built with Kotlin and Jetpack Compose.</p>
  <p>
    <a href="https://github.com/rteitch/aurora-launcher/releases/download/v2.12.0/aurora-launcher-v2.12.0.apk"><strong>Download APK v2.12.0 (GitHub Release)</strong></a>
    &nbsp;&middot;&nbsp;
    <a href="releases/aurora-launcher-v2.12.0.apk"><strong>Repository APK Mirror</strong></a>
    &nbsp;&middot;&nbsp;
    <a href="DESIGN.md"><strong>Design System</strong></a>
    &nbsp;&middot;&nbsp;
    <a href="docs/architecture-rationale.md"><strong>Architecture</strong></a>
  </p>
</div>

---

## Overview

Aurora Launcher organizes installed Android apps into a calm spatial grid with continuous `22.4%` superellipse icons, adaptive glass chrome, procedural iOS-inspired wallpapers, continuous auto-reflow, unified vertical gestures, an automatic App Library, and instant local search. Every feature runs offline on the device. The merged release manifest requests zero `INTERNET` and zero `QUERY_ALL_PACKAGES` permissions (measured).

## Release Package

Download and install the signed `v2.12.0` (`versionCode = 28`) release build on any device running Android 8.0 (`API 26`) through Android 17 (`API 36+`). Both APKs are signed with a dedicated RSA-4096 release certificate using APK Signature Scheme `v2` and `v3` (measured):

| Edition | Download Asset | Size and SHA-256 (measured) | Play Protect Sideload Compatibility |
| :--- | :--- | :--- | :--- |
| **Standard (`sideload`)** | [GitHub Release (`aurora-launcher-v2.12.0.apk`)](https://github.com/rteitch/aurora-launcher/releases/download/v2.12.0/aurora-launcher-v2.12.0.apk) / [Repo Mirror](releases/aurora-launcher-v2.12.0.apk) | `3.52 MB` (`3,689,367` bytes)<br />`728ac707d2dacdbc5de851a82ee4c3b165cba81f56a736424976effe4d572384` | Recommended for browser downloads. Declares `0` `BIND_NOTIFICATION_LISTENER_SERVICE` and `0` `READ_CONTACTS` entries in manifest and `classes.dex` to pass Google Play Protect Enhanced Fraud Protection. |
| **Full (`full`)** | [GitHub Release (`aurora-launcher-v2.12.0-full.apk`)](https://github.com/rteitch/aurora-launcher/releases/download/v2.12.0/aurora-launcher-v2.12.0-full.apk) / [Repo Mirror](releases/aurora-launcher-v2.12.0-full.apk) | `3.52 MB` (`3,689,515` bytes)<br />`240db80a3f4cc64b219ad817f2d60854c75e607f8c5c05e829ee1c7333bc7c1b` | Optional build adding opt-in Notification Count Badges and Contacts Search. Install via `adb install -r aurora-launcher-v2.12.0-full.apk` on regions enforcing Enhanced Fraud Protection. |

On first installation from GitHub, Android Play Protect may show a standard unrecognized-developer prompt because the open-source signing key is distributed outside Google Play. Tap **More details** and choose **Install anyway** to finish installing. Devices upgrading from debug-signed `v1.1.0` must uninstall `v1.1.0` once before installing release-signed versions.

## Application Screenshots

All screenshots below were captured from the running application on an Android 17 (`ps16k`, `16,384` byte page size) device image (measured).

### v2.11.0 Highlights: Performance, Stability & Anomaly Hardening Across All 12 Modules

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/95_v211_home_crisp_icons_dock_swap.png" width="195" alt="Home screen showing crisp edge-to-edge adaptive squircle icons and Desktop to Full-Dock swap with YT Music in the Dock and Camera moved to the grid" /><br />
      <sub><strong>Crisp Icons &amp; Full-Dock Swap</strong><br />Removes opaque boxes behind adaptive icons and adds direct Desktop to Full-Dock swapping.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/96_v211_edit_mode_swipe_guard.png" width="195" alt="Edit Mode keeping pager swipe locked to workspace pages without soft-locking into App Library and protecting Smart Glance row 0" /><br />
      <sub><strong>Hardened Edit Mode</strong><br />Blocks Edit Mode App Library soft-lock, guards Smart Glance row 0, and fixes side-dock dwell collisions.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/97_v211_ios_widgets_live_hardened.png" width="195" alt="Live iOS built-in widgets showing real local World Clock city code BAN and Focus Timer running accurately after backgrounding" /><br />
      <sub><strong>Hardened iOS Widgets</strong><br />Shared single-receiver clock ticker, real local city codes, monotonic Focus Timer, and EXIF-safe Photos.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/98_v211_control_panel_adaptive_brightness.png" width="195" alt="Quick Controls sheet showing the Adaptive brightness toggle chip and responsive OEM high-range brightness slider" /><br />
      <sub><strong>Adaptive Brightness &amp; OEM Scale</strong><br />Adds Adaptive brightness toggle, detects OEM brightness ranges above 255, and moves hardware IO off Main.</sub>
    </td>
  </tr>
</table>

### v2.10.0 Highlights: 11 Offline iOS Widgets, Desktop-Style Page Sort, Smooth Full-Icon Drag & OEM/HiOS Compatibility

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/91_v210_ios_widgets_home_suite.png" width="195" alt="Home screen displaying expanded offline iOS widgets including World Clock, Photos, Focus Timer Pomodoro ring, Countdown, and Quick Controls" /><br />
      <sub><strong>11 Offline iOS Widgets</strong><br />Adds World Clock, Photos, Music &amp; Media, Focus Timer, Countdown, and Quick Controls on Home.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/92_v210_edit_mode_page_sort.png" width="195" alt="Edit Mode showing refined corner minus badges and the Sort Page 1 desktop-style sheet with Name A to Z, Z to A, By Category, Fill Gaps, and Tidy All Pages options" /><br />
      <sub><strong>Desktop-Style Page Sort</strong><br />Sort the active page A-Z, Z-A, by Category, Fill Gaps, or Tidy All Pages with full Undo support.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/93_v210_ios_widget_gallery_expanded.png" width="195" alt="Expanded Widget Picker gallery showcasing live previews and size chips for Photos, Music and Media, Focus Timer, Countdown, and Quick Controls" /><br />
      <sub><strong>Expanded Widget Gallery</strong><br />Live offline previews, size chips (2x2, 4x2, 4x4), and one-tap placement across all 11 built-in widgets.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/94_v210_system_live_wallpaper_sheet.png" width="195" alt="Wallpapers and Style quick sheet showing System and Live Wallpaper card with extracted WallpaperColors gradient preview and direct Device and Live Wallpaper picker buttons" /><br />
      <sub><strong>System &amp; Live Wallpapers</strong><br />Automatic Device, HiOS, and Live Wallpaper picker switching with extracted WallpaperColors preview.</sub>
    </td>
  </tr>
</table>

### v2.9.0 Highlights: Native iOS-Style Widgets, Spring Physics, 1-Tap Back & Lossless Crisp Icons

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/87_v29_ios_widget_picker_gallery.png" width="195" alt="Widget Picker gallery showcasing built-in offline iOS-style widgets including Clock, Calendar, Batteries and Device, and App Suggestions with preset size chips" /><br />
      <sub><strong>iOS-Style Widget Gallery</strong><br />Five zero-setup offline built-in widgets with live previews, size chips, and one-tap placement.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/88_v29_home_ios_widgets_suite.png" width="195" alt="Home screen displaying built-in analog Clock, Calendar, Batteries and Device circular rings, and App Suggestions grid with crisp lossless icons" /><br />
      <sub><strong>Live Home Widget Suite</strong><br />Analog Clock, Calendar, Battery/RAM/Storage rings, and App Suggestions with lossless 192px icons.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/89_v29_home_ios_quick_notes.png" width="195" alt="Home screen featuring the interactive Quick Notes 4x2 sticky checklist widget with checked and pending items" /><br />
      <sub><strong>Interactive Quick Notes</strong><br />Sticky offline checklist right on Home with instant completion toggles and local persistence.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/90_v29_spotlight_zero_fbo_1back.png" width="195" alt="Spotlight search overlay returning Calendar and New event shortcut over a zero-FBO frosted backdrop with 1-tap Back dismissal" /><br />
      <sub><strong>Zero-FBO &amp; 1-Tap Back</strong><br />Eliminates the 10.4 MB offscreen RenderTarget FBO and dismisses Spotlight and overlays in one Back press.</sub>
    </td>
  </tr>
</table>

### v2.8.0 Highlights: Deep Engine Optimization (4.66x Cold Start, 8.46x Warm Resume, -54% GPU RAM) & Sleek Page Indicator

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/83_v28_sleek_page_indicator_home.png" width="195" alt="Home screen in v2.8.0 with sleek 18dp frosted page indicator pill cleanly separated from bottom app icons and pre-baked Glass Dock" /><br />
      <sub><strong>Sleek 18dp Page Indicator</strong><br />Slim frosted capsule with guaranteed zero-overlap bottom clearance and cached RGB_565 wallpaper planes.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/84_v28_spotlight_frosted_recess.png" width="195" alt="Spotlight overlay over pre-blurred frosted Aurora modal backdrop with instant debounced search results" /><br />
      <sub><strong>Zero-Live-Blur Spotlight</strong><br />Reuses 1/4-res pre-blurred backdrop and split debounced search for 8.3x faster P99 frame times.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/85_v28_applibrary_fast_clusters.png" width="195" alt="App Library category clusters with 64px mini-quadrant icons and low-jank scroll" /><br />
      <sub><strong>Low-Jank App Library</strong><br />Bucketed 64px mini-icons, off-main sorting, and ref-based bounds drop jank from 96.3% to 13.7%.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/86_v28_settings_split_chunks.png" width="195" alt="Launcher Settings with split LazyColumn card chunks, isolated jump pill bar, and Live Home Preview" /><br />
      <sub><strong>Responsive Settings</strong><br />Split card chunks, isolated jump pill bar, and 144x256 RGB_565 thumbnails drop jank from 100% to 10.7%.</sub>
    </td>
  </tr>
</table>

### v2.7.0 Highlights: Icon-Origin Clip-Reveal, System Wallpaper Parallax, Direct Icons Deep-Link & Gesture Reference

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/79_v27_fresh_aurora_flagship_home.png" width="195" alt="Fresh post-onboarding Home landing directly in Aurora Flagship with frameless Smart Glance, battery pill, and Bottom Search Pill" /><br />
      <sub><strong>Aurora Flagship First-Run</strong><br />Fresh installs land directly in frameless Glance, Bottom Search Pill, and clip-reveal transitions.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/80_v27_icon_settings_deeplink.png" width="195" alt="Launcher Settings deep-linked directly to Icons and Packs with the Icons pill highlighted" /><br />
      <sub><strong>Direct Icons Deep-Link</strong><br />Open Icon Settings jumps straight to Icons & Packs with synchronized jump pill scroll.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/81_v27_gesture_quick_reference.png" width="195" alt="Quick Gesture Reference card inside Gestures listing Pinch-In, Long-Press Space, App Swipe-Up, and vertical edge gestures" /><br />
      <sub><strong>Quick Gesture Reference</strong><br />Scannable 4-item gesture cheat sheet inside Gestures plus System Wallpaper parallax sync.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/82_v27_settings_flagship_active.png" width="195" alt="Launcher Settings Appearance showing Aurora Flagship active with checkmark immediately after onboarding" /><br />
      <sub><strong>Active Preset Parity</strong><br />Aurora Flagship preset highlights active immediately on fresh installs with 1:1 live preview.</sub>
    </td>
  </tr>
</table>

### v2.6.0 Highlights: Unified Search Pills, 1-Tap Style Presets, Airy A-Z Library, Actionable Icon Settings & Pinch-In Pages

<table>
  <tr>
    <td align="center" width="20%">
      <img src="docs/screenshots/74_v26_settings_presets_single_row.png" width="165" alt="Launcher Settings featuring unified AuroraSearchPill, 1-tap Quick Style Presets strip, and single-row Glass Surface Intensity chips" /><br />
      <sub><strong>Presets & Single-Row Glass</strong><br />Unified search pill, 5 one-tap style presets, and orphan-free Glass Surface Intensity bar.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/75_v26_home_quick_sheet_presets.png" width="165" alt="Opaque Wallpapers and Style quick sheet on Home featuring Quick Style Presets strip at the top" /><br />
      <sub><strong>Home Quick Presets</strong><br />Switch full wallpaper, layout, and icon themes live from Home in one tap.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/76_v26_applibrary_pill_airy_az.png" width="165" alt="App Library A-Z view with unified circular AuroraSearchPill and airy borderless rows separated by delicate hairlines" /><br />
      <sub><strong>Airy A-Z App Library</strong><br />Borderless high-density rows, inset hairlines, circular search pill, and fast scrubber rail.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/77_v26_change_icon_settings_cta.png" width="165" alt="Change Icon dialog showing actionable Open Icon Settings button inside the icon pack hint card" /><br />
      <sub><strong>Actionable Icon Settings</strong><br />Direct Open Icon Settings shortcut inside Change Icon across Home, Library, Folder, and Spotlight.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/78_v26_preset_daylight_silk_light.png" width="165" alt="Daylight Silk 1-tap preset transforming Home to Light theme, Pastel Silk wallpaper, bottom search pill, and daylight chrome" /><br />
      <sub><strong>1-Tap Daylight Silk</strong><br />Instant switch to Light mode, Pastel Silk mesh, frameless Glance, and harmonized daylight chrome.</sub>
    </td>
  </tr>
</table>

### v2.5.0 Highlights: Two-Tier Edit Mode, Opaque Edit Pages, Pill Widget Picker, Compact Onboarding & Landscape Proportions

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/68_v25_edit_mode_two_tier.png" width="200" alt="Two-tier Edit Mode with uncluttered Undo/Redo/Settings/Done top bar and Widgets/Wallpaper/Pages/Tidy bottom bar above Dock" /><br />
      <sub><strong>Two-Tier Edit Mode</strong><br />Uncluttered top Undo/Redo/Settings/Done bar plus labeled bottom Widgets/Wallpaper/Pages/Tidy bar above Dock.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/69_v25_page_manager_opaque.png" width="200" alt="Fully opaque theme-adaptive Edit Pages overlay with 17 items and Empty Page count badges and zero Home icon bleed-through" /><br />
      <sub><strong>Opaque Edit Pages</strong><br />Solid theme-adaptive backdrop with zero bleed-through, item count badges, and tap-card direct page jump.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/70_v25_widget_picker_pill_cards.png" width="200" alt="Widget Picker with top swipe-down handle, circular frosted pill search bar, 2-line titles, and compact span plus tonal Add footer" /><br />
      <sub><strong>Pill Widget Picker & Swipe</strong><br />Top swipe-down dismiss handle, frosted pill search bar, 2-line titles, and compact span + tonal Add chip.</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/71_v25_onboarding_compact_fold.png" width="200" alt="Fresh onboarding with single-line compact privacy capsule right below subtitle, Live Home Preview, and Home Layout Style above the fold" /><br />
      <sub><strong>Compact Onboarding Fold</strong><br />Single-line privacy capsule below subtitle brings Live Home Preview, layouts, and wallpaper strip above the fold.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/72_v25_quick_actions_fade_inline_battery.png" width="200" alt="Classic Grid Home with inline Smart Glance battery pill and Calendar Quick Actions showing Move to position above the fold with bottom fade" /><br />
      <sub><strong>Inline Battery & Fade Menu</strong><br />Compact battery percentage pill in inline Smart Glance plus tighter Quick Actions with smooth bottom fade.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/73_v25_landscape_grid_proportion.png" width="300" alt="Landscape phone Home showing proportionally centered 4-column grid, unclipped Search inline pill, battery pill, and right vertical Dock" /><br />
      <sub><strong>Proportional Landscape Grid</strong><br />Centered 4-column desktop grid, unclipped inline Search and battery pills, and vertical right-edge Dock.</sub>
    </td>
  </tr>
</table>

### v2.4.0 Highlights: Live Onboarding Preview, Icon Quick Actions, Focus List A-Z Rail, Thumb Spotlight & Folder Add Apps

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/60_v24_onboarding_live_preview.png" width="195" alt="Onboarding screen with interactive portrait LiveHomePreviewCard updating live with layout and wallpaper choices" /><br />
      <sub><strong>Live Onboarding Preview</strong><br />Shared portrait LiveHomePreviewCard reflects wallpaper, layout, theme, and grid live during setup.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/61_v24_quick_actions_icon_menu.png" width="195" alt="Long-press Quick Actions popup with 32dp app icon header, uniform compact action bar, leading icons, and grouped sections" /><br />
      <sub><strong>Icon-Paired Quick Actions</strong><br />32dp icon header, uniform Info/Share/Edit bar, leading icons, and grouped sections.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/62_v24_focus_list_az_rail.png" width="195" alt="Focus List home layout with EditorialDepthClockHeader, Date and Battery percentage pill, right-edge A-Z rail, and zero bottom page dots" /><br />
      <sub><strong>Focus List A-Z Rail & Parity</strong><br />Editorial Depth Clock with Calendar/Alarm taps, Battery pill, A-Z index rail, and zero page dots.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/63_v24_focus_list_all_apps.png" width="195" alt="Focus List inline All Apps alphabetical directory opened via A-Z rail with frosted Favorites return pill" /><br />
      <sub><strong>Inline All Apps Directory</strong><br />Tap or scrub the A-Z rail to jump straight to any letter with a one-tap Favorites return pill.</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/64_v24_spotlight_bottom_pill.png" width="195" alt="Spotlight search overlay anchored above the soft keyboard with frosted pill search input and top swipe-down grab handle" /><br />
      <sub><strong>Thumb-Anchored Spotlight</strong><br />Opens above the keyboard when Bottom Search Pill is active with a frosted pill input and swipe-down handle.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/65_v24_control_panel_compact.png" width="195" alt="Quick Controls overlay with live clock and battery percentage subtitle, compact single-row Brightness Grant Access pill, and bottom swipe-up handle" /><br />
      <sub><strong>Compact Quick Controls</strong><br />Live clock and battery status, single-row Brightness Grant Access pill, and swipe-up grab handle.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/66_v24_applibrary_balanced_cards.png" width="195" alt="App Library modal with top pull-down handle, vertically centered 1-2 app category cards, and app count badges" /><br />
      <sub><strong>Balanced App Library Cards</strong><br />Vertically centered compact category previews, app count badges, and modal top pull-down handle.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/67_v24_folder_add_apps.png" width="195" alt="Folder overlay with top swipe-down grab handle and plus button for multi-select Add Apps dialog" /><br />
      <sub><strong>Folder + Add Apps & Swipe</strong><br />Top swipe-down dismiss handle plus multi-select Add Apps dialog directly from any folder.</sub>
    </td>
  </tr>
</table>

### v2.3.1 Highlights: Wallpaper-Harmonized Chrome, Feathered Depth Clock, Frameless Glance & Portrait Settings Preview

<table>
  <tr>
    <td align="center" width="20%">
      <img src="docs/screenshots/55_v231_wallpaper_chrome_harmony_dark.png" width="165" alt="Dark Borealis Twilight wallpaper under Light system theme with dark frosted chrome, frameless Smart Glance, and 100% battery pill" /><br />
      <sub><strong>Wallpaper-Synced Chrome</strong><br />Dark frosted Search Pill, Page Dots, Dock, and frameless Glance with battery pill on dark wallpapers even in Light theme.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/59_v231_light_wallpaper_frameless_dots.png" width="165" alt="Light Pastel Silk wallpaper with frameless dark ink Smart Glance, battery badge, and soft frosted light Page Dots" /><br />
      <sub><strong>Daylight Frosted Chrome</strong><br />Frameless dark ink Clock and Date, Calendar tap target, and soft light frosted Page Dots over Pastel Silk.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/57_v231_feathered_depth_clock_thumb.png" width="165" alt="Solar Flare Thumb-Reach layout with feathered Depth Clock crest and sculpted Liquid Glass icons" /><br />
      <sub><strong>Feathered Depth Clock</strong><br />Offscreen horizontal and bottom feathered crest with generous upper sky and spring press-scale icons.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/56_v231_quick_wallpaper_opaque_labels.png" width="165" alt="Opaque bleed-free Wallpapers and Style bottom sheet showing unclipped Aura Flow, Midnight Aurora, and Glacier Morning captions" /><br />
      <sub><strong>Opaque Quick Sheet</strong><br />Bleed-free solid sheet surface with centered 2-line captions so preset names never truncate.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/58_v231_settings_portrait_preview.png" width="165" alt="Launcher Settings showing a proportional 114x204 portrait phone preview beside a live summary with miniature Dock hidden in Focus List" /><br />
      <sub><strong>Portrait Live Preview</strong><br />Proportional phone frame beside live configuration summary with accurate Focus List Dock visibility.</sub>
    </td>
  </tr>
</table>

### v2.3.0 Highlights: Floating Labels, Airy Focus List, Quick Wallpaper Sheet, Live Preview & Symmetric Tablet Grid

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/47_v23_floating_labels_dark.png" width="195" alt="Borealis Twilight Home with clean floating shadow labels and single bottom search pill" /><br />
      <sub><strong>Floating Shadow Labels</strong><br />Sticker-free typography and clean Clock & Date Smart Glance.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/50_v23_thumb_depth_liquid_glass.png" width="195" alt="Solar Flare Thumb-Reach with prominent Depth Clock overlap and sculpted Liquid Glass icons" /><br />
      <sub><strong>Depth Clock & Liquid Glass</strong><br />Prominent ridge overlap, floating date, and diagonal glass sheen.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/51_v23_airy_focus_list_fade.png" width="195" alt="Airy Niagara-style Focus List floating directly over Aura Flow mesh with edge fade" /><br />
      <sub><strong>Airy Focus List</strong><br />Box-free floating rows with smooth top/bottom edge fade.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/49_v23_quick_wallpaper_sheet.png" width="195" alt="Quick Wallpaper & Style live bottom sheet opened directly on Home" /><br />
      <sub><strong>Quick Wallpaper Sheet</strong><br />Long-press Home to switch wallpapers, layouts, and icons live.</sub>
    </td>
  </tr>
</table>

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/53_v23_settings_search_preview.png" width="190" alt="Launcher Settings featuring search bar, category jump pills, and 176dp Live Home Preview" /><br />
      <sub><strong>Settings Search & Live Preview</strong><br />Instant EN/ID search, 1-tap category pills, and live miniature Home.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/52_v23_spotlight_balanced_recs.png" width="190" alt="Spotlight Recommended for Now displaying a balanced 2x4 eight-app grid" /><br />
      <sub><strong>Balanced Spotlight Recs</strong><br />Contextual top-up ensures full 4 or 8 app suggestion grids.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/48_v23_pastel_silk_floating_light.png" width="190" alt="Daylight Pastel Silk Home with dark floating ink labels and uncluttered Smart Glance" /><br />
      <sub><strong>Daylight Floating Ink</strong><br />Crisp dark floating labels over Pastel Silk with single search bar.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/54_v23_tablet_symmetric_6x5.png" width="250" alt="1280x800 160dpi tablet Home with symmetric 6-column grid reflow" /><br />
      <sub><strong>Symmetric 6x5 Tablet Grid</strong><br />Auto-reflow balances icons across all 6 columns on 1280x800 tablets.</sub>
    </td>
  </tr>
</table>

### v2.2.0 Highlights: Luminous Mesh Wallpapers, Depth Layering, 2026 Trending Layouts, Liquid Glass Icons & Crisp Tablet UI

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/39_v22_borealis_mesh_home.png" width="195" alt="Home Page 1 with upgraded Borealis Twilight luminous mesh wallpaper and Strategy A blurred Dock" /><br />
      <sub><strong>Borealis Twilight Mesh</strong><br />Luminous multi-bloom aurora gradients, depth ridge, and blurred Dock.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/40_v22_solar_thumb_reach_glass.png" width="195" alt="Solar Flare wallpaper with Thumb-Reach layout, Editorial Depth Clock, Liquid Glass icons, and Bottom Search Pill" /><br />
      <sub><strong>Thumb-Reach & Liquid Glass</strong><br />Editorial Depth Clock, Solar Flare mesh, Liquid Glass icons, and thumb Search Pill.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/41_v22_focus_list_aura_flow.png" width="195" alt="Focus List minimalist favorites layout over Aura Flow mesh wallpaper with adaptive lavender accent" /><br />
      <sub><strong>Focus List (Aura Flow)</strong><br />Calm one-handed favorites list with wallpaper-adaptive accent.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/42_v22_pastel_silk_light.png" width="195" alt="Daylight Pastel Silk mesh wallpaper in Light mode with dark status bar icons and rose-berry adaptive accent" /><br />
      <sub><strong>Pastel Silk Daylight</strong><br />Luminous daylight silk mesh, adaptive accent, and dark status bar icons.</sub>
    </td>
  </tr>
</table>

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/43_v22_wallpaper_gallery_12.png" width="190" alt="Settings 9:16 wallpaper gallery showing 12 luminous mesh presets and Wallpaper-Adaptive Accent toggle" /><br />
      <sub><strong>12-Preset Mesh Gallery</strong><br />9:16 luminous previews plus Wallpaper-Adaptive Accent.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/44_v22_settings_layouts_glass.png" width="190" alt="Settings showing Icon Visual Style and Folder Preview Style selectors tinted by Solar Flare accent" /><br />
      <sub><strong>Liquid Glass & Cover Folders</strong><br />Original, Monochrome, or Liquid Glass icons plus 3 folder cover styles.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/45_v22_tablet_vistatab_home.png" width="250" alt="1280x800 160dpi tablet Home screen with razor-sharp 192px lossless icons and centered 960dp grid" /><br />
      <sub><strong>Crisp 160dpi Tablet Home</strong><br />Sharp 192px lossless icons on 1280x800 mdpi tablets (itel VistaTab 10).</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/46_v22_tablet_vistatab_applibrary.png" width="250" alt="1280x800 160dpi tablet App Library displaying 5 centered compact columns and sharp mini-quadrant icons" /><br />
      <sub><strong>Crisp Tablet App Library</strong><br />5 centered columns (1040dp max) with sharp quadrant previews.</sub>
    </td>
  </tr>
</table>

### v2.1.0 Highlights: Landscape App Library, A-Z Scrubber, Rename App, Page Reorder & Immersion

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/33_v21_applibrary_landscape.png" width="380" alt="Landscape App Library displaying 5 compact columns with 56dp icons and single-row header" /><br />
      <sub><strong>Landscape App Library Reflow</strong><br />5 compact columns, capped 56dp icons, and single-row landscape header.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/34_v21_applibrary_az_scrubber.png" width="190" alt="App Library A-Z view with 3-way sort chips and right-edge fast alphabet scrubber" /><br />
      <sub><strong>A-Z Fast Scrubber & Sort</strong><br />Touch-draggable alphabet index rail plus A-Z, Newest, and Most Used sort.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/35_v21_rename_app_dialog.png" width="190" alt="Rename App dialog with custom label input, character counter, and save action" /><br />
      <sub><strong>Rename Any App</strong><br />Per-app custom labels synced across Home, Folder, Library, and Spotlight.</sub>
    </td>
  </tr>
</table>

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/36_v21_page_management_reorder.png" width="200" alt="Edit Pages overlay showing Main badge, Set as Main button, and 48dp left/right reorder arrows" /><br />
      <sub><strong>Page Reorder & Main Home</strong><br />Reorder pages and choose your default Home page directly in Edit Pages.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/37_v21_home_immersive_dock_labels.png" width="200" alt="Immersive Home with hidden system status bar and optional Dock app labels" /><br />
      <sub><strong>Immersive Status Bar & Dock Labels</strong><br />Hide status bar on Home and optionally display Dock app names or hide Dock.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/38_v21_settings_swipe_dock.png" width="200" alt="Launcher Settings showing Add New Apps to Home, Dock toggles, and 4-way Swipe Down selector" /><br />
      <sub><strong>Notification Shade Swipe & Controls</strong><br />Swipe down to pull Notification Shade, Spotlight, Quick Controls, or None.</sub>
    </td>
  </tr>
</table>

### v2.0.0 Highlights: Strategy A Dock Blur, Optical Refraction, Personalization & Spotlight Shortcuts

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/26_v2_dock_blur_portrait.png" width="200" alt="Portrait Home with Strategy A blurred Dock and AGSL optical rim" /><br />
      <sub><strong>Strategy A Dock Blur & AGSL</strong><br />Live blurred wallpaper behind Dock with optical rim refraction.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/28_v2_change_icon_dialog.png" width="200" alt="Per-app Change Icon dialog supporting gallery photos and icon pack drawables" /><br />
      <sub><strong>Per-App Icon Override</strong><br />Pick a custom gallery photo or icon pack drawable per app.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/29_v2_swipe_gesture_dialog.png" width="200" alt="Per-app Swipe-Up Action configuration dialog" /><br />
      <sub><strong>Per-App Swipe-Up Gesture</strong><br />Assign App Info, Spotlight, or another app per home icon.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/30_v2_spotlight_shortcuts.png" width="200" alt="Spotlight search returning matching app and dynamic App Shortcut" /><br />
      <sub><strong>Spotlight App Shortcuts</strong><br />Instant offline search across installed apps and dynamic shortcuts.</sub>
    </td>
  </tr>
</table>

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/27_v2_landscape_vertical_dock.png" width="380" alt="Landscape phone Home layout with right-side vertical blurred Dock and 1:1 icons" /><br />
      <sub><strong>Landscape Phone Reflow & Vertical Dock</strong><br />Right-side vertical blurred Dock, compact Smart Glance bar, and 1:1 superellipse icons.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/31_v2_settings_parallax_recs.png" width="190" alt="Settings showing 9:16 wallpaper gallery, dimming, and Wallpaper Depth Parallax" /><br />
      <sub><strong>9:16 Gallery & Parallax</strong><br />9 curated presets, system wallpaper, dimming, and multi-plane depth parallax.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/32_v2_applibrary_modal.png" width="190" alt="App Library opened as a dismissible full-screen modal overlay" /><br />
      <sub><strong>App Library Modal</strong><br />Dismissible modal overlay when the embedded library page is disabled.</sub>
    </td>
  </tr>
</table>

### Home Workspace and Procedural Wallpapers

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/04_home_default_active.png" width="210" alt="Home screen on Iridescent Strata wallpaper" /><br />
      <sub><strong>Home (Iridescent Strata)</strong><br />iOS-inspired spectral waves, superellipse icons, and floating dock.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/17_aura_flow_wallpaper.png" width="210" alt="Home screen on Aura Flow procedural wallpaper" /><br />
      <sub><strong>Home (Aura Flow)</strong><br />Layered chromatic fluid glass ribbons.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/13_home_light_mode.png" width="210" alt="Home screen in Warm Ivory Mist light theme" /><br />
      <sub><strong>Home (Ivory Mist)</strong><br />Daylight palette with dark status bar icons.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/05_edit_mode.png" width="210" alt="Home screen in Edit Mode with Tidy button" /><br />
      <sub><strong>Edit Mode & Tidy</strong><br />Compact 56dp top bar, Tidy button, and wallpaper cycler.</sub>
    </td>
  </tr>
</table>

### Search, App Library, and System Overlays

<table>
  <tr>
    <td align="center" width="20%">
      <img src="docs/screenshots/07_spotlight_search.png" width="175" alt="Local Spotlight Search" /><br />
      <sub><strong>Spotlight Search</strong><br />Swipe down from anywhere to open prefix & fuzzy search.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/08_app_library.png" width="175" alt="App Library category clusters" /><br />
      <sub><strong>App Library</strong><br />Swipe up from anywhere to open 2x2 category clusters.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/09_app_library_az.png" width="175" alt="App Library alphabetical index" /><br />
      <sub><strong>Alphabetical Index</strong><br />Full A to Z catalog drawer.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/10_control_panel.png" width="175" alt="Quick Control Panel overlay" /><br />
      <sub><strong>Control Panel</strong><br />Wi-Fi, Bluetooth, torch, and brightness shortcuts.</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/06_widget_picker.png" width="175" alt="Native AppWidget picker with previews" /><br />
      <sub><strong>Widget Picker</strong><br />Real visual preview cards and responsive layout.</sub>
    </td>
  </tr>
</table>

### Widgets, Page Management, and Smart Glance Header

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/19_smart_header_home.png" width="200" alt="Page 1 Smart Glance Header with clock, date and search" /><br />
      <sub><strong>Smart Glance Header</strong><br />Live clock, date, Google search, and voice mic intent.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/20_widget_picker_2col.png" width="200" alt="Full-height 92% bottom sheet widget gallery in 2 columns" /><br />
      <sub><strong>2-Column Widget Gallery</strong><br />Full 92% bottom sheet with category chips and search.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/21_page_management.png" width="200" alt="Page Management screen with thumbnail cards" /><br />
      <sub><strong>Page Management</strong><br />Thumbnail cards, visibility checkmarks, and empty page deletion.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/22_edit_mode_pages.png" width="200" alt="Edit mode with minus badges, resize controls, and pages button" /><br />
      <sub><strong>Edit Mode Controls</strong><br />Minus badges, resize modal, and Halaman button.</sub>
    </td>
  </tr>
</table>

### Page Management Expansion, Target Page Picker, and Undo/Redo

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/23_page_management_add_delete.png" width="200" alt="Page Management screen with Add Page card and page cards" /><br />
      <sub><strong>Page Management (Add & Safe Relocation)</strong><br />Add new blank pages, toggle visibility, and delete pages with safe app relocation.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/24_target_page_picker.png" width="200" alt="Target page picker dialog from App Library" /><br />
      <sub><strong>Target Page Picker</strong><br />Add apps from App Library to any specific screen or a new blank page.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/25_undo_redo_topbar.png" width="200" alt="Edit Mode top action bar with Undo and Redo buttons" /><br />
      <sub><strong>Undo & Redo Action Bar</strong><br />One-tap undo and redo for item moves, drops, tidying, and page mutations.</sub>
    </td>
  </tr>
</table>

### Settings, Auto-Reflow, and Quick Actions

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/11_settings_dark.png" width="200" alt="Launcher Settings in dark mode with auto-reflow switch" /><br />
      <sub><strong>Settings (Dark)</strong><br />Wallpapers, grid sizes, and Auto-Fill toggle.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/12_settings_light.png" width="200" alt="Launcher Settings in light mode" /><br />
      <sub><strong>Settings (Light)</strong><br />Full configuration parity in daylight theme.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/16_quick_actions_menu.png" width="200" alt="Long-press Quick Actions popup" /><br />
      <sub><strong>Quick Actions</strong><br />App shortcuts, App Info, Hide, and Biometric Lock.</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/01_onboarding_dark.png" width="200" alt="Onboarding in dark mode" /><br />
      <sub><strong>Onboarding</strong><br />Grid preset, theme, and preview-first launch.</sub>
    </td>
  </tr>
</table>

<div align="center">
  <img src="docs/screenshots/14_tablet_adaptive_home.png" width="520" alt="Adaptive 6x5 tablet workspace layout" /><br />
  <sub><strong>Adaptive Large-Screen Workspace (`>= 600 dp`)</strong><br />Expands automatically to a 6x5 desktop grid with a centered 6-slot dock.</sub>
</div>

---

## Core Capabilities

- **Anti-Slop Visual Elegance, Full EN/ID Parity & Security Hardening (v2.12.0).** Achieves 100% EN/ID localization parity (`640/640` shared keys plus `37/37` widget keys), replaces generic icons and hype copy (`Clear Icon Cache` -> `Free Icon Memory`, `Minimal Mode`, `Built-In Widgets`, honest Spotlight and Auto Backup notices), raises WCAG AA contrast across Dark `outline` (`#6E7D94`), sliders, Home headers, Focus List, and 8 built-in widgets, unifies Edit Mode and Home widget chrome with wallpaper polarity (`LocalWidgetIsLightChrome`), prevents Edit Mode `SmartGlanceHeader` from jumping into inline `Search...`, fixes Landscape Onboarding/Home/App Library proportions and Indonesian `FlowRow` wrapping, adds persistent wall-clock `FocusTimerPersistence` with delete/wipe cleanup, closes the `wipeAllLocalData()` vs cloud mirror race, hardens backup import validation and `7 MB` encrypted envelope round-trips, enforces `20 MB` EXIF/canonical image safety, fixes biometric anti-loop, `deletePage()` mutex/delta undo, `PinRequestActivity` space pre-check, and `ControlPanelGateway` torch recovery, expands `World Clock` IATA codes (`BKK`, `MNL`, `KUL`, `SGN`, `DEL`, `YYZ`), harmonizes `Quick Controls` widget icons, and eliminates banner/em-dash comment slop (measured).
- **Recents Window Surface Fix & TDD Runtime Hardening (v2.11.1).** Restores `PixelFormat.OPAQUE` on the Home window whenever procedural or custom wallpapers are active (`PixelFormat.TRANSLUCENT` only with `FLAG_SHOW_WALLPAPER`) so Android 14 to 17 and HiOS 3-button and gesture Recents display open apps cleanly without being occluded by a translucent Home surface. Clears cross-window blur on pause in System Wallpaper mode, removes the solid cold-start scrim flash over live/system wallpapers, fixes the JVM `Void` bridge `ClassCastException` in `SystemResult.Failure.getOrDefault`, prevents ghost Edit Mode long-presses on non-clickable 3P widget areas, preserves `PinRequestActivity` configuration state while ordering `pinRequest.accept` before `placeWidget`, pauses Edit Mode jiggle at `0f` behind modals, wires deferred orphaned widget cleanup after drop-and-pack completes, enforces biometric guards on Home Lock App, completes owned widget photo deletion + cache eviction before dialog dismissal, guards row-0 Smart Glance against full-dock swaps and Settings toggles, maps hidden dock ranks accurately, serializes Control Panel mutations against in-flight refreshes, fences in-flight icon loads by epoch, and adds `:app:assembleSideloadRelease` to PR CI checks (measured).
- **Performance, Stability & Anomaly Hardening (v2.11.0).** Fixes 6 critical P0 bugs, 24 P1 performance/lifecycle/privacy bugs, and prioritized P2 items across all 12 modules: repairs post-wipe Onboarding soft-lock, prevents Edit Mode App Library soft-lock, protects Smart Glance row 0 across drops and page sorts, eliminates third-party `AppWidgetProviderInfo` IPC crashes and uncommitted `AppWidgetId` leaks, enforces strict Private Space isolation in Spotlight and App Library, fixes multi-profile uninstall safety and `activeGridSpec` races, adds Desktop to Full-Dock swapping (`DropResolution.SwapDesktopAndDock`), cleans adaptive icon rasterization with targeted invalidation, unifies all iOS widgets onto a shared clock/date/battery ticker (`LocalAuroraSystemClockBattery`), upgrades Focus Timer to monotonic `elapsedRealtime` deadlines and Photos to API 28+ `ImageDecoder` with 5 MB caching, moves PBKDF2 backup encryption and Control Panel hardware IO off the Main thread, adds Adaptive brightness toggle with dynamic OEM `>255` scale support, and hardens `desktopLocked` and biometric guards across Folder, Settings, and Spotlight (measured).
- **11 Offline iOS Widgets, Desktop-Style Page Sort, Smooth Full-Icon Drag & OEM/HiOS Compatibility (v2.10.0).** Expands the zero-setup built-in offline iOS widget suite to 11 widgets by adding `World Clock`, `Photos`, `Music & Media`, `Focus Timer`, `Countdown`, and `Quick Controls` alongside `Clock`, `Calendar`, `Batteries & Device`, `App Suggestions`, and `Quick Notes`. Adds Edit Mode desktop-style current-page Sort (`Name A to Z`, `Name Z to A`, `By Category`, `Fill Gaps (This Page)`, and `Tidy All Pages`) while keeping widgets pinned in place with atomic `Undo` and `Redo` support. Upgrades Edit Mode drag to smooth full-icon tracking via `PointerEventPass.Initial`, GPU-layer drag ghost, live drop target highlight, spring icon repositioning, and refined corner remove badges. Fixes Play Store duplicate-install icon races, adds dynamic OEM/HiOS default app resolution with a 6-tier blank-icon fallback pipeline, adds Android 11+ `<queries>` for OEM/HiOS `AppWidgetProvider` discovery, and automatically switches to Device, HiOS, or Live Wallpaper pickers with an extracted `WallpaperColors` preview (measured).
- **Two-Tier Edit Mode, Opaque Page Manager, Pill Widget Picker & Landscape Proportion Polish (v2.5).** Splits Edit Mode into an uncluttered top bar (`Undo`, `Redo`, `Settings`, full unclipped `Done`) and a sleek labeled bottom bar (`Widgets`, `Wallpaper`, `Pages`, `Tidy`) above the Dock, upgrades `Edit Pages` to a fully opaque theme-adaptive backdrop with zero bleed-through, item count badges, and tap-card direct page jump, adds swipe-down-to-dismiss + circular frosted pill search + compact span/tonal `+ Add` footers to the Widget Picker, compacts Onboarding with a single-line privacy capsule right under the subtitle, tightens Quick Actions with a bottom scroll-fade so `Move to position...` sits above the fold, adds a battery percentage pill to inline `SmartGlanceHeader`, and centers phone landscape grids with an unclipped `"Search..."` inline pill (measured).
- **Live Onboarding Preview, Icon Quick Actions, Focus List A-Z Rail & Tactile Overlays (v2.4).** Promotes portrait `LiveHomePreviewCard` into Onboarding and Settings, upgrades icon Quick Actions with a 32dp thumbnail header, uniform compact action tiles, leading icons, and grouped sections, adds a slim right-edge A-Z Quick Index Rail + inline All Apps + Date/Battery parity to `Focus List` (with page dots hidden), anchors Spotlight near the bottom above the keyboard when Bottom Search Pill is enabled with a frosted pill input and swipe-down handle, compacts Quick Controls with live time/battery + single-row Brightness permission + swipe-up handle, balances 1-2 app App Library category cards with count badges and modal pull-down dismiss, adds per-app swipe-up micro-indicators on icons, and introduces in-folder `+ Add Apps` multi-select with swipe-down dismiss (measured).
- **Floating Shadow Typography, Airy Focus List & Quick Wallpaper Sheet (v2.3).** Replaces heavy dark label sticker pills on procedural wallpapers with crisp contrast-aware floating shadow text, lightens `Focus List` into floating Niagara-style rows with `BlendMode.DstIn` edge fade, adds a live long-press `Wallpapers & Style` bottom sheet directly on Home, deduplicates top/bottom search bars in `Classic Grid`, strengthens `Liquid Glass` diagonal sheen and `EditorialDepthClockHeader` ridge overlap, tops up Spotlight recommendations into balanced 4 or 8 app grids, adds Settings search + jump pills + `Live Home Preview`, and symmetrically reflows `4x6` layouts into `6x5` tablet grids (measured).
- **12 Luminous Multi-Stop Mesh Wallpapers & Wallpaper-Adaptive Accent (v2.2).** Upgrades all 9 existing presets and adds `Solar Flare`, `Midnight Aurora`, and `Pastel Silk` using off-axis radial blooms, sweeping silk folds, and specular highlight crests, paired with WCAG-AA-verified (`>= 5.47:1`) adaptive accent colors and glass tinting (measured).
- **Depth Effect, Tilt Layering & Spatial Modal Recession (v2.2).** Layers `ProceduralWallpaperForegroundDepthLayer` along the Smart Glance card rim, adds lifecycle-safe `DepthTiltSensor` (`TYPE_ROTATION_VECTOR` / `TYPE_GRAVITY`) 2D plane motion with automatic `ON_PAUSE` unregister, and recesses Home smoothly (`0.955f`) behind blurred modal overlays (measured).
- **2026 Trending Layouts, Liquid Glass Icons, Bottom Search Pill & Cover Folders (v2.2).** Adds selectable `Classic Grid`, `Thumb-Reach` (Editorial Depth Clock + bottom thumb-zone apps and search), and `Focus List` (calm minimalist favorites list) home layouts, `Liquid Glass` frosted icon styling, R-10-compliant `HomeBottomSearchPill`, `2x2 Bento` and `Minimal Cover` folder previews, and an upgraded Onboarding with live mesh previews (measured).
- **Crisp Tablet Icons (`160dpi` mdpi Fix) & Synchronous Search Inputs (v2.2).** Requests `480/640dpi` icons with lossless WebP/PNG disk cache (`v2|` auto-invalidation), `PaintFlagsDrawFilter`, and Compose `FilterQuality.High` to eliminate pixelated icons on `1280x800` `mdpi` tablets like itel VistaTab 10; switches all search/rename fields to synchronous `TextFieldValue` state to eliminate backwards cursor jumps while typing (measured across 3 emulator profiles).
- **Adaptive Landscape App Library, A-Z Fast Scrubber & 3-Way Sort (v2.1).** Reflows App Library into 4 to 5 compact columns with capped `56dp` quadrant icons and a single-row header in landscape, adds a touch-draggable `A-Z #` fast alphabet scrubber with haptics and floating indicator, and supports `A-Z`, `Newest`, and `Most Used` list sorting (measured).
- **Per-App Custom Rename, Swipe Down Notification Shade & Page Reordering (v2.1).** Lets users rename any app across Home, Dock, Folder, App Library, and Spotlight (searchable by custom alias or original name), expands the native Android Notification Shade via mid-screen swipe down (`EXPAND_STATUS_BAR`, Play-Protect safe), and adds Edit Pages reordering plus selectable Main Home page (measured).
- **Dock Visibility/Labels, Immersive Status Bar, Auto-Add New Apps & Locked Apps Manager (v2.1).** Adds toggles to hide the Dock, show portrait Dock labels, hide the system status bar on Home, auto-place newly installed apps onto Home, and manage all locked apps from a biometric-gated `Manage Locked Apps` settings screen (measured).
- **Strategy A Dock Backdrop Blur & AGSL Optical Refraction (v2.0).** Renders a clipped, live blurred wallpaper backdrop directly behind the Home Dock with a custom API 33+ AGSL shader providing curved rim refraction and Fresnel edge sheen while preserving the single-glass Home budget (measured on Android 17 emulator).
- **Multi-Plane Wallpaper Parallax & Curated 9:16 Gallery (v2.0).** Drives smooth 3-plane depth parallax and custom-photo overscan from Home pager scroll, paired with 9 curated light/dark procedural presets, live System Wallpaper support (`FLAG_SHOW_WALLPAPER` + API 31+ cross-window blur), EXIF-aware custom photos, and adjustable wallpaper dimming (measured).
- **Landscape Phone Reflow & 1:1 Icon Enforcement (v2.0).** Detects compact landscape phone viewports cleanly, collapses Smart Glance Header to a single line, shifts the blurred Dock vertically to the right edge, and preserves strict `1:1` icon proportions without clipping (measured).
- **Hoisted Cross-Page Drag & Dock Folder Merge (v2.0).** Anchors Edit Mode drag pointer tracking above `HorizontalPager` so icons survive multi-page drag turns, supports dragging directly onto Dock items to create or append Dock folders with a hover halo, and merges folders cleanly on drop (measured).
- **Per-App Icon Override & Per-App Swipe-Up Gestures (v2.0).** Lets users customize any app icon from the gallery or active icon pack (`icon_override` Room v2 table) and bind custom upward swipe actions (App Info, Spotlight, or launching another app) on Home and Dock tiles (measured).
- **Spotlight App Shortcuts & Local Contextual Recommendations (v2.0).** Indexes dynamic `LauncherApps` shortcuts inside offline Spotlight search and ranks local time-of-day app recommendations (`MORNING`, `AFTERNOON`, `EVENING`, `NIGHT`) using an on-device Room `app_usage_slot` table (measured).
- **Full Folder Quick Actions, Share App, Widget Stack Manager & App Library Modal (v2.0).** Upgrades folder child long-press to full Quick Actions (shortcuts, move out, info, biometric lock/unlock, hide, share, change icon, protected uninstall), adds Edit Mode widget stack reordering and unstacking, and opens App Library as a dismissible modal overlay when the embedded library page is disabled (measured).
- **Device-Local Sensitive Preferences Isolation & GitHub Actions CI/CD (v2.0).** Isolates biometric lock state and custom wallpaper paths into `aurora_local_only.preferences_pb` excluded from Android Auto Backup via allowlist rules, and ships `.github/workflows/android-ci.yml` for automated test, lint, and release verification (measured).
- **Google Android Architecture Recommendations Compliance.** Enforces official layered separation across data, domain, and UI tiers. Replaces full table clear-and-insert cycles with differential Room database updates to prevent unnecessary UI invalidation and disk writes (verified).
- **Centralized LaunchAppUseCase Security Gatekeeper.** Centralizes all app launches from Home, App Library, Spotlight, and Quick Actions through a unified domain use case. Enforces biometric authentication and suspended package verification before starting activities (verified).
- **Low-RAM Cache Eviction (onTrimMemory).** Hooks into `ComponentCallbacks2.onTrimMemory` to evict cached icon bitmaps when system memory pressure increases. Recycles memory aggressively to prevent background process kills (verified).
- **Active Workspace Page Restoration.** Persists the active workspace page index across configuration changes and process death. Restores the exact screen position when returning to the launcher (verified).
- **Responsive AppWidget Size Options.** Injects `OPTION_APPWIDGET_MIN_WIDTH`, `OPTION_APPWIDGET_MIN_HEIGHT`, `OPTION_APPWIDGET_MAX_WIDTH`, and `OPTION_APPWIDGET_MAX_HEIGHT` bundles into widget hosts. Invokes `updateAppWidgetSize` dynamically based on desktop cell spans (verified).
- **Android 15+ Private Space Profile Drawer.** Provides dedicated Private Space lock and unlock controls in App Library. Prompts system biometric authentication to reveal or hide protected private apps (verified).
- **Edge Gesture Isolation During Drag.** Workspace edge drag zones apply dynamic 200dp `Modifier.systemGestureExclusion()` bounds. Prevents accidental Android back navigation gestures during icon reordering (verified).
- **Folder Child Extraction & Auto-Dissolution.** Moving an item out of a folder safely relocates it to the nearest available desktop slot. When a folder reaches a single remaining item, it automatically dissolves back into a clean desktop item without orphan entries (verified).
- **Resilient Notification Badge Auto-Rebind.** Automatically invokes `requestRebind` when the listener disconnects or the launcher resumes from background, keeping unread notification count badges synchronized (verified).
- **Comprehensive Automated Test Coverage.** Full unit test coverage across 15 module suites with 559 test executions spanning `fullDebug`, `sideloadDebug`, library `debug`, and `:core:model` targets validating anti-slop contrast tokens, backup DoS/limit classification and encrypted round-trips, wipe vs cloud mirror races, `FocusTimerPersistence` lifecycle/clock rollback, `World Clock` IATA and locale formatting, `PinWidgetCoordinator` edge safety, `ControlPanelGateway` recovery, `IconCacheAndLoader` canonical byte-cap imports, window surface config, `safeSystemCall` cancellation and failure paths, desktop to Full-Dock swap, Smart Glance row-0 protection, multi-profile safety, Private Space isolation, desktop page sort, Play Store install deduplication, OEM/HiOS platform fallbacks, 11 built-in widgets, Room v1 to v2 migration, depth tilt/icon crispness, layout metrics, Settings search, Focus List A-Z index, overlay gestures, repositories, viewmodels, and platform gateways (measured).
- **Cross-Page Drag & Drop with Edge Dwell Paging.** Holding a dragged icon within 48dp of the screen edge for 400ms automatically flips to the adjacent page with haptic feedback. Dwelling at the right edge of the last page for 550ms dynamically creates and flips to a brand-new page.
- **Smart Glance Header Deletion & Restoration.** The primary Page 1 Smart Glance Header includes a circular red minus button during Edit Mode to delete it cleanly. The header can be restored at any time as a first-party widget from the widget gallery.
- **Workspace Undo & Redo History.** Edit Mode features dedicated Undo and Redo toolbar buttons. Every drag-drop move, tidy reflow, widget resize, and page mutation can be stepped backward or forward with atomic workspace snapshots.
- **Page Management Expansion (Add Blank Page & Safe Relocation).** Tapping page indicator dots or the toolbar button reveals full page management with a "+ Tambah Halaman" (Add Page) card. Deleting a non-empty page safely relocates all its applications to remaining pages without data loss.
- **Flexible Target Page Picker.** Adding apps to the home screen from App Library presents an intuitive target page selector allowing direct placement onto any existing page or immediate creation of a new blank page.
- **Zero-Lag GPU Wallpaper Rendering.** Isolates `ProceduralWallpaperCanvas` behind `.graphicsLayer()` with cached vector `Path` objects, eliminating swipe stutter and rendering page transitions at a solid 60/120 fps.
- **Smart Glance Header on Page 1.** Seated dynamically on row 0 of Page 1 with a live digital clock, localized date format, battery indicator, and optional Spotlight search bar with voice mic intent launcher. Automatically allocates space above application icons.
- **Full-Height 2-Column Widget Gallery.** Opens in a full 92% modal bottom sheet with rounded drag handle, category filter chips, search query input, and responsive 2-column preview cards.
- **Universal Widget Resize & Borderless Squircles.** Eliminates neon widget border frames for authentic iOS squircle aesthetics. Adds Edit Mode circular minus badges and a dedicated resize modal supporting standard presets (`2x2`, `4x1`, `4x2`, `4x3`, `4x4`) and dimension steppers.
- **Page Management (Edit Pages).** Tapping page indicator dots or the toolbar button in Edit Mode reveals a 2-column thumbnail card overview of all workspace pages with visibility checkmark toggles and empty page deletion.
- **Unified Vertical Gestures.** Swipe down from any workspace area to open Spotlight Search. Swipe up from anywhere to access App Library. Both use a responsive 32dp gesture threshold.
- **Procedural Zero-Bitmap Wallpapers.** Renders GPU-accelerated procedural backgrounds including `AURA_FLOW` (chromatic fluid glass ribbons) and `IRIDESCENT_STRATA` (spectral waves) without static image assets.
- **Continuous Auto-Reflow & Smart Drag Displacement.** Dropping an item onto an occupied slot swaps and displaces items smoothly. The "Rapikan" (Tidy) button and "Auto-Fill Empty Spaces" preference toggle eliminate gaps across all pages in row-major order.
- **120fps Drag Fluidity.** Direct bounding-box tests eliminate per-frame 2D array allocations during drag gestures, preventing micro-stutters.
- **Spatial Home Grid and Dock.** Supports `4x5`, `4x6`, and `5x6` phone grids plus an automatic `6x5` tablet grid with multi-page horizontal paging and a pinned floating dock.
- **Superellipse Icon Pipeline.** Normalizes adaptive, legacy, monochrome, and third-party ADW/Nova `appfilter.xml` icon packs into a uniform `22.4%` continuous superellipse mask.
- **Three-Tier Adaptive Glass.** Selects real `RenderEffect` blur (`API 31+`), downsampled cached backdrop blur (`API 28` to `30`), or low-RAM translucent surfaces automatically based on device capability and battery state.
- **Folders and Native AppWidgets with Visual Previews.** Supports drag-and-drop folder creation, inline folder renaming, `SafeAppWidgetHostView` crash containment, real visual preview bitmaps in the picker, and widget span resizing.
- **Local Spotlight Search & Quick Actions.** Combines prefix/fuzzy app matching, launch-frequency weighting, static and dynamic `LauncherApps` shortcuts, deterministic arithmetic evaluation, and unit conversion with zero network calls. Supports long-press quick actions (Add to Home, Lock/Unlock, Hide, App Info, Uninstall) and swipe-left gestures on search result rows for instant action buttons.
- **Automatic App Library.** Categorizes installed apps across all active user profiles (`Personal`, `Work`, and `Private Space`) using `ApplicationInfo.category` and curated package heuristics.
- **Biometric App Lock and Hidden Apps.** Protects hidden or locked apps behind `BiometricPrompt` (`BIOMETRIC_STRONG` or device credential) before launching activities or revealing search results.
- **Encrypted Layout Snapshots.** Exports and restores `.aurorabackup` archives encrypted with `AES-256-GCM` (`PBKDF2WithHmacSHA256` passphrase derivation) via the Storage Access Framework.

## Privacy and Permissions

Aurora Launcher enforces strict permission boundaries across [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) and [`app/src/full/AndroidManifest.xml`](app/src/full/AndroidManifest.xml):

- **No Network Access.** Both editions declare zero `android.permission.INTERNET` and zero `ACCESS_NETWORK_STATE` permissions (measured).
- **No Broad Package Visibility Permission.** Launcher catalog discovery uses the standard `<queries>` `ACTION_MAIN` + `CATEGORY_LAUNCHER` intent filter and `LauncherApps` APIs instead of `QUERY_ALL_PACKAGES` (measured).
- **Play-Protect-Safe Default Manifest.** The default `sideload` edition declares zero `BIND_NOTIFICATION_LISTENER_SERVICE`, zero `BIND_ACCESSIBILITY_SERVICE`, zero SMS permissions, and zero `READ_CONTACTS` permissions, and R8 strips `AuroraNotificationListenerService` from `classes.dex` (measured via [`scripts/verify-play-protect-compliance.ps1`](scripts/verify-play-protect-compliance.ps1)).
- **Opt-In Full Edition Listeners.** In the optional `full` edition, notification count badges (`NotificationListenerService`) and contact search (`READ_CONTACTS`) stay disabled until explicitly granted by the user in Android settings, and never read or persist notification message text.
- **Sanitized Cloud Backup & Local-Only Sensitive Store.** Android Auto Backup uses strict allowlist rules (`data_extraction_rules.xml` and `backup_rules.xml`) that include only non-sensitive settings (`aurora_launcher_settings.preferences_pb`) and sanitized workspace coordinates (`cloud_backup/`), excluding `aurora_local_only.preferences_pb` (biometric lock state and custom wallpaper path), SQLite usage history, search history, and lock metadata (measured with 0 Android Lint `FullBackupContent` issues).

## Multi-Module Architecture

The project is organized into 14 Gradle modules under a Shell-Orchestrated Slot Architecture where `:feature:*` modules never depend on one another:

```text
aurora-launcher/
├── app/                  # Single-Activity Compose shell, AppWidgetHost, BiometricPrompt gate
├── core/
│   ├── common/           # AuroraDispatchers, SystemResult, safeSystemCall IPC wrapper
│   ├── model/            # Pure Kotlin domain models, Squircle math, search/math engines
│   ├── designsystem/     # Obsidian & Warm Ivory tokens, SquircleShape, AuroraIsometricLogo
│   ├── data/             # Room v2 database (exported schemas 1.json & 2.json) & dual DataStores
│   ├── platform/         # LauncherApps, WidgetHost, Biometric, RoleManager, Torch, IconPack
│   └── testing/          # Deterministic fakes and coroutine test rules
├── feature/
│   ├── onboarding/       # Preview-first onboarding & RoleManager.ROLE_HOME handoff
│   ├── home/             # Paged grid, Dock, Edit Mode drag controller, Quick Actions
│   ├── folder/           # Paged folder sheet & inline rename
│   ├── spotlight/        # Local Spotlight search, shortcuts, math & unit converter
│   ├── applibrary/       # 2x2 category clusters & alphabetical drawer
│   ├── widgets/          # Native AppWidget picker & span calculator
│   ├── controlpanel/     # Connectivity, torch, audio, and brightness sheet
│   └── settings/         # Appearance, glass tier, gestures, privacy, and AES-GCM backup
├── benchmark/            # Jetpack Macrobenchmark startup & scroll suite
└── baselineprofile/      # Baseline Profile generator module
```

## Measured Runtime Metrics

All figures below were measured on `Medium_Phone` (`1080x2400 @ 420dpi`, Android 17 API 37, `-gpu swiftshader_indirect`, Active Tier A AGSL + Blur) comparing minified `v2.7.0` against `v2.9.0` (measured):

| Metric | Target Budget | v2.7.0 Baseline | v2.9.0 Measured | Status |
| :--- | :--- | :--- | :--- | :--- |
| Minified Release APK Size | `<= 15.0 MB` | `3.05 MB` (`sideload`), `3.06 MB` (`full`) | `3.25 MB` (`3,404,243` B `sideload` / `3,404,399` B `full`, `1.02 MB` hot `classes.dex`) | Pass |
| Cold Start (`am start -W`, median of 5) | `< 700 ms` | `1,672 ms` | **`307 ms`** (`5.45x` faster vs `v2.7.0`) | Pass |
| Warm Resume (`Settings -> Home`, median of 5) | `< 150 ms` | `668 ms` | **`102 ms`** (`6.55x` faster; runs 2-5: `79-103 ms`) | Pass |
| Stationary Idle (6s still on Home) | `0` idle frames | `1` frame / `210 ms` CPU | **`0` frames / `10 ms` CPU** (`-95.2%` idle CPU) | Pass |
| Resident Memory (`dumpsys meminfo`) | `< 110 MB` | `66.1 MB` Total PSS | **`67.4 MB` Total PSS** / `31.4 MB` Native Heap | Pass |
| Skia GPU / RenderTarget Memory | Low offscreen RAM | `93.05 MB` Skia GPU | **`30.85 MB` Skia GPU** (`-66.8%` vs `v2.7.0`) / **`5.00 MB` RenderTarget** | Pass |
| Home Swipe / App Library / Settings (`gfxinfo`) | Smooth 60+ fps | `750 / 250 / 350 ms` P90 | **`61 / 46 / 44 ms` P90** (`40.0% / 15.2% / 16.6%` jank) | Pass |
| ART Baseline Profile (`app/aurora` methods) | Hot startup AOT | `2` methods (`4` lines) | **`599` methods + `64` classes** + R8 DEX startup split | Pass |
| `INTERNET` / `QUERY_ALL_PACKAGES` in Merged Manifest | `0` | `0` | `0` | Pass |

## Building from Source

Prerequisites:

- JDK 21 (for example Android Studio bundled JBR).
- Android SDK Platform `37` (`compileSdk = 37`, `targetSdk = 36`, `minSdk = 26`).

Run unit tests, Android Lint, and build both minified release editions from the repository root:

```bash
./gradlew testSideloadDebugUnitTest testFullDebugUnitTest :core:model:test lintSideloadDebug lintFullDebug assembleSideloadRelease assembleFullRelease
```

The release packages are written to `app/build/outputs/apk/sideload/release/app-sideload-release.apk` and `app/build/outputs/apk/full/release/app-full-release.apk`. Verify binary manifest, DEX, and signature compliance with [`scripts/verify-play-protect-compliance.ps1`](scripts/verify-play-protect-compliance.ps1).

## License

Copyright 2026 Aurora Launcher Contributors. Released for open-source distribution and inspection in this repository.
