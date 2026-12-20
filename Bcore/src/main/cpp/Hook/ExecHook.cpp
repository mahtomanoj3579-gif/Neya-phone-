// NEYA: makes exec() of virtual paths (e.g. /system/xbin/su) work inside the sandbox,
// and puts the virtual root tools first in PATH for child processes.
#include "ExecHook.h"
#include "IO.h"
#include "Log.h"
#include "xdl.h"
#include "Dobby/dobby.h"
#include <cstring>
#include <cstdio>
#include <unistd.h>

static int (*orig_execve)(const char *path, char *const argv[], char *const envp[]) = nullptr;

static int new_execve(const char *path, char *const argv[], char *const envp[]) {
    if (path == nullptr || path[0] != '/') {
        return orig_execve(path, argv, envp);
    }
    const char *suProbe = IO::redirectPath("/system/xbin/su");
    bool rooted = suProbe != nullptr && strcmp(suProbe, "/system/xbin/su") != 0;
    if (!rooted) {
        return orig_execve(path, argv, envp);
    }

    const char *real = IO::redirectPath(path);
    if (real == nullptr) real = path;

    // directory that holds the virtual su and its helper tools
    char dir[1024];
    snprintf(dir, sizeof(dir), "%s", suProbe);
    char *slash = strrchr(dir, '/');
    if (slash) *slash = '\0';

    char *newenv[1024];
    char pathbuf[4096];
    int n = 0;
    bool found = false;
    for (int i = 0; envp != nullptr && envp[i] != nullptr && n < 1000; ++i) {
        if (strncmp(envp[i], "PATH=", 5) == 0) {
            snprintf(pathbuf, sizeof(pathbuf), "PATH=%s:%s", dir, envp[i] + 5);
            newenv[n++] = pathbuf;
            found = true;
        } else {
            newenv[n++] = envp[i];
        }
    }
    if (!found) {
        snprintf(pathbuf, sizeof(pathbuf), "PATH=%s:/system/bin:/system/xbin", dir);
        newenv[n++] = pathbuf;
    }
    newenv[n] = nullptr;
    return orig_execve(real, argv, newenv);
}

void ExecHook::init() {
    void *handle = xdl_open("libc.so", XDL_DEFAULT);
    if (!handle) {
        ALOGE("ExecHook: cannot open libc");
        return;
    }
    void *target = xdl_dsym(handle, "execve", nullptr);
    if (target) {
        if (DobbyHook(target, (void *) new_execve, (void **) &orig_execve) == 0) {
            ALOGD("ExecHook: execve hooked");
        } else {
            ALOGE("ExecHook: DobbyHook failed");
        }
    }
    xdl_close(handle);
}
