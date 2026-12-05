# History, training and band screens

These screens share the home screen's upright Manrope display weights, semantic metric colors, rounded surfaces and floating navigation. All graphs and summaries use recorded data; there are no generated measurements or health scores.

## History

- Five visible metric groups: movement, sleep, pulse, stress and oxygen. Movement's title opens steps, calories and standing time; the same additional metrics are reachable from its facts.
- Day, seven-day and 30-day views use a common compact date picker. The arrow buttons shift by the selected period, and future dates are disabled.
- The hero readout follows a tapped or horizontally scrubbed sample. Vertical drags remain available for page scrolling. A selected date in a multi-day view can be opened from the chart's header without scrolling below the floating navigation.
- Cumulative metrics show totals; sleep and physiological metrics show averages across recorded days. Coverage is visible. A measured zero has a filled mark; missing data has an empty mark.
- Daily charts use real timestamps and the recorded day's timezone, including 23/25-hour days. Pulse lines stop at gaps over ten minutes. Oxygen stays a discrete series. Weekly and monthly lines never bridge missing dates.
- Current incomplete cumulative days are not compared against complete historical totals. Period comparisons require complete coverage of both finished windows. The previous window is fetched only when comparison is appropriate.
- Personal ranges and robust trends appear inline with a shaded reference band and daily observations. The selected day is excluded from reference calculations. Only finished selected days are compared with full-day references. A tap opens the existing 7/14/30/90-day detail with weekday/weekend medians. Trend wording requires at least ten completed observations over at least fourteen calendar days and a meaningful metric-specific change.
- Sleep timing uses recorded primary nights on a shared local-clock axis, with typical bedtime/wake time and a weekday/weekend wake shift when both groups contain at least three nights. Day view shows seven nights; month view shows the latest fourteen rows while typical times use the full selected period. This is descriptive history; sleep planning remains removed.
- Resting pulse uses the bracelet's explicit resting value. Night pulse uses the recorded sleep window, excludes awake stages when available and requires at least three readings. Neither is replaced by the daytime mean.
- A compact hourly coverage strip distinguishes measured hours, elapsed hours without measurements and future hours. It uses actual 23/24/25-hour dates; it never labels missing samples as inactivity.
- “Что повторяется” loads up to ninety finished days on demand. Existing association calculations run off the UI thread, retain their sample-size, stability and multiple-comparison gates and display at most three supported relationships with actual paired points. Clock-time and subjective-energy relationships are not enabled. Missing observations are never filled with zero; statements describe associations rather than causes.

## Training

- Seven-day and 30-day summaries show recorded duration, sessions, distance and calories. Unknown distance and calories remain unknown; partial totals are identified.
- The day strip filters the journal without changing its period. Workouts are deduplicated by start, end and sport and grouped by their actual start date.
- A workout opened from a long-range view is stored independently of the current seven-day source state, so older sessions can still open and survive activity recreation.
- Workout details load their own pulse context, including the minute after the end when available. Pulse zones retain the existing user-defined thresholds and analytics. No default physiological thresholds are invented.
- Recovery is independent of zone setup: a real reading in the final fifteen seconds is paired with a real reading 45–75 seconds after the finish. The view shows both samples and their difference, with no interpolation or health grading. Missing samples remain unknown; an entirely missing pair is one compact note. Recovery is not repeated inside zone details.
- Mixed-sport periods show a duration-weighted color ribbon and labelled sport durations. Single-sport periods do not add a redundant distribution card.

## Home metric details

- Home loads today plus fourteen previous days without moving its date. Its factual brief and metric sheets share that context.
- Sleep compares recorded duration with preceding nights. Step pace compares fully observed hourly prefixes at the same local-clock cutoff, including recorded zeroes and rejecting missing hours. Today's partial calorie and standing totals are not compared with historical full-day totals.
- Pulse and stress compare a recent hour's typical reading with the same local-clock window in at least five previous days. Each window needs at least three clean samples spanning twenty minutes. Oxygen compares the last spot reading with matched historical windows. Above/below wording requires both leaving the personal reference band and a meaningful difference; no clinical interpretation is inferred.
- The new comparison card sits inside existing metric sheets, followed by contextual night/resting pulse or a sleep timing view where relevant. It uses short observations and a reference ribbon. Home's day rhythm remains one noninteractive line with its legend.

## Band

- The hero displays actual connection state and battery availability, alongside a native shaded band illustration. Demo mode is explicit here; an unknown charge is never replaced with an estimate.
- One primary action follows connection state: pair, connect or update. Sync/connect states disable duplicate actions and show progress.
- Monitoring switches preserve their original repository settings and are disabled offline or during transfer. Finding the band, notification access and re-pairing remain available in their appropriate states.
- Development samples are behind `BuildConfig.DAYTESS_DEMO`, defaulting to false. Enable explicitly with `:app:assembleOpenbandDebug -PdaytessDemo=true`; release and other non-debug build types always keep it disabled. Both recorded-history and bracelet-state fallbacks use the flag, and only when no real Mi Band 10 is paired. No demo labels or developer explanations are shown in the product UI. Sample changes use a separate `daytess_demo_band` store and never enter real device preferences or trigger hardware/system-notification actions.
- The Compose alarm editor supports time, seven independent repeat days, smart wakeup when supported, enable/disable and deletion. It respects the advertised slot count. Real changes preserve untouched alarm fields and other slots, migrate legacy stored alarms as the existing alarm screen does, persist locally and send the full alarm list. A saved message describes sending rather than confirmed device acknowledgement.
- The compact editor uses two snapping time wheels with accessible increment/decrement actions. It opens without the keyboard, scales row height for larger fonts, keeps weekday selection and smart wakeup together, and places save/delete on one action row. Settings previews use collapsible category cards and styled value rows, including brightness and schedule controls.
- Bracelet toggles are custom softly shaded tracks with animated pearl thumbs, not Material switches. Alarm lists have a bounded 232dp scrolling area; their header and add action remain outside the list. The hero uses a small portrait, battery/status, update time and icon actions for sync/find.
- Watchface and app cards expose installed-item management and file import separately. Real devices open the existing AppManager on its requested tab; selection, activation, removal and app controls remain handled by the integration. Document selection uses the same InstallLauncher compatibility routing and reviewed install screens as Gadgetbridge. A pending import is bound to the originally selected device address and survives activity recreation; connection/busy state is rechecked after picking a file. No upload starts automatically.
- Development libraries keep sample selections and imported filenames only in the isolated development store; they never call the hardware installer. Actual package transfer requires a real connected device and a compatible file. Hardware transfer was not exercised without a real device/package supplied for that purpose.
- Display/gestures, quiet mode, health and notifications have direct entries. Real devices use the integration's existing capability-aware configuration screens; full device settings and advanced alarm options remain accessible. Demo entries instead open local interactive previews, including brightness, screen behavior, editable quiet-mode times, notification switches, measurement cadence, wrist and units. Demo previews are examples, not claims that every hardware model supports every option.

## Navigation and verification

Secondary close, cancel, back and delete actions use consistent compact icon controls with explicit accessibility descriptions. Sheet titles have a close icon; duplicate footer cancellation is removed where it has the same effect. Workout back navigation shares the title row. Primary save/confirm actions keep their text labels. Calendar and pairing dismissal follow the same icon treatment.

The floating navbar surface has 90% opacity and a subdued border; icon and active-indicator contrast stay independent of the translucent background.

Each tab preserves its scroll and local selection when returning via the navbar. History and Training keep independent date cursors; Home always returns to today, including after viewing a past date elsewhere. Opening a metric explicitly from the home screen starts its history at the chart and requested date. The navbar remains a transparent overlay outside its own capsule; final content can scroll clear of the buttons.

A bounded UI-lifetime cache retains completed date windows by device source, transfer timestamp, end date and period. This prevents a temporary short dataset from clamping a restored scroll position when returning from workout details. New transfer timestamps invalidate the corresponding lookup keys.

Visual review on the connected phone covered the history day/week/30-day layouts, selecting a day, sleep presentation, the training journal and a workout outside the current week, return navigation, and the unpaired/demo band view. The journal was restored at the same selected date and scroll position after closing that older workout.

## Chart presentation

Shared drawing primitives in `ChartStyle.kt` provide softly shaded capsule bars, monotone cubic curves, continuous area washes, selection guides, pearl markers and value callouts. Cubic control points are constrained to each measured pair's bounds so the presentation does not overshoot recorded extrema. Disconnected sample groups remain separate; oxygen measurements remain discrete dots. Selection resolves to original observations, never to an interpolated value.

History uses a quiet solid grid, a distinct dashed goal reference and a high-contrast date/time pill for selection. Day labels are touch targets too. Entrance animation yields immediately to interaction; horizontal scrubbing does not consume vertical page scrolling. Axis space adapts to text height. The same bar and line treatments extend to home previews, weekly sheets, training and personal-range plots.

Automated tests are deferred at the user's request. Existing navigation test expectations were updated only for the intentional selection and label changes.
