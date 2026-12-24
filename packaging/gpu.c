// SPDX-License-Identifier: GPL-3.0-or-later
// Lets the programs of the private Xfce session draw with the graphics chip of
// the phone. Part of ps-pad.so, see native/gpu/ps-gpu.c for the other end.
//
// Mesa ends the program if nobody answers at its socket, so the choice is made
// each time a program starts. While the service runs it keeps READY locked, and
// the kernel drops that lock with the process. Without it, or in a program that
// is better off alone, Mesa draws with the processor as always.
#define _GNU_SOURCE
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <stdlib.h>
#include <string.h>
#include <sys/file.h>
#include <sys/syscall.h>
#include <unistd.h>

#ifndef GPU_FOLDER
#define GPU_FOLDER "/mnt/desk/gpu"
#endif
#define DRIVER "virpipe"

static int serving(void) {
    // Not open(), which this library replaces for controllers.
    int fd = (int)syscall(SYS_openat, AT_FDCWD, GPU_FOLDER "/ready", O_RDONLY | O_CLOEXEC | O_NOFOLLOW, 0);
    if (fd < 0) return 0;
    int locked = flock(fd, LOCK_SH | LOCK_NB) && errno == EWOULDBLOCK;
    close(fd);
    return locked;
}

// Browsers and LibreOffice have safe paths of their own for this display, and
// the parts of Xfce must start even if the driver of the phone is broken.
static int stays_out(void) {
    static const char *const names[] = {"firefox", "firefox-esr", "firefox-bin", "librewolf", "librewolf-bin",
                                        "chromium", "soffice.bin", "Xtigervnc"};
    const char *self = program_invocation_short_name;
    for (size_t i = 0; self && i < sizeof names / sizeof *names; i++) {
        if (!strcmp(self, names[i])) return 1;
    }
    static const char *const kits[] = {"libgtk-3.so.0", "libgtk-4.so.1"};
    for (size_t i = 0; i < sizeof kits / sizeof *kits; i++) {
        void *kit = dlopen(kits[i], RTLD_LAZY | RTLD_NOLOAD);
        if (kit) {
            dlclose(kit);
            return 1;
        }
    }
    return 0;
}

__attribute__((constructor)) static void choose_driver(void) {
    int saved = errno;
    const char *driver = getenv("GALLIUM_DRIVER");
    // Any other value is a choice of the user.
    if (!driver || !strcmp(driver, DRIVER)) {
        if (serving() && !stays_out()) {
            setenv("GALLIUM_DRIVER", DRIVER, 1);
            setenv("VTEST_SOCKET_NAME", GPU_FOLDER "/socket", 1);
        } else if (driver) {
            // Inherited from a program that started while the service was running.
            unsetenv("GALLIUM_DRIVER");
        }
    }
    errno = saved;
}
