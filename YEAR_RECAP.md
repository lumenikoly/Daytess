# New Year stories

Home offers the previous calendar year's review only January 1–5 inclusive in
the phone's local zone. There is no December preview in the ordinary app. The
foreground clock updates the boundary on resume and minute ticks. An already
opened review remains readable after January 5.

The review is a horizontal set of festive postcards, with manual navigation,
finite entrances, gentle snow and an original frosted-glass winter illustration.
Pages adapt to the available data: cover, movement, records/streak, monthly
rhythm, sleep, training, journeys, and a final summary poster. Missing categories
do not become invented achievements. All cards, including the final poster, use the same 9:16 size
and can be saved or shared without choosing a format.

## Facts and performance

History loads in seven-day portions (53 for a calendar year). Each raw portion
becomes compact YearDay facts immediately; a year's minute-level samples are
never accumulated. A two-review UI cache is invalidated by source, sync,
step threshold and journey metadata. Loading and failures are separate from
an empty year; a failed batch never silently becomes a complete review.

Dates are deduplicated and bounded to January 1–December 31, including leap day.
No missing values are replaced with zero or extrapolated to a whole year.
The artwork omits technical coverage counters. Annual totals include
ordinary days and travel, without changing ordinary recommendation baselines.
Streaks require consecutive dates at/above the explicitly displayed current
step threshold and break on gaps. The most active month uses mean recorded
daily steps with at least 14 observed days; the sleep month uses the same
minimum for valid sleep. Sleep includes naps. Workouts are deduplicated and
assigned by local start date. Sport ranking is by recorded duration.
Marathon equivalence is only a distance comparison (42.195 km), not claimed races.

## Export

A graphics layer records vector text and drawing at 1080×1920 for every card. The phone draws a scaled preview of that layer;
export excludes app controls, system bars and the rounded preview frame.
Buttons wait for the page entrance to finish and paging is frozen while
capturing. PNG preserves text quality and the illustration's alpha composition.

Android 10+ saves through MediaStore into Pictures/Daytess, using IS_PENDING
and deleting an incomplete item on failure. Older Android uses CreateDocument.
Sharing opens the Android chooser with a read-only FileProvider URI in the
existing cache/images path. Nothing is posted or sent automatically. No new
broad storage permission is required.

Official implementation references: [Compose capture](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers),
[GraphicsLayer](https://developer.android.com/reference/kotlin/androidx/compose/ui/graphics/layer/GraphicsLayer),
[MediaStore](https://developer.android.com/training/data-storage/shared/media).

## Developer preview

Only DEBUG + DAYTESS_DEMO, with no selected physical band, accepts:

```powershell
adb -s 192.168.1.120:44761 shell am start -S -f 0x10008000 -n app.openband.android/app.openband.android.OpenBandActivity --ei daytess_year_preview 2025
```

This makes the Home card inspectable outside January for the synthetic source.
A normal launch without the extra restores the real date rule. No phone clock
change is needed. Demo history covers two previous calendar years, with seasonal
variation and a few genuine fixture gaps; the most recent 96-day fixture behavior
is preserved. Example archival journeys exist only in the annual synthetic view,
without writing travel preferences or a physical device's database.

## Illustration

Generated with the built-in image_gen tool via the imagegen skill, with true alpha.
Project asset: `band-ui/src/main/res/drawable-nodpi/year_winter_globe.png`.
The original generated image was copied into the project and left intact.

Exact generation prompt:

> Create one premium 3D illustration asset for Daytess, a sophisticated wellness app with a soft gradient design language. Portrait composition, isolated on TRUE transparent background. A beautiful large translucent frosted lavender glass Christmas bauble / snow globe, with a small champagne-gold hanging loop and a softly draped pale lavender satin ribbon. Inside the bauble: a tiny snowy landscape of smooth sculptural mint-green and icy blue hills, a winding elegant gold walking trail, two minimal rounded evergreen trees, a tiny warm peach sun. A few tasteful pearl-white snow particles and small gold four-point stars float around it; all particles close to the central composition. The object looks expensive: matte ceramic + frosted glass, rich soft ambient occlusion, delicate refraction, subsurface scattering, large diffuse studio lighting, restrained highlights, subtle depth, beautifully rounded volumes. Calm optimistic New Year feeling, cozy yet contemporary, immaculate art direction, not childish, not cartoon clipart. Lavender, icy powder blue, sage/mint, warm pearl, pale champagne gold. Object occupies the center 80% of the canvas, balanced tall silhouette, no large shadows outside the subject, no background plane, no pedestal, NO typography, NO letters, NO numbers, NO logos, NO UI elements. Transparent alpha background, high resolution. Intended as a hero illustration floating against the app's pale winter gradient.

Automated tests are not run at the user's request. Validation uses a debug build,
manual phone navigation and inspection of saved PNG files.

## Manual checks

Checked all eight populated pages on the connected 720×1600 / Android 13 phone,
including light/dark chrome, the Home card in explicit developer preview, an
ordinary December launch without the card, and an empty historical year with
only two pages and no invented records/journeys. Saved PNGs were pulled back and
visually inspected: cover 1080×1920, summary poster 1080×1350, with crisp text,
complete data and no phone/app controls. Android ChooserActivity opened for
sharing; no recipient was selected and nothing was sent. Appearance preferences
are restored from an exact backup after the dark-theme check. The phone's clock
and real travel records are untouched.

## Refined story chrome

Save and Share are small toolbar icons; the explanation sheet, page-name/count
row and Next button are removed. Swiping and the top progress segments remain.
The card uses the released space, with 12dp side margins. The final poster has exactly the same dimensions and toolbar as other pages,
with no format picker or alternative compact layout.
Artwork uses neutral first-person framing (Мой год), no periods in headings,
no coverage footer, and understated fir sprigs, frosted baubles and snowflakes
on inner pages. Reporting still uses only observed values internally.

The refined version was checked on all eight pages, including swipe navigation,
toolbar export actions and gallery export. The final poster now uses the same
9:16 layout and export resolution as all preceding cards.
The share icon opens the Android chooser. Decorative snowflakes remain outside
the text margins. The updated debug APK was installed on the connected phone;
no automated tests were run.
