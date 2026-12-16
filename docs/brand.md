# SaifSpace brand & design system

Logo: supplied by Saif 2026-12-16, kept byte-for-byte as `logo.png`
(1254x1254, SHA-256
4db77269cb179a9c439a3ca5cd2e558b0f15f5ef1e4b6e44e9557ff04add44a9).
Two phones - cyan/blue and magenta/purple - bound by an infinity ribbon
on black. Never recolor, re-matte or redraw it. Launcher icons are
resized WebP copies only (all densities together ~37 KB).

## Color language (sampled from the logo)

| token | hex | use |
| --- | --- | --- |
| SpaceBlack | #000000 | app background (dark), logo field |
| DeepNavy | #10075D | surfaces, cards on black |
| Indigo | #1E0362 | secondary surface, gradients |
| RoyalBlue | #01217E | gradient mid, pressed states |
| Cyan | #1FE1FA | primary accent, Space 1 / original account |
| Azure | #14BAF7 | links, focus, selected |
| Blue | #0467E6 | primary buttons (with white text) |
| Violet | #5105AF | gradient bridge |
| Purple | #A504ED | secondary accent, Space 2 / clone |
| Magenta | #E604D7 | highlights, badges |
| Pink | #DB24CA | gradient end, destructive-adjacent emphasis only |

Signature gradient: Cyan -> Blue -> Violet -> Purple -> Magenta, used
sparingly: logo-adjacent headers, primary FAB, space badges, progress.
Body surfaces stay near-black navy so the gradient reads premium, not loud.
Light theme: white/very light lavender surfaces, DeepNavy text, same
cyan-to-magenta accents darkened enough for readable contrast; every
element recolors fully in both themes, text readable in every state.

Account color coding: original/system app = cyan ring, clone = magenta
ring, additional spaces cycle violet/pink/azure - so users can tell
accounts apart at a glance.

## Rules (Saif, 2026-12-16)

- Advanced, professional design everywhere, built from this color language.
- **No animations.** No animated transitions, splash animation, shimmer,
  Lottie, animated icons or motion effects anywhere in the app. State
  changes are instant. (Progress indicators may show determinate
  progress value; no decorative motion.)
- **Keep the final APK small.** WebP icons/assets, no bundled fonts beyond
  necessity (system font first), R8 minify + shrinkResources, arm64-only
  primary release, no unused libraries, no ad/analytics SDKs. Every
  dependency must justify its size; report APK size with every release.
- Icon buttons with clear labels where meaning is not obvious; readable
  text in both themes; premium responsive layout on all screen sizes.
