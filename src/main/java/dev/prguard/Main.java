package dev.prguard;

import dev.prguard.config.Config;
import dev.prguard.diff.GitDiff;
import dev.prguard.engine.Analyzer;
import dev.prguard.engine.CheckstyleAnalyzer;
import dev.prguard.engine.CustomRuleAnalyzer;
import dev.prguard.engine.PmdAnalyzer;
import dev.prguard.engine.SpotBugsAnalyzer;
import dev.prguard.gate.QualityGate;
import dev.prguard.github.CheckRunReporter;
import dev.prguard.github.GitHubAppAuth;
import dev.prguard.github.PrReviewer;
import dev.prguard.model.Issue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Main {

    public static void main(String[] args) {
        try {
            System.exit(run(parseArgs(args)));
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(2);
        }
    }

    static Map<String, String> parseArgs(String[] args) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--")) continue;
            String key = args[i].substring(2);
            if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                map.put(key, args[++i]);
            } else {
                map.put(key, "true");
            }
        }
        return map;
    }

    private record PipelineResult(List<Issue> filtered, QualityGate.GateResult gate) {}

    static int run(Map<String, String> args) throws IOException {
        Path repoRoot = Path.of(args.getOrDefault("repo-root", ".")).toAbsolutePath().normalize();
        Config cfg = Config.load(repoRoot.resolve(args.getOrDefault("config", "pr-guard.properties")));

        if (args.containsKey("dry-run")) {
            PipelineResult result = runPipeline(repoRoot, cfg, args);
            result.filtered().forEach(i -> System.out.printf("%s:%d [%s:%s] %s (%s)%n",
                    i.file(), i.startLine(), i.engine(), i.rule(), i.message(), i.severity()));
            System.out.println(result.gate().summaryMarkdown());
            return result.gate().pass() ? 0 : 1;
        }

        // GitHub 리포팅: 파이프라인 실행 전에 체크런을 먼저 생성해 크래시도 리포팅되게 한다
        org.kohsuke.github.GitHub gh = GitHubAppAuth.connect(
                requireEnv("PRGUARD_APP_ID"),
                Long.parseLong(requireEnv("PRGUARD_INSTALLATION_ID")),
                Path.of(requireEnv("PRGUARD_KEY_FILE")));
        org.kohsuke.github.GHRepository repo = gh.getRepository(args.get("repo"));
        CheckRunReporter reporter = new CheckRunReporter(repo, args.get("head-sha"));
        org.kohsuke.github.GHCheckRun checkRun = reporter.start();
        try {
            PipelineResult result = runPipeline(repoRoot, cfg, args);
            reporter.conclude(checkRun, result.filtered(), result.gate(), cfg.annotationsMax());
            if (args.containsKey("pr-number")) {
                try {
                    PrReviewer.submit(repo, Integer.parseInt(args.get("pr-number")), result.gate());
                } catch (Exception e) {
                    System.err.println("[pr-guard] PR 리뷰 게시 실패(check run은 게시됨, 계속 진행): " + e);
                }
            }
            return result.gate().pass() ? 0 : 1;
        } catch (Exception e) {
            reporter.concludeCrash(checkRun, e);
            throw new IllegalStateException("GitHub 리포팅 실패", e);
        }
    }

    private static PipelineResult runPipeline(Path repoRoot, Config cfg, Map<String, String> args) {
        Map<String, BitSet> changed = GitDiff.changedLines(repoRoot, args.get("base-ref"));
        List<Path> files = changed.keySet().stream()
                .map(repoRoot::resolve).filter(Files::isRegularFile).toList();

        List<Path> classesDirs = resolveClassesDirs(repoRoot, args);
        Set<String> enabledEngines = cfg.engines();

        List<Issue> all = new ArrayList<>();
        List<String> engineErrors = new ArrayList<>();
        List<String> engineSummary = new ArrayList<>();
        for (Analyzer engine : buildEngines(repoRoot, classesDirs)) {
            if (!enabledEngines.contains(engine.name())) {
                engineSummary.add(engine.name() + " 스킵(engines 제외)");
                continue;
            }
            if (engine instanceof SpotBugsAnalyzer && classesDirs.isEmpty()) {
                engineSummary.add(engine.name() + " 스킵(classes 없음)");
                continue;
            }
            try {
                List<Issue> found = engine.analyze(files, cfg);
                all.addAll(found);
                engineSummary.add(engine.name() + " " + found.size() + "건");
            } catch (Exception e) {
                engineErrors.add(engine.name() + ": " + e.getMessage());
                engineSummary.add(engine.name() + " 실패");
                System.err.println("[pr-guard] 엔진 실패(계속 진행): " + engine.name() + " — " + e);
            }
        }

        List<Issue> filtered = all.stream()
                .filter(i -> changed.getOrDefault(i.file(), new BitSet()).get(i.startLine()))
                .filter(i -> !cfg.disabledRules().contains(i.rule()))
                .map(i -> new Issue(i.file(), i.startLine(), i.rule(),
                        cfg.severityOverride(i.rule(), i.severity()), i.message(), i.engine()))
                .toList();

        QualityGate.GateResult gate = QualityGate.evaluate(filtered, cfg);
        String summary = gate.summaryMarkdown() + "\n**엔진 실행 현황:** " + String.join(" / ", engineSummary) + "\n";
        if (!engineErrors.isEmpty()) {
            summary += "\n**엔진 실패로 분석 미완료:** " + engineErrors + "\n";
            gate = new QualityGate.GateResult(false, summary);
        } else {
            gate = new QualityGate.GateResult(gate.pass(), summary);
        }
        return new PipelineResult(filtered, gate);
    }

    private static String requireEnv(String name) {
        String v = System.getenv(name);
        if (v == null || v.isBlank()) throw new IllegalStateException("환경변수 누락: " + name);
        return v;
    }

    private static List<Path> resolveClassesDirs(Path repoRoot, Map<String, String> args) {
        List<Path> classesDirs = args.containsKey("classes-dir")
                ? List.of(repoRoot.resolve(args.get("classes-dir")))
                : SpotBugsAnalyzer.findClassesDirs(repoRoot);
        if (classesDirs.isEmpty()) System.err.println("[pr-guard] classes 디렉토리 없음 — spotbugs 건너뜀");
        return classesDirs;
    }

    private static List<Analyzer> buildEngines(Path repoRoot, List<Path> classesDirs) {
        return List.of(
                new CheckstyleAnalyzer(repoRoot),
                new PmdAnalyzer(repoRoot),
                new SpotBugsAnalyzer(repoRoot, classesDirs),
                new CustomRuleAnalyzer(repoRoot));
    }
}
