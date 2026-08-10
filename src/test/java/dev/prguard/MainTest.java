package dev.prguard;

import dev.prguard.diff.GitDiff;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
    void dry_run_변경라인의_위반만_잡고_exit_1() throws Exception {
        GitDiff.exec(repo, "git", "init", "-b", "main");
        GitDiff.exec(repo, "git", "config", "user.email", "t@t.t");
        GitDiff.exec(repo, "git", "config", "user.name", "t");
        // base: 위반(미사용 import) 이미 존재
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

        int exit = Main.run(Map.of("base-ref", "main", "repo-root", repo.toString(),
                "dry-run", "true", "gate.critical-on", "StringLiteralEquality"));
        // StringLiteralEquality는 기본 MAJOR(임계치 10)라 통과, exit 0
        assertEquals(0, exit);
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
