package es.anntoo.launcher

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Normalizer

private fun normalize(s: String) =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Drawer(state: LauncherState, onClose: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<AppEntry?>(null) }
    val filtered = state.apps.filter {
        it.key !in state.settings.hidden && normalize(it.label).contains(normalize(query.trim()))
    }
    val close by rememberUpdatedState(onClose)
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 30f) close()
                return Offset.Zero
            }
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().imePadding().padding(horizontal = 12.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar apps") },
                singleLine = true,
                shape = RoundedCornerShape(32.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { filtered.firstOrNull()?.let { context.launchApp(it) } }),
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(state.settings.cols),
                modifier = Modifier.fillMaxSize().nestedScroll(connection)
            ) {
                items(filtered, key = { it.key }) { app ->
                    Column(
                        Modifier
                            .combinedClickable(onClick = { context.launchApp(app) }, onLongClick = { selected = app })
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(app.icon, app.label, Modifier.size(56.dp))
                        Text(app.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    selected?.let { app ->
        AppDialog(app, "Añadir a inicio", { selected = null }) {
            state.addApp(app.key)
            onClose()
        }
    }
}

@Composable
fun WidgetPicker(widgets: WidgetController, onClose: () -> Unit) {
    val context = LocalContext.current
    val providers = remember {
        val pm = context.packageManager
        widgets.manager.installedProviders.map { info ->
            val app = try {
                pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
            } catch (e: Exception) {
                info.provider.packageName
            }
            Triple(app, info.loadLabel(pm), info)
        }.sortedBy { it.first.lowercase() }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().padding(16.dp)) {
            TextButton(onClick = onClose) { Text("‹ Volver") }
            LazyColumn {
                items(providers) { (app, label, info) ->
                    Column(Modifier.fillMaxWidth().clickable { onClose(); widgets.add(info) }.padding(vertical = 12.dp)) {
                        Text(label)
                        Text(app, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun Toggle(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
fun SettingsScreen(state: LauncherState, onClose: () -> Unit) {
    val context = LocalContext.current
    val s = state.settings
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(state.export().toByteArray()) }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            context.contentResolver.openInputStream(uri)?.use { state.import(it.readBytes().decodeToString()) }
        }
    }
    Surface(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.systemBarsPadding().padding(16.dp)) {
            item {
                TextButton(onClick = onClose) { Text("‹ Volver") }
                Text("Efecto al cambiar de pantalla")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TRANSITIONS.forEachIndexed { i, name ->
                        FilterChip(
                            selected = s.transition == i,
                            onClick = { state.change(s.copy(transition = i)) },
                            label = { Text(name) },
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }
                Toggle("5 columnas", s.cols == 5) { state.change(s.copy(cols = if (it) 5 else 4)) }
                Toggle("6 filas", s.rows == 6) { state.change(s.copy(rows = if (it) 6 else 5)) }
                Toggle("Nombres en el escritorio", s.labels) { state.change(s.copy(labels = it)) }
                Toggle("Iconos temáticos (Android 13+)", s.themed) { state.change(s.copy(themed = it)) }
                Toggle("Puntos de notificación", s.dots) { state.change(s.copy(dots = it)) }
                TextButton(onClick = { context.notificationAccess() }) { Text("Conceder acceso a notificaciones") }
                TextButton(onClick = { context.defaultHomeSettings() }) { Text("Elegir lanzador predeterminado") }
                TextButton(onClick = { export.launch("lanzador.json") }) { Text("Exportar disposición (sin widgets)") }
                TextButton(onClick = { import.launch(arrayOf("*/*")) }) { Text("Restaurar disposición") }
                HorizontalDivider()
                Text("Ocultar apps del cajón", Modifier.padding(vertical = 12.dp))
            }
            items(state.apps, key = { it.key }) { app ->
                Toggle(app.label, app.key in s.hidden) {
                    state.change(s.copy(hidden = if (it) s.hidden + app.key else s.hidden - app.key))
                }
            }
        }
    }
}
