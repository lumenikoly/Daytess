package app.openband.ui

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.openband.analytics.*
import app.openband.api.*
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun YearStoryScreen(year: Int, state: BandScreenState, trips: List<YearTrip>, cache: YearReviewCache,
                             load: suspend (LocalDate) -> List<BandDay>, back: () -> Unit) {
    BackHandler(onBack = back)
    var retry by remember { mutableIntStateOf(0) }
    val result = rememberYearReview(year, state.status.source, state.goals.steps, trips, cache, retry, load)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    val saveDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val file = pendingPath?.let(::File); pendingPath = null
        if (uri != null && file != null) scope.launch {
            try { saveYearDocument(context, file, uri); Toast.makeText(context, l(R.string.daytess_image_saved), Toast.LENGTH_SHORT).show() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { exportError = l(R.string.daytess_could_not_save_image) }
        }
    }
    val globe = painterResource(R.drawable.year_winter_globe)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (result.review == null) YearStoryToolbar(year, back)
            when {
                result.failed -> Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Image(globe, null, Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Fit)
                    Text(l(R.string.daytess_could_not_load_year_recap), style = MaterialTheme.typography.headlineSmall)
                    Text(l(R.string.daytess_you_can_try_again), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { retry++ }) { Text(l(R.string.daytess_retry)) }
                }
                result.review == null -> Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Image(globe, null, Modifier.size(260.dp), contentScale = ContentScale.Fit)
                    Text(l(R.string.daytess_preparing_your_year_recap), style = MaterialTheme.typography.headlineSmall)
                    LinearProgressIndicator(progress = { result.progress }, modifier = Modifier.padding(vertical = 24.dp).fillMaxWidth(.65f),
                        color = YearLavender, trackColor = YearLavender.copy(alpha = .15f), drawStopIndicator = {})
                }
                else -> result.review?.let { review ->
                    val pages = remember(review) { yearPages(review) }
                    val pager = rememberPagerState(pageCount = { pages.size })
                    val layers = remember { mutableStateMapOf<Int, GraphicsLayer>() }
                    val ready = remember { mutableStateMapOf<Int, Boolean>() }
                    val enabled = !exporting && ready[pager.currentPage] == true && layers[pager.currentPage] != null && !pager.isScrollInProgress
                    fun export(share: Boolean) {
                        if (!enabled || exporting || pager.isScrollInProgress || ready[pager.currentPage] != true) return
                        val page = pager.currentPage
                        val layer = layers[page] ?: return
                        exporting = true; exportError = null
                        scope.launch {
                            try {
                                withFrameNanos { }
                                val file = yearPng(context, layer, year, page + 1)
                                when {
                                    share -> shareYearPng(context, file)
                                    Build.VERSION.SDK_INT >= 29 -> { saveYearPng(context, file); Toast.makeText(context, l(R.string.daytess_saved_to_gallery), Toast.LENGTH_SHORT).show() }
                                    else -> { pendingPath = file.absolutePath; saveDocument.launch(file.name) }
                                }
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) { exportError = if (share) l(R.string.daytess_could_not_prepare_image) else l(R.string.daytess_could_not_save_image) }
                            finally { exporting = false }
                        }
                    }
                    YearStoryToolbar(year, back) {
                        IconButton(onClick = { export(false) }, enabled = enabled) {
                            if (exporting) CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 1.5.dp)
                            else Icon(painterResource(R.drawable.year_download), l(R.string.daytess_save_image), Modifier.size(21.dp))
                        }
                        IconButton(onClick = { export(true) }, enabled = enabled) {
                            Icon(painterResource(R.drawable.year_share), l(R.string.daytess_share_image), Modifier.size(21.dp))
                        }
                    }
                    LaunchedEffect(exportError) {
                        exportError?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        pages.forEachIndexed { index, page ->
                            Box(Modifier.weight(1f).height(18.dp).clip(CircleShape)
                                .clickable(enabled = !exporting, role = Role.Tab, onClickLabel = page.label) { scope.launch { pager.animateScrollToPage(index) } }
                                .semantics { contentDescription = l(R.string.daytess_text_1_of_2_3, index + 1, pages.size, page.label) }, contentAlignment = Alignment.Center) {
                                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(
                                    if (index <= pager.currentPage) MaterialTheme.colorScheme.onSurface.copy(alpha = .65f)
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = .12f)))
                            }
                        }
                    }
                    HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f), pageSpacing = 18.dp, userScrollEnabled = !exporting) { index ->
                        val layer = rememberGraphicsLayer()
                        val active = pager.currentPage == index
                        val entrance = remember { Animatable(0f) }
                        LaunchedEffect(active) {
                            if (active) {
                                ready[index] = false
                                entrance.snapTo(0f)
                                entrance.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
                                ready[index] = true
                            }
                        }
                        DisposableEffect(index, layer) {
                            layers[index] = layer
                            onDispose { layers.remove(index); ready.remove(index) }
                        }
                        val snow by rememberInfiniteTransition(label = "Winter snow").animateFloat(0f, 1f,
                            infiniteRepeatable(tween(300_000, easing = LinearEasing), RepeatMode.Restart), label = "Snow drift")
                        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            val ratio = 9f / 16f
                            val width = minOf(maxWidth, maxHeight * ratio)
                            val density = LocalDensity.current
                            val posterDensity = Density(density.density * (width / 360.dp), fontScale = 1f)
                            Box(Modifier.width(width).aspectRatio(ratio).clip(DaytessSpace.metric).drawWithContent {
                                // Record vector text/drawing at export resolution, then scale only the on-screen view.
                                val factor = 1080f / size.width
                                layer.record(size = IntSize(1080, 1920)) {
                                    scale(factor, pivot = Offset.Zero) { this@drawWithContent.drawContent() }
                                }
                                scale(1f / factor, pivot = Offset.Zero) { drawLayer(layer) }
                            }) {
                                CompositionLocalProvider(LocalDensity provides posterDensity) {
                                    YearStoryCanvas(review, pages[index], globe, entrance.value, snow)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearStoryToolbar(year: Int, back: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(painterResource(R.drawable.band_close), l(R.string.daytess_close_year_recap), Modifier.size(21.dp)) }
        Text(l(R.string.daytess_my_1, year), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        actions()
    }
}
