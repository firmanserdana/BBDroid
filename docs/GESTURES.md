# Gestures in BBDroid (Tier 1) and conflicts with the system

All thresholds live in `app/src/main/kotlin/dev/example/bbdroid/domain/GestureConfig.kt`.

## What BBDroid listens for (inside the launcher only)
| Gesture | Where | Result |
|---|---|---|
| Swipe left/right | anywhere on home | Move between Hub, Active Frames and app pages |
| Pull down | top 40 dp of the home area, just **below** the status bar | Quick settings panel (release past 35% to open) |
| Drag up or tap the handle, tap outside, Back, Home | quick settings | Close the panel |
| Swipe up | on the page dots / bottom bar | Back to Active Frames (BB10 "minimise") |
| Swipe up, then slide right | on the bottom bar | Peek at the Hub (release past 40% to open) |
| Drag right | left edge, middle 200 dp | Peek at the Hub (this strip is excluded from Android's Back gesture) |
| Long-press | a widget or frame | Edit Frames |
| Long-press | a Hub item | Mark read/unread, Delete |

Starting the pull **on** the status bar opens the system notification shade, not BBDroid's panel. That is Android's edge and an app can't take it.

## Known conflicts and what to change on the phone
Android reserves the screen edges for system gestures; an app can only opt out a small part of the side edges
(max 200 dp per edge) and cannot take the bottom edge at all while gesture navigation is on.

**Stock Samsung One UI (Note10, Android 12)**: menu names from memory of One UI 4; **verify on the device** and correct this table.
| Conflict | Symptom | Suggested setting |
|---|---|---|
| Gesture navigation, "swipe from sides and bottom" | Left-edge Peek outside the middle 200 dp triggers Back | Settings > Display > Navigation bar: either **Buttons** (best for BB10 swipe-up), or swipe gestures with "Swipe from bottom" style, or lower the back-gesture sensitivity |
| Gesture navigation owns the bottom edge | Swipe up from the very bottom goes to the system Home/Recents, not BBDroid's Frames | Use **Buttons** navigation, or swipe up on BBDroid's bottom bar instead of the edge |
| Edge panels handle (default on the right edge) | Accidental edge panel while swiping pages | Settings > Display > Edge panels: off, or move the handle |
| One UI Home "swipe down for notification panel" | Only applies to Samsung's own launcher; no effect once BBDroid is the home app | Nothing to change |

**LineageOS 23.2 (Tier 2 target)**: Settings > System > Gestures > System navigation offers 3-button navigation; same advice as above.
The ROM tiers (Tier 2/3) are where the real bottom-edge swipe-up and system-wide Peek come from.

## Verified
- Emulator (Android 16, gesture navigation), 2026-11-05: pull-down opens quick settings, horizontal swipes in the top zone still page,
  widget long-press still enters edit mode, left-edge Peek works in the excluded strip.
- Note10: not yet tested.
