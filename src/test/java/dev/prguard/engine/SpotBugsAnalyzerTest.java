package dev.prguard.engine;

import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javax.tools.ToolProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SpotBugsAnalyzerTest {

    @TempDir Path repo;

    @Test
    void equals만_오버라이드한_클래스에서_HE_버그_검출() throws Exception {
        Path src = repo.resolve("src/main/java/fx/SbBad.java");
        Files.createDirectories(src.getParent());
        Files.writeString(src, """
                package fx;

                public class SbBad {
                    @Override
                    public boolean equals(Object o) {
                        return o instanceof SbBad;
                    }
                }
                """);
        Path classes = repo.resolve("build/classes/java/main");
        Files.createDirectories(classes);
        int rc = ToolProvider.getSystemJavaCompiler()
                .run(null, null, null, "-g", "-d", classes.toString(), src.toString());
        assertEquals(0, rc);

        Config cfg = Config.load(repo.resolve("absent.properties"));
        List<Issue> issues = new SpotBugsAnalyzer(repo, List.of(classes)).analyze(List.of(src), cfg);

        assertTrue(issues.stream().anyMatch(i ->
                i.rule().equals("HE_EQUALS_USE_HASHCODE")
                        && i.file().equals("src/main/java/fx/SbBad.java")
                        && i.engine().equals("spotbugs")));
    }

    @Test
    void classes_디렉토리_자동_탐지() throws Exception {
        Files.createDirectories(repo.resolve("moduleA/build/classes/java/main"));
        Files.createDirectories(repo.resolve("moduleB/target/classes"));
        Files.createDirectories(repo.resolve(".git/build/classes/java/main")); // 제외 대상
        List<Path> dirs = SpotBugsAnalyzer.findClassesDirs(repo);
        assertEquals(2, dirs.size());
        assertTrue(dirs.stream().noneMatch(p -> p.toString().contains(".git")));
    }
}
