// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.core.AppMatcher

/** A section is an existing card, never an action. Opening it cannot change a setting. */
internal enum class StudioSection(val page: StudioPage) {
    Styles(StudioPage.Look), Wallpaper(StudioPage.Look), Background(StudioPage.Look), Menus(StudioPage.Look),
    Icons(StudioPage.Look), Themes(StudioPage.Look), Custom(StudioPage.Look), PromptColor(StudioPage.Look), Crt(StudioPage.Look),
    Motion(StudioPage.Mobile), Gestures(StudioPage.Mobile), Drawer(StudioPage.Mobile),
    HomeScene(StudioPage.Mobile), Widgets(StudioPage.Mobile),
    Reading(StudioPage.Type), Input(StudioPage.Type), Identity(StudioPage.Type),
    Session(StudioPage.Linux), Exchange(StudioPage.Linux), Verify(StudioPage.Linux), Files(StudioPage.Linux), Backup(StudioPage.Linux),
    Favorites(StudioPage.Apps), Order(StudioPage.Apps), Hidden(StudioPage.Apps),
    Display(StudioPage.General),
    Profiles(StudioPage.Profiles), Schedule(StudioPage.Profiles), SettingsFile(StudioPage.Profiles), Reset(StudioPage.Profiles);

    /** These open their own panel over the settings, because they show private files. */
    val panel get() = this == Exchange || this == Verify
}

/** Search within one control at a time, showing at most one result per page. */
internal object StudioSearch {
    data class Result(val page: StudioPage, val detail: String, val section: StudioSection? = null)
    data class Destination(val query: String, val result: Result) {
        fun resolve(current: String): Result? = result.takeIf { query == current }
    }
    private val spaces = Regex("""\s+""")
    private val broadNames = setOf("terminal", "debian", "linux", "xfce", "escritorio", "tactil")
    private val titles = StudioPage.entries.associateWith { AppMatcher.norm(it.title) }

    private class Label(val title: String, aliases: String = "", val fullOnly: Boolean = false) {
        val words = AppMatcher.norm("$title $aliases").split(spaces)
    }

    private val controls = mapOf(
        StudioSection.Icons to listOf(
            Label("Tamaño de los iconos", "móvil flotantes diámetro cajón", fullOnly = true),
            Label("Estilo de los iconos", "móvil simplificar redondos círculos minimalistas símbolo original un solo color monocromo tematizados", fullOnly = true),
            Label("Paquete de iconos", "móvil pack tema icon", fullOnly = true)
        ),
        StudioSection.Gestures to listOf(
            Label("Botón del cajón de apps", "gestos accesos móvil deslizar arriba aplicaciones"),
            Label("Botón de búsqueda", "gestos accesos móvil deslizar izquierda derecha lateral horizontal buscar lupa"),
            Label("Centro de notificaciones", "gestos móvil deslizar abajo Android"),
            Label("Gestos de Móvil", "deslizar tocar dos veces doble toque mantener pulsado acción asignar cambiar imán juntar atraer")
        ),
        StudioSection.Widgets to listOf(
            Label("Widgets", "móvil música reproductor tiempo clima reloj memoria RAM CPU temperatura batería")
        ),
        StudioSection.Drawer to listOf(
            Label("Cajón de aplicaciones", "móvil bolitas cuadrícula con nombres ordenadas páginas apps grupos"),
            Label("Letras para saltar", "móvil cajón abecedario índice alfabeto")
        ),
        StudioSection.Wallpaper to listOf(
            Label("Fondo de Móvil", "ambiente foto imagen galería wallpaper android inicio táctil pantalla cajón desenfoque blur oscuridad niebla dunas órbita aurora luces dinámico animado", fullOnly = true)
        ),
        StudioSection.HomeScene to listOf(
            Label("Reloj grande de fondo", "móvil inicio hora fecha")
        ),
        StudioSection.Motion to listOf(
            Label("Cómo se mueven", "móvil iconos bolitas flotar gravedad orden cuadrícula órbita movimiento física inercia inclinación rebote acelerómetro"),
            Label("Elasticidad", "móvil iconos bolitas goma aplastar gelatina rebote estirar"),
            Label("Onda al tocar el fondo", "móvil iconos bolitas empujar toque gestos"),
            Label("Líneas entre iconos", "móvil bolitas conexiones red nodos enlaces"),
            Label("Máxima fluidez", "móvil 120 Hz 90 FPS suave rendimiento"),
            Label("Intensidad del movimiento", "móvil iconos fuerza impulso velocidad"),
            Label("Sensibilidad al agitar", "móvil iconos acelerómetro agitación sacudida impulso golpe vibrar caminar"),
            Label("Luz en movimiento", "móvil iconos estela reflejo destello iluminación"),
            Label("Sombra bajo los iconos", "móvil bolitas relieve"),
            Label("Sonido al chocar", "móvil iconos bolitas golpe golpearse ruido choques suenen"),
            Label("Movimiento vistoso", "móvil iconos bolitas efectos rebotes temblor"),
            Label("Vibración al chocar", "móvil iconos choques colisiones bordes impactos háptica háptico vibrar"),
            Label("Con ahorro de batería", "móvil iconos modo bajo consumo energía reducir fps pausar frecuencia fluidez")
        ),
        StudioSection.Display to listOf(
            Label("Animaciones", "movimiento menús"), Label("Vibración breve", "tocar"),
            Label("Barra de estado de Android", "móvil pantalla superior notificaciones hora reloj señal batería mostrar ocultar status bar", fullOnly = true),
            Label("Barra de navegación de Android", "móvil inferior gestos botones atrás volver píldora navigation bar ocultar navegación"),
            Label("Rotación automática", "móvil giro giroscopio orientación pantalla bloquear", fullOnly = true)
        ),
        StudioSection.Reading to listOf(
            Label("Tamaño de letra", "fuente texto lectura"), Label("Líneas guardadas", "historial"),
            Label("Ajustar líneas largas")
        ),
        StudioSection.Input to listOf(
            Label("Indicador de Ctrl", "control teclado"), Label("Sugerencias al escribir"),
            Label("Pulsación larga", "gestos copiar limpiar"), Label("Velocidad del historial")
        ),
        StudioSection.Identity to listOf(
            Label("Identidad de la terminal", "usuario equipo hostname"), Label("Prompt corto")
        ),
        StudioSection.Themes to listOf(Label("Temas de la terminal", "paleta colores"), Label("Fijar tema actual", "favoritos")),
        StudioSection.Custom to listOf(
            Label("Mis temas", "editor"), Label("Personalizar colores")
        ),
        StudioSection.PromptColor to listOf(Label("Color del prompt")),
        StudioSection.Styles to listOf(
            Label("Estilos listos", "aspecto apariencia combinación completo ambiente tema")
        ),
        StudioSection.Menus to listOf(
            Label("Color de acento", "menús propio sistema material you tono"),
            Label("Desenfoque del cristal", "blur menús"), Label("Transparencia del cristal", "opaco menús")
        ),
        StudioSection.Crt to listOf(
            Label("Líneas CRT", "monitor velocidad intensidad barrido")
        ),
        StudioSection.Background to listOf(
            Label("Fondo de terminal", "liso aurora luz bruma prisma halo oscuridad"), Label("Desenfoque de la foto"),
            Label("Movimiento al ejecutar"), Label("Eliminar foto guardada")
        ),
        StudioSection.Session to listOf(
            Label("Reposo de terminal", "inactividad"), Label("Reiniciar terminal Linux")
        ),
        StudioSection.Files to listOf(
            Label("Exportar carpeta ZIP", "archivos de documentos linux xfce personal")
        ),
        StudioSection.Backup to listOf(
            Label("Copia de seguridad", "exportar importar copia restaurar debian backup tar.gz")
        ),
        StudioSection.Exchange to listOf(
            Label("Intercambio con Android", "importar exportar transferir enviar recibir guardar archivos desde a de móvil debian"),
            Label("Intercambio con Android", "copiar archivos desde a de móvil debian")
        ),
        StudioSection.Verify to listOf(
            Label("Verificar SHA-256", "verificación comprobar comparar hash huella integridad checksum sha256 suma archivo archivos")
        ),
        StudioSection.Profiles to listOf(Label("Perfiles", "perfil cambiar trabajo guardia")),
        StudioSection.Schedule to listOf(Label("Horario de perfiles", "automático turno hora programar días")),
        StudioSection.SettingsFile to listOf(
            Label("Exportar ajustes", "exportar importar guardar restaurar configuración preferencias")
        ),
        StudioSection.Reset to listOf(Label("Restablecer ajustes", "fábrica deshacer valores iniciales")),
        StudioSection.Hidden to listOf(Label("Aplicaciones ocultas", "mostrar recuperar apps ocultar")),
        StudioSection.Favorites to listOf(Label("Ordenar favoritas", "orden fijar aplicaciones apps")),
        StudioSection.Order to listOf(
            Label("Recientes", "ordenar aplicaciones apps"),
            Label("Frecuentes", "ordenar aplicaciones apps")
        )
    ).entries.sortedBy { it.key.ordinal }.flatMap { (section, labels) ->
        labels.map { label -> Result(section.page, label.title, section) to label }
    }.groupBy { it.first.page }

    fun results(query: String, full: Boolean, desktop: DesktopShortcut?): List<Result> {
        val q = AppMatcher.norm(query).replace(spaces, " ")
        val pages = StudioPage.destinations(q, full, desktop)
        if (q.length < 2) return pages.map { Result(it, it.detail) }
        val terms = q.split(' ')
        val broad = q in broadNames || q in titles.values
        return StudioPage.entries.mapNotNull { page ->
            if (!page.available(full)) return@mapNotNull null
            val generic = broad || q in titles.getValue(page) || (page == StudioPage.Linux && desktop != null)
            val match = if (generic) null else controls[page]?.firstOrNull { (_, label) ->
                (full || !label.fullOnly) && terms.all { term -> label.words.any { word -> word.startsWith(term) } }
            }?.first
            match ?: if (page in pages) Result(page, page.detail) else null
        }
    }

    /** Never guess while the app list is loading or another kind of result is present. */
    fun forEnter(query: String, results: List<Result>, appsReady: Boolean, hasOtherResults: Boolean): Result? {
        if (!appsReady || hasOtherResults || !AppMatcher.isPlainName(query) ||
            query.count { it.isLetterOrDigit() } < 2) return null
        // Even a unique query must not reveal hidden apps or the contents of
        // a private folder just because the user pressed Enter on the keyboard.
        return results.singleOrNull()?.takeUnless {
            it.section == StudioSection.Hidden || it.section == StudioSection.Exchange
        }
    }
}
