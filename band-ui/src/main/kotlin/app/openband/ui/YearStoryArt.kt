package app.openband.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.openband.analytics.*
import java.time.Month
import java.time.format.TextStyle
import kotlin.math.*

internal val YearInk = Color(0xFF293C4A)
internal val YearMuted = Color(0xFF667887)
internal val YearGold = Color(0xFFBA9560)
internal val YearMint = Color(0xFF7C9C80)
internal val YearLavender = Color(0xFF9684BA)
private fun yearSport(name: String) = if (name == "Тренировка") l(R.string.daytess_workout) else name
private fun yearWord(count: Long, one: String, few: String, many: String) = when {
    appLocale.language != "ru" -> if (count == 1L) one else many
    count % 100 in 11L..14L -> many
    count % 10 == 1L -> one
    count % 10 in 2L..4L -> few
    else -> many
}
internal enum class YearPage(private val labelRes: Int) { COVER(R.string.daytess_my_year), MOVEMENT(R.string.daytess_steps_0290), RECORDS(R.string.daytess_records), MONTHS(R.string.daytess_months), SLEEP(R.string.daytess_sleep), TRAINING(R.string.daytess_workouts), TRAVEL(R.string.daytess_trips_0740), POSTER(R.string.daytess_postcard);
    val label: String get() = l(labelRes)
}

internal fun yearPages(review: YearReview) = buildList {
    add(YearPage.COVER)
    if (review.steps != null) add(YearPage.MOVEMENT)
    if (review.bestDay != null) add(YearPage.RECORDS)
    if (review.months.count { it.averageSteps != null } >= 2 && (review.steps ?: 0) > 0) add(YearPage.MONTHS)
    if (review.sleep != null) add(YearPage.SLEEP)
    if (review.sessions.isNotEmpty()) add(YearPage.TRAINING)
    if (review.trips.isNotEmpty()) add(YearPage.TRAVEL)
    add(YearPage.POSTER)
}

@Composable
internal fun YearBanner(year: Int, modifier: Modifier = Modifier, open: () -> Unit) {
    Surface(onClick = open, modifier = modifier.fillMaxWidth(), shape = DaytessSpace.summary, color = Color.Transparent) {
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFFE1EAF1), Color(0xFFE8E1F2), Color(0xFFF4E8D6))))) {
            Image(painterResource(R.drawable.year_winter_globe), null, Modifier.align(Alignment.CenterEnd).offset(x = 12.dp).size(124.dp), contentScale = ContentScale.Fit)
            Column(Modifier.padding(20.dp).fillMaxWidth(.7f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(l(R.string.daytess_happy_new_year), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp), color = YearMuted)
                Text(l(R.string.daytess_my_1, year), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = dayGreetingFont, fontWeight = FontWeight.Bold), color = YearInk)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(l(R.string.daytess_a_look_back_at_the_year), style = MaterialTheme.typography.bodySmall, color = YearInk)
                    Icon(painterResource(R.drawable.band_arrow_forward), null, Modifier.size(14.dp), tint = YearInk)
                }
            }
        }
    }
}

@Composable
internal fun YearStoryCanvas(review: YearReview, page: YearPage, globe: Painter, reveal: Float, snow: Float) {
    val palette = when (page) {
        YearPage.SLEEP -> listOf(Color(0xFFD8E1F2), Color(0xFFE9E2F4), Color(0xFFF6F0E8))
        YearPage.MOVEMENT, YearPage.RECORDS -> listOf(Color(0xFFE0EBDD), Color(0xFFF3F0DE), Color(0xFFE9E1F0))
        YearPage.TRAVEL -> listOf(Color(0xFFDAE8F0), Color(0xFFE1E9DD), Color(0xFFF7E9DA))
        else -> listOf(Color(0xFFE4EAF4), Color(0xFFEEE5F1), Color(0xFFF7EFDF))
    }
    CompositionLocalProvider(LocalContentColor provides YearInk) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(palette))) {
            WinterAtmosphere(snow, page.ordinal)
            when (page) {
                YearPage.COVER -> YearCover(review, globe, reveal)
                YearPage.MOVEMENT -> YearMovement(review, reveal)
                YearPage.RECORDS -> YearRecords(review, reveal)
                YearPage.MONTHS -> YearMonths(review, reveal)
                YearPage.SLEEP -> YearSleep(review, reveal)
                YearPage.TRAINING -> YearTraining(review, reveal)
                YearPage.TRAVEL -> YearTravel(review, reveal)
                YearPage.POSTER -> YearPoster(review, globe)
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 17.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("DAYTESS / ${review.year}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 1.5.sp), color = YearMuted)
            }
        }
    }
}

@Composable
private fun WinterAtmosphere(progress: Float, seed: Int) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .8f), Color.Transparent), Offset(w * .85f, h * .12f), w * .8f), w * .8f, Offset(w * .85f, h * .12f))
        val lower = Path().apply { moveTo(0f, h * .86f); cubicTo(w * .3f, h * .78f, w * .7f, h * .98f, w, h * .88f); lineTo(w, h); lineTo(0f, h); close() }
        drawPath(lower, Color.White.copy(alpha = .3f))
        repeat(30) { i ->
            val x = ((i * 73 + seed * 31 + 17) % 337) / 337f * w
            val y = (((i * 127 + seed * 47) % 997) / 997f + progress * (1 + i % 2)) % 1f * h
            drawCircle(Color.White.copy(alpha = .38f + (i % 3) * .15f), (if (i % 5 == 0) 2f else 1.1f).dp.toPx(), Offset(x, y))
        }
        listOf(Offset(w * .12f, h * .21f), Offset(w * .88f, h * .39f), Offset(w * .82f, h * .08f)).forEachIndexed { index, p ->
            yearStar(p, (if (index == 1) 7f else 4f).dp.toPx(), YearGold.copy(alpha = .6f))
        }
        if (seed != YearPage.COVER.ordinal) {
            // Fine evergreen branches frame the content, leaving the central reading area clear.
            yearSprig(Offset(w * .92f, -3.dp.toPx()), 55.dp.toPx(), .85f)
            withTransform({ rotate(60f, Offset(w * .97f, h * .98f)) }) {
                yearSprig(Offset(w * .97f, h * .98f), 48.dp.toPx(), .6f)
            }
            val sway = sin(progress * PI * 4).toFloat() * 1.5.dp.toPx()
            yearBauble(Offset(w * .955f + sway, h * .235f), 9.dp.toPx(), YearLavender)
            yearBauble(Offset(w * .985f - sway, h * .315f), 12.dp.toPx(), YearMint)
            listOf(Offset(w * .025f, h * .66f), Offset(w * .975f, h * .73f)).forEach {
                yearSnowflake(it, 5.dp.toPx())
            }
        }
    }
}

private fun DrawScope.yearSprig(start: Offset, length: Float, opacity: Float) {
    val tip = start + Offset(-length, length * .35f)
    drawLine(YearGold.copy(alpha = opacity * .45f), start, tip, 1.dp.toPx(), StrokeCap.Round)
    repeat(10) { index ->
        val t = (index + 1) / 11f
        val root = lerp(start, tip, t)
        val needle = length * (.2f - .11f * t)
        val color = lerp(YearMint, Color.White, if (index % 2 == 0) .28f else .1f).copy(alpha = opacity)
        drawLine(color, root, root + Offset(-needle * .55f, -needle * .68f), 1.3.dp.toPx(), StrokeCap.Round)
        drawLine(color, root, root + Offset(needle * .05f, needle), 1.3.dp.toPx(), StrokeCap.Round)
    }
    yearStar(start + Offset(-length * .25f, length * .55f), 3.dp.toPx(), YearGold.copy(alpha = opacity))
}

private fun DrawScope.yearBauble(center: Offset, radius: Float, tint: Color) {
    drawLine(YearGold.copy(alpha = .35f), Offset(center.x, center.y - radius * 4.5f),
        center - Offset(0f, radius), .7.dp.toPx())
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .9f), lerp(tint, Color.White, .5f), tint.copy(alpha = .55f)),
        center - Offset(radius * .35f, radius * .4f), radius * 1.8f), radius, center)
    drawCircle(Color.White.copy(alpha = .65f), radius, center, style = Stroke(.6.dp.toPx()))
    drawRoundRect(YearGold.copy(alpha = .7f), center - Offset(radius * .28f, radius * 1.18f),
        Size(radius * .56f, radius * .25f), CornerRadius(1.dp.toPx()))
    drawArc(Color.White.copy(alpha = .8f), 210f, 65f, false, center - Offset(radius * .66f, radius * .66f),
        Size(radius * 1.32f, radius * 1.32f), style = Stroke(1.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.yearSnowflake(center: Offset, radius: Float) {
    repeat(3) { index ->
        val angle = PI / 3 * index
        val arm = Offset(cos(angle).toFloat() * radius, sin(angle).toFloat() * radius)
        drawLine(Color.White.copy(alpha = .9f), center - arm, center + arm, 1.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.yearStar(center: Offset, radius: Float, color: Color) {
    val star = Path()
    repeat(8) { i ->
        val angle = (i * PI / 4 - PI / 2)
        val r = if (i % 2 == 0) radius else radius * .22f
        val x = center.x + cos(angle).toFloat() * r; val y = center.y + sin(angle).toFloat() * r
        if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
    }
    star.close(); drawPath(star, color)
}

@Composable
private fun YearHeading(eyebrow: String, title: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text(eyebrow.uppercase(appLocale), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp), color = YearMuted)
        Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontFamily = dayGreetingFont,
            fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.3).sp), color = YearInk)
    }
}

@Composable
private fun YearNumber(value: String, modifier: Modifier = Modifier, size: Int = 48) {
    Text(value, modifier, style = MaterialTheme.typography.displayMedium.copy(fontFamily = dayGreetingFont, fontSize = size.sp,
        lineHeight = (size + 5).sp, letterSpacing = (-size / 24f).sp, fontWeight = FontWeight.Bold), color = YearInk)
}

@Composable
private fun YearCover(review: YearReview, globe: Painter, reveal: Float) {
    Column(Modifier.fillMaxSize().padding(26.dp).padding(bottom = 22.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text(l(R.string.daytess_it_was), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 3.sp), color = YearMuted)
            YearNumber(review.year.toString(), size = 94)
        }
        Spacer(Modifier.weight(1f))
        Text(if (review.recordedDays > 0) l(R.string.daytess_a_year_nin_motion) else l(R.string.daytess_no_records_nfor_this_year_yet),
            style = MaterialTheme.typography.headlineLarge.copy(fontFamily = dayGreetingFont, fontWeight = FontWeight.Bold,
                fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-1).sp), color = YearInk)
        Text(if (review.recordedDays > 0) l(R.string.daytess_let_s_revisit_the_highlights) else l(R.string.daytess_no_records_for_1_yet, review.year),
            Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = YearMuted)
    }
    Image(globe, null, Modifier.fillMaxWidth().height(340.dp).padding(horizontal = 18.dp).offset(y = 135.dp)
        .graphicsLayer { scaleX = .88f + reveal * .12f; scaleY = scaleX; rotationZ = -5f * (1f - reveal); alpha = reveal }, contentScale = ContentScale.Fit)
}

@Composable
private fun YearMovement(review: YearReview, reveal: Float) {
    Column(Modifier.fillMaxSize().padding(26.dp).padding(bottom = 26.dp), verticalArrangement = Arrangement.SpaceBetween) {
        YearHeading(l(R.string.daytess_steps_and_distance), l(R.string.daytess_a_year_nof_movement))
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            YearNumber(review.steps?.let { number((it.toDouble() * reveal).roundToLong()) } ?: "—", size = 48)
            Text(l(R.string.daytess_steps_counted), style = MaterialTheme.typography.bodyMedium, color = YearMuted)
            Canvas(Modifier.fillMaxWidth().height(128.dp)) {
                val route = Path().apply { moveTo(-size.width * .1f, size.height * .8f); cubicTo(size.width * .3f, -size.height * .1f, size.width * .6f, size.height * 1.2f, size.width * 1.1f, size.height * .15f) }
                val path = PathMeasure().apply { setPath(route, false) }; val shown = Path(); path.getSegment(0f, path.length * reveal, shown)
                drawPath(shown, YearMint.copy(alpha = .2f), style = Stroke(30.dp.toPx(), cap = StrokeCap.Round))
                drawPath(shown, YearGold.copy(alpha = .85f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 7.dp.toPx()))))
                val end = path.getPosition(path.length * reveal)
                drawCircle(Color.White, 8.dp.toPx(), end); drawCircle(YearMint, 5.dp.toPx(), end)
            }
            YearNumber(review.km?.let { String.format(appLocale, "%,.0f", it) + l(R.string.daytess_km) } ?: "—", size = 38)
            review.km?.takeIf { it >= 42.195 }?.let {
                Text(l(R.string.daytess_in_marathons_1, String.format(appLocale, "%.1f", it / 42.195)),
                    style = MaterialTheme.typography.bodyMedium, color = YearMuted)
            }
        }
        YearPill(l(R.string.daytess_text_1_2_of_movement, review.movementDays ?: 0, yearWord((review.movementDays ?: 0).toLong(), l(R.string.daytess_day_0538), l(R.string.daytess_days_0539), l(R.string.daytess_days))), YearMint)
    }
}

@Composable
private fun YearRecords(review: YearReview, reveal: Float) {
    val peak = review.bestDay ?: return
    Column(Modifier.fillMaxSize().padding(26.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.SpaceBetween) {
        YearHeading(l(R.string.daytess_most_steps), l(R.string.daytess_this_year_s_nrecord))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(peak.date.format(dateText), style = MaterialTheme.typography.titleLarge.copy(fontSize = 25.sp), color = YearMint)
            YearNumber(number(((peak.steps ?: 0).toDouble() * reveal).roundToLong()), size = 62)
            Text(l(R.string.daytess_text_1_in_a_single_day, yearWord(peak.steps ?: 0, l(R.string.daytess_step), l(R.string.daytess_steps_0757), l(R.string.daytess_steps))), style = MaterialTheme.typography.bodyMedium, color = YearMuted)
        }
        review.streak?.let { streak ->
            Column(Modifier.clip(DaytessSpace.summary).background(Color.White.copy(alpha = .55f)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(l(R.string.daytess_longest_streak_0759), style = MaterialTheme.typography.labelMedium, color = YearMuted)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YearNumber(streak.days.toString(), size = 44)
                    Text(l(R.string.daytess_text_1_in_a_row, yearWord(streak.days.toLong(), l(R.string.daytess_day_0538), l(R.string.daytess_days_0539), l(R.string.daytess_days))), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium, color = YearInk)
                }
                Text(l(R.string.daytess_at_least_1_steps_a_day, number(review.threshold.toLong())), style = MaterialTheme.typography.bodySmall, color = YearMuted)
                Text("${streak.start.format(dateText)} — ${streak.end.format(dateText)}", style = MaterialTheme.typography.labelSmall, color = YearMuted)
            }
        }
    }
}

@Composable
private fun YearMonths(review: YearReview, reveal: Float) {
    Column(Modifier.fillMaxSize().padding(26.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.SpaceBetween) {
        YearHeading(l(R.string.daytess_activity_by_month), l(R.string.daytess_month_nby_month))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val maximum = review.months.maxOfOrNull { it.averageSteps ?: 0.0 }?.coerceAtLeast(1.0) ?: 1.0
            Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                val cell = size.width / 12
                review.months.forEachIndexed { index, month ->
                    val x = cell * index + cell * .15f
                    val value = month.averageSteps
                    if (value == null) drawCircle(YearMuted.copy(alpha = .3f), 1.5.dp.toPx(), Offset(x + cell * .3f, size.height - 2.dp.toPx()))
                    else {
                        val height = max(3.dp.toPx(), (value / maximum).toFloat() * (size.height - 18.dp.toPx()) * reveal)
                        val color = if (month.month == review.bestMonth?.month) YearMint else if (index % 2 == 0) YearLavender else Color(0xFF9AB9C7)
                        drawRoundRect(Brush.verticalGradient(listOf(color, color.copy(alpha = .4f))), Offset(x, size.height - height), Size(cell * .7f, height), CornerRadius(cell * .35f), alpha = if (month.days >= 14) 1f else .45f)
                        if (month.month == review.bestMonth?.month) yearStar(Offset(x + cell * .35f, size.height - height - 11.dp.toPx()), 5.dp.toPx(), YearGold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) { review.months.forEach { month ->
                Text(Month.of(month.month).getDisplayName(TextStyle.SHORT_STANDALONE, appLocale).trimEnd('.').take(3), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = YearMuted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            } }
            Text(l(R.string.daytess_daily_average), style = MaterialTheme.typography.bodySmall, color = YearMuted)
        }
        review.bestMonth?.let { best ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(l(R.string.daytess_most_movement_in), style = MaterialTheme.typography.bodyMedium, color = YearMuted)
                Text(Month.of(best.month).getDisplayName(TextStyle.FULL_STANDALONE, appLocale).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.headlineLarge.copy(fontFamily = dayGreetingFont, fontWeight = FontWeight.Bold), color = YearInk)
                Text(l(R.string.daytess_text_1_steps_a_day, number(best.averageSteps!!.roundToLong())), style = MaterialTheme.typography.bodySmall, color = YearMuted)
            }
        }
    }
}

@Composable
private fun YearSleep(review: YearReview, reveal: Float) {
    Column(Modifier.fillMaxSize().padding(26.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.SpaceBetween) {
        YearHeading(l(R.string.daytess_a_year_of_sleep), l(R.string.daytess_time_nfor_sleep))
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(190.dp)) {
                val r = size.width * .4f
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .65f), Color.Transparent)), r * 1.3f)
                val moon = Path().apply { addOval(Rect(center - Offset(r, r), Size(r * 2, r * 2))) }
                val cut = Path().apply { addOval(Rect(center + Offset(-r * .35f, -r * 1.15f), Size(r * 1.85f, r * 1.85f))) }
                drawPath(Path.combine(PathOperation.Difference, moon, cut), Brush.linearGradient(listOf(Color.White, Color(0xFFB4A3D1))))
                yearStar(center + Offset(r * .55f, r * .05f), 9.dp.toPx(), YearGold)
                yearStar(center + Offset(r * .85f, -r * .45f), 4.dp.toPx(), YearGold)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            YearNumber(review.sleep?.let { duration((it * reveal).roundToLong()) } ?: "—", size = 42)
            Text(l(R.string.daytess_average_sleep_per_day), style = MaterialTheme.typography.bodyMedium, color = YearMuted)
            Text(l(R.string.daytess_text_1_2_of_sleep_this_year, number(review.sleepHours ?: 0), yearWord(review.sleepHours ?: 0, l(R.string.daytess_hour), l(R.string.daytess_hours_0770), l(R.string.daytess_hours_0349))), style = MaterialTheme.typography.bodySmall, color = YearMuted)
        }
        review.sleepMonth?.let { best -> YearPill(l(R.string.daytess_more_time_for_sleep_in_1, Month.of(best.month).getDisplayName(TextStyle.FULL_STANDALONE, appLocale)), YearLavender) }
    }
}

@Composable
private fun YearTraining(review: YearReview, reveal: Float) {
    Column(Modifier.fillMaxSize().padding(26.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.SpaceBetween) {
        YearHeading(l(R.string.daytess_workouts), l(R.string.daytess_time_nfor_sport))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            YearNumber((review.sessions.size * reveal).roundToInt().toString(), size = 92)
            Text(l(R.string.daytess_text_1_this_year, yearWord(review.sessions.size.toLong(), l(R.string.daytess_workout_0774), l(R.string.daytess_workouts_0775), l(R.string.daytess_workouts_0776))), style = MaterialTheme.typography.bodyMedium, color = YearMuted)
            YearPill(trainingDuration(review.workoutSeconds), YearMint)
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(l(R.string.daytess_most_time_spent_on_1, yearSport(review.sports.firstOrNull()?.first.orEmpty())), style = MaterialTheme.typography.titleLarge, color = YearInk)
            review.sports.take(3).forEachIndexed { index, (sport, seconds) ->
                val fraction = seconds.toFloat() / review.workoutSeconds.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(yearSport(sport), style = MaterialTheme.typography.bodySmall, color = YearMuted)
                        Text(trainingDuration(seconds), style = MaterialTheme.typography.bodySmall, color = YearMuted)
                    }
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = .45f))) {
                        Box(Modifier.fillMaxWidth(fraction * reveal).fillMaxHeight().clip(CircleShape).background(if (index == 0) YearMint else YearLavender))
                    }
                }
            }
        }
    }
}

@Composable
private fun YearTravel(review: YearReview, reveal: Float) {
    Column(Modifier.fillMaxSize().padding(26.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.SpaceBetween) {
        YearHeading(l(R.string.daytess_trips_0740), l(R.string.daytess_where_the_nyear_took_you))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            YearNumber(review.trips.size.toString(), size = 82)
            Text(l(R.string.daytess_text_1_this_year, yearWord(review.trips.size.toLong(), l(R.string.daytess_trip_0780), l(R.string.daytess_trips_0781), l(R.string.daytess_trips_0782))), style = MaterialTheme.typography.bodyMedium, color = YearMuted)
            Canvas(Modifier.fillMaxWidth().height(100.dp)) {
                val route = Path().apply { moveTo(10.dp.toPx(), size.height * .7f); cubicTo(size.width * .3f, -size.height * .3f, size.width * .65f, size.height * 1.4f, size.width - 10.dp.toPx(), size.height * .25f) }
                val measure = PathMeasure().apply { setPath(route, false) }; val part = Path(); measure.getSegment(0f, measure.length * reveal, part)
                drawPath(part, YearGold, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 7.dp.toPx()))))
                listOf(.03f, .5f, .97f).forEach { fraction ->
                    val point = measure.getPosition(measure.length * fraction)
                    drawCircle(Color.White, 8.dp.toPx(), point); drawCircle(YearMint, 4.dp.toPx(), point)
                }
            }
            review.trips.take(3).forEach { trip ->
                Text(trip.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp), color = YearInk)
            }
        }
        review.tripSteps?.let { YearPill(l(R.string.daytess_text_1_2_travelling, number(it), yearWord(it, l(R.string.daytess_step), l(R.string.daytess_steps_0757), l(R.string.daytess_steps))), YearMint) }
    }
}

@Composable
private fun YearPoster(review: YearReview, globe: Painter) {
    Column(Modifier.fillMaxSize().padding(26.dp).padding(bottom = 22.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.fillMaxWidth().height(140.dp)) {
            Column {
                Text(l(R.string.daytess_my_year_in_motion), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp), color = YearMuted)
                YearNumber(review.year.toString(), size = 76)
            }
            Image(globe, null, Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-12).dp).size(160.dp), contentScale = ContentScale.Fit)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            YearNumber(review.steps?.let(::number) ?: "—", size = 48)
            Text(l(R.string.daytess_text_1_this_year, yearWord(review.steps ?: 0, l(R.string.daytess_step), l(R.string.daytess_steps_0757), l(R.string.daytess_steps))), style = MaterialTheme.typography.bodyMedium, color = YearMuted)
        }
        Column(verticalArrangement = Arrangement.spacedBy(26.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                YearFact(review.km?.let { String.format(appLocale, l(R.string.daytess_text_0f_km), it) } ?: "—", l(R.string.daytess_distance_0535), Modifier.weight(1f))
                YearFact(review.sleep?.let { duration(it.roundToLong()) } ?: "—", l(R.string.daytess_average_sleep), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                YearFact(review.movementDays?.toString() ?: "—", l(R.string.daytess_text_1_of_movement, yearWord((review.movementDays ?: 0).toLong(), l(R.string.daytess_day_0538), l(R.string.daytess_days_0539), l(R.string.daytess_days))), Modifier.weight(1f))
                YearFact(if (review.recordedDays > 0) review.sessions.size.toString() else "—", yearWord(review.sessions.size.toLong(), l(R.string.daytess_workout_0774), l(R.string.daytess_workouts_0775), l(R.string.daytess_workouts_0776)), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                val streakLabel = review.streak?.let { l(R.string.daytess_text_1_in_a_row_nat_least_2_steps, yearWord(it.days.toLong(), l(R.string.daytess_day_0538), l(R.string.daytess_days_0539), l(R.string.daytess_days)), number(review.threshold.toLong())) } ?: l(R.string.daytess_streak_of_at_least_1_steps, number(review.threshold.toLong()))
                YearFact(review.streak?.days?.toString() ?: "—", streakLabel, Modifier.weight(1f))
                if (review.trips.isNotEmpty()) YearFact(review.trips.size.toString(), yearWord(review.trips.size.toLong(), l(R.string.daytess_trip_0780), l(R.string.daytess_trips_0781), l(R.string.daytess_trips_0782)), Modifier.weight(1f))
                else YearFact(review.thresholdDays?.toString() ?: "—", l(R.string.daytess_text_1_with_at_least_2_steps, yearWord((review.thresholdDays ?: 0).toLong(), l(R.string.daytess_day_0538), l(R.string.daytess_days_0539), l(R.string.daytess_days)), number(review.threshold.toLong())), Modifier.weight(1f))
            }
        }
        Text(l(R.string.daytess_have_a_wonderful_new_year), style = MaterialTheme.typography.titleMedium, color = YearInk)
    }
}

@Composable
private fun YearFact(value: String, label: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, letterSpacing = (-.7).sp), color = YearInk)
        Text(label, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = YearMuted)
    }
}

@Composable
private fun YearPill(text: String, tint: Color) {
    Text(text, Modifier.clip(DaytessSpace.softControl).background(Color.White.copy(alpha = .5f)).padding(horizontal = 14.dp, vertical = 11.dp),
        style = MaterialTheme.typography.bodySmall, color = lerp(YearInk, tint, .3f))
}
