package com.fivedlink.app;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bounded card checks triggered by a capture event. */
final class CaptureRecovery {
    private static final int SETTLE_MS = 500;
    private static final int RAW_SETTLE_MS = 200;
    private static final int RETRY_MS = 900;
    private static final int MAX_CHECKS = 3;
    private static final int UNRESOLVED_QUIET_MS = 1500;
    private final Set<String> pendingRaw = new HashSet<>();
    private boolean unresolved;
    private long nextCheck;
    private int checksLeft;
    private long lastUnresolvedEvent = -UNRESOLVED_QUIET_MS;

    void request(long now, String path) {
        if (path.isEmpty()) {
            boolean sameBurst = now - lastUnresolvedEvent < UNRESOLVED_QUIET_MS;
            lastUnresolvedEvent = now;
            if (sameBurst && !isPending()) {
                return;
            }
        }
        boolean raw = isRaw(path);
        if (raw) {
            pendingRaw.add(stem(path));
        } else {
            unresolved = true;
        }
        if (checksLeft == 0) {
            checksLeft = MAX_CHECKS;
            nextCheck = now + (raw ? RAW_SETTLE_MS : SETTLE_MS);
        }
    }

    void receivedJpeg(String path) {
        if (pendingRaw.remove(stem(path)) && pendingRaw.isEmpty() && !unresolved) {
            completeCheck(0, false);
        }
    }

    boolean isPending() {
        return checksLeft > 0;
    }

    boolean isDue(long now) {
        return checksLeft > 0 && now >= nextCheck;
    }

    int eventWait(long now, int idleWait) {
        return checksLeft == 0 ? idleWait : (int) Math.max(1, Math.min(idleWait, nextCheck - now));
    }

    boolean isLastCheck() {
        return checksLeft == 1;
    }

    void completeCheck(long now, boolean retry) {
        if (retry && checksLeft > 1) {
            checksLeft--;
            nextCheck = now + RETRY_MS;
        } else {
            checksLeft = 0;
            pendingRaw.clear();
            unresolved = false;
        }
    }

    static boolean isRaw(String path) {
        return path.length() >= 4 && path.regionMatches(true, path.length() - 4, ".cr2", 0, 4);
    }

    static boolean hasJpegCompanion(String rawPath, Set<String> paths) {
        String prefix = rawPath.substring(0, rawPath.length() - 4);
        return paths.contains(prefix + ".JPG") || paths.contains(prefix + ".JPEG")
                || paths.contains(prefix + ".jpg") || paths.contains(prefix + ".jpeg");
    }

    /** Returned paths retain the caller's order. Prefer a real JPEG from the same folder and shot. */
    static List<String> candidates(String[] paths, Set<String> seen) {
        Set<String> jpegStems = new HashSet<>();
        for (String path : paths) {
            if (!isRaw(path)) {
                jpegStems.add(stem(path));
            }
        }
        List<String> newPhotos = new ArrayList<>();
        for (String path : paths) {
            if (!seen.contains(path) && (!isRaw(path) || !jpegStems.contains(stem(path)))) {
                newPhotos.add(path);
            }
        }
        return newPhotos;
    }

    static String stem(String path) {
        int extension = path.lastIndexOf('.');
        return path.substring(0, extension < 0 ? path.length() : extension).toLowerCase(Locale.ROOT);
    }
}
