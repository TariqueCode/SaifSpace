# SaifSpace component specs (replica-design, 2026-12-16)

Android-native adaptation: tokens in tokens-dark.json / tokens-light.json,
implemented as roles in Theme.kt (Palette). Theme modes: Dark / Light /
Device. No animation anywhere except the developer portrait entrance
(Saif's explicit exception). Logo always transparent, never a background
behind it. Developer portrait is one vector, tinted per theme.

## Header
  variants  home (logo + title + settings), back (chevron + title)
  sizes     title 24sp bold, touch target 48dp
  states    default only; instant
  tokens    text, accent chevron
  a11y      contentDescription on icon actions
  used on   home, picker, settings, secret zone, about

## Space chip
  variants  selected (signature gradient, white text), unselected (surface-alt)
  sizes     height 40dp, radius pill, label 15sp bold
  states    selected, unselected, long-press (space options)
  tokens    gradient / surface-alt, text
  used on   home

## Space card
  variants  numbered badge (gradient) + "Space N · X apps" + clone grid
  sizes     radius xl 22dp, padding 14dp
  states    empty (hint text), populated
  tokens    surface, text, text-muted
  used on   home

## Clone cell
  variants  icon with account ring (cyan original / magenta clone /
            space ring cycle), label 2 lines max
  sizes     icon 56dp, grid 3/4/5 columns (setting)
  states    ready, broken (danger badge), hidden (secret zone only),
            long-press menu (shortcut, hide, notifications, storage, delete)
  tokens    surface-alt ring base, text
  a11y      label + space announced
  used on   home, secret zone

## FAB (add)
  variants  primary gradient circle, white +
  sizes     64dp, bottom-end, 20dp margin
  states    default, pressed (instant)
  tokens    gradient, on-accent
  used on   home (opens picker)

## Picker row / HOT cell
  variants  tabs Installed / System, HOT grid, A-Z sections, search field
  sizes     row 64dp, icon 44dp, + action 40dp
  states    already cloned (check + label), installing (progress dialog)
  tokens    surface, surface-alt selected tab, accent
  used on   install apps

## Install-from-file card
  variants  format list APK/XAPK/APKM/APKS/ZIP, Choose file primary button
  states    parsing, signature mismatch warning dialog (fingerprint in
            monospace, danger heading), error with plain reason
  tokens    surface, accent-fill button, danger
  used on   picker import

## Setting row
  variants  label + value + chevron; switch variant (biometric)
  sizes     min height 56dp, radius md 14dp, padding 14dp
  states    default, value changed (instant recolor on theme change)
  tokens    surface, text, accent value
  used on   settings (Theme Dark/Light/Device, Grid, PIN,
            Secret zone, GMS, All-files access, About & Developer)

## Dialog
  variants  choice list, PIN entry, confirm destructive (delete clone/space),
            progress (determinate only)
  states    destructive action in danger, cancel always present
  tokens    surface, text, danger
  a11y      title states consequence plainly

## About & Developer (fully English)
  variants  transparent logo, app name/version, sections, developer card
  portrait  one vector (developer_vector.xml), no background; Dark tint
            bright cyan + magenta duotone offset, Light tint deep navy +
            violet offset; entrance fade/scale 650ms (only animation)
  buttons   Developer Website (primary gradient), Source Code (secondary)
  tokens    surface card, accent headings, text / text-muted facts
  used on   about

## Empty / error states
  variants  no clones yet, no hidden clones, no search results, broken clone
  copy      written fresh for SaifSpace, plain and short, BN + EN
            (About stays English by Saif's order)
