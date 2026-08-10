package dev.prguard.gate;

import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import dev.prguard.model.Severity;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class QualityGate {

    public record GateResult(boolean pass, String summaryMarkdown) {}

    private QualityGate() {}

    public static GateResult evaluate(List<Issue> issues, Config cfg) {
        Map<Severity, Long> counts = new EnumMap<>(Severity.class);
        for (Severity s : Severity.values()) counts.put(s, 0L);
        for (Issue i : issues) counts.merge(i.severity(), 1L, Long::sum);

        boolean pass = true;
        StringBuilder md = new StringBuilder("| Severity | Count | Threshold |\n|---|---|---|\n");
        for (Severity s : Severity.values()) {
            int threshold = cfg.gateThreshold(s);
            long count = counts.get(s);
            boolean over = count > threshold;
            if (over) pass = false;
            md.append("| ").append(s).append(over ? " ❌" : "").append(" | ").append(count)
              .append(" | ").append(threshold == Integer.MAX_VALUE ? "-" : threshold).append(" |\n");
        }
        md.append("\n**Quality Gate: ").append(pass ? "PASSED ✅" : "FAILED ❌").append("**\n");
        return new GateResult(pass, md.toString());
    }
}
