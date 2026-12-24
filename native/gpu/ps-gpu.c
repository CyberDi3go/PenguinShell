// SPDX-License-Identifier: GPL-3.0-or-later
// Draws the 3D of Debian programs with the graphics chip of the phone.
//
// Programs in Debian talk to Mesa. Its "virpipe" driver sends the OpenGL work
// through a Unix socket and virglrenderer repeats it here with the OpenGL ES
// driver that Android already has, whatever its maker. This process runs
// outside PRoot, with the same user and permissions as the app.
//
//   libpsgpu.so SOCKET READY
//
// One line on standard output tells the app what happened:
//   ready <chip> | <version>    accepting programs
//   off <reason>                this phone cannot, or it failed too often
// READY exists and stays locked while programs can use the socket. The kernel
// drops the lock with the process, so a killed app leaves no false promise.
//
// On standard input, "0" stops offering the chip to new programs without
// touching the ones that already draw with it, and "1" offers it again. The
// service ends when standard input closes.
#include <errno.h>
#include <fcntl.h>
#include <poll.h>
#include <signal.h>
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/file.h>
#include <sys/prctl.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/un.h>
#include <sys/wait.h>
#include <time.h>
#include <unistd.h>

#include <epoxy/egl.h>
#include <epoxy/gl.h>

#include "vtest_server.h"
#include "vtest_shm.h"

enum {
    PROBE_MS = 15000,  // The first start of a driver may compile shaders.
    MAX_CLIENTS = 24,
    MAX_FAILURES = 2,  // In a row. A program that worked clears the count.
    GOOD_SECONDS = 20,
};

struct client {
    pid_t pid;
    time_t since;
};

static const char *ready_path, *socket_path;
static int ready = -1;
static struct client clients[MAX_CLIENTS];

static void on_child(int sig) { (void)sig; }

static time_t now(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec;
}

// Names come from the driver. Keep the protocol to a single plain line.
static void copy_name(char *to, size_t size, const char *from) {
    size_t n = 0;
    for (; from && *from && n + 1 < size; from++) {
        to[n++] = *from >= ' ' && *from < 127 && *from != '|' ? *from : ' ';
    }
    to[n] = 0;
}

static _Noreturn void off(const char *reason) {
    if (ready_path) unlink(ready_path);
    if (socket_path) unlink(socket_path);
    printf("off %s\n", reason);
    fflush(stdout);
    for (int i = 0; i < MAX_CLIENTS; i++) {
        if (clients[i].pid) kill(clients[i].pid, SIGKILL);
    }
    _exit(3);
}

// Runs in its own process: a broken driver may crash or never return.
static _Noreturn void probe(int out) {
    static const EGLint want[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE,
        EGL_OPENGL_ES2_BIT, EGL_RED_SIZE, 1, EGL_GREEN_SIZE, 1, EGL_BLUE_SIZE, 1, EGL_NONE};
    static const EGLint version[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
    char line[256] = "off sin EGL", chip[96], name[96];
    EGLConfig config;
    EGLint count = 0, major = 0, minor = 0;
    EGLContext context;
    EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (!vtest_shm_check()) {
        strcpy(line, "off sin memoria compartida");
    } else if (display && eglInitialize(display, NULL, NULL) && eglBindAPI(EGL_OPENGL_ES_API) &&
               eglChooseConfig(display, want, &config, 1, &count) && count == 1 &&
               (context = eglCreateContext(display, config, EGL_NO_CONTEXT, version)) &&
               eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, context)) {
        copy_name(chip, sizeof chip, (const char *)glGetString(GL_RENDERER));
        copy_name(name, sizeof name, (const char *)glGetString(GL_VERSION));
        glGetIntegerv(GL_MAJOR_VERSION, &major);
        glGetIntegerv(GL_MINOR_VERSION, &minor);
        if (major * 10 + minor < 31) {
            snprintf(line, sizeof line, "off version %d.%d", major, minor);
        } else if (!getenv("PS_GPU_ANY") && (strcasestr(chip, "swiftshader") || strcasestr(chip, "llvmpipe"))) {
            // Drawing by software here and copying the result is the slow way.
            strcpy(line, "off sin chip");
        } else {
            snprintf(line, sizeof line, "ready %s | %s", chip, name);
        }
    }
    ssize_t written = write(out, line, strlen(line));
    _exit(written > 0 ? 0 : 1);
}

static void check_driver(char *line, size_t size) {
    int pipe_fd[2], status;
    if (pipe2(pipe_fd, O_CLOEXEC)) off("sin memoria");
    pid_t pid = fork();
    if (pid < 0) off("sin memoria");
    if (pid == 0) {
        prctl(PR_SET_PDEATHSIG, SIGKILL);
        close(pipe_fd[0]);
        probe(pipe_fd[1]);
    }
    close(pipe_fd[1]);
    struct pollfd wait = {.fd = pipe_fd[0], .events = POLLIN};
    int got;
    time_t limit = now() + PROBE_MS / 1000;
    do got = poll(&wait, 1, PROBE_MS); while (got < 0 && errno == EINTR && now() < limit);
    ssize_t n = got > 0 ? read(pipe_fd[0], line, size - 1) : 0;
    close(pipe_fd[0]);
    kill(pid, SIGKILL);
    while (waitpid(pid, &status, 0) < 0 && errno == EINTR) {}
    if (n <= 0) off(got > 0 ? "el controlador se cierra" : "el controlador no responde");
    line[n] = 0;
    if (strncmp(line, "ready ", 6)) off(line + 4);
}

static int listen_at(const char *path) {
    struct sockaddr_un at = {.sun_family = AF_UNIX};
    if (strlen(path) >= sizeof at.sun_path) off("ruta larga");
    strcpy(at.sun_path, path);
    int fd = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC | SOCK_NONBLOCK, 0);
    unlink(path);
    if (fd < 0 || bind(fd, (struct sockaddr *)&at, sizeof at) || chmod(path, 0600) || listen(fd, 8)) off("sin socket");
    return fd;
}

static void offer(bool wanted) {
    if (wanted == (ready >= 0)) return;
    if (!wanted) {
        unlink(ready_path);
        close(ready);
        ready = -1;
        return;
    }
    ready = open(ready_path, O_RDWR | O_CREAT | O_TRUNC | O_CLOEXEC | O_NOFOLLOW, 0600);
    if (ready < 0 || flock(ready, LOCK_EX | LOCK_NB)) off("sin archivo");
}

int main(int argc, char **argv) {
    char line[256];
    int failures = 0, status;
    if (argc != 3) return 2;
    umask(077);
    signal(SIGPIPE, SIG_IGN);
    // Declare whole numbers as such in shaders. virglrenderer only does it for
    // Mali, but ANGLE, which Samsung uses for Xclipse, turns them into fractions
    // otherwise and animated characters disappear.
    setenv("VIRGL_USE_INTEGER", "1", 0);
    unlink(argv[2]);
    check_driver(line, sizeof line);

    // SIGCHLD is only delivered inside ppoll, so no exit can be missed.
    sigset_t blocked, normal;
    sigemptyset(&blocked);
    sigaddset(&blocked, SIGCHLD);
    sigprocmask(SIG_BLOCK, &blocked, &normal);
    struct sigaction action = {.sa_handler = on_child};
    sigaction(SIGCHLD, &action, NULL);

    socket_path = argv[1];
    int listener = listen_at(socket_path);
    ready_path = argv[2];
    offer(true);
    puts(line);
    fflush(stdout);

    for (;;) {
        pid_t pid;
        while ((pid = waitpid(-1, &status, WNOHANG)) > 0) {
            for (int i = 0; i < MAX_CLIENTS; i++) {
                if (clients[i].pid != pid) continue;
                bool failed = !WIFEXITED(status) || WEXITSTATUS(status);
                if (!failed && now() - clients[i].since >= GOOD_SECONDS) failures = 0;
                clients[i].pid = 0;
                if (failed && ++failures >= MAX_FAILURES) off("el controlador ha fallado");
            }
        }
        struct pollfd wait[] = {{.fd = STDIN_FILENO, .events = POLLIN}, {.fd = listener, .events = POLLIN}};
        if (ppoll(wait, 2, NULL, &normal) < 0) {
            if (errno == EINTR) continue;
            off("sin espera");
        }
        if (wait[0].revents) {
            char orders[64];
            ssize_t n = read(STDIN_FILENO, orders, sizeof orders);
            if (n <= 0) off("cerrado");
            for (ssize_t i = 0; i < n; i++) {
                if (orders[i] == '0' || orders[i] == '1') offer(orders[i] == '1');
            }
        }
        if (!(wait[1].revents & POLLIN)) continue;
        int fd = accept4(listener, NULL, NULL, SOCK_CLOEXEC);
        if (fd < 0) continue;
        int slot = 0;
        while (slot < MAX_CLIENTS && clients[slot].pid) slot++;
        pid = slot < MAX_CLIENTS ? fork() : -1;
        if (pid == 0) {
            // One process per program. A crash takes that program only.
            prctl(PR_SET_PDEATHSIG, SIGKILL);
            if (getppid() == 1) _exit(0);
            signal(SIGCHLD, SIG_DFL);
            sigprocmask(SIG_SETMASK, &normal, NULL);
            close(listener);
            // The lock belongs to the open file, so a copy left here would keep it.
            if (ready >= 0) close(ready);
            int quiet = open("/dev/null", O_RDWR);
            dup2(quiet, STDIN_FILENO);
            dup2(quiet, STDOUT_FILENO);
            // Skip the exit handlers of the driver. The kernel frees it all.
            _exit(vtest_serve(fd));
        }
        if (pid > 0) clients[slot] = (struct client){pid, now()};
        close(fd);
    }
}
