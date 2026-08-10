package dev.prguard.diff;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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

    public static Map<String, BitSet> changedLines(Path repoRoot, String baseRef) {
        return parse(exec(repoRoot, "git", "-c", "core.quotePath=false", "diff",
                "--src-prefix=a/", "--dst-prefix=b/", "--no-ext-diff",
                "-U0", "--no-color", "--diff-filter=ACMR",
                baseRef + "...HEAD", "--", "*.java"));
    }

    public static String exec(Path dir, String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).directory(dir.toFile()).start();
            var outF = CompletableFuture.supplyAsync(() -> readAll(p.getInputStream()));
            var errF = CompletableFuture.supplyAsync(() -> readAll(p.getErrorStream()));
            if (!p.waitFor(120, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IllegalStateException("timeout: " + String.join(" ", cmd));
            }
            String out = outF.get(10, TimeUnit.SECONDS);
            String err = errF.get(10, TimeUnit.SECONDS);
            if (p.exitValue() != 0) {
                throw new IllegalStateException(String.join(" ", cmd) + " 실패(exit " + p.exitValue() + "): " + err);
            }
            return out;
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("명령 실행 실패: " + String.join(" ", cmd), e);
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException("명령 실행 실패: " + String.join(" ", cmd), e);
        }
    }

    private static String readAll(java.io.InputStream is) {
        try {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
