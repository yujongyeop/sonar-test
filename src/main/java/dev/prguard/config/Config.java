package dev.prguard.config;

import dev.prguard.model.Severity;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

public final class Config {

    private final Properties props;

    private Config(Properties props) { this.props = props; }

    public static Config load(Path file) {
        Properties p = new Properties();
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
            } catch (IOException e) {
                throw new IllegalStateException("설정 파일 읽기 실패: " + file, e);
            }
        }
        return new Config(p);
    }

    private static final Set<String> KNOWN_ENGINES = Set.of("checkstyle", "pmd", "spotbugs", "custom");

    public Set<String> engines() {
        String v = props.getProperty("engines", "checkstyle,pmd,spotbugs,custom");
        Set<String> configured = csv(v);
        if (!KNOWN_ENGINES.containsAll(configured)) {
            throw new IllegalStateException("잘못된 설정값: engines=" + v);
        }
        return configured;
    }

    public Set<String> disabledRules() {
        return csv(props.getProperty("rule.disable", ""));
    }

    public Severity severityOverride(String rule, Severity fallback) {
        String v = props.getProperty("severity." + rule);
        if (v == null) return fallback;
        try {
            return Severity.valueOf(v.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("잘못된 설정값: severity." + rule + "=" + v, e);
        }
    }

    public int gateThreshold(Severity sev) {
        String def = switch (sev) {
            case BLOCKER, CRITICAL -> "0";
            case MAJOR -> "10";
            case MINOR, INFO -> String.valueOf(Integer.MAX_VALUE);
        };
        String key = "gate.fail." + sev;
        String v = props.getProperty(key, def).trim();
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("잘못된 설정값: " + key + "=" + v, e);
        }
    }

    public int annotationsMax() {
        String key = "annotations.max";
        String v = props.getProperty(key, "200").trim();
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("잘못된 설정값: " + key + "=" + v, e);
        }
    }

    public String checkstyleConfig() { return props.getProperty("checkstyle.config"); }

    public String pmdRulesets() {
        return props.getProperty("pmd.rulesets", "category/java/bestpractices.xml,category/java/codestyle.xml,"
                + "category/java/design.xml,category/java/documentation.xml,category/java/errorprone.xml,"
                + "category/java/multithreading.xml,category/java/performance.xml,category/java/security.xml");
    }

    private static Set<String> csv(String v) {
        return Arrays.stream(v.split(","))
                .map(String::trim).filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
