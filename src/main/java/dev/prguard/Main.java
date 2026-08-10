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
import dev.prguard.model.Issue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    static int run(Map<String, String> args) {
        Path repoRoot = Path.of(args.getOrDefault("repo-root", ".")).toAbsolutePath().normalize();
        Config cfg = Config.load(repoRoot.resolve(args.getOrDefault("config", "pr-guard.properties")));

        Map<String, BitSet> changed = GitDiff.changedLines(repoRoot, args.get("base-ref"));
        List<Path> files = changed.keySet().stream()
                .map(repoRoot::resolve).filter(Files::isRegularFile).toList();

        List<Issue> all = new ArrayList<>();
        List<String> engineErrors = new ArrayList<>();
        for (Analyzer engine : buildEngines(repoRoot, cfg, args)) {
            if (!cfg.engines().contains(engine.name())) continue;
            try {
                all.addAll(engine.analyze(files, cfg));
            } catch (Exception e) {
                engineErrors.add(engine.name() + ": " + e.getMessage());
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

        if (args.containsKey("dry-run")) {
            filtered.forEach(i -> System.out.printf("%s:%d [%s:%s] %s (%s)%n",
                    i.file(), i.startLine(), i.engine(), i.rule(), i.message(), i.severity()));
            System.out.println(gate.summaryMarkdown());
            if (!engineErrors.isEmpty()) System.out.println("engine errors: " + engineErrors);
            return gate.pass() ? 0 : 1;
        }
        // GitHub 리포팅
        org.kohsuke.github.GitHub gh;
        org.kohsuke.github.GHCheckRun checkRun = null;
        CheckRunReporter reporter = null;
        try {
            gh = GitHubAppAuth.connect(
                    requireEnv("PRGUARD_APP_ID"),
                    Long.parseLong(requireEnv("PRGUARD_INSTALLATION_ID")),
                    Path.of(requireEnv("PRGUARD_KEY_FILE")));
            reporter = new CheckRunReporter(gh.getRepository(args.get("repo")), args.get("head-sha"));
            checkRun = reporter.start();
            reporter.conclude(checkRun, filtered, gate, cfg.annotationsMax());
            return gate.pass() ? 0 : 1;
        } catch (Exception e) {
            if (reporter != null && checkRun != null) reporter.concludeCrash(checkRun, e);
            throw new IllegalStateException("GitHub 리포팅 실패", e);
        }
    }

    private static String requireEnv(String name) {
        String v = System.getenv(name);
        if (v == null || v.isBlank()) throw new IllegalStateException("환경변수 누락: " + name);
        return v;
    }

    private static List<Analyzer> buildEngines(Path repoRoot, Config cfg, Map<String, String> args) {
        List<Path> classesDirs = args.containsKey("classes-dir")
                ? List.of(repoRoot.resolve(args.get("classes-dir")))
                : SpotBugsAnalyzer.findClassesDirs(repoRoot);
        if (classesDirs.isEmpty()) System.err.println("[pr-guard] classes 디렉토리 없음 — spotbugs 건너뜀");
        return List.of(
                new CheckstyleAnalyzer(repoRoot),
                new PmdAnalyzer(repoRoot),
                new SpotBugsAnalyzer(repoRoot, classesDirs),
                new CustomRuleAnalyzer(repoRoot));
    }
}
