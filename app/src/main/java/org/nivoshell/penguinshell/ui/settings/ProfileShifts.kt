// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime

/** A weekly turn on the hour. [days] has one bit per weekday, Monday first. An end before the start crosses midnight. */
internal data class ProfileShift(val profile: String, val days: Int, val from: Int, val to: Int) {
    class Turn(val shift: ProfileShift, val id: String)

    val hours get() = "$from:00 a $to:00"
    val week get() = when (days) {
        127 -> "Todos los días"
        31 -> "De lunes a viernes"
        96 -> "Fin de semana"
        else -> letters.filterIndexed { i, _ -> days shr i and 1 == 1 }.joinToString(" ")
    }

    private fun starts(date: LocalDate) = days shr (date.dayOfWeek.value - 1) and 1 == 1

    private fun turn(now: LocalDateTime): Turn? {
        val today = now.toLocalDate()
        val overnight = to <= from
        val start = when {
            now.hour >= from && (overnight || now.hour < to) && starts(today) -> today
            overnight && now.hour < to && starts(today.minusDays(1)) -> today.minusDays(1)
            else -> return null
        }
        return Turn(this, "$start $from $profile")
    }

    companion object {
        const val MAX = 8
        val letters = listOf("L", "M", "X", "J", "V", "S", "D")
        val names = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

        /** The first one in the list wins when two overlap. */
        fun current(all: List<ProfileShift>, now: LocalDateTime): Turn? = all.firstNotNullOfOrNull { it.turn(now) }

        // Profile names cannot contain either separator.
        fun render(all: List<ProfileShift>) = all.joinToString(";") { "${it.profile}|${it.days}|${it.from}|${it.to}" }

        fun parse(raw: String?): List<ProfileShift> = raw.orEmpty().split(';').mapNotNull { row ->
            val cells = row.split('|')
            if (cells.size != 4) return@mapNotNull null
            val name = LauncherProfile.cleanName(cells[0]) ?: return@mapNotNull null
            val days = cells[1].toIntOrNull()?.takeIf { it in 1..127 } ?: return@mapNotNull null
            val from = cells[2].toIntOrNull()?.takeIf { it in 0..23 } ?: return@mapNotNull null
            val to = cells[3].toIntOrNull()?.takeIf { it in 0..23 } ?: return@mapNotNull null
            ProfileShift(name, days, from, to)
        }.take(MAX)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleOptions(profiles: List<LauncherProfile>?, shifts: List<ProfileShift>, save: (List<ProfileShift>) -> Unit) {
    val soft = GlassInk.soft
    SectionTitle("Horario")
    Type("El launcher cambia de perfil al llegar la hora o cuando vuelves a él. Si lo cambias a mano durante un turno, se respeta.", 14, soft)
    for (shift in shifts) key(shift) {
        Row(Modifier.fillMaxWidth().background(GlassInk.well, RoundedCornerShape(18.dp)).padding(start = 14.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Type(shift.profile, 16, weight = FontWeight.SemiBold)
                Type(shift.week + ", " + shift.hours, 13, soft)
            }
            Chip("Quitar") { save(shifts - shift) }
        }
    }
    val names = profiles.orEmpty().map { it.name }
    if (names.size < 2) {
        if (profiles != null) Type("Guarda al menos dos perfiles para poder alternarlos.", 14, soft)
        return
    }
    if (shifts.isNotEmpty()) Type("Solo cambia cuando el perfil en uso no tiene cambios sin guardar.", 13, soft)
    if (shifts.size >= ProfileShift.MAX) return

    var profile by remember(names) { mutableStateOf(names.first()) }
    var days by remember { mutableIntStateOf(31) }
    var from by remember { mutableIntStateOf(8) }
    var to by remember { mutableIntStateOf(15) }
    var start by remember { mutableStateOf<Int?>(null) }
    var end by remember { mutableStateOf<Int?>(null) }
    val accent = LocalTint.current
    Type("Nuevo turno", 16, weight = FontWeight.SemiBold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        for (name in names) Pill(name, name == profile) { profile = name }
    }
    Row(Modifier.fillMaxWidth()) {
        ProfileShift.letters.forEachIndexed { i, letter ->
            val on = days shr i and 1 == 1
            Box(Modifier.weight(1f).heightIn(min = 48.dp).aspectRatio(1f, matchHeightConstraintsFirst = false).clip(CircleShape).studioFocus(CircleShape)
                .semantics { contentDescription = ProfileShift.names[i] }
                .toggleable(on, role = Role.Checkbox) { days = days xor (1 shl i) }.padding(3.dp)
                .background(if (on) accent.copy(alpha = .22f) else GlassInk.well, CircleShape)
                .border(1.dp, if (on) accent.copy(alpha = .6f) else Color.White.copy(alpha = .1f), CircleShape),
                contentAlignment = Alignment.Center) {
                Type(letter, 15, if (on) accent else soft, FontWeight.SemiBold)
            }
        }
    }
    ValueSlider("Empieza", from, ":00", 0..23, start, { start = it }) { from = it }
    ValueSlider("Termina", to, ":00", 0..23, end, { end = it },
        hint = if ((end ?: to) <= (start ?: from)) "Termina al día siguiente." else null) { to = it }
    val next = ProfileShift(profile, days, from, to)
    Chip("Añadir turno", true, Modifier.fillMaxWidth(), enabled = days != 0 && next !in shifts) { save(shifts + next) }
}
