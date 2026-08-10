package dev.prguard.diff;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class GitDiffExecTest {

    @TempDir Path repo;

    private void git(String... args) {
        String[] cmd = new String[args.length + 1];
        cmd[0] = "git";
        System.arraycopy(args, 0, cmd, 1, args.length);
        GitDiff.exec(repo, cmd);
    }

    @Test
    void 실제_git_리포에서_변경_라인_추출() throws Exception {
        git("init", "-b", "main");
        git("config", "user.email", "t@t.t");
        git("config", "user.name", "t");
        Files.writeString(repo.resolve("A.java"), "class A {\n}\n");
        git("add", ".");
        git("commit", "-m", "base");
        // 2번째 라인에 필드 삽입
        Files.writeString(repo.resolve("A.java"), "class A {\n    int x;\n}\n");
        git("commit", "-am", "change");

        Map<String, BitSet> r = GitDiff.changedLines(repo, "HEAD~1");
        assertTrue(r.get("A.java").get(2));
        assertFalse(r.get("A.java").get(1));
    }

    @Test
    void rename된_파일의_변경_라인_포함() throws Exception {
        git("init", "-b", "main");
        git("config", "user.email", "t@t.t");
        git("config", "user.name", "t");
        StringBuilder sb = new StringBuilder("class Old {\n");
        for (int i = 0; i < 60; i++) sb.append("    int f").append(i).append(";\n");
        sb.append("}\n");
        Files.writeString(repo.resolve("Old.java"), sb.toString());
        git("add", ".");
        git("commit", "-m", "base");

        git("mv", "Old.java", "New.java");
        String modified = sb.toString().replace("int f5;", "int f5 = 1;");
        Files.writeString(repo.resolve("New.java"), modified);
        git("add", "New.java");
        git("commit", "-m", "rename and edit");

        Map<String, BitSet> r = GitDiff.changedLines(repo, "HEAD~1");
        assertTrue(r.containsKey("New.java"), "rename된 새 경로가 changedLines에 포함되어야 함: " + r.keySet());
        assertTrue(r.get("New.java").get(7), "rename 후 수정된 라인(7번째, f5)이 포함되어야 함");
    }

    @Test
    void exec_실패시_stderr_포함_예외() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
            () -> GitDiff.exec(repo, "git", "diff", "--invalid"));
        assertTrue(ex.getMessage().contains("error:"),
            "stderr should be included in exception message: " + ex.getMessage());
    }
}
