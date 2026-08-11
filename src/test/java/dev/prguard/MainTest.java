package dev.prguard;

import dev.prguard.diff.GitDiff;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class MainTest {

    @TempDir Path repo;

    @Test
    void parseArgs는_키값과_플래그를_구분() {
        Map<String, String> a = Main.parseArgs(new String[]{"--base-ref", "origin/main", "--dry-run"});
        assertEquals("origin/main", a.get("base-ref"));
        assertEquals("true", a.get("dry-run"));
    }

    @Test
    void dry_run_출력에는_변경라인의_위반만_포함되고_미변경_파일은_제외() throws Exception {
        GitDiff.exec(repo, "git", "init", "-b", "main");
        GitDiff.exec(repo, "git", "config", "user.email", "t@t.t");
        GitDiff.exec(repo, "git", "config", "user.name", "t");
        // base: 위반(미사용 import) 이미 존재 — 이번 PR에서 건드리지 않음
        Files.writeString(repo.resolve("Old.java"), """
                import java.util.List;

                public class Old {
                }
                """);
        GitDiff.exec(repo, "git", "add", ".");
        GitDiff.exec(repo, "git", "commit", "-m", "base");
        // PR: 새 파일에 문자열 == 비교 위반 추가
        Files.writeString(repo.resolve("New.java"), """
                public class New {
                    boolean f(String a) {
                        if (a == "x") {
                            return true;
                        }
                        return false;
                    }
                }
                """);
        GitDiff.exec(repo, "git", "checkout", "-b", "pr");
        GitDiff.exec(repo, "git", "add", ".");
        GitDiff.exec(repo, "git", "commit", "-m", "pr");

        PrintStream originalOut = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        int exit;
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            exit = Main.run(Map.of("base-ref", "main", "repo-root", repo.toString(), "dry-run", "true"));
        } finally {
            System.setOut(originalOut);
        }
        String output = captured.toString(StandardCharsets.UTF_8);
        // PMD 8개 카테고리 전체 활성화로 New.java가 MAJOR 10건을 초과해 게이트 실패(exit 1).
        // 이 테스트의 검증 대상은 게이트 pass/fail(QualityGateTest가 별도로 커버)이 아니라
        // "변경 라인의 위반만 출력에 포함되는지"이므로 exit 값은 실제 검출 결과를 그대로 반영한다.
        assertEquals(1, exit);
        assertTrue(output.contains("New.java"), "변경된 New.java의 위반은 출력에 포함되어야 함: " + output);
        assertFalse(output.contains("Old.java"), "변경되지 않은 Old.java는 출력에서 제외되어야 함: " + output);
    }

    @Test
    void 변경_없으면_exit_0() throws Exception {
        GitDiff.exec(repo, "git", "init", "-b", "main");
        GitDiff.exec(repo, "git", "config", "user.email", "t@t.t");
        GitDiff.exec(repo, "git", "config", "user.name", "t");
        Files.writeString(repo.resolve("A.java"), "public class A {\n}\n");
        GitDiff.exec(repo, "git", "add", ".");
        GitDiff.exec(repo, "git", "commit", "-m", "base");
        int exit = Main.run(Map.of("base-ref", "HEAD", "repo-root", repo.toString(), "dry-run", "true"));
        assertEquals(0, exit);
    }
}
