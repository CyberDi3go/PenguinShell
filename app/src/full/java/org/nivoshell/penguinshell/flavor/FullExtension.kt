package org.nivoshell.penguinshell.flavor

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandExtension
import org.nivoshell.penguinshell.full.linux.FullLinux
import org.nivoshell.penguinshell.full.linux.LinuxCommand

/** Lo carga `CommandExtensions` por reflexión (regla -keep en proguard-rules.pro). */
class FullExtension : CommandExtension {
    override fun commands(): List<Command> = listOf(LinuxCommand(FullLinux))

 /** Linux disponible desde el arranque, sin tener que escribir antes `linux`. */
    override fun attach(appContext: android.content.Context) = FullLinux.attach(appContext)
}
