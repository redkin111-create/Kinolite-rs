package org.kinolite.probe;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded persistent snapshot; caller owns a separate store per account or diagnostic mode. */
final class ResumeHistory {
    static final int LIMIT = 100;
    static final int MAX_SNAPSHOT = 80000;
    private final LinkedHashMap<String, Long> positions = new LinkedHashMap<>();
    private static String part(String id) {
        if (id == null || id.trim().isEmpty()) return null;
        byte[] bytes = id.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 256) return null;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    private static String key(String series, String episode) {
        String a = part(series), b = part(episode);
        return a == null || b == null ? null : a + "." + b;
    }
    long get(String series, String episode) {
        String k = key(series, episode);
        return k == null ? 0 : positions.getOrDefault(k, 0L);
    }
    void save(String series, String episode, long position, long duration, boolean ended, boolean live) {
        String k = key(series, episode);
        if (k == null || live) return;
        put(k, PlaybackOrder.resumePosition(position, duration, ended, false));
    }
    private void put(String k, long position) {
        positions.remove(k);
        if (position <= 0) return;
        positions.put(k, position);
        while (positions.size() > LIMIT) positions.remove(positions.keySet().iterator().next());
    }
    String encode() {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Long> e : positions.entrySet())
            out.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        return out.toString();
    }
    static ResumeHistory decode(String raw) {
        ResumeHistory result = new ResumeHistory();
        if (raw == null || raw.length() > MAX_SNAPSHOT) return result;
        for (String line : raw.split("\n")) {
            int sep = line.indexOf('=');
            if (sep <= 0 || sep == line.length()-1) continue;
            String k = line.substring(0, sep);
            if (!k.matches("[A-Za-z0-9_-]{1,342}\\.[A-Za-z0-9_-]{1,342}")) continue;
            try {
                long position = Long.parseLong(line.substring(sep+1));
                if (position > 0) result.put(k, position);
            } catch (NumberFormatException ignored) { /* corrupted row */ }
        }
        return result;
    }
}
