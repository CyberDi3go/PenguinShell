// SPDX-License-Identifier: GPL-3.0-or-later
#define _GNU_SOURCE
#include <sys/socket.h>

// Android arm64 supports accept4. A zero flags argument keeps accept() semantics.
int accept(int fd, struct sockaddr *addr, socklen_t *length) {
    return accept4(fd, addr, length, 0);
}
