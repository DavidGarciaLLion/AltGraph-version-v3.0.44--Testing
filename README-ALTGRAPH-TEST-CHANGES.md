# AltGraph test version: changes from v3.0.44

This README describes the **current test version**, from the start of our work through **3.0.44-test4.23**. It compares the test build with the original AltGraph **v3.0.44**, based on [commit 17050be](https://github.com/DAVOE75/AltGraph/commit/17050be53ff6101ff0244b8b4614fe85fd209c44).

The test version is experimental. It is not an official AltGraph release.

## 1. Separate test application

- The test app is named **ALTGRAPH (test version)** and can be installed alongside the original AltGraph.
- Its Android package is `com.example.altgraph.testversion`; its Karoo extension ID is `altgraphtest`. Its map-overlay and climb-alert IDs are also separate, to avoid conflicts with the original.
- The original app's update-manifest link is not used by the test version.
- The test app has its own settings; it does not automatically share the original app's settings. Select the test extension's data fields in your Karoo ride profile when testing.
- Latest file: [ALTGRAPH-test-version-latest update.apk](./ALTGRAPH-test-version-latest%20update.apk). It is version **3.0.44-test4.23**, version code **488**.
- Install a compatible update **over the existing test app**, without uninstalling it, to keep its test settings. The package and signing certificate have been checked against the previous test build.

## 2. 3D vertical fitting and terrain shape

Location: **3D → 3D Fitting & Road**.

- **Vertical scale fitting** is optional and is off by default. When it is off, the original scaling behaviour is retained.
- **Manual fitting** offers five **Terrain style** choices: Most detail, More detail, Balanced, Gentler and Flatter. They adjust how much vertical range the graph uses; they do not change the underlying elevations.
- **Relief adjustment** provides readable labels for the existing exaggeration control. The previous x15 setting is the neutral point for the main 3D manual-fit formula. More relief can make terrain look steeper; the graph can limit it to keep terrain in view.
- The graph's small `…x` tag shows its **calculated** displayed exaggeration, not necessarily the selected relief setting.
- **Automatic fitting** adapts the main 3D graph to the visible terrain and distance, with margins and a slightly lower profile position. It expands the scale promptly when needed and adjusts more gradually as the terrain range contracts.
- The main 3D manual-fit transition was shortened from approximately 3.5 seconds to 1 second. Automatic fitting uses its own transition behaviour.
- These fitting options can be used with or without a loaded route. The separate climb viewer keeps its own fitting/scaling behaviour and existing relief adjustment. Global Isometric uses its own scaling rather than the new automatic fit.
- The design was inspired by RoadAhead, but it is **not an exact copy** of RoadAhead's graph or positioning. Actual fit and transitions still need varied on-road testing.

## 3. Optional WAHOO-inspired colours

Location: **Style → Profile Styles & Colours → Colour scheme**.

- Choose **Altgraph** (default) or **WAHOO**. This selector is separate from the graph-style selector.
- WAHOO is a **custom Wahoo-inspired hybrid**, not a claim to reproduce Wahoo's exact palette. It applies to the main 3D profile and climb viewer; the radar, map and unrelated fields keep their existing colours.
- The selected palette also colours applicable 3D header gradient values. WAHOO gradient text has an outline for readability. Some 3D profile lines are slightly thicker with this scheme; individual visual styles may apply their own shading or effects.

| Gradient | WAHOO-inspired colour |
|---|---|
| At or below −5% | Dark grey |
| Above −5% to below 0% | Light grey |
| 0% to below 2% | Soft green |
| 2% to below 4% | Dark green |
| 4% to below 8% | Yellow |
| 8% to below 12% | Orange |
| 12% to below 20% | Maroon |
| 20% and above | Dark red |

## 4. Faster road prediction after turns

Location: **3D → 3D Fitting & Road → Faster turn detection**.

- This is **optional, off by default**, and independent of the vertical-fitting switch.
- Without a loaded route, the alternative mode considers the rider's direction as well as proximity to the predicted road. It can request a new prediction sooner when the rider leaves the held path or changes direction.
- The mode uses RoadAhead-inspired tracking and road selection while retaining AltGraph's own road-following and elevation logic. It is not a full RoadAhead engine replacement, and faster results are not guaranteed at every junction.
- Background requests are coordinated so an older result cannot simply replace a newer request. The 3D graph can show **Updating road…** or **Road update unavailable** when appropriate.
- The route-free prediction is shared, so this setting also affects the **radar**. The alternative road-selection mode does not apply the prefer-cycleway setting.
- With the option off, the original prediction path is retained. Real-world timing and behaviour still need ride testing.

## 5. Junction and possible road-end markers

Location: **3D → 3D Fitting & Road → Junction and possible road end markers**.

- Optional and **off by default**; independent of vertical fitting and faster turn detection.
- In the route-free 3D prediction, a **fork badge** identifies the first point where the predicted road becomes a guess. It does **not** mark every junction, turn or roundabout.
- A **warning badge and distance** can identify a **possible road end** when no continuation is found.
- A map gap or road-selection limitation can also produce a possible-end warning; it is not proof of a real dead end. Very short predictions may not be displayed by the existing predictor.
- When enabled, the new fork badge replaces the old guessed-road `?` POI on the 3D graph. The original Pro guess setting remains available when the new marker option is off.

## 6. More 3D header data

- **With a route:** eight new Karoo stream choices are available under **3D → Header & Route Information → Show stats in 3D header**: Karoo ascent, Karoo grade, normalized power, Karoo elevation, Karoo speed, Karoo distance, power to weight and average power.
- **Without a route:** those same eight choices, plus power, heart rate and cadence, are available under **Pro → Header Without a Route**.
- The Karoo-labelled values come from the device's streams and remain distinct from AltGraph's existing calculated values. Existing selections and defaults were preserved.
- An unavailable reading displays `--`. Power-derived readings depend on the appropriate Karoo data being available. Fields 4 and 5 are shown in landscape.
- The no-route heart-rate value can use the current **Karoo heart-rate zone** for colouring. The palette is community-reported: the SDK exposes the zone but not the device's exact colours, so an exact visual match is not guaranteed. If the reading or zone is unavailable, the value remains neutral.
- Sensor-backed selections trigger header redraws when their readings change; unavailable or disconnected streams are cleared rather than showing stale readings.

## 7. Round gradient labels

Location: **3D → Blocks & Gradients → Round gradient percentages**, below **Show average % per block**.

- Optional and **off by default**. When enabled, gradient labels inside the main 3D graph use whole percentages.
- Values round to the nearest integer; exact halves round away from zero.
- This changes display text only. Gradient calculations, colours, filtering, header values and the separate climb viewer are unchanged.

## 8. Settings-panel redesign

Settings are organised into independently expandable groups with coloured headings, icons and short summaries. Collapsing a group does not change its saved settings.

| Tab | Groups |
|---|---|
| **Style** | Templates & Units; Profile Styles & Colours; Text & Orientation; Climb Viewer |
| **3D** | View & Zoom; Blocks & Gradients; 3D Fitting & Road; Route & Markers; Beacon & Gears; Header & Route Information |
| **2D** | Profile Blocks; Attack Alerts |
| **VAM** | Target VAM; Road Surface |
| **Pro** | Road Horizon; Road Prediction; Terrain & Downloads; Header Without a Route; Pro Riding Features; Testing & Diagnostics |
| **Elite** | Radar & Map; Profile TV & Climbs; Ghost & Ride Data; Power & Pacing; Voice Copilot; Integrations |

- VAM's two groups start expanded; the other main groups start collapsed. Expanding one does not automatically close another.
- The longer POI and header-field lists have separate expandable sections. Hidden-gradient-range inputs appear when their associated switch is enabled.
- The **Voice Copilot** master switch remains separate from its expandable alert options. Elite restrictions and saved settings remain in force.
- Section labels and summaries were added for English, German, Spanish, French, Italian and Portuguese. Some experimental test-specific labels remain in English.
- Fixed a layout issue where a collapsed 2D heading could stretch down the screen and hide the second heading. The shared group-heading fix also prevents that stretching in the other tabs.

### Header and navigation

- Redesigned the top area with the AltGraph logo beside the title, a warm-gold version number, and **Settings Panel** below it. The version and subtitle are centred under the name.
- Adjusted the layout and text sizing to prevent the app name and version wrapping on the tested emulator.
- The **sun/moon** button remains available to switch the settings panel between light and dark themes.
- When the main header scrolls out of view, only the **tab bar** stays at the top. It returns to its normal position when scrolling back up.

### Elite licence section

- Removed the repeated blue **ALTGRAPH ELITE** heading.
- The licence status stays visible. When unlocked, licence entry starts collapsed and collapses after successful activation; tap the status line to open it again.
- When locked, the licence entry starts expanded. Licence validation and existing Elite feature restrictions remain in place.

## 9. Testing and remaining checks

- Builds and focused regression tests were run during development, including fitting, colour boundaries, sensor handling, road prediction and marker tests. The latest build also passed its targeted regression test.
- Recent settings-panel changes, collapsed 2D headings, pinned tabs in dark and light themes, and reopening the unlocked licence section were checked on the Android emulator.
- Emulator checks do not replace testing on the **Karoo 3**. In particular, check the header and pinned tabs on the device, WAHOO colours in different light, live sensor values, and route-free prediction and markers during real rides.
- Road-end warnings and predicted junction choices are advisory and depend on available map data. Do not rely on them as a substitute for the road ahead.

## 10. Approximate development sequence

1. Created a separate test app from AltGraph v3.0.44.
2. Added and refined manual and automatic 3D vertical fitting.
3. Added the WAHOO-inspired colour scheme and gradient-header colours.
4. Added optional faster turn detection and possible junction/road-end markers.
5. Added Karoo header metrics and heart-rate zone colouring.
6. Reorganised all settings tabs, added gradient-label rounding and corrected the 2D collapsed-heading layout.
7. Refined the app header, pinned the tab bar while scrolling, and compacted the Elite licence section.

This sequence is a summary of the **final result**, not a list of every intermediate experiment or temporary preview.
