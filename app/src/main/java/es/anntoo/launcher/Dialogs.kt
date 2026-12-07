package es.anntoo.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun AppDialog(app: AppEntry, action: String, onDismiss: () -> Unit, onAction: () -> Unit) {
    val context = LocalContext.current
    val shortcuts = remember(app.key) { context.shortcutsFor(app) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                shortcuts.forEach { shortcut ->
                    TextButton(onClick = { onDismiss(); context.openShortcut(shortcut) }) {
                        Text((shortcut.shortLabel ?: shortcut.id).toString())
                    }
                }
                if (shortcuts.isNotEmpty()) HorizontalDivider()
                TextButton(onClick = { onAction(); onDismiss() }) { Text(action) }
                TextButton(onClick = { onDismiss(); context.appInfo(app) }) { Text("Información de la app") }
                TextButton(onClick = { onDismiss(); context.uninstall(app) }) { Text("Desinstalar") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

@Composable
fun FolderDialog(item: Item, byKey: Map<String, AppEntry>, state: LauncherState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // El dialogo trabaja sobre su copia actual, que cambia al renombrar o sacar apps.
    var current by remember(item) { mutableStateOf(item) }
    var editing by remember { mutableStateOf(false) }

    fun save(new: Item) {
        state.replace(current, new)
        current = new
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            if (editing) {
                OutlinedTextField(current.name, { save(current.copy(name = it)) }, singleLine = true)
            } else {
                Text(current.name)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                current.apps.mapNotNull { byKey[it] }.forEach { app ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f).clickable { onDismiss(); context.launchApp(app) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(app.icon, null, Modifier.size(40.dp))
                            Text(app.label, Modifier.padding(start = 12.dp))
                        }
                        if (editing) {
                            TextButton(onClick = {
                                val spot = state.items.freeSpot(1, 1, state.settings, state.currentPage)
                                if (spot != null) {
                                    val rest = current.copy(apps = current.apps - app.key)
                                    state.update(
                                        state.items.mapNotNull {
                                            if (it == current) rest.takeIf { r -> r.apps.isNotEmpty() } else it
                                        } + spot.copy(apps = listOf(app.key))
                                    )
                                    current = rest
                                    if (rest.apps.size < 2) onDismiss()
                                }
                            }) { Text("Sacar") }
                        }
                    }
                }
                if (editing) {
                    TextButton(onClick = { state.replace(current, null); onDismiss() }) { Text("Eliminar carpeta") }
                }
            }
        },
        dismissButton = { TextButton(onClick = { editing = !editing }) { Text(if (editing) "Listo" else "Editar") } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}

@Composable
fun WidgetDialog(item: Item, onShape: (Item) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    @Composable
    fun Pair(title: String, a: String, first: Item, b: String, second: Item) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f))
            TextButton(onClick = { onShape(first) }) { Text(a) }
            TextButton(onClick = { onShape(second) }) { Text(b) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Widget") },
        text = {
            Column {
                Pair("Horizontal", "←", item.copy(x = item.x - 1), "→", item.copy(x = item.x + 1))
                Pair("Vertical", "↑", item.copy(y = item.y - 1), "↓", item.copy(y = item.y + 1))
                Pair("Ancho", "−", item.copy(w = item.w - 1), "+", item.copy(w = item.w + 1))
                Pair("Alto", "−", item.copy(h = item.h - 1), "+", item.copy(h = item.h + 1))
                Pair("Página", "‹", item.copy(page = item.page - 1), "›", item.copy(page = item.page + 1))
                TextButton(onClick = onRemove) { Text("Quitar widget") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Listo") } }
    )
}
