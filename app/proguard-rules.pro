# Reglas R8 para el build release de PenguinShell.
# Compose, AndroidX y kotlinx-coroutines incluyen sus propias reglas de consumidor,
# así que no hace falta añadir keeps generales.

# Conserva la información de línea para poder interpretar trazas con mapping.txt.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# punto de extensión del flavor full (CommandExtensions la carga por reflexión).
-keep class io.github.cyberdi3go.penguinshell.flavor.FullExtension { <init>(); }
