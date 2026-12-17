package com.example.recipes

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val ctx = LocalContext.current
            MaterialTheme(colorScheme = if (Build.VERSION.SDK_INT >= 31) dynamicLightColorScheme(ctx) else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { App(viewModel()) }
            }
        }
    }
}

@Composable
fun App(vm: VM) {
    var tab by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<Long?>(null) }
    var adding by remember { mutableStateOf(false) }
    val tabs = listOf("Рецепты" to Icons.Default.Home, "Из продуктов" to Icons.Default.Search,
        "Неделя" to Icons.Default.DateRange, "Корзина" to Icons.Default.ShoppingCart)
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (t, ic) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(ic, t) }, label = { Text(t, maxLines = 1) })
                }
            }
        },
        floatingActionButton = { if (tab == 0) FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Default.Add, "Добавить рецепт") } }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) { 0 -> Recipes(vm) { open = it }; 1 -> Fridge(vm) { open = it }; 2 -> Plan(vm); else -> Cart(vm) }
        }
    }
    open?.let { id -> vm.data.recipes.find { it.id == id }?.let { Detail(vm, it) { open = null } } }
    if (adding) AddDialog(vm) { adding = false }
}

@Composable
fun RCard(r: Recipe, vm: VM, sub: String = "${r.ings.size} ингредиентов", onOpen: (Long) -> Unit) {
    ElevatedCard(onClick = { onOpen(r.id) }, Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.title, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { vm.toggleSaved(r.id) }) {
                Icon(Icons.Default.Favorite, "В библиотеку",
                    tint = if (r.saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
fun Recipes(vm: VM, onOpen: (Long) -> Unit) {
    var q by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(0) } // 0 все, 1 библиотека, 2 интернет
    var shown by remember { mutableStateOf<Online?>(null) }
    val list = vm.data.recipes.filter { r ->
        (mode != 1 || r.saved) && (r.title.contains(q, true) || r.ings.any { it.name.contains(q, true) })
    }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(),
            label = { Text(if (mode == 2) "Поиск в интернете (по-английски)" else "Поиск рецептов") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (mode == 2) vm.searchOnline(q) }),
            trailingIcon = { if (mode == 2) IconButton(onClick = { vm.searchOnline(q) }) { Icon(Icons.Default.Search, "Найти") } })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Все") })
            FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Библиотека") })
            FilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text("Интернет") })
        }
        if (mode == 2) {
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            vm.onlineMsg?.let { Text(it) }
            if (!vm.loading && vm.online.isEmpty() && vm.onlineMsg == null)
                Text("Введите запрос и нажмите лупу. Источники: TheMealDB, DummyJSON.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(vm.online) { o ->
                    ElevatedCard(onClick = { shown = o }, Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(o.title, style = MaterialTheme.typography.titleMedium)
                            Text("${o.source} · ${o.ings.size} ингредиентов", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                items(list, key = { it.id }) { RCard(it, vm, onOpen = onOpen) }
            }
        }
    }
    shown?.let { o ->
        AlertDialog(
            onDismissRequest = { shown = null },
            title = { Text(o.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Источник: ${o.source}", style = MaterialTheme.typography.bodySmall)
                    Text("Ингредиенты", style = MaterialTheme.typography.titleSmall)
                    o.ings.forEach { Text("• ${it.name} ${fmtIng(it)}") }
                    Text("Приготовление", style = MaterialTheme.typography.titleSmall)
                    Text(o.steps)
                }
            },
            confirmButton = { TextButton(onClick = { vm.importOnline(o); shown = null }) { Text("Сохранить в библиотеку") } },
            dismissButton = { TextButton(onClick = { shown = null }) { Text("Закрыть") } }
        )
    }
}

@Composable
fun Fridge(vm: VM, onOpen: (Long) -> Unit) {
    var t by remember { mutableStateOf("") }
    val have = t.split(",", ";").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
    val ranked = vm.data.recipes.map { r ->
        val miss = r.ings.filter { i -> have.none { h -> i.name.lowercase().contains(h) || h.contains(i.name.lowercase()) } }
        Triple(r, r.ings.size - miss.size, miss)
    }.filter { it.second > 0 }.sortedByDescending { it.second.toFloat() / it.first.ings.size }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), label = { Text("Что есть дома (через запятую)") })
        if (have.isEmpty()) Text("Введите продукты, например: яйца, молоко, сыр", style = MaterialTheme.typography.bodyMedium)
        else if (ranked.isEmpty()) Text("Ничего не найдено")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ranked, key = { it.first.id }) { (r, n, miss) ->
                RCard(r, vm, "Есть $n из ${r.ings.size}" + if (miss.isNotEmpty()) " · не хватает: " + miss.joinToString { it.name } else " · всё есть!", onOpen)
            }
        }
    }
}

@Composable
fun Plan(vm: VM) {
    LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
        items(7) { d ->
            Text(DAYS[d], style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            val rs = vm.data.plan[d].orEmpty().mapNotNull { id -> vm.data.recipes.find { it.id == id } }
            if (rs.isEmpty()) Text("—", Modifier.padding(vertical = 8.dp))
            rs.forEach { r ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.title, Modifier.weight(1f))
                    IconButton(onClick = { vm.togglePlan(r.id, d) }) { Icon(Icons.Default.Close, "Убрать") }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
        }
    }
}

@Composable
fun Cart(vm: VM) {
    val items = shoppingList(vm.data)
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Добавьте рецепты в план на неделю — корзина соберётся сама") }
        return
    }
    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        items(items, key = { key(it) }) { i ->
            val done = key(i) in vm.data.bought
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(done, { vm.toggleBought(key(i)) })
                Text(i.name, Modifier.weight(1f), color = if (done) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface)
                Text(fmtIng(i), color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@Composable
fun Detail(vm: VM, r: Recipe, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(r.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ингредиенты", style = MaterialTheme.typography.titleSmall)
                r.ings.forEach { Text("• ${it.name} ${fmtIng(it)}") }
                Text("Приготовление", style = MaterialTheme.typography.titleSmall)
                Text(r.steps)
                Text("Добавить в план недели", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DAYS.forEachIndexed { d, n ->
                        FilterChip(selected = r.id in vm.data.plan[d].orEmpty(), onClick = { vm.togglePlan(r.id, d) }, label = { Text(n) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } },
        dismissButton = { TextButton(onClick = { vm.delete(r.id); onClose() }) { Text("Удалить") } }
    )
}

@Composable
fun AddDialog(vm: VM, onClose: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var ings by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Новый рецепт") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Название") }, singleLine = true)
                OutlinedTextField(ings, { ings = it }, label = { Text("Ингредиенты: по одному в строке") },
                    supportingText = { Text("Формат: Мука 200 г") }, minLines = 3)
                OutlinedTextField(steps, { steps = it }, label = { Text("Приготовление") }, minLines = 3)
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                vm.add(title.trim(), ings.lines().mapNotNull(::parseIng), steps.trim()); onClose()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
    )
}
