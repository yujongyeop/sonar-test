package dev.prguard.engine;

import com.github.javaparser.StaticJavaParser;
import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import dev.prguard.rules.JavaRule;
import dev.prguard.rules.NoSystemOutRule;
import dev.prguard.rules.TransactionalOnPrivateMethodRule;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class CustomRuleAnalyzer implements Analyzer {

    private static final List<JavaRule> RULES = List.of(
            new NoSystemOutRule(),
            new TransactionalOnPrivateMethodRule());

    private final Path repoRoot;

    public CustomRuleAnalyzer(Path repoRoot) { this.repoRoot = repoRoot; }

    @Override
    public String name() { return "custom"; }

    @Override
    public List<Issue> analyze(List<Path> changedJavaFiles, Config cfg) {
        List<Issue> issues = new ArrayList<>();
        for (Path file : changedJavaFiles) {
            try {
                var cu = StaticJavaParser.parse(file);
                String rel = repoRoot.relativize(file).toString().replace('\\', '/');
                for (JavaRule rule : RULES) rule.check(cu, rel, issues);
            } catch (Exception e) {
                System.err.println("[pr-guard] 파싱 실패, 건너뜀: " + file + " — " + e.getMessage());
            }
        }
        return issues;
    }
}
