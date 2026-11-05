# Subway icon set (third-party)

- **Author:** Mariusz Ostrowski ([@faktory](https://twitter.com/faktory)), "Subway" icon set: a set of 306 icons made for iOS, Windows Phone, Windows 8 and BlackBerry 10.
- **Source:** https://github.com/pixle/subway (files from `SVG/`, upstream commit `98cc590b68185db5746604cdb23831bb313f0c0f`, fetched 2026-11-05)
- **Licence:** Creative Commons Attribution 4.0 International (CC BY 4.0), https://creativecommons.org/licenses/by/4.0/ (see `LICENSE.md`)

This is a third-party icon set designed in the BB10 style. It is **not** BlackBerry artwork and has no affiliation with BlackBerry Limited.

## What we use and what we changed
`svg/` holds the unmodified upstream SVGs that BBDroid uses (28 of 306).
`scripts/icons/gen_icons.py` converts them to Android vector drawables (`app/src/main/res/drawable/ic_bb_*.xml`).
Changes: converted from SVG to Android VectorDrawable format, and recoloured at runtime by tinting (white/cyan). Shapes are unchanged.

| BBDroid icon | Subway file |
|---|---|
| phone | call.svg |
| search | search.svg |
| camera | camera.svg |
| wifi | netwark.svg |
| bluetooth | bluetooth.svg |
| airplane | airplane-mode.svg |
| flashlight | power.svg |
| rotate | redo-icon.svg |
| dnd | subtraction.svg |
| volume | sound.svg |
| settings | settong.svg |
| brightness | brightest.svg |
| close | multiply-1.svg |
| left / right | left-arrow.svg / right-arrow.svg |
| add | add-1.svg |
| done, mark_read | tick.svg |
| reply | reply.svg |
| send | mail-icon.svg |
| mail | massage.svg |
| hub | massage-1.svg |
| delete | delete.svg |
| message | sms.svg |
| other | bell.svg |
| contact | admin.svg |
| web | world.svg |
| widget | four-box.svg |
| palette | brush.svg |

Icons not in Subway (currently `overflow`) are original BBDroid artwork, defined in `scripts/icons/gen_icons.py`.
