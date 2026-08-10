package dev.prguard.rules;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.expr.MethodCallExpr;
import dev.prguard.model.Issue;
import dev.prguard.model.Severity;

import java.util.List;

// ponytail: name-based matching, add SymbolSolver only if false positives actually occur.
public final class NoSystemOutRule implements JavaRule {

    @Override public String id() { return "NoSystemOut"; }
    @Override public Severity defaultSeverity() { return Severity.MAJOR; }

    @Override
    public void check(CompilationUnit cu, String relativePath, List<Issue> out) {
        cu.findAll(MethodCallExpr.class).forEach(call ->
                call.getScope().ifPresent(scope -> {
                    String s = scope.toString();
                    if (s.equals("System.out") || s.equals("System.err")) {
                        out.add(new Issue(relativePath,
                                call.getRange().map(r -> r.begin.line).orElse(1),
                                id(), defaultSeverity(),
                                "System.out/err 대신 로거를 사용하세요", "custom"));
                    }
                }));
    }
}
