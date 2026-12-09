# Docs

- `samatha_score_methodology.md` - technical reference for the v0.91 pipeline: signal intake and loss detection, stream checks, features, calibration and adaptation, quality gate, classifier, smoothing and lag, audio (noise and soundscape), Practice scene input and tower physics, recording, and how a sit waits for a dropped headset link. Names the source file for each part.
- `samatha_theravada_context.md` - practical Theravada framing, terminology caveats, and source links.

Keeping the help true: when a setting or a rule changes, search Learn (`learn_*` in `strings.xml`) and the Practice Guide (`guide_*`, `practice_guide_*`) for it, as well as these docs. `HelpTextTest` guards against claims the app has already outgrown, and against "session", filler and em dashes in anything a person reads. `ShortLinesTest` holds status and helper lines to one line of 45 characters with no closing full stop, and `MetricGlossaryTest` keeps one metric order and the "Rises with" clauses lower case.

Historical note:

- `v0.3` and earlier docs described the retired RAI/Samatha-score pipeline.
- `v0.4` introduced the frontal-state classifier.
- `v0.5` added the dashboard-first UI, shared-source model, and optional artefact capture.
- `v0.6` keeps the classifier, moves dashboard source selection into the Session card, adds pannable paused plots, removes crackle overlay, and expands the Game tab into four scene-specific neurofeedback experiences.
- `v0.7` hardens Sky Tower with composite convex stones, a custom contained stack simulator, spring-style wobble, frictional grip, faster fall timing, and refreshed release-facing docs.
- `v0.80` removes the Game tab, all four scenes, the Godot runtime and the physics engine; fixes the early-calibration-skip baseline, Bluetooth threading and disconnect handling; and remembers the last selected headset. The game reference images and the v0.6–v0.72 LLM context packs were removed (they remain in git history).

- `v0.81` keeps sessions alive with the screen off; detects lost samples and wrong sample rates; separates eyes-open and eyes-closed baselines with slow adaptation; rescales Meditation Proxy (geometric mean); moves to 5-second windows, contiguous bands and auto 50/60 Hz mains handling; saves all settings; adds audio focus, connection messages, a theme setting, session sharing, developer options for debug replay, an app icon and the MIT license; and splits the UI and ViewModel into smaller files.

- `v0.82` adds the Practice tab (kasina flame that catches from an ember, a watercolour fern crozier that unrolls during calibration and keeps unfurling from a still centre with spring physics, stone tower on dyn4j with realistic physics), a single soundscape feedback sound (noise bed with waves or wind, drops, drone) with a live preview in Settings, eyes open/closed switching during a session (by hand or automatically), a blink task and chimes in the artefact capture, and raises minSdk to 33.

- `v0.90` makes drift two-step: a Drift term is split by the alpha centroid into Mind Wandering and Sinking, with OFF_OBJECT (shown as "Drifting") when the direction is unclear; every window is scored against the eyes-state baseline with sign-aware formulas; a drowsy eyes-open baseline is called out after calibration; and the Practice scenes are reworked for legibility at seconds scale — the fern's muted zone with colour fixed in place and flowers in one heart ring (the return's gold marked in the same frame as its light), a rounded sinking halo from all four edges, a flicker-proof folded headset card, floating practice controls, the tower floor above them, and fresh screenshots.

- `v0.91` sets Atkinson Hyperlegible as the default readable font (a System choice in Settings), adds the Appearance panel, a Feedback threshold slider (0–80%, never silences small readings), removes the Response setting (the soundscape always eases over 3 s) and near-square corners with no tab indicator, evens the rhythm across tabs with sticky sub-navigation, closes the measured contrast gaps (opaque Start, 3:1 control borders, theme-aware signal dot), honours the system's remove-animations, marks every title a heading for screen readers, cleans the copy of gamified wording, and renames Learn's first page to Foundations.

Toolchain note (2026-11): this project targets AGP 9.5.1 (built-in Kotlin) + Gradle 9.9.1 + Kotlin 2.4.21 + Compose Compiler Gradle plugin; versions live in `gradle/libs.versions.toml`.
