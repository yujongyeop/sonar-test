package dev.prguard.engine;

import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import dev.prguard.model.Severity;
import net.sourceforge.pmd.PMDConfiguration;
import net.sourceforge.pmd.PmdAnalysis;
import net.sourceforge.pmd.reporting.RuleViolation;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class PmdAnalyzer implements Analyzer {

    private final Path repoRoot;

    public PmdAnalyzer(Path repoRoot) { this.repoRoot = repoRoot; }

    @Override
    public String name() { return "pmd"; }

    @Override
    public List<Issue> analyze(List<Path> changedJavaFiles, Config cfg) {
        if (changedJavaFiles.isEmpty()) return List.of();
        PMDConfiguration conf = new PMDConfiguration();
        for (String rs : cfg.pmdRulesets().split(",")) conf.addRuleSet(rs.trim());

        List<Issue> issues = new ArrayList<>();
        try (PmdAnalysis pmd = PmdAnalysis.create(conf)) {
            changedJavaFiles.forEach(pmd.files()::addFile);
            for (RuleViolation v : pmd.performAnalysisAndCollectReport().getViolations()) {
                String rel = repoRoot.relativize(Path.of(v.getFileId().getOriginalPath()))
                        .toString().replace('\\', '/');
                issues.add(new Issue(rel, v.getBeginLine(), v.getRule().getName(),
                        mapPriority(v.getRule().getPriority().getPriority()),
                        v.getDescription(), "pmd"));
            }
        }
        return issues;
    }

    private static Severity mapPriority(int p) {
        return switch (p) {
            case 1 -> Severity.BLOCKER;
            case 2 -> Severity.CRITICAL;
            case 3 -> Severity.MAJOR;
            case 4 -> Severity.MINOR;
            default -> Severity.INFO;
        };
    }
}
