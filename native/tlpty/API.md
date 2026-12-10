# libtlpty.so — API JNI (APK-BUILD)

Código propio en C (`native/tlpty/tlpty.c`, GPL-3.0-or-later), solo arm64-v8a, alineado a 16 KB.
Clase Kotlin (de LÓGICA): `io.github.cyberdi3go.penguinshell.full.pty.TlPty` (`object`, métodos `@JvmStatic external`),
que carga la biblioteca con `System.loadLibrary("tlpty")`. Sin red: no importa socket/bind/listen/accept.

| Kotlin | Símbolo JNI | Qué hace |
|---|---|---|
| `spawn(path: String, argv: Array<String>, envp: Array<String>, cwd: String, rows: Int, cols: Int): IntArray` | `Java_io_github_cyberdi3go_penguinshell_full_pty_TlPty_spawn` | Abre el maestro con `posix_openpt(O_RDWR\|O_NOCTTY\|O_CLOEXEC)`, `grantpt`, `unlockpt`, `ptsname_r`; pone `IUTF8` y el tamaño (`TIOCSWINSZ`). `fork()`; en el hijo: señales por defecto y máscara vacía, `setsid`, abre el esclavo, `TIOCSCTTY`, `dup2` a 0/1/2, cierra el resto de fds, `chdir(cwd)` (si no está vacío) y `execve(path, argv, envp)`. Devuelve `[masterFd, pid]`. |
| `resize(fd: Int, rows: Int, cols: Int)` | `..._resize` | `ioctl(fd, TIOCSWINSZ)` sobre el maestro (el kernel manda `SIGWINCH` al grupo). |
| `waitFor(pid: Int): Int` | `..._waitFor` | `waitpid` bloqueante (reintenta con `EINTR`). Código de salida, o `128 + señal`; `-1` si el pid no es hijo nuestro o ya se recogió. Llamarlo desde un hilo propio, nunca desde el principal. |
| `signal(pid: Int, sig: Int)` | `..._signal` | `kill(-pid, sig)`: a todo el grupo de procesos (por `setsid`, pgid = pid). |
| `close(fd: Int)` | `..._close` | `close(fd)`. |

**Errores:** `spawn` lanza `java.io.IOException` («posix_openpt: …», «fork: …», «spawn (child): No such file or directory»…).
Los fallos del hijo antes de `execve` (setsid, TIOCSCTTY, chdir, execve) llegan al padre por una tubería `O_CLOEXEC`,
así que un `path` inexistente o sin permiso de ejecución da `IOException` y no un proceso zombi (se recoge con `waitpid`).
`resize` lanza `IOException` si falla el ioctl.

**Notas para LÓGICA:**
- `path` debe ser absoluto (no se busca en `PATH`); `argv[0]` lo pone quien llama. Para proot: `path = nativeLibraryDir + "/libproot.so"`, y en `envp` `PROOT_LOADER=<nativeLibraryDir>/libproot-loader.so`, `PROOT_TMP_DIR=<cacheDir>`. `libproot.so` lleva `RUNPATH $ORIGIN` y encuentra `libtalloc.so` sola en `nativeLibraryDir`; `LD_LIBRARY_PATH=<nativeLibraryDir>` (lo que hace hoy `ProotCommand.kt`) funciona igual, pero no hace falta y lo heredan los procesos de Debian, así que es mejor quitarlo.
- El maestro tiene `O_CLOEXEC`: no se hereda en otros procesos. Se lee y escribe con `ParcelFileDescriptor.adoptFd(masterFd)`; al cerrar ese PFD se cierra el fd (no llamar además a `close()`, sería un doble cierre).
- `rows`/`cols` se truncan a 16 bits sin signo.
