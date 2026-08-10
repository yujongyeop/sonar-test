package dev.prguard.rules;

import com.github.javaparser.ast.CompilationUnit;
import dev.prguard.model.Issue;
import dev.prguard.model.Severity;

import java.util.List;

public interface JavaRule {
    String id();
    Severity defaultSeverity();
    void check(CompilationUnit cu, String relativePath, List<Issue> out);
}
