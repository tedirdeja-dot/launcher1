package es.anntoo.launcher

import android.os.BatteryManager
import android.os.Bundle
import android.appwidget.AppWidgetManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val shadowText = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 2f), 6f))

private data class Cell(val page: Int, val x: Int, val y: Int)

@Composable
fun LauncherScreen(state: LauncherState, widgets: WidgetController, homePresses: Int) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var drawer by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<Item?>(null) }
    var folder by remember { mutableStateOf<Item?>(null) }
    var widgetMenu by remember { mutableStateOf<Item?>(null) }
    var homeMenu by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf<Item?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    val bounds = remember { mutableMapOf<Cell, Rect>() }
    val pager = rememberPagerState { PAGES }
    val settings = state.settings
    val byKey = remember(state.apps) { state.apps.associateBy { it.key } }

    LaunchedEffect(pager.currentPage) { state.currentPage = pager.currentPage }
    LaunchedEffect(homePresses) {
        if (homePresses > 0) {
            drawer = false; menu = null; folder = null; widgetMenu = null
            homeMenu = false; picker = false; settingsOpen = false
            pager.animateScrollToPage(0)
        }
    }
    BackHandler {
        drawer = false
        picker = false
        settingsOpen = false
    }

    fun cellAt(point: Offset): Cell? = bounds.entries.firstOrNull {
        (it.key.page == DOCK || it.key.page == pager.currentPage) && it.value.contains(point)
    }?.key

    fun itemAt(cell: Cell?) = cell?.let { c -> state.items.firstOrNull { it.covers(c.page, c.x, c.y) } }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var lastFlip = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Con una pantalla superpuesta, el escritorio no responde.
                    if (drawer || picker || settingsOpen) return@awaitEachGesture
                    val start = down.position
                    val item = itemAt(cellAt(start))
                    // Los widgets gestionan sus propios toques.
                    if (item?.isWidget == true) return@awaitEachGesture
                    var cancelled = false
                    var released = false
                    val finished = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (!cancelled && !released) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || change.isConsumed ||
                                (change.position - start).getDistance() > viewConfiguration.touchSlop
                            ) cancelled = true
                            else if (change.changedToUp()) released = true
                        }
                        true
                    }
                    if (finished != null) {
                        if (released && item != null) {
                            if (item.isFolder) folder = item
                            else state.apps.firstOrNull { it.key == item.apps.firstOrNull() }
                                ?.let { context.launchApp(it) }
                        }
                        return@awaitEachGesture
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    var moved = false
                    var position = start
                    dragPos = start
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        position = change.position
                        change.consume()
                        if ((position - start).getDistance() > viewConfiguration.touchSlop * 2) moved = true
                        if (item != null && moved) {
                            dragging = item
                            dragPos = position
                            val edge = size.width * 0.08f
                            val now = System.currentTimeMillis()
                            val step = if (position.x < edge) -1 else if (position.x > size.width - edge) 1 else 0
                            val target = pager.currentPage + step
                            if (step != 0 && target in 0 until PAGES && now - lastFlip > 800) {
                                lastFlip = now
                                scope.launch { pager.animateScrollToPage(target) }
                            }
                        }
                        if (!change.pressed) break
                    }
                    if (item != null && moved) {
                        cellAt(position)?.let { state.drop(item, it.page, it.x, it.y) }
                    } else if (item != null) {
                        menu = item
                    } else if (!moved) {
                        homeMenu = true
                    }
                    dragging = null
                }
            }
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onVerticalDrag = { _, dy ->
                        total += dy
                        if (total < -80f && !picker && !settingsOpen) drawer = true
                    }
                )
            }
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 12.dp)) {
            Glance()
            val fling = PagerDefaults.flingBehavior(
                state = pager,
                snapAnimationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
            )
            HorizontalPager(state = pager, modifier = Modifier.weight(1f), flingBehavior = fling) { page ->
                Grid(
                    page, settings.rows, state, byKey, widgets, bounds, dragging, settings.labels,
                    effect = Modifier.pageEffect(pager, page, settings.transition)
                ) {
                    widgetMenu = it
                }
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.Center) {
                repeat(PAGES) {
                    val alpha = if (it == pager.currentPage) 1f else 0.4f
                    Box(Modifier.padding(3.dp).size(7.dp).clip(CircleShape).background(Color.White.copy(alpha = alpha)))
                }
            }
            Box(Modifier.fillMaxWidth().height(80.dp)) {
                Grid(DOCK, 1, state, byKey, widgets, bounds, dragging, false) {}
            }
            SearchPill()
        }

        dragging?.let { item ->
            byKey[item.apps.firstOrNull()]?.let { app ->
                Image(
                    app.icon, null,
                    Modifier
                        .offset { IntOffset((dragPos.x - 36.dp.toPx()).roundToInt(), (dragPos.y - 36.dp.toPx()).roundToInt()) }
                        .size(72.dp)
                )
            }
        }

        AnimatedVisibility(visible = drawer, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            Drawer(state, onClose = { drawer = false })
        }
        if (picker) WidgetPicker(widgets, { picker = false })
        if (settingsOpen) SettingsScreen(state) { settingsOpen = false }
    }

    menu?.let { item ->
        if (item.isFolder) {
            FolderDialog(item, byKey, state) { menu = null }
        } else {
            byKey[item.apps.firstOrNull()]?.let { app ->
                AppDialog(app, "Quitar de inicio", { menu = null }) { state.replace(item, null) }
            }
        }
    }
    folder?.let { item -> FolderDialog(item, byKey, state) { folder = null } }

    widgetMenu?.let { item ->
        WidgetDialog(
            item,
            onShape = { new ->
                val result = state.reshape(item, new)
                widgetMenu = result
                if (result.page != pager.currentPage) scope.launch { pager.animateScrollToPage(result.page) }
            },
            onRemove = {
                widgets.host.deleteAppWidgetId(item.widgetId)
                state.replace(item, null)
                widgetMenu = null
            },
            onDismiss = { widgetMenu = null }
        )
    }

    if (homeMenu) {
        AlertDialog(
            onDismissRequest = { homeMenu = false },
            title = { Text("Pantalla de inicio") },
            text = {
                Column {
                    TextButton(onClick = { homeMenu = false; picker = true }) { Text("Widgets") }
                    TextButton(onClick = { homeMenu = false; context.wallpaper() }) { Text("Fondo de pantalla") }
                    TextButton(onClick = { homeMenu = false; settingsOpen = true }) { Text("Ajustes") }
                }
            },
            confirmButton = { TextButton(onClick = { homeMenu = false }) { Text("Cerrar") } }
        )
    }
}

@Composable
private fun Grid(
    page: Int, rows: Int, state: LauncherState, byKey: Map<String, AppEntry>, widgets: WidgetController,
    bounds: MutableMap<Cell, Rect>, dragging: Item?, labels: Boolean, effect: Modifier = Modifier,
    onWidgetLong: (Item) -> Unit
) {
    val cols = state.settings.cols
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cw = maxWidth / cols
        val ch = maxHeight / rows
        // Celdas invisibles: destino de toques y arrastres.
        repeat(rows) { y ->
            repeat(cols) { x ->
                val cell = Cell(page, x, y)
                DisposableEffect(cell) { onDispose { bounds.remove(cell) } }
                Box(Modifier.offset(cw * x, ch * y).size(cw, ch).onGloballyPositioned { bounds[cell] = it.boundsInRoot() })
            }
        }
        // El efecto solo se aplica al contenido: las celdas conservan sus coordenadas.
        Box(Modifier.fillMaxSize().then(effect)) {
        state.items.filter { it.page == page }.forEach { item ->
            key(item.id, item.widgetId) {
                Box(
                    Modifier.offset(cw * item.x, ch * item.y).size(cw * item.w, ch * item.h),
                    contentAlignment = Alignment.Center
                ) {
                    if (item.isWidget) {
                        WidgetView(
                            item, widgets, (cw * item.w).value.toInt(), (ch * item.h).value.toInt()
                        ) { onWidgetLong(item) }
                    } else if (dragging != item) {
                        Icon(item, byKey, labels, state.settings.dots)
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun Icon(item: Item, byKey: Map<String, AppEntry>, labels: Boolean, dots: Boolean) {
    val members = item.apps.mapNotNull { byKey[it] }
    if (members.isEmpty()) return
    val notified = dots && members.any { it.component.packageName in Dots.packages }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp)) {
            if (item.isFolder) {
                Column(
                    Modifier.fillMaxSize().clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant).padding(8.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    members.take(4).chunked(2).forEach { pair ->
                        Row { pair.forEach { Image(it.icon, null, Modifier.size(20.dp).padding(1.dp)) } }
                    }
                }
            } else {
                Image(members[0].icon, members[0].label, Modifier.fillMaxSize())
            }
            if (notified) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(13.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
        if (labels) {
            Text(
                if (item.isFolder) item.name else members[0].label,
                color = Color.White, fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = shadowText
            )
        }
    }
}

@Composable
private fun WidgetView(item: Item, widgets: WidgetController, width: Int, height: Int, onLong: () -> Unit) {
    val info = widgets.manager.getAppWidgetInfo(item.widgetId)
    if (info == null) {
        Surface(Modifier.clickable { onLong() }, shape = RoundedCornerShape(16.dp)) {
            Text("Widget no disponible", Modifier.padding(12.dp))
        }
        return
    }
    AndroidView(
        modifier = Modifier.fillMaxSize().padding(4.dp),
        factory = { context ->
            widgets.host.createView(context.applicationContext, item.widgetId, info)
        },
        update = { view ->
            (view as LauncherWidgetView).onLong = onLong
            val options: Bundle = widgets.manager.getAppWidgetOptions(item.widgetId)
            if (options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) != width ||
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) != height
            ) {
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
                widgets.manager.updateAppWidgetOptions(item.widgetId, options)
            }
        }
    )
}

@Composable
private fun Glance() {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    var battery by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val manager = context.getSystemService(BatteryManager::class.java)
        while (true) {
            now = Date()
            battery = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            delay(30_000)
        }
    }
    val text = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("es", "ES")).format(now)
        .replaceFirstChar { it.uppercase() }
    Column(Modifier.padding(12.dp, 20.dp).clickable { context.openCalendar() }) {
        Text(text, color = Color.White, fontSize = 22.sp, style = shadowText)
        Text("Batería $battery %", color = Color.White, fontSize = 13.sp, style = shadowText)
    }
}

@Composable
private fun SearchPill() {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(56.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Buscar en la web", Modifier.weight(1f).clickable { context.webSearch() }.padding(20.dp, 16.dp))
            TextButton(onClick = { context.voice() }) { Text("Voz") }
        }
    }
}
