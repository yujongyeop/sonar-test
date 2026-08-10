package dev.prguard.engine;

import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PmdAnalyzerTest {

    @Test
    void 빈_catch_블록_검출() {
        Path repoRoot = Path.of("src/test/resources").toAbsolutePath();
        Config cfg = Config.load(repoRoot.resolve("absent.properties"));

        List<Issue> issues = new PmdAnalyzer(repoRoot)
                .analyze(List.of(repoRoot.resolve("fixtures/PmdBad.java")), cfg);

        assertTrue(issues.stream().anyMatch(i ->
                i.rule().equals("EmptyCatchBlock")
                        && i.file().equals("fixtures/PmdBad.java")
                        && i.startLine() == 7
                        && i.engine().equals("pmd")));
    }
}
