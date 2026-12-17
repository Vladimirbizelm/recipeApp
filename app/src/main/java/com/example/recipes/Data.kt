package com.example.recipes

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable data class Ing(val name: String, val qty: Double = 0.0, val unit: String = "")
@Serializable data class Recipe(val id: Long, val title: String, val ings: List<Ing>, val steps: String, val saved: Boolean = false)
@Serializable data class Store(val recipes: List<Recipe>, val plan: Map<Int, List<Long>> = emptyMap(), val bought: Set<String> = emptySet())

val DAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
private val json = Json { ignoreUnknownKeys = true }

/** "Мука 200 г" -> Ing("Мука", 200.0, "г"); "Соль" -> Ing("Соль") */
fun parseIng(line: String): Ing? {
    val s = line.trim(); if (s.isEmpty()) return null
    val m = Regex("^(.+?)\\s+(\\d+[.,]?\\d*)\\s*(\\S*)$").find(s) ?: return Ing(s)
    return Ing(m.groupValues[1], m.groupValues[2].replace(',', '.').toDouble(), m.groupValues[3])
}

fun fmtIng(i: Ing): String =
    if (i.qty <= 0) "" else (if (i.qty % 1.0 == 0.0) i.qty.toLong().toString() else i.qty.toString()) + " " + i.unit

fun shoppingList(s: Store): List<Ing> =
    s.plan.values.flatten().mapNotNull { id -> s.recipes.find { it.id == id } }
        .flatMap { it.ings }
        .groupBy { it.name.trim().lowercase() to it.unit.lowercase() }
        .map { (k, v) -> Ing(k.first.replaceFirstChar { it.uppercase() }, v.sumOf { it.qty }, k.second) }
        .sortedBy { it.name }

fun key(i: Ing) = i.name.lowercase() + "|" + i.unit.lowercase()

private fun seed() = Store(listOf(
    Recipe(1, "Омлет с сыром", listOf(Ing("Яйца", 3.0, "шт"), Ing("Молоко", 50.0, "мл"), Ing("Сыр", 40.0, "г")), "Взбейте яйца с молоком, вылейте на сковороду, посыпьте сыром и готовьте под крышкой 5 минут."),
    Recipe(2, "Паста с томатами", listOf(Ing("Паста", 200.0, "г"), Ing("Томаты", 300.0, "г"), Ing("Чеснок", 2.0, "зубч"), Ing("Сыр", 30.0, "г")), "Отварите пасту. Обжарьте чеснок и томаты 10 минут, смешайте с пастой, посыпьте сыром."),
    Recipe(3, "Блины", listOf(Ing("Мука", 200.0, "г"), Ing("Молоко", 400.0, "мл"), Ing("Яйца", 2.0, "шт")), "Смешайте ингредиенты в жидкое тесто и пожарьте тонкие блины с двух сторон.")
))

class VM(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("recipes", 0)
    var data by mutableStateOf(
        runCatching { json.decodeFromString<Store>(prefs.getString("d", null)!!) }.getOrElse { seed() }
    )
        private set

    private fun edit(f: (Store) -> Store) { data = f(data); prefs.edit().putString("d", json.encodeToString(data)).apply() }

    fun add(title: String, ings: List<Ing>, steps: String) =
        edit { it.copy(recipes = it.recipes + Recipe(System.currentTimeMillis(), title, ings, steps)) }
    fun toggleSaved(id: Long) = edit { s -> s.copy(recipes = s.recipes.map { if (it.id == id) it.copy(saved = !it.saved) else it }) }
    fun delete(id: Long) = edit { s -> s.copy(recipes = s.recipes.filter { it.id != id }, plan = s.plan.mapValues { (_, v) -> v - id }) }
    fun togglePlan(id: Long, day: Int) = edit { s ->
        val cur = s.plan[day].orEmpty()
        s.copy(plan = s.plan + (day to if (id in cur) cur - id else cur + id))
    }
    fun toggleBought(k: String) = edit { it.copy(bought = if (k in it.bought) it.bought - k else it.bought + k) }
}
