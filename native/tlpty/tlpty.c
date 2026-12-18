/*
 * libtlpty.so — pty propio de Terminal Launcher FULL (PLAN-2.0.md §2 y §7).
 * Copyright (C) 2026 Terminal Launcher contributors. Licencia: GPL-3.0-or-later.
 *
 * Implementa por JNI la API io.github.cyberdi3go.penguinshell.full.pty.TlPty:
 *   spawn(path, argv, envp, cwd, rows, cols) -> int[]{masterFd, pid}
 *   resize(fd, rows, cols), waitFor(pid) -> int, signal(pid, sig), close(fd)
 *   echoOn(fd) -> 1 eco encendido, 0 apagado, -1 error (tcgetattr sobre el maestro)
 * Sin red: no usa socket/bind/listen/accept ni nada parecido.
 */
#define _GNU_SOURCE
#include <jni.h>
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <termios.h>
#include <unistd.h>
#include <dirent.h>
#include <sys/ioctl.h>
#include <sys/types.h>
#include <sys/wait.h>

static void throw_io(JNIEnv *env, const char *what, int err) {
    char msg[256];
    snprintf(msg, sizeof msg, "%s: %s", what, strerror(err));
    jclass cls = (*env)->FindClass(env, "java/io/IOException");
    if (cls != NULL) (*env)->ThrowNew(env, cls, msg);
}

static void free_strv(char **v) {
    if (v == NULL) return;
    for (char **p = v; *p != NULL; p++) free(*p);
    free(v);
}

/* Copia un String[] de Java a un char*[] terminado en NULL (antes del fork). */
static char **to_strv(JNIEnv *env, jobjectArray arr) {
    jsize n = arr ? (*env)->GetArrayLength(env, arr) : 0;
    char **v = calloc((size_t)n + 1, sizeof(char *));
    if (v == NULL) return NULL;
    for (jsize i = 0; i < n; i++) {
        jstring s = (jstring)(*env)->GetObjectArrayElement(env, arr, i);
        if (s == NULL) { free_strv(v); return NULL; }
        const char *c = (*env)->GetStringUTFChars(env, s, NULL);
        if (c == NULL) { (*env)->DeleteLocalRef(env, s); free_strv(v); return NULL; }
        v[i] = strdup(c);
        (*env)->ReleaseStringUTFChars(env, s, c);
        (*env)->DeleteLocalRef(env, s);
        if (v[i] == NULL) { free_strv(v); return NULL; }
    }
    return v;
}

static char *to_str(JNIEnv *env, jstring s) {
    if (s == NULL) return NULL;
    const char *c = (*env)->GetStringUTFChars(env, s, NULL);
    if (c == NULL) return NULL;
    char *r = strdup(c);
    (*env)->ReleaseStringUTFChars(env, s, c);
    return r;
}

/* Hijo: solo llamadas async-signal-safe. Si algo falla, manda errno por la tubería y sale. */
static void child(const char *slave, int errpipe, int rows, int cols,
                  const char *path, char **argv, char **envp, const char *cwd) {
    int err;
    sigset_t all;
    sigemptyset(&all);
    sigprocmask(SIG_SETMASK, &all, NULL);          /* ART bloquea algunas señales */
    for (int s = 1; s < NSIG; s++) signal(s, SIG_DFL);

    if (setsid() < 0) goto fail;
    int fd = open(slave, O_RDWR);                   /* sin O_NOCTTY: pasa a ser la terminal */
    if (fd < 0) goto fail;
    if (ioctl(fd, TIOCSCTTY, 0) < 0) goto fail;
    struct winsize ws = { .ws_row = (unsigned short)rows, .ws_col = (unsigned short)cols };
    ioctl(fd, TIOCSWINSZ, &ws);
    if (dup2(fd, 0) < 0 || dup2(fd, 1) < 0 || dup2(fd, 2) < 0) goto fail;
    if (fd > 2) close(fd);

    /* Cierra todo lo heredado salvo 0-2 y la tubería de error (que es O_CLOEXEC). */
    for (int i = 3; i < 1024; i++) if (i != errpipe) close(i);

    if (cwd != NULL && cwd[0] != '\0' && chdir(cwd) < 0) goto fail;
    execve(path, argv, envp);
fail:
    err = errno;
    (void)!write(errpipe, &err, sizeof err);
    _exit(127);
}

JNIEXPORT jintArray JNICALL
Java_io_github_cyberdi3go_penguinshell_full_pty_TlPty_spawn(JNIEnv *env, jclass clazz,
        jstring jpath, jobjectArray jargv, jobjectArray jenvp, jstring jcwd, jint rows, jint cols) {
    (void)clazz;
    jintArray result = NULL;
    int master = -1, pipefd[2] = { -1, -1 };
    char slave[128];
    char *path = to_str(env, jpath), *cwd = to_str(env, jcwd);
    char **argv = to_strv(env, jargv), **envp = to_strv(env, jenvp);
    if (path == NULL || argv == NULL || envp == NULL) {
        if (!(*env)->ExceptionCheck(env)) throw_io(env, "spawn: bad arguments", EINVAL);
        goto out;
    }

    master = posix_openpt(O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (master < 0) { throw_io(env, "posix_openpt", errno); goto out; }
    if (grantpt(master) < 0) { throw_io(env, "grantpt", errno); goto out; }
    if (unlockpt(master) < 0) { throw_io(env, "unlockpt", errno); goto out; }
    if (ptsname_r(master, slave, sizeof slave) != 0) { throw_io(env, "ptsname_r", errno); goto out; }

    /* UTF-8 en la entrada y tamaño inicial. */
    struct termios tio;
    if (tcgetattr(master, &tio) == 0) { tio.c_iflag |= IUTF8; tcsetattr(master, TCSANOW, &tio); }
    struct winsize ws = { .ws_row = (unsigned short)rows, .ws_col = (unsigned short)cols };
    ioctl(master, TIOCSWINSZ, &ws);

    if (pipe2(pipefd, O_CLOEXEC) < 0) { throw_io(env, "pipe2", errno); goto out; }

    pid_t pid = fork();
    if (pid < 0) { throw_io(env, "fork", errno); goto out; }
    if (pid == 0) child(slave, pipefd[1], rows, cols, path, argv, envp, cwd);

    close(pipefd[1]); pipefd[1] = -1;
    int child_err = 0;
    ssize_t n;
    do { n = read(pipefd[0], &child_err, sizeof child_err); } while (n < 0 && errno == EINTR);
    if (n == (ssize_t)sizeof child_err) {           /* execve no llegó a ejecutarse */
        int st;
        while (waitpid(pid, &st, 0) < 0 && errno == EINTR) {}
        throw_io(env, "spawn (child)", child_err);
        goto out;
    }

    result = (*env)->NewIntArray(env, 2);
    if (result != NULL) {
        jint v[2] = { master, (jint)pid };
        (*env)->SetIntArrayRegion(env, result, 0, 2, v);
        master = -1;                                /* ahora es de Kotlin */
    }
out:
    if (pipefd[0] >= 0) close(pipefd[0]);
    if (pipefd[1] >= 0) close(pipefd[1]);
    if (master >= 0) close(master);
    free(path); free(cwd); free_strv(argv); free_strv(envp);
    return result;
}

JNIEXPORT void JNICALL
Java_io_github_cyberdi3go_penguinshell_full_pty_TlPty_resize(JNIEnv *env, jclass clazz,
        jint fd, jint rows, jint cols) {
    (void)clazz;
    struct winsize ws = { .ws_row = (unsigned short)rows, .ws_col = (unsigned short)cols };
    if (ioctl(fd, TIOCSWINSZ, &ws) < 0) throw_io(env, "TIOCSWINSZ", errno);
}

JNIEXPORT jint JNICALL
Java_io_github_cyberdi3go_penguinshell_full_pty_TlPty_waitFor(JNIEnv *env, jclass clazz, jint pid) {
    (void)env; (void)clazz;
    int st;
    for (;;) {
        pid_t r = waitpid(pid, &st, 0);
        if (r == pid) break;
        if (r < 0 && errno == EINTR) continue;
        return -1;                                  /* no es hijo nuestro o ya recogido */
    }
    if (WIFEXITED(st)) return WEXITSTATUS(st);
    if (WIFSIGNALED(st)) return 128 + WTERMSIG(st);
    return -1;
}

JNIEXPORT void JNICALL
Java_io_github_cyberdi3go_penguinshell_full_pty_TlPty_signal(JNIEnv *env, jclass clazz, jint pid, jint sig) {
    (void)env; (void)clazz;
    if (pid > 0) kill(-pid, sig);                   /* al grupo entero (setsid => pgid == pid) */
}

JNIEXPORT void JNICALL
Java_io_github_cyberdi3go_penguinshell_full_pty_TlPty_close(JNIEnv *env, jclass clazz, jint fd) {
    (void)env; (void)clazz;
    if (fd >= 0) close(fd);
}

JNIEXPORT jint JNICALL
Java_io_github_cyberdi3go_penguinshell_full_pty_TlPty_echoOn(JNIEnv *env, jclass clazz, jint fd) {
    (void)env; (void)clazz;
    struct termios t;
    if (fd < 0 || tcgetattr(fd, &t) != 0) return -1;
    return (t.c_lflag & ECHO) ? 1 : 0;
}
