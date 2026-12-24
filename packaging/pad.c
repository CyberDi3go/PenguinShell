// SPDX-License-Identifier: GPL-3.0-or-later
// Game controllers for the programs of the private Xfce session.
//
// Android does not let an app read /dev/input or create devices, so the app
// offers one Unix socket per controller as /dev/input/eventN. This library
// connects to it when a program opens that path and answers the questions that
// the kernel would answer for a real controller. Everything else goes to libc
// untouched. The descriptor is the socket itself, so read, write, poll, dup and
// fork need no help and there is no table to keep.
//
// It takes the place of ps-accept.so in the desktop only, and keeps its job.
#define _GNU_SOURCE
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <stdarg.h>
#include <stddef.h>
#include <stdint.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/syscall.h>
#include <sys/sysmacros.h>
#include <sys/un.h>
#include <unistd.h>

#define EXPORT __attribute__((visibility("default")))
#define PADS 4
// Messages to the app that evdev does not have. See PadServer.kt.
#define EV_EFFECT 0x7f01
#define EV_LENGTH 0x7f02

// Android arm64 supports accept4. A zero flags argument keeps accept() semantics.
EXPORT int accept(int fd, struct sockaddr *addr, socklen_t *length) {
    return accept4(fd, addr, length, 0);
}

static int number(const char *name) {
    static const char prefix[] = "/dev/input/event";
    if (!name || strncmp(name, prefix, sizeof prefix - 1)) return -1;
    name += sizeof prefix - 1;
    return name[0] >= '0' && name[0] < '0' + PADS && !name[1] ? name[0] - '0' : -1;
}

// Which controller this descriptor is, or -1. The kernel keeps the answer.
static int pad(int fd) {
    struct sockaddr_un peer;
    socklen_t size = sizeof peer;
    int saved = errno, found = -1;
    memset(&peer, 0, sizeof peer);
    if (!getpeername(fd, (struct sockaddr *)&peer, &size) && peer.sun_family == AF_UNIX) {
        char path[sizeof peer.sun_path + 1];
        memcpy(path, peer.sun_path, sizeof peer.sun_path);
        path[sizeof peer.sun_path] = 0;
        // The name may be the one inside Debian or the one Android knows.
        size_t n = strlen(path);
        if (n > 13 && !memcmp(path + n - 13, "/input/event", 12) &&
            path[n-1] >= '0' && path[n-1] < '0' + PADS) found = path[n-1] - '0';
    }
    errno = saved;
    return found;
}

static int join(int n, int flags) {
    struct sockaddr_un to = {.sun_family = AF_UNIX};
    int type = SOCK_STREAM | (flags & O_CLOEXEC ? SOCK_CLOEXEC : 0) | (flags & O_NONBLOCK ? SOCK_NONBLOCK : 0);
    int fd = socket(AF_UNIX, type, 0);
    if (fd < 0) return -1;
    memcpy(to.sun_path, "/dev/input/event", 16);
    to.sun_path[16] = (char)('0' + n);
    if (!connect(fd, (struct sockaddr *)&to, sizeof to)) return fd;
    close(fd);
    errno = ENODEV;
    return -1;
}

#define NEXT(name) \
    static __typeof__(&name) next; \
    if (!next) next = (__typeof__(&name))dlsym(RTLD_NEXT, #name)
#define WITH_MODE(flags) \
    mode_t mode = 0; \
    if ((flags) & O_CREAT || ((flags) & O_TMPFILE) == O_TMPFILE) { \
        va_list rest; va_start(rest, flags); mode = va_arg(rest, mode_t); va_end(rest); \
    }

#define OPEN(name) \
    EXPORT int name(const char *path, int flags, ...) { \
        WITH_MODE(flags) \
        int n = number(path); \
        if (n >= 0) return join(n, flags); \
        NEXT(name); \
        return next ? next(path, flags, mode) : (int)syscall(SYS_openat, AT_FDCWD, path, flags, mode); \
    }
#define OPENAT(name) \
    EXPORT int name(int dir, const char *path, int flags, ...) { \
        WITH_MODE(flags) \
        int n = number(path); \
        if (n >= 0) return join(n, flags); \
        NEXT(name); \
        return next ? next(dir, path, flags, mode) : (int)syscall(SYS_openat, dir, path, flags, mode); \
    }
OPEN(open)
OPEN(open64)
OPENAT(openat)
OPENAT(openat64)

// What programs built with _FORTIFY_SOURCE call when there is no mode.
int __open_2(const char *, int);
int __open64_2(const char *, int);
#define OPEN_2(name) \
    EXPORT int name(const char *path, int flags) { \
        int n = number(path); \
        if (n >= 0) return join(n, flags); \
        NEXT(name); \
        return next ? next(path, flags) : (int)syscall(SYS_openat, AT_FDCWD, path, flags, 0); \
    }
OPEN_2(__open_2)
OPEN_2(__open64_2)

// Programs tell two controllers apart by their device number.
static void as_device(int n, mode_t *mode, dev_t *device) {
    *mode = S_IFCHR | 0600;
    *device = makedev(13, 64 + n);
}
#define STAT(name, type) \
    EXPORT int name(const char *path, struct type *out) { \
        NEXT(name); \
        if (!next) { errno = ENOSYS; return -1; } \
        int result = next(path, out); \
        if (!result && S_ISSOCK(out->st_mode)) { \
            int n = number(path); \
            if (n >= 0) as_device(n, &out->st_mode, &out->st_rdev); \
        } \
        return result; \
    }
#define FSTAT(name, type) \
    EXPORT int name(int fd, struct type *out) { \
        NEXT(name); \
        if (!next) { errno = ENOSYS; return -1; } \
        int result = next(fd, out); \
        if (!result && S_ISSOCK(out->st_mode)) { \
            int n = pad(fd); \
            if (n >= 0) as_device(n, &out->st_mode, &out->st_rdev); \
        } \
        return result; \
    }
STAT(stat, stat)
STAT(stat64, stat64)
FSTAT(fstat, stat)
FSTAT(fstat64, stat64)

// The same layout as the Xbox 360 controller of the kernel, which every game
// knows. PadState.kt sends the values.
static const uint16_t keys[] = {BTN_A, BTN_B, BTN_X, BTN_Y, BTN_TL, BTN_TR, BTN_SELECT, BTN_START,
                                BTN_MODE, BTN_THUMBL, BTN_THUMBR};
static const uint16_t axes[] = {ABS_X, ABS_Y, ABS_Z, ABS_RX, ABS_RY, ABS_RZ, ABS_HAT0X, ABS_HAT0Y};

static int answer(void *to, size_t room, const void *from, size_t size) {
    if (size > room) size = room;
    memcpy(to, from, size);
    return (int)size;
}
static int bits(void *to, size_t room, const uint16_t *codes, size_t count) {
    uint8_t set[KEY_CNT / 8] = {0};
    for (size_t i = 0; i < count; i++) set[codes[i] / 8] |= (uint8_t)(1u << codes[i] % 8);
    return answer(to, room, set, sizeof set);
}
static int tell(int fd, uint16_t type, uint16_t code, int32_t value) {
    struct input_event e = {.type = type, .code = code, .value = value};
    ssize_t n;
    do n = send(fd, &e, sizeof e, MSG_NOSIGNAL); while (n < 0 && errno == EINTR);
    if (n == (ssize_t)sizeof e) return 0;
    errno = ENODEV;
    return -1;
}
static int upload(int fd, struct ff_effect *e) {
    if (e->type != FF_RUMBLE || e->id >= 16) { errno = EINVAL; return -1; }
    // One slot is enough: controllers have a single pair of motors.
    if (e->id < 0) e->id = 0;
    int32_t power = (int32_t)((uint32_t)e->u.rumble.strong_magnitude << 16 | e->u.rumble.weak_magnitude);
    return tell(fd, EV_LENGTH, (uint16_t)e->id, e->replay.length) ||
           tell(fd, EV_EFFECT, (uint16_t)e->id, power) ? -1 : 0;
}

static int question(int fd, unsigned long request, void *arg) {
    static const char name[] = "Microsoft X-Box 360 pad";
    size_t room = _IOC_SIZE(request);
    unsigned nr = _IOC_NR(request);
    if (_IOC_DIR(request) == _IOC_READ) {
        if (nr == _IOC_NR(EVIOCGVERSION)) { *(int *)arg = EV_VERSION; return 0; }
        if (nr == _IOC_NR(EVIOCGID)) {
            struct input_id id = {BUS_USB, 0x045e, 0x028e, 0x0114};
            answer(arg, room, &id, sizeof id);
            return 0;
        }
        if (nr == _IOC_NR(EVIOCGEFFECTS)) { *(int *)arg = 16; return 0; }
        if (nr == _IOC_NR(EVIOCGNAME(0))) return answer(arg, room, name, sizeof name);
        // Held buttons arrive as events right after the connection.
        if (nr == _IOC_NR(EVIOCGPROP(0)) || nr == _IOC_NR(EVIOCGKEY(0)) || nr == _IOC_NR(EVIOCGLED(0)) ||
            nr == _IOC_NR(EVIOCGSW(0))) {
            memset(arg, 0, room);
            return (int)room;
        }
        if (nr >= 0x20 && nr < 0x20 + EV_CNT) {
            static const uint16_t types[] = {EV_SYN, EV_KEY, EV_ABS, EV_FF}, motors[] = {FF_RUMBLE};
            memset(arg, 0, room);
            switch (nr - 0x20) {
                case 0: return bits(arg, room, types, 4);
                case EV_KEY: return bits(arg, room, keys, sizeof keys / sizeof *keys);
                case EV_ABS: return bits(arg, room, axes, sizeof axes / sizeof *axes);
                case EV_FF: return bits(arg, room, motors, 1);
                default: return (int)room;
            }
        }
        if (nr >= 0x40 && nr < 0x40 + ABS_CNT) {
            struct input_absinfo info = {0};
            switch (nr - 0x40) {
                case ABS_X: case ABS_Y: case ABS_RX: case ABS_RY:
                    info.minimum = -32768; info.maximum = 32767; info.fuzz = 16; info.flat = 128; break;
                case ABS_Z: case ABS_RZ: info.maximum = 255; break;
                case ABS_HAT0X: case ABS_HAT0Y: info.minimum = -1; info.maximum = 1; break;
                default: errno = EINVAL; return -1;
            }
            answer(arg, room, &info, sizeof info);
            return 0;
        }
        if (nr == _IOC_NR(EVIOCGPHYS(0)) || nr == _IOC_NR(EVIOCGUNIQ(0))) { errno = ENOENT; return -1; }
    } else if (_IOC_DIR(request) == _IOC_WRITE) {
        if (nr == _IOC_NR(EVIOCSFF) && room == sizeof(struct ff_effect)) return upload(fd, arg);
        if (nr == _IOC_NR(EVIOCRMFF)) return tell(fd, EV_FF, (uint16_t)(uintptr_t)arg, 0);
        if (nr == _IOC_NR(EVIOCGRAB) || nr == _IOC_NR(EVIOCSCLOCKID)) return 0;
    }
    errno = EINVAL;
    return -1;
}

EXPORT int ioctl(int fd, unsigned long request, ...) {
    va_list rest;
    va_start(rest, request);
    void *arg = va_arg(rest, void *);
    va_end(rest);
    // Every question about input has this letter. Nothing else is looked at.
    if (_IOC_TYPE(request) == 'E' && pad(fd) >= 0) return question(fd, request, arg);
    return (int)syscall(SYS_ioctl, fd, request, arg);
}

// The sound server and its programs introduce themselves with a user number.
// Inside PRoot that number is not the one of the app, so the kernel refuses the
// message and the connection ends. Send the real one instead. Only after such a
// refusal, and only for that part of the message.
EXPORT ssize_t sendmsg(int fd, const struct msghdr *message, int flags) {
    NEXT(sendmsg);
    if (!next) { errno = ENOSYS; return -1; }
    ssize_t n = next(fd, message, flags);
    if (n >= 0 || errno != EPERM || !message->msg_control) return n;
    _Alignas(struct cmsghdr) char control[256];
    struct msghdr copy = *message;
    if (copy.msg_controllen > sizeof control) { errno = EPERM; return -1; }
    memcpy(control, message->msg_control, copy.msg_controllen);
    copy.msg_control = control;
    for (struct cmsghdr *part = CMSG_FIRSTHDR(&copy); part; part = CMSG_NXTHDR(&copy, part)) {
        if (part->cmsg_level != SOL_SOCKET || part->cmsg_type != SCM_CREDENTIALS ||
            part->cmsg_len < CMSG_LEN(sizeof(struct ucred))) continue;
        int pair[2];
        struct ucred mine;
        socklen_t size = sizeof mine;
        if (socketpair(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0, pair)) break;
        int known = !getsockopt(pair[0], SOL_SOCKET, SO_PEERCRED, &mine, &size);
        close(pair[0]);
        close(pair[1]);
        if (!known) break;
        memcpy(CMSG_DATA(part), &mine, sizeof mine);
        return next(fd, &copy, flags);
    }
    errno = EPERM;
    return -1;
}
