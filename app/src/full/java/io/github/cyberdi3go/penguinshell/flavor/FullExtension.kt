package io.github.cyberdi3go.penguinshell.flavor

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandExtension
import io.github.cyberdi3go.penguinshell.full.linux.FullLinux
import io.github.cyberdi3go.penguinshell.full.linux.LinuxCommand

/** Lo carga `CommandExtensions` por reflexión (regla -keep en proguard-rules.pro). */
class FullExtension : CommandExtension {
    override fun commands(): List<Command> = listOf(LinuxCommand(FullLinux))

 /** Linux disponible desde el arranque, sin tener que escribir antes `linux`. */
    override fun attach(appContext: android.content.Context) = FullLinux.attach(appContext)
}
