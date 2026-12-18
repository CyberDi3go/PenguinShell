// SPDX-License-Identifier: GPL-3.0-or-later
#include <stdio.h>
#include <unistd.h>
#include <errno.h>
#include <stdatomic.h>
#include <stdint.h>

// Only for the non-privileged D-Bus session in PRoot. Read the actual process
// credentials from the kernel. Never infer identity from user-controlled env.
static _Atomic uint64_t ids;
static uint64_t current_ids(void) {
    int saved = errno;
    uint64_t value = atomic_load(&ids);
    if (!value) {
        char line[256];
        unsigned u = 0, g = 0, eu = 0, eg = 0;
        FILE *in = fopen("/proc/self/status", "re");
        if (!in) _exit(125);
        while (fgets(line, sizeof line, in)) {
            if (sscanf(line,"Uid: %u %u",&u,&eu) == 2) continue;
            if (sscanf(line,"Gid: %u %u",&g,&eg) == 2) break;
        }
        fclose(in);
        if (u < 10000 || g < 10000 || u != eu || g != eg) _exit(125);
        value = ((uint64_t)u << 32) | g;
        atomic_store(&ids, value);
    }
    errno = saved;
    return value;
}
uid_t getuid(void) { return current_ids() >> 32; }
uid_t geteuid(void) { return getuid(); }
gid_t getgid(void) { return (gid_t)current_ids(); }
gid_t getegid(void) { return getgid(); }
