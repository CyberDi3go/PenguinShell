/* Comprueba el SIGSYS sin fake_id0: 0 si la llamada no cambia ids, -EPERM si pide otro. */
#define _GNU_SOURCE
#include <stdio.h>
#include <unistd.h>
#include <errno.h>
#include <sys/types.h>
int main(void)
{
    uid_t r, e, s;
    gid_t rg, eg, sg;
    int rc, err;

    if (getresuid(&r, &e, &s) < 0 || getresgid(&rg, &eg, &sg) < 0)
	return 2;
    errno = 0; rc = setuid(r); err = errno;
    printf("nop_setuid=%d errno=%d\n", rc, err);
    errno = 0; rc = setresuid((uid_t) -1, (uid_t) -1, (uid_t) -1); err = errno;
    printf("nop_setresuid=%d errno=%d\n", rc, err);
    errno = 0; rc = setgid(rg); err = errno;
    printf("nop_setgid=%d errno=%d\n", rc, err);
    errno = 0; rc = setuid(0); err = errno;
    printf("setuid0=%d errno=%d\n", rc, err);
    errno = 0; rc = setresuid(0, 0, 0); err = errno;
    printf("setresuid0=%d errno=%d\n", rc, err);
    errno = 0; rc = setgid(0); err = errno;
    printf("setgid0=%d errno=%d\n", rc, err);
    return 0;
}
