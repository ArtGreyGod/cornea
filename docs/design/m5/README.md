# M5 design

Approved by the owner on 2026-12-16 (option A, plus subtle animations for switches and sliders).

- One window for everything. Tabs on the left: General (blue), Quality (purple), Performance (green, was "Advanced"),
  Shader Packs (orange). Sliders, switches and buttons have the color of their tab.
- The world stays visible behind it. Without a world, a colored background instead of dirt.
- Shader packs have readable names. "Settings" on the selected pack opens its options in the same window.
- Pages scroll if they don't fit. "Done" and Escape save the changes; "Undo" drops them. Changing from Shader Packs to
  another tab applies the chosen pack, so that the choice isn't lost.
- No donation button. CaffeineMC is still credited in Pupil's `NOTICE` and mod metadata.

Approaches: (A) a color per tab, (B) one teal to purple gradient. The code is shared in Pupil's `client/gui/theme`
(`Theme`, `AnimatedValue`, `SettingsSidebar`), because Cornea's screens can use Pupil's classes, but not the other way round.
