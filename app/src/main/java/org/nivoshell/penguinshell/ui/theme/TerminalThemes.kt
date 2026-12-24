/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Tema de terminal. [palette] tiene exactamente 16 colores ANSI:
 * 0-7 normales (negro, rojo, verde, amarillo, azul, magenta, cian, blanco) y 8-15 brillantes.
 */
@Immutable
data class TerminalTheme(
    val id: String,
    val displayName: String,
    val background: Color,
    val foreground: Color,
    val prompt: Color,
    val cursor: Color,
    val error: Color,
    val dim: Color,
    val palette: List<Color>,
 /** 1.3.0: fondo de la selección de texto (por defecto, el cursor translúcido). */
    val selection: Color = cursor.copy(alpha = 0.35f),
 /** 1.3.0: predicción fantasma y sugerencias (más visible que [dim]; >= 3:1 sobre el fondo). */
    val suggestion: Color = dim,
 /** el `$`/`#` tras una orden fallida: rojo suave legible (>= 4,5:1) en todos los temas. */
    val promptFail: Color = error,
 /** halo sutil en el acento del prompt (temas OLED). */
    val promptGlow: Boolean = false,
 /**
 * código SGR (31-37, 90-97) del `usuario@equipo` en el PS1 de bash, el que en la paleta
 * de este tema vale el acento del prompt; [tabFail] es el del `$` tras un fallo.
 */
    val tabAccent: Int = 92,
    val tabFail: Int = 91,
) {
    init {
        require(palette.size == 16) { "ANSI palette must have 16 colors" }
    }
}

/** Contraste WCAG 2.x entre dos colores opacos (1..21). */
object ThemeContrast {
    fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun channel(c: Float): Double {
        val v = c.toDouble()
        return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    }

    fun luminance(c: Color): Double = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
}

object TerminalThemes {
 /** «Minimal» pasa a llamarse «Carbon» (id `carbon`); sigue siendo el tema por defecto. */
    const val DEFAULT_ID = "carbon"

 /**
 * 1.1.0: tema por defecto, como un terminal sin colores: fondo negro, texto gris claro,
 * prompt y cursor en blanco, gris tenue solo para la predicción. El único color de la
 * app es el verde del robot de `fastfetch`. La paleta ANSI es una escala de grises
 * (todos cumplen AA, >= 4,5:1, sobre #000000). Texto 14,2:1, prompt 19,3:1, tenue 6,1:1.
 */
    val Minimo = TerminalTheme(
        id = "carbon",
        displayName = "Carbon",
        background = Color(0xFF000000),
        foreground = Color(0xFFD4D4D4),
        prompt = Color(0xFFF5F5F5),
        cursor = Color(0xFFD4D4D4),
        error = Color(0xFFF5F5F5),
        dim = Color(0xFF8A8A8A),
        promptFail = Color(0xFFFF7B7B),
        palette = listOf(
            Color(0xFF8A8A8A), Color(0xFFD4D4D4), Color(0xFFD4D4D4), Color(0xFFD4D4D4),
            Color(0xFFD4D4D4), Color(0xFFD4D4D4), Color(0xFFD4D4D4), Color(0xFFD4D4D4),
            Color(0xFFA0A0A0), Color(0xFFF5F5F5), Color(0xFFF5F5F5), Color(0xFFF5F5F5),
            Color(0xFFF5F5F5), Color(0xFFF5F5F5), Color(0xFFF5F5F5), Color(0xFFF5F5F5),
        ),
    )

 /** Ámbar retro (monitor de fósforo P3) sobre negro. */
    val Ambar = TerminalTheme(
        id = "amber-crt",
        displayName = "Ámbar CRT",
        background = Color(0xFF000000),
        foreground = Color(0xFFFFB000),
        prompt = Color(0xFFFFCC33),
        cursor = Color(0xFFFFCC33),
        error = Color(0xFFFF6A3D),
        dim = Color(0xFF9A6A00),
        promptFail = Color(0xFFFF7A5C),
        palette = listOf(
            Color(0xFF1A1000), Color(0xFFFF5A36), Color(0xFFFFC23D), Color(0xFFFFD866),
            Color(0xFFD99A2B), Color(0xFFFF9F59), Color(0xFFFFCF8A), Color(0xFFFFE0A8),
            Color(0xFF7A5200), Color(0xFFFF7A59), Color(0xFFFFD56B), Color(0xFFFFE699),
            Color(0xFFFFB347), Color(0xFFFFB98A), Color(0xFFFFDDB0), Color(0xFFFFF2D6),
        ),
    )

 // ---------------------------------------------------------------- 1.3.0

 /** Verde fósforo P1 monocromo (todo en tonos de verde, como un VT100 verde). fondo OLED #000000. */
    val Phosphor = TerminalTheme(
        id = "green-crt",
        displayName = "Verde CRT",
        background = Color(0xFF000000),
        foreground = Color(0xFF33FF33),
        prompt = Color(0xFF66FF66),
        cursor = Color(0xFF66FF66),
        error = Color(0xFFCCFF66),
        dim = Color(0xFF1A8C1A),
        palette = listOf(
            Color(0xFF0F3D0F), Color(0xFF5CE65C), Color(0xFF33FF33), Color(0xFF99FF66),
            Color(0xFF2EB82E), Color(0xFF47D147), Color(0xFF66FFB3), Color(0xFFB3FFB3),
            Color(0xFF1A8C1A), Color(0xFF85FF85), Color(0xFF66FF66), Color(0xFFCCFF99),
            Color(0xFF5CD65C), Color(0xFF70E070), Color(0xFF99FFCC), Color(0xFFE6FFE6),
        ),
        selection = Color(0xFF0F3D0F),
        suggestion = Color(0xFF22A822),
        promptFail = Color(0xFFFF7B7B),
    )

 /** rojo intenso: usuario@equipo rojo vivo; texto, carpeta y `$` en rojo cálido saturado (sin salmón ni rosa); error y `$` fallido en amarillo (el rojo ya es el tema). Fondo #000000, todo en un solo tono; texto, prompt, cursor, error, tenue y ANSI 1-15 con >= 4,5:1. */
    val Crimson = TerminalTheme(
        id = "crimson",
        displayName = "Crimson",
        background = Color(0xFF000000),
        foreground = Color(0xFFFF5A4A),
        prompt = Color(0xFFFF2D3F),
        cursor = Color(0xFFFF2D3F),
        error = Color(0xFFFFD84D),
        dim = Color(0xFFC4545B),
        palette = listOf(
            Color(0xFF1A0507), Color(0xFFFF4D5A), Color(0xFF4DFF9D), Color(0xFFFFD84D),
            Color(0xFF5C9DFF), Color(0xFFFF6A38), Color(0xFF4DE8FF), Color(0xFFFFFFFF),
            Color(0xFFC4545B), Color(0xFFFF2D3F), Color(0xFF7CFFB6), Color(0xFFFFE680),
            Color(0xFF8CB8FF), Color(0xFFFF7A40), Color(0xFF8CF0FF), Color(0xFFFFFFFF),
        ),
        selection = Color(0xFF3D0A10),
        suggestion = Color(0xFFD8666C),
        promptFail = Color(0xFFFFE066),
        promptGlow = true,
        tabAccent = 91,
        tabFail = 93,
    )

 /** azul eléctrico: usuario@equipo azul vivo; texto, carpeta y `$` en azul hielo. Fondo #000000, todo en un solo tono; texto, prompt, cursor, error, tenue y ANSI 1-15 con >= 4,5:1. */
    val Electric = TerminalTheme(
        id = "electric",
        displayName = "Electric",
        background = Color(0xFF000000),
        foreground = Color(0xFF9CC4FF),
        prompt = Color(0xFF3D8BFF),
        cursor = Color(0xFF5C9DFF),
        error = Color(0xFFFF5C5C),
        dim = Color(0xFF5B8FE0),
        palette = listOf(
            Color(0xFF050B1A), Color(0xFFFF5C5C), Color(0xFF3DFF9A), Color(0xFFFFD84D),
            Color(0xFF3D8BFF), Color(0xFFB4D2FF), Color(0xFF3DE6FF), Color(0xFFE1EEFF),
            Color(0xFF5B8FE0), Color(0xFFFF5A4A), Color(0xFF7CFFB8), Color(0xFFFFE680),
            Color(0xFF6FAEFF), Color(0xFFCFE1FF), Color(0xFF8CF0FF), Color(0xFFFFFFFF),
        ),
        selection = Color(0xFF0A1F4D),
        suggestion = Color(0xFF6F9FEA),
        promptFail = Color(0xFFFF6B6B),
        promptGlow = true,
        tabAccent = 34,
        tabFail = 91,
    )

 /** verde Matrix: usuario@equipo verde fósforo vivo; texto, carpeta y `$` en verde menta. Fondo #000000, todo en un solo tono; texto, prompt, cursor, error, tenue y ANSI 1-15 con >= 4,5:1. */
    val Matrix = TerminalTheme(
        id = "matrix",
        displayName = "Matrix",
        background = Color(0xFF000000),
        foreground = Color(0xFFA6FFBD),
        prompt = Color(0xFF00FF41),
        cursor = Color(0xFF00FF41),
        error = Color(0xFFFF5F5F),
        dim = Color(0xFF3FB35E),
        palette = listOf(
            Color(0xFF021A08), Color(0xFFFF5F5F), Color(0xFF00FF41), Color(0xFFE6FF4D),
            Color(0xFF5CB8FF), Color(0xFFB5FFC8), Color(0xFF4DFFE0), Color(0xFFDFFFE8),
            Color(0xFF3FB35E), Color(0xFFFF5A4A), Color(0xFF66FF8A), Color(0xFFF0FF80),
            Color(0xFF8CCBFF), Color(0xFFCCFFDA), Color(0xFF8CFFEA), Color(0xFFFFFFFF),
        ),
        selection = Color(0xFF06330F),
        suggestion = Color(0xFF52C874),
        promptFail = Color(0xFFFF6B6B),
        promptGlow = true,
        tabAccent = 32,
        tabFail = 91,
    )

 /** cian hielo: usuario@equipo cian eléctrico; texto, carpeta y `$` en cian pálido. Fondo #000000, todo en un solo tono; texto, prompt, cursor, error, tenue y ANSI 1-15 con >= 4,5:1. */
    val Ice = TerminalTheme(
        id = "ice",
        displayName = "Ice",
        background = Color(0xFF000000),
        foreground = Color(0xFFA8F4FF),
        prompt = Color(0xFF00E5FF),
        cursor = Color(0xFF00E5FF),
        error = Color(0xFFFF5C5C),
        dim = Color(0xFF49AFC4),
        palette = listOf(
            Color(0xFF03161A), Color(0xFFFF5C5C), Color(0xFF5CFF9E), Color(0xFFFFE14D),
            Color(0xFF4D9DFF), Color(0xFFB8F2FF), Color(0xFF00E5FF), Color(0xFFE0FBFF),
            Color(0xFF49AFC4), Color(0xFFFF5A4A), Color(0xFF85FFB8), Color(0xFFFFEB85),
            Color(0xFF85BFFF), Color(0xFFCFF8FF), Color(0xFF66F0FF), Color(0xFFFFFFFF),
        ),
        selection = Color(0xFF062C33),
        suggestion = Color(0xFF5CBFD2),
        promptFail = Color(0xFFFF6B5C),
        promptGlow = true,
        tabAccent = 36,
        tabFail = 91,
    )

 /** naranja neón: usuario@equipo naranja vivo; texto, carpeta y `$` en ámbar suave. Fondo #000000, todo en un solo tono; texto, prompt, cursor, error, tenue y ANSI 1-15 con >= 4,5:1. */
    val Blaze = TerminalTheme(
        id = "blaze",
        displayName = "Blaze",
        background = Color(0xFF000000),
        foreground = Color(0xFFFFC48A),
        prompt = Color(0xFFFF8A1F),
        cursor = Color(0xFFFF8A1F),
        error = Color(0xFFFF3838),
        dim = Color(0xFFC8782A),
        palette = listOf(
            Color(0xFF1A0A00), Color(0xFFFF4040), Color(0xFF4DFF88), Color(0xFFFFE14D),
            Color(0xFF4D9DFF), Color(0xFFFFD9B3), Color(0xFF3DE6FF), Color(0xFFFFEBD6),
            Color(0xFFC8782A), Color(0xFFFF3838), Color(0xFF85FFAD), Color(0xFFFF8A1F),
            Color(0xFF85BFFF), Color(0xFFFFE6CC), Color(0xFF85F0FF), Color(0xFFFFFFFF),
        ),
        selection = Color(0xFF402000),
        suggestion = Color(0xFFD88A3E),
        promptFail = Color(0xFFFF3838),
        promptGlow = true,
        tabAccent = 93,
        tabFail = 91,
    )

 /** amarillo tóxico: usuario@equipo amarillo ácido; texto, carpeta y `$` en amarillo pálido. Fondo #000000, todo en un solo tono; texto, prompt, cursor, error, tenue y ANSI 1-15 con >= 4,5:1. */
    val Toxic = TerminalTheme(
        id = "toxic",
        displayName = "Toxic",
        background = Color(0xFF000000),
        foreground = Color(0xFFF1FF99),
        prompt = Color(0xFFE6FF00),
        cursor = Color(0xFFE6FF00),
        error = Color(0xFFFF4D4D),
        dim = Color(0xFFA8B800),
        palette = listOf(
            Color(0xFF141800), Color(0xFFFF5C4D), Color(0xFF3DFF7A), Color(0xFFE6FF00),
            Color(0xFF4DB8FF), Color(0xFFEEFF99), Color(0xFF3DFFD9), Color(0xFFF7FFCC),
            Color(0xFFA8B800), Color(0xFFFF6A48), Color(0xFF7AFFA0), Color(0xFFF2FF66),
            Color(0xFF85CCFF), Color(0xFFF5FFB3), Color(0xFF85FFE6), Color(0xFFFFFFFF),
        ),
        selection = Color(0xFF2E3300),
        suggestion = Color(0xFFB8C928),
        promptFail = Color(0xFFFF5C5C),
        promptGlow = true,
        tabAccent = 33,
        tabFail = 91,
    )

 /** blanco plata: usuario@equipo blanco brillante; texto, carpeta y `$` en plata azulada. Fondo #000000, todo en un solo tono; texto, prompt, cursor, error, tenue y ANSI 1-15 con >= 4,5:1. */
    val Silver = TerminalTheme(
        id = "silver",
        displayName = "Silver",
        background = Color(0xFF000000),
        foreground = Color(0xFFB8C2D0),
        prompt = Color(0xFFFFFFFF),
        cursor = Color(0xFFFFFFFF),
        error = Color(0xFFFF5C5C),
        dim = Color(0xFF7D8794),
        palette = listOf(
            Color(0xFF0B0E14), Color(0xFFFF6B6B), Color(0xFF6BFF9A), Color(0xFFFFE066),
            Color(0xFF6BA8FF), Color(0xFFD5DCE8), Color(0xFF66E8F5), Color(0xFFE8EDF5),
            Color(0xFF8A94A3), Color(0xFFFF5A4A), Color(0xFF94FFB8), Color(0xFFFFEB99),
            Color(0xFF94C2FF), Color(0xFFEEF2F8), Color(0xFF94F0FA), Color(0xFFFFFFFF),
        ),
        selection = Color(0xFF1C2330),
        suggestion = Color(0xFF95A0AE),
        promptFail = Color(0xFFFF6B6B),
        promptGlow = true,
        tabAccent = 97,
        tabFail = 91,
    )

    /** Matching ANSI and Compose accents, with distinct normal and bright tones. */
    fun studio(id:String, title:String, bg:Color, ink:Color, accent:Color, secondary:Color):TerminalTheme {
        val coral = Color(0xffff928f)
        val quiet = androidx.compose.ui.graphics.lerp(ink,bg,0.33f)
        val row = listOf(quiet,coral,Color(0xff89dfac),Color(0xffffd991),secondary,
            Color(0xffef99cd),accent,ink)
        val palette = row + row.mapIndexed { i,c ->
            if(i==6 || i==1) c else androidx.compose.ui.graphics.lerp(c,Color.White,.22f)
        }
        return TerminalTheme(id,title,bg,ink,accent,accent,coral,quiet,palette,
            suggestion=quiet, promptGlow=id.endsWith("-crt"),tabAccent=96,tabFail=91)
    }
    private fun tone(id:String, title:String, bg:Long, text:Long, accent:Long, sky:Long) =
        studio(id,title,Color(bg),Color(text),Color(accent),Color(sky))

    val editions = listOf(
        tone("lagoon","Laguna",0xff061d25,0xffd5f8ee,0xff5dedd1,0xff7dd8ff),
        tone("iris","Iris",0xff141127,0xffeeeaff,0xffc7a6ff,0xff9fbeff),
        tone("dune","Duna",0xff231817,0xffffeddb,0xffffaf82,0xffa4cdee),
        tone("cobalt","Cobalto",0xff071529,0xffd9ebff,0xff78baff,0xffb3a5ff),
        tone("moss","Bosque",0xff111e16,0xffe1f6df,0xffb1ed85,0xff83cbd8),
        tone("rosewood","Cerezo",0xff20111f,0xffffe7f2,0xffff9eca,0xffc0b4fb),
        tone("moon","Lunar",0xff101720,0xffdce7f0,0xffdfd5ba,0xff92ccf5),
        tone("synth","Sintetizador",0xff170b27,0xffffdefa,0xfffc8bea,0xff78e3ff),
        tone("p7-crt","Fósforo P7",0xff050d14,0xffa8e8ff,0xffeffffe,0xff82ddff),
        tone("radar-crt","Radar",0xff041407,0xffadff8b,0xffdcffb5,0xff7deea6),
    )
    val collections = listOf(
        tone("fjord","Fiordo",0xff061721,0xffd5f3ff,0xff89f6fe,0xffc4a7ff),
        tone("frost","Escarcha",0xff131e2f,0xfff2f4ff,0xffbfe2fa,0xff87dce0),
        tone("kelp","Algas",0xff03201e,0xffdcfbda,0xff9aef9a,0xff8be2ff),
        tone("opal","Ópalo",0xff171628,0xfff4e7fd,0xffb0ffea,0xffe69dea),
        tone("abyss","Abismo",0xff01040c,0xffc9dafa,0xff7e88ff,0xff4ffbd8),
        tone("reef","Arrecife",0xff051820,0xffe1eeff,0xffff9b91,0xff3ce6d0),
        tone("orchid","Orquídea",0xff210f27,0xffffeaff,0xffe3afff,0xffffc095),
        tone("sunset","Ocaso",0xff240f0d,0xfffff1de,0xffffbb56,0xffff96b7),
        tone("cherry","Picota",0xff1e060f,0xffffe0e7,0xffff7198,0xffffc0e2),
        tone("flare","Bengala",0xff0e0907,0xffffe5d6,0xffff8348,0xffffd76c),
        tone("lemon","Limón",0xff1a1b0b,0xfff5ffde,0xffe4fa66,0xff94e5c4),
        tone("terrace","Terracota",0xff1f1515,0xfff5ede1,0xffecb39f,0xffb9e0ca),
        tone("pencil","Grafito",0xff111417,0xffe4e8eb,0xffc1cbd2,0xff86b3d2),
        tone("typer","Tinta",0xff101720,0xffd8dfed,0xffa0b8ff,0xffefa0c9),
        tone("sepia","Sepia",0xff1b160d,0xffefe4cf,0xffd8c496,0xff9bddc1),
        tone("slate","Pizarra",0xff101d1c,0xffe5ece8,0xff95c0af,0xffa8c3db),
        tone("vinyl","Vinilo",0xff080708,0xfff7f1ee,0xfff3dbcc,0xfff2a875),
        tone("indigo","Índigo",0xff0b0c1c,0xffd4daff,0xffa0a0ff,0xff74cbed),
    )
    val slots = (1..3).map { editions[it-1].copy(id="studio-$it",displayName="Personal $it") }

    val all: List<TerminalTheme> = listOf(
        Minimo, Ambar, Phosphor,
        Crimson, Electric, Matrix, Ice, Blaze, Toxic, Silver,
    ) + editions + slots + collections

    val ids: List<String> = all.map { it.id }
    private val byKey = all.associateBy { it.id }

 /**
 * Ids antiguos aceptados solo como entrada y migración; nunca se muestran.
 * - 1.2.6: ids en español.
 * los 3 clásicos renombrados van a su nombre nuevo; los temas retirados van al tema por defecto.
 */
    val RENAMED_IDS: Map<String, String> = mapOf(
        "minimal" to "carbon", "minimo" to "carbon",
        "amber" to "amber-crt", "ambar" to "amber-crt",
        "phosphor" to "green-crt",
 // los OLED caen en el monocromo más cercano.
        "aurora-oled" to "ice", "ember-oled" to "blaze", "neon-tokyo-oled" to "electric",
        "deep-sea-oled" to "electric", "sakura-oled" to "crimson", "volt-oled" to "toxic",
        "red-alert" to "crimson", "nord-oled" to "ice", "gruvbox-oled" to "blaze", "night-city" to "electric",
    )
    val RETIRED_IDS: Set<String> = setOf(
        "minimal-light", "minimo-claro", "green", "verde", "dracula", "nord", "gruvbox", "catppuccin-mocha",
        "catppuccin-latte", "tokyo-night", "solarized-dark", "solarized-light", "cyberpunk", "starship",
        "dracula-oled", "catppuccin-mocha-oled",
    )
    val LEGACY_IDS: Map<String, String> = RENAMED_IDS + RETIRED_IDS.associateWith { DEFAULT_ID }

    fun canonical(id: String?): String? {
        val k = id?.trim()?.lowercase() ?: return null
        val c = LEGACY_IDS[k] ?: k
        return c.takeIf(byKey::containsKey)
    }

    fun contains(id: String): Boolean = canonical(id) != null

 /** Devuelve el tema con ese id, o el mínimo por defecto si no existe. */
    fun byId(id: String?): TerminalTheme =
        byKey[canonical(id)] ?: Minimo
}
