# M5 plan: BB10 look and feel (theme, icons, components, motion)

Goal: when someone who used BB10 picks up the Note10, BBDroid should *feel* like BB10 at a glance, using
**original artwork only** (CLAUDE.md hard rule: no BlackBerry logos, wordmarks, fonts, icons or sounds).

Our references: `docs/reference/retro-shell.html` (colours, layout) and memory of BB10 10.2/10.3.
Details below marked *(confirm)* are from memory; the user should confirm them, ideally with their own screenshots of a BB10 device
(kept outside the repo unless they are the user's own and contain no BlackBerry artwork).

## 1. Design audit (first step)
- Make a side-by-side table in this file: BB10 element, what BBDroid shows now (screenshot), the gap, fix.
- Elements to cover: Active Frames, app grid, Hub (list, account rail, action bar), Peek, quick settings, search, edit mode,
  bottom bar, lock-screen-like clock on Frames (none yet), dialogs, toasts.

## 2. Original icon set
Single style, drawn by us as Android vector drawables (`res/drawable/ic_bb_*.xml`), and exported to `docs/icons/` previews.
- Style: thin line glyphs, ~1.75 dp stroke on a 24 dp grid, square caps, white (`#EAEAEA`) by default, cyan accent when active.
- Set (about 30): bottom bar (phone, search, camera); Hub (all, messages, mail, other, reply, mark read, delete, compose, overflow ⋯);
  quick settings (Wi-Fi, Bluetooth, airplane, flashlight, auto-rotate, do not disturb, volume, brightness, settings);
  frames (close ✕, add widget, move); search (contact, web); edit mode (done).
- Replace every text placeholder (“Phone”, “Search”, ◀ ▶ ✕) with these icons, keeping content descriptions for TalkBack.
- The launcher's own icon stays the existing original "two overlapping frames" mark.

## 3. Third-party app icons (uniform BB10-style grid)
BB10's grid looked uniform: rounded dark squares with light glyphs *(confirm)*. Options, user-selectable in Settings:
1. **Tile (current):** app's own icon inside our dark gradient rounded square.
2. **Monochrome:** use the adaptive icon's `monochrome` layer (Android 13+ themed icons), tinted light on the dark tile;
   fall back to option 1 for apps without one. Closest to the BB10 look with zero third-party assets.
3. **Icon packs:** read standard launcher icon packs that the user installs (ADW/Nova-style `appfilter.xml`); optional, later.
- Labels: one line, small, light grey; no label shadows.

## 4. Typography
- BB10's own typeface is BlackBerry's and must not be used. Use **Open Sans** (Apache-2.0/OFL, bundled under `res/font/` with its licence)
  or Roboto (system). Decide by screenshot comparison.
- Type scale (draft): screen titles 22 sp Light; list primary 16 sp; secondary 13 sp muted; frame titles 13 sp SemiBold; clock 56 sp Thin.

## 5. Components (Compose, `ui/components/`)
- **Action bar** (bottom): up to 3-4 icon actions + overflow ⋯ sliding a side menu in from the right *(confirm)*; used in Hub, Search, Edit Frames.
- **Title bar**: flat, dark, thin cyan underline (already used in Search/QS).
- **Lists**: 1 dp dividers `#23262B`, cyan press highlight instead of Material ripples.
- **Toggles and sliders**: thin flat track, square-ish thumb, cyan when on (restyle the Material 3 slider in quick settings).
- **Frame cards**: dark gradient, title strip at the bottom with name and a round close button; live widget or app summary above.
- **Dialogs/toasts**: dark panel, 2 dp corners, cyan primary button text.
- Remove remaining Material defaults (purple tints, pill shapes, ripples) via the theme.

## 6. Motion and feel
- App launch from a frame/tile: scale-up from the tile; Home/swipe-up: shrink back into the frame position *(within the launcher only)*.
- Page swipes: fast, no overscroll glow; Peek: parallax so Home slides slightly while the Hub is revealed.
- Haptics: light tick on long-press and when Peek passes the open threshold.
- All motion respects the system "Remove animations" setting.

## 7. Wallpaper and background
- Option: show the system wallpaper behind Active Frames with a dark dim (BB10 showed the wallpaper behind frames *(confirm)*);
  app grid stays on the near-black background.

## 8. Settings exposed (feeds M6)
Icon style (tile/monochrome/pack), wallpaper on/off and dim level, typeface (Open Sans/Roboto), accent colour (cyan default).

## Acceptance
- Side-by-side audit table filled in, every gap either fixed or listed as a Tier 2/3 limit.
- No text placeholders left for icons; TalkBack still reads every control.
- Asset check: every file in `res/drawable`, `res/font`, `docs/icons` is ours or has a compatible licence recorded in `docs/ASSETS.md`.
- Screenshots refreshed in the README.
