package dev.prguard.engine;

import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import dev.prguard.model.Severity;
import edu.umd.cs.findbugs.BugCollectionBugReporter;
import edu.umd.cs.findbugs.BugInstance;
import edu.umd.cs.findbugs.DetectorFactoryCollection;
import edu.umd.cs.findbugs.FindBugs2;
import edu.umd.cs.findbugs.Priorities;
import edu.umd.cs.findbugs.Project;
import edu.umd.cs.findbugs.config.UserPreferences;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class SpotBugsAnalyzer implements Analyzer {

    private final Path repoRoot;
    private final List<Path> classesDirs;

    public SpotBugsAnalyzer(Path repoRoot, List<Path> classesDirs) {
        this.repoRoot = repoRoot;
        this.classesDirs = classesDirs;
    }

    @Override
    public String name() { return "spotbugs"; }

    @Override
    public List<Issue> analyze(List<Path> changedJavaFiles, Config cfg) {
        if (classesDirs.isEmpty() || changedJavaFiles.isEmpty()) return List.of();
        Project project = new Project();
        classesDirs.forEach(d -> project.addFile(d.toString()));
        project.addSourceDir(repoRoot.toString());

        BugCollectionBugReporter reporter = new BugCollectionBugReporter(project);
        reporter.setPriorityThreshold(Priorities.LOW_PRIORITY);

        FindBugs2 engine = new FindBugs2();
        engine.setProject(project);
        engine.setBugReporter(reporter);
        engine.setUserPreferences(UserPreferences.createDefaultUserPreferences());
        engine.setDetectorFactoryCollection(DetectorFactoryCollection.instance());
        try {
            engine.execute();
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException("spotbugs 실행 실패", e);
        } finally {
            engine.dispose();
        }

        List<String> changedRel = changedJavaFiles.stream()
                .map(f -> repoRoot.relativize(f).toString().replace('\\', '/')).toList();

        List<Issue> issues = new ArrayList<>();
        for (BugInstance bug : reporter.getBugCollection()) {
            var line = bug.getPrimarySourceLineAnnotation();
            String sourcePath = line.getSourcePath(); // 예: fx/SbBad.java (패키지 기준)
            List<String> matches = changedRel.stream()
                    .filter(rel -> rel.equals(sourcePath) || rel.endsWith("/" + sourcePath)).toList();
            if (matches.size() == 1) {
                issues.add(new Issue(matches.get(0),
                        Math.max(line.getStartLine(), 1),
                        bug.getType(), mapRank(bug.getBugRank()),
                        bug.getMessageWithoutPrefix(), "spotbugs"));
            } else if (matches.size() > 1) {
                System.err.println("[pr-guard] 경로 모호 — annotation 생략: " + sourcePath + " → " + matches);
            }
        }
        return issues;
    }

    private static Severity mapRank(int rank) {
        if (rank <= 4) return Severity.CRITICAL;
        if (rank <= 9) return Severity.MAJOR;
        return Severity.MINOR;
    }

    public static List<Path> findClassesDirs(Path repoRoot) {
        try (Stream<Path> walk = Files.walk(repoRoot, 6)) {
            return walk.filter(Files::isDirectory)
                    .filter(p -> !p.toString().contains("/.git/") && !p.toString().contains("\\.git\\"))
                    .filter(p -> p.endsWith(Path.of("build", "classes", "java", "main"))
                            || p.endsWith(Path.of("target", "classes")))
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("classes 디렉토리 탐색 실패", e);
        }
    }
}
