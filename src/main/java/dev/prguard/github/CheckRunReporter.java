package dev.prguard.github;

import dev.prguard.gate.QualityGate.GateResult;
import dev.prguard.model.Issue;
import dev.prguard.model.Severity;
import org.kohsuke.github.GHCheckRun;
import org.kohsuke.github.GHCheckRunBuilder;
import org.kohsuke.github.GHRepository;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class CheckRunReporter {

    public static final String CHECK_NAME = "pr-guard";
    private static final int BATCH = 50; // Checks API 요청당 annotation 상한

    private final GHRepository repo;
    private final String headSha;

    public CheckRunReporter(GHRepository repo, String headSha) {
        this.repo = repo;
        this.headSha = headSha;
    }

    public GHCheckRun start() throws IOException {
        return repo.createCheckRun(CHECK_NAME, headSha)
                .withStatus(GHCheckRun.Status.IN_PROGRESS)
                .create();
    }

    public void conclude(GHCheckRun run, List<Issue> issues, GateResult gate, int annotationsMax) throws IOException {
        List<Issue> capped = capBySeverity(issues, annotationsMax);
        String summary = gate.summaryMarkdown()
                + (issues.size() > capped.size()
                   ? "\n(annotation 상한 초과 — " + (issues.size() - capped.size()) + "건 생략)\n" : "");
        List<List<Issue>> batches = partition(capped, BATCH);

        if (batches.isEmpty()) {
            run.update().withStatus(GHCheckRun.Status.COMPLETED).withConclusion(conclusion(gate))
                    .add(new GHCheckRunBuilder.Output(CHECK_NAME, summary)).create();
            return;
        }
        for (int b = 0; b < batches.size(); b++) {
            GHCheckRunBuilder.Output out = new GHCheckRunBuilder.Output(CHECK_NAME, summary);
            for (Issue i : batches.get(b)) {
                out.add(new GHCheckRunBuilder.Annotation(i.file(), i.startLine(), level(i.severity()),
                        "[" + i.engine() + ":" + i.rule() + "] " + i.message()).withTitle(i.rule()));
            }
            GHCheckRunBuilder update = run.update().add(out);
            if (b == batches.size() - 1) {
                update.withStatus(GHCheckRun.Status.COMPLETED).withConclusion(conclusion(gate));
            }
            update.create();
        }
    }

    public void concludeCrash(GHCheckRun run, Exception e) {
        try {
            StringWriter sw = new StringWriter();
            e.printStackTrace(new PrintWriter(sw));
            String trace = sw.toString();
            run.update().withStatus(GHCheckRun.Status.COMPLETED)
                    .withConclusion(GHCheckRun.Conclusion.FAILURE)
                    .add(new GHCheckRunBuilder.Output(CHECK_NAME,
                            "pr-guard 실행 오류:\n```\n"
                            + trace.substring(0, Math.min(trace.length(), 60000)) + "\n```"))
                    .create();
        } catch (IOException suppressed) {
            System.err.println("[pr-guard] 크래시 리포팅도 실패: " + suppressed);
        }
    }

    private static GHCheckRun.Conclusion conclusion(GateResult gate) {
        return gate.pass() ? GHCheckRun.Conclusion.SUCCESS : GHCheckRun.Conclusion.FAILURE;
    }

    static GHCheckRun.AnnotationLevel level(Severity s) {
        return switch (s) {
            case BLOCKER, CRITICAL -> GHCheckRun.AnnotationLevel.FAILURE;
            case MAJOR, MINOR -> GHCheckRun.AnnotationLevel.WARNING;
            case INFO -> GHCheckRun.AnnotationLevel.NOTICE;
        };
    }

    static List<Issue> capBySeverity(List<Issue> issues, int max) {
        List<Issue> sorted = issues.stream().sorted(Comparator.comparing(Issue::severity)).toList();
        return sorted.size() > max ? sorted.subList(0, max) : sorted;
    }

    static <T> List<List<T>> partition(List<T> list, int size) {
        List<List<T>> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i += size) {
            out.add(list.subList(i, Math.min(i + size, list.size())));
        }
        return out;
    }
}
