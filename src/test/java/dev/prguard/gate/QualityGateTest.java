package dev.prguard.gate;

import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import dev.prguard.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class QualityGateTest {

    @TempDir Path dir;

    private Issue issue(Severity s) { return new Issue("A.java", 1, "R", s, "m", "e"); }

    @Test
    void 기본값에서_CRITICAL_1건이면_실패() {
        Config cfg = Config.load(dir.resolve("absent"));
        QualityGate.GateResult r = QualityGate.evaluate(List.of(issue(Severity.CRITICAL)), cfg);
        assertFalse(r.pass());
        assertTrue(r.summaryMarkdown().contains("CRITICAL"));
    }

    @Test
    void 기본값에서_MAJOR_10건은_통과_11건은_실패() {
        Config cfg = Config.load(dir.resolve("absent"));
        List<Issue> ten = java.util.stream.IntStream.range(0, 10).mapToObj(i -> issue(Severity.MAJOR)).toList();
        assertTrue(QualityGate.evaluate(ten, cfg).pass());
        List<Issue> eleven = java.util.stream.IntStream.range(0, 11).mapToObj(i -> issue(Severity.MAJOR)).toList();
        assertFalse(QualityGate.evaluate(eleven, cfg).pass());
    }

    @Test
    void 이슈_없으면_통과() {
        Config cfg = Config.load(dir.resolve("absent"));
        assertTrue(QualityGate.evaluate(List.of(), cfg).pass());
    }
}
