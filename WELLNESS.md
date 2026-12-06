# Recommendations in Statistics

Statistics opens a dedicated recommendations screen. It has a dated seven-day view,
four small coverage indicators, native Vitality, at most three suggestions, and
daily tools. Tapping a suggestion reveals measured days alongside the personal
reference and a link to the original metric. The information button opens short
method notes. Advice is local and deterministic; no network or language model is
used to interpret personal readings.

## Data and scope

Only completed days, bounded by the selected Statistics date, enter recommendations.
Ordinary days and each trip are separate cohorts. Active travel selects its cohort
automatically; historical trip dates also resolve to their own journey. There is
no manual ordinary/trip switch. References use the 30 days
before the observation week, excluding every trip; trip references also precede
the trip's first day. Current samples never enter their own baseline. At least
four measured current days and seven reference days are required per metric.

* Steps require 12 observed hours spanning at least 14 hours; days with over 30%
  recorded non-wear are excluded. Reference weekdays match when at least three
  examples exist. Missing days never become zero.
* Sleep requires bounded, coherent night duration; all sleep episodes contribute
  to daily duration. Bedtime uses the main sleep, minutes since noon, circular
  differences, consecutive dates, and a single time zone.
* Night pulse uses nonconflicting valid samples from the main sleep and excludes
  awake stages. At least 12 samples in eight distinct half-hour bins are needed.
* Stress uses valid, nonconflicting 09:00–21:00 readings, at least 12 readings in
  four two-hour bins. Each bin gets equal weight. Vendor stress estimates are
  not interpreted as a diagnosis or direct measurement of emotion.

Suggestions need changes repeated on at least three days and a majority of
observed days. Sensitivity thresholds (sleep 30 minutes, movement 20%, pulse
max(5 bpm, 2.5 × scaled MAD), stress max(10 points, 2.5 × scaled MAD)) are product
rules, not clinical thresholds. High night pulse combined with shorter sleep or
greater activity becomes one suggestion; redundant sleep advice is suppressed.
Steady habits can be highlighted, without claiming that the user is healthy.
There are no recommendations from SpO₂ or the percentage of a sleep phase.

## Vitality and daily tools

Vitality is read from XiaomiDailySummarySample: vitalityCurrent is the device's
seven-day rolling score; light/moderate/high increases are native daily gains.
Absent values remain absent, including an incomplete three-part gain. The
adapter cache includes all four fields so a new sync updates the presentation.
We do not sum overlapping rolling scores, estimate proprietary points from HR,
or substitute a WHO-derived score. The device's rolling score includes travel;
its information sheet states this when the displayed week contains trip days.

Breathing is an optional five-minute practice, with five-second visual inhale
and exhale cues, pause/resume and restart. The timer uses elapsed real time;
animation speed does not change session duration. It gives no breath-hold or
forced-breath instructions. Closing the sheet ends the local session. Device
move/stress reminders use existing Gadgetbridge configuration keys, only when
exposed by the device; controls are disabled during transfer/offline. No new
background notification service or continuous raw HRV processing is implied.
Daily goals reuse the existing editor and device synchronization.

## Sources

* [Xiaomi: native Vitality and its 100-point reference](https://www.mi.com/uk/support/faq/details/KA-231464/)
* [WHO: activity, gradual progression, replacing sedentary time](https://www.who.int/news-room/fact-sheets/detail/physical-activity)
* [CDC: consistent sleep and wake times, relaxing bedtime habits](https://www.cdc.gov/sleep/about/index.html)
* [NHS: gentle breathing, without forcing, for at least five minutes](https://www.nhs.uk/mental-health/self-help/guides-tools-and-activities/breathing-exercises-for-stress/)
* [AHA: pulse influences and when to discuss changes with a professional](https://www.heart.org/en/health-topics/high-blood-pressure/the-facts-about-high-blood-pressure/all-about-heart-rate-pulse)

Synthetic examples exist only in the build-gated demo source, never in the real
device database or ordinary production mode.

## Manual verification

Checked on the connected 720×1600 phone using the build-gated demo source:
History entry, light/dark palettes, expanding/collapsing advice, source navigation
to the correct metric/week, separated trip observations with paired pulse/activity
charts, a historical period with no records, breathing start/pause/close, goals
opening, and the move-reminder toggle (restored after the check). The inspected
app log contained no runtime exceptions. Automated tests were not run, as requested.

Live Vitality sync and firmware reminder delivery still need a paired physical
bracelet; the phone check exercises their UI using mock data.
