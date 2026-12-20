package top.niunaijun.blackbox.core;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

import top.niunaijun.blackbox.core.env.BEnvironment;

/** NEYA: state of the virtual root (global switch, per-app deny list, request log). Sandbox only. */
public class RootCore {

    public static File rootDir() {
        File d = new File(BEnvironment.getVirtualRoot(), "rootfs");
        d.mkdirs();
        return d;
    }

    private static File flag(String name) {
        return new File(rootDir(), name);
    }

    public static boolean isGlobalEnabled() {
        return !flag("disabled").exists();
    }

    public static void setGlobalEnabled(boolean on) {
        File f = flag("disabled");
        try {
            if (on) {
                f.delete();
            } else {
                f.createNewFile();
            }
        } catch (Exception ignored) {
        }
    }

    public static boolean isGranted(String pkg) {
        return !new File(new File(rootDir(), "deny"), pkg).exists();
    }

    public static void setGranted(String pkg, boolean granted) {
        File dir = new File(rootDir(), "deny");
        dir.mkdirs();
        File f = new File(dir, pkg);
        try {
            if (granted) {
                f.delete();
            } else {
                f.createNewFile();
            }
        } catch (Exception ignored) {
        }
    }

    /** Lines look like: epochSeconds|package|GRANTED or DENIED|command */
    public static List<String> readLog() {
        List<String> out = new ArrayList<>();
        File f = flag("su.log");
        if (!f.exists()) return out;
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line = r.readLine()) != null) {
                out.add(line);
                if (out.size() > 2000) out.remove(0);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void clearLog() {
        flag("su.log").delete();
    }
}
