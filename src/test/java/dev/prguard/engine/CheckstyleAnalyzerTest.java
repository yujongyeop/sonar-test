package dev.prguard.engine;

import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CheckstyleAnalyzerTest {

    @Test
    void fixture에서_UnusedImports와_StringLiteralEquality_검출() {
        Path repoRoot = Path.of("src/test/resources").toAbsolutePath();
        Path fixture = repoRoot.resolve("fixtures/Bad.java");
        Config cfg = Config.load(repoRoot.resolve("absent.properties"));

        List<Issue> issues = new CheckstyleAnalyzer(repoRoot).analyze(List.of(fixture), cfg);

        assertTrue(issues.stream().anyMatch(i ->
                i.rule().equals("UnusedImports") && i.startLine() == 3 && i.file().equals("fixtures/Bad.java")));
        assertTrue(issues.stream().anyMatch(i ->
                i.rule().equals("StringLiteralEquality") && i.startLine() == 7));
        assertTrue(issues.stream().allMatch(i -> i.engine().equals("checkstyle")));
    }
}
