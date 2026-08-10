package dev.prguard.engine;

import com.puppycrawl.tools.checkstyle.Checker;
import com.puppycrawl.tools.checkstyle.ConfigurationLoader;
import com.puppycrawl.tools.checkstyle.PropertiesExpander;
import com.puppycrawl.tools.checkstyle.api.AuditEvent;
import com.puppycrawl.tools.checkstyle.api.AuditListener;
import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import dev.prguard.model.Severity;
import org.xml.sax.InputSource;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public final class CheckstyleAnalyzer implements Analyzer {

    private final Path repoRoot;

    public CheckstyleAnalyzer(Path repoRoot) { this.repoRoot = repoRoot; }

    @Override
    public String name() { return "checkstyle"; }

    @Override
    public List<Issue> analyze(List<Path> changedJavaFiles, Config cfg) {
        List<Issue> issues = new ArrayList<>();
        try {
            Checker checker = new Checker();
            try {
                checker.setModuleClassLoader(Checker.class.getClassLoader());
                checker.configure(loadConfig(cfg));
                checker.addListener(new AuditListener() {
                    @Override public void auditStarted(AuditEvent event) {}
                    @Override public void auditFinished(AuditEvent event) {}
                    @Override public void fileStarted(AuditEvent event) {}
                    @Override public void fileFinished(AuditEvent event) {}
                    @Override public void addException(AuditEvent event, Throwable throwable) {}
                    @Override public void addError(AuditEvent e) {
                        String rule = e.getSourceName().substring(e.getSourceName().lastIndexOf('.') + 1)
                                .replaceAll("Check$", "");
                        String rel = repoRoot.relativize(Path.of(e.getFileName())).toString().replace('\\', '/');
                        issues.add(new Issue(rel, e.getLine(), rule, mapSeverity(e), e.getMessage(), "checkstyle"));
                    }
                });
                checker.process(changedJavaFiles.stream().map(Path::toFile).toList());
            } finally {
                checker.destroy();
            }
        } catch (Exception e) {
            throw new IllegalStateException("checkstyle 실행 실패", e);
        }
        return issues;
    }

    private com.puppycrawl.tools.checkstyle.api.Configuration loadConfig(Config cfg) throws Exception {
        InputStream in;
        if (cfg.checkstyleConfig() != null && Files.isRegularFile(repoRoot.resolve(cfg.checkstyleConfig()))) {
            in = Files.newInputStream(repoRoot.resolve(cfg.checkstyleConfig()));
        } else {
            in = CheckstyleAnalyzer.class.getResourceAsStream("/prguard-checkstyle.xml");
            if (in == null) throw new IllegalStateException("내장 checkstyle 설정 리소스를 찾을 수 없습니다: /prguard-checkstyle.xml");
        }
        try (in) {
            return ConfigurationLoader.loadConfiguration(new InputSource(in),
                    new PropertiesExpander(new Properties()),
                    ConfigurationLoader.IgnoredModulesOptions.OMIT);
        }
    }

    private static Severity mapSeverity(AuditEvent e) {
        return switch (e.getSeverityLevel()) {
            case ERROR -> Severity.MAJOR;
            case WARNING -> Severity.MINOR;
            default -> Severity.INFO;
        };
    }
}
