package dev.prguard.diff;

import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GitDiff {

    private static final Pattern HUNK = Pattern.compile("^@@ -\\d+(?:,\\d+)? \\+(\\d+)(?:,(\\d+))? @@");

    private GitDiff() {}

    public static Map<String, BitSet> parse(String diffOutput) {
        Map<String, BitSet> result = new LinkedHashMap<>();
        String current = null;
        for (String line : diffOutput.split("\n", -1)) {
            if (line.startsWith("+++ b/")) {
                current = line.substring("+++ b/".length()).trim();
                result.computeIfAbsent(current, k -> new BitSet());
            } else if (line.startsWith("+++ ")) {
                current = null; // 삭제된 파일(+++ /dev/null) 등
            } else if (current != null && line.startsWith("@@")) {
                Matcher m = HUNK.matcher(line);
                if (m.find()) {
                    int start = Integer.parseInt(m.group(1));
                    int count = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
                    for (int i = 0; i < count; i++) result.get(current).set(start + i);
                }
            }
        }
        return result;
    }
}
