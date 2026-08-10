package dev.prguard.engine;

import dev.prguard.config.Config;
import dev.prguard.model.Issue;

import java.nio.file.Path;
import java.util.List;

public interface Analyzer {
    String name();
    List<Issue> analyze(List<Path> changedJavaFiles, Config cfg);
}
