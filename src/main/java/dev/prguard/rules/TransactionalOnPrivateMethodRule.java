package dev.prguard.rules;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.MethodDeclaration;
import dev.prguard.model.Issue;
import dev.prguard.model.Severity;

import java.util.List;

// ponytail: name-based matching, add SymbolSolver only if false positives actually occur.
public final class TransactionalOnPrivateMethodRule implements JavaRule {

    @Override public String id() { return "TransactionalOnPrivateMethod"; }
    @Override public Severity defaultSeverity() { return Severity.CRITICAL; }

    @Override
    public void check(CompilationUnit cu, String relativePath, List<Issue> out) {
        cu.findAll(MethodDeclaration.class).forEach(m -> {
            if (m.isPrivate() && m.getAnnotationByName("Transactional").isPresent()) {
                out.add(new Issue(relativePath,
                        m.getRange().map(r -> r.begin.line).orElse(1),
                        id(), defaultSeverity(),
                        "private 메서드의 @Transactional은 Spring 프록시가 무시합니다", "custom"));
            }
        });
    }
}
