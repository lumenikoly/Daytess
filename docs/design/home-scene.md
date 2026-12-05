# Home scene

The home screen uses a transparent clay landscape rather than a metric illustration or a health score. The walking path is a visual setting. Its shape does not encode medical information.

## Asset

`band-ui/src/main/res/drawable-nodpi/daytess_landscape_soft.png`

1536 × 1024 RGBA, generated with the built-in image_gen tool on 2026-12-04. The alpha channel is preserved. The application composites the foreground over a native sky and changes its lighting without additional images or a network request.

Final generation prompt:

> Use case: stylized-concept. Asset type: production foreground illustration for a premium soft wellness Android app, a wide landscape 3D clay illustration cutout with REAL transparent background. Primary request: a serene tiny rolling landscape with a gentle winding walking path as a visual metaphor for a person's day. Scene: one cohesive organic terrain, three softly overlapping rounded hills, low warm cream foreground, desaturated sage and lilac hills behind, a smooth blush ribbon footpath winding from the bottom center toward the distant right hill, two tiny rounded sculptural trees at different distances (one sage, one muted lavender) as part of the landscape. Style: art-directed minimal high-end 3D clay render, sophisticated tactile matte porcelain/silicone, very smooth organic forms, broad diffuse lighting, subtle ambient occlusion, delicate pearly highlights, almost no texture. Composition: panoramic, approximately 3:2 canvas; landscape fills the lower 65 percent, clean upper area is transparent, camera near horizon slightly elevated, everything centered with breathing room at the sides. The bottom terrain fades softly into true transparency with feathered atmospheric edges, no hard rectangular crop, no pedestal, no floating circular island. Color palette pastel sage, dusty lavender, pale warm peach and ivory, harmonious and restrained, gently neutral lighting so the app can light it for dawn or evening. Constraints: foreground ONLY, absolutely no sky, no background color, no sun, no moon, no stars, no clouds, no people, no text, no icons, no symbols, no watermarks, no frame, no UI, no sharp mountains, no black outlines, no flat vector shapes, no cartoon face. Beautiful graceful coherent terrain geometry, luxurious and quiet, not plastic toy clipart.

## Behavior

- Lighting follows device local time: morning 06–10, day 11–16, evening 17–21, night 22–05. It updates on resume and once per minute while the screen is resumed.
- There are no manual lighting controls. Light follows local time automatically.
- Home always shows today's date and has no calendar or date-switching controls. Historical dates are available in History, which preserves its own selected date when returning from Home.
- Today's brief is part of the sky composition: an upright bold Manrope greeting and one short factual observation in a consistent body style. There is no separate small supporting note. Meaningful comparisons take precedence over a neutral sleep observation; when the history is insufficient, only the greeting is shown.
- The evening and night sky uses a deterministic native star field with small dots, soft halos and curved four-point stars. Contrast adapts to the app theme, and stars behind text are subdued. No stars are shown by day.
- Overlapping radial mist gradients and a broad vertical feather dissolve the landscape into the page background above the metric cards.
- Colors, sun position, stars and foreground tint transition together. Compose animations follow the system animation duration scale. There is no continuously running animation or background clock loop.
- Selecting a previous day from a home metric's weekly chart opens that date in History. It never replaces today's home records. The current date updates on resume and across midnight.

## Brief

`HomeBrief.kt` selects one factual observation, computed locally from recorded values. No generative model is called at runtime. Completed step goals are already visible in the steps card and do not produce a celebratory slogan in the greeting.

- Personal references use the preceding 14 days, require at least five recorded days and exclude the selected date and future records.
- Sleep duration is compared with the personal median; ±40 minutes selects the longer/shorter wording.
- Today's step pace is compared only with fully recorded hourly prefixes using the existing activity analytics. A partial day is not compared with historical full-day totals.
- Pulse comparisons use recorded resting pulse only, never raw daytime pulse as a substitute.
- Stress comparisons require at least ten valid, non-conflicting samples per day and sufficient personal history.
- Missing observations are never replaced with an inferred health score. The brief opens the metric that supports its first observation.

Automated tests were intentionally not run at the user's request.

## Day rhythm

- “Ритм дня” is one compact, noninteractive color ribbon with a time axis and a wrapping legend for sleep, movement and workouts. There is no hour selector, detail sheet, duplicated metric readout or movement button.
- Movement denotes hours containing positive step records, not continuous walking or its duration. Timed sleep and workout records take precedence over hourly movement. Recorded awake intervals leave gaps in sleep. Unclassified time is neutral and is never labelled rest.
- The current-time marker bounds today's records; future time remains a subdued empty track. Positions use actual elapsed time in the record's timezone, including daylight-saving changes.
- Sleep and step metrics retain their own home cards; recorded workouts remain available under Training.

## Display typeface

Display headings use upright 600/700 weights of the existing bundled Manrope variable font. The home greeting uses 700 at 36sp, paired with a single 18sp observation. Other screen headings use 600. Italic display styling is no longer used.
