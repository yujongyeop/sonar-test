package dev.prguard.github;

import dev.prguard.model.Issue;
import dev.prguard.model.Severity;
import org.junit.jupiter.api.Test;
import org.kohsuke.github.GHCheckRun;
import java.util.List;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

class CheckRunReporterTest {

    @Test
    void partition은_50개_배치로_분할() {
        List<Integer> items = IntStream.range(0, 120).boxed().toList();
        List<List<Integer>> batches = CheckRunReporter.partition(items, 50);
        assertEquals(3, batches.size());
        assertEquals(50, batches.get(0).size());
        assertEquals(20, batches.get(2).size());
    }

    @Test
    void partition_빈_리스트는_빈_결과() {
        assertTrue(CheckRunReporter.partition(List.of(), 50).isEmpty());
    }

    @Test
    void capBySeverity는_심각도_순으로_정렬_후_상한을_적용() {
        List<Issue> issues = List.of(
                new Issue("A.java", 1, "r1", Severity.MINOR, "m", "custom"),
                new Issue("B.java", 2, "r2", Severity.BLOCKER, "m", "custom"),
                new Issue("C.java", 3, "r3", Severity.MAJOR, "m", "custom"));
        List<Issue> capped = CheckRunReporter.capBySeverity(issues, 2);
        assertEquals(2, capped.size());
        assertEquals(Severity.BLOCKER, capped.get(0).severity());
        assertEquals(Severity.MAJOR, capped.get(1).severity());
    }

    @Test
    void 심각도_annotation_레벨_매핑() {
        assertEquals(GHCheckRun.AnnotationLevel.FAILURE, CheckRunReporter.level(Severity.BLOCKER));
        assertEquals(GHCheckRun.AnnotationLevel.FAILURE, CheckRunReporter.level(Severity.CRITICAL));
        assertEquals(GHCheckRun.AnnotationLevel.WARNING, CheckRunReporter.level(Severity.MAJOR));
        assertEquals(GHCheckRun.AnnotationLevel.WARNING, CheckRunReporter.level(Severity.MINOR));
        assertEquals(GHCheckRun.AnnotationLevel.NOTICE, CheckRunReporter.level(Severity.INFO));
    }
}
