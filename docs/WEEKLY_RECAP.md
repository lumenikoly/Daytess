# Weekly recap

Statistics permanently offers Recommendations and Weekly recap. A Home banner
appears only on Monday, from local 00:00 until Tuesday 00:00. It links to the
completed Monday–Sunday week that ended yesterday. There is no Sunday preview.
The foreground scene clock updates at minute boundaries and on resume, so the
banner follows local date/time changes without a background job or notification.

The recap always ends on a past Sunday. Previous/next arrows can browse completed
weeks; the latest available Sunday is the upper bound. Dates use calendar days
in the device's current zone, rather than a fixed 168-hour offset. The overlay
loads its own seven-day seed and longer reference context, preserving the date
and scroll position of the originating page.

The first section presents total steps, daily bars against the previous calendar
week, distance, mean daily sleep, workout count/duration and days reaching the
current step goal. Further down are the most active day and up to two existing
wellness suggestions, aligned exactly to the recap's Monday–Sunday interval.
Brief encouragement depends on measured change, prioritizing shorter sleep over
praise for meeting a movement goal. No invented health score is used.

Missing data is never zero. Available step counters and distances contribute to
totals even after partial wear; comparisons reuse the full-day coverage/non-wear gate.
sleep includes valid main sleep and naps; duplicate/cross-midnight workout rows
are counted once on their local start date. A weekly delta is shown only when
that metric has all seven matched days in both weeks. Sleep compares means,
other quantities compare totals; a zero previous total never produces infinity.
Available-day totals remain visible with coverage when a comparison is unavailable.

Travel cohorts are automatic across Statistics, recommendations and training.
Active trip data is selected when the viewed date belongs to the active journey;
historical trip dates resolve by their annotations. On finishing, today's
recommendations return to the ordinary cohort. Recaps select an active trip if it
intersects their week; ordinary recaps exclude all trip days and show a small
scope label when relevant. Trips never enter the ordinary recommendation baseline.

Automated tests remain disabled at the user's request; validation uses a debug
build and manual checks on the connected phone. The demo feature flag is unchanged.

Manual device checks covered the renamed Statistics header (including historical
dates), both themes, the compact first-page summary, previous/next weeks, a week
without records, source navigation to the matching sleep week, and automatic
recommendation scoping after activating the mock trip. Travel preferences were
backed up and restored byte for byte; the original theme was restored. The Monday
condition was reviewed without changing the phone's clock.
