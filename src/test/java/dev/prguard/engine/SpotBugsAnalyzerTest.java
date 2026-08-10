package dev.prguard.engine;

import dev.prguard.config.Config;
import dev.prguard.model.Issue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javax.tools.ToolProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SpotBugsAnalyzerTest {

    @TempDir Path repo;

    @Test
    void equals만_오버라이드한_클래스에서_HE_버그_검출() throws Exception {
        Path src = repo.resolve("src/main/java/fx/SbBad.java");
        Files.createDirectories(src.getParent());
        Files.writeString(src, """
                package fx;

                public class SbBad {
                    @Override
                    public boolean equals(Object o) {
                        return o instanceof SbBad;
                    }
                }
                """);
        Path classes = repo.resolve("build/classes/java/main");
        Files.createDirectories(classes);
        int rc = ToolProvider.getSystemJavaCompiler()
                .run(null, null, null, "-g", "-d", classes.toString(), src.toString());
        assertEquals(0, rc);

        Config cfg = Config.load(repo.resolve("absent.properties"));
        List<Issue> issues = new SpotBugsAnalyzer(repo, List.of(classes)).analyze(List.of(src), cfg);

        assertTrue(issues.stream().anyMatch(i ->
                i.rule().equals("HE_EQUALS_USE_HASHCODE")
                        && i.file().equals("src/main/java/fx/SbBad.java")
                        && i.engine().equals("spotbugs")));
    }

    @Test
    void 동일_패키지_동일_파일명이_서로_다른_모듈에_있으면_실제_소속_모듈로_귀속() throws Exception {
        // 주의: 완전히 동일한 정규화 클래스명(fx.SbBad)을 가진 클래스가 서로 다른 classesDir에
        // 동시에 존재하면 SpotBugs는 두 클래스를 병합된 하나의 코드베이스로 취급해
        // 먼저 추가된 classesDir의 클래스 1개만 분석한다(동일 클래스명 충돌 시 후순위 무시).
        // 따라서 검증 대상은 "검출된 버그가 실제로 분석에 쓰인 모듈로 정확히 귀속되는지"이며
        // classesDirs 순서를 바꿔가며 매번 귀속이 실제 소속 모듈을 따라가는지 확인한다.
        Path srcA = repo.resolve("moduleA/src/main/java/fx/SbBad.java");
        Files.createDirectories(srcA.getParent());
        Files.writeString(srcA, """
                package fx;

                public class SbBad {
                    private int a;
                    @Override
                    public boolean equals(Object o) {
                        return o instanceof SbBad;
                    }
                }
                """);
        Path srcB = repo.resolve("moduleB/src/main/java/fx/SbBad.java");
        Files.createDirectories(srcB.getParent());
        Files.writeString(srcB, """
                package fx;

                public class SbBad {
                    private int b;
                    @Override
                    public boolean equals(Object o) {
                        return o instanceof SbBad;
                    }
                }
                """);

        Path classesA = repo.resolve("moduleA/build/classes/java/main");
        Files.createDirectories(classesA);
        assertEquals(0, ToolProvider.getSystemJavaCompiler()
                .run(null, null, null, "-g", "-d", classesA.toString(), srcA.toString()));

        Path classesB = repo.resolve("moduleB/target/classes");
        Files.createDirectories(classesB);
        assertEquals(0, ToolProvider.getSystemJavaCompiler()
                .run(null, null, null, "-g", "-d", classesB.toString(), srcB.toString()));

        Config cfg = Config.load(repo.resolve("absent.properties"));
        List<Path> changed = List.of(srcA, srcB);

        List<Issue> issuesAFirst = new SpotBugsAnalyzer(repo, List.of(classesA, classesB)).analyze(changed, cfg);
        assertTrue(issuesAFirst.stream().anyMatch(i ->
                        i.rule().equals("HE_EQUALS_USE_HASHCODE") && i.file().equals("moduleA/src/main/java/fx/SbBad.java")),
                "moduleA 귀속 issue 없음: " + issuesAFirst);
        assertTrue(issuesAFirst.stream().noneMatch(i -> i.file().equals("moduleB/src/main/java/fx/SbBad.java")),
                "moduleB로 잘못 귀속됨: " + issuesAFirst);

        List<Issue> issuesBFirst = new SpotBugsAnalyzer(repo, List.of(classesB, classesA)).analyze(changed, cfg);
        assertTrue(issuesBFirst.stream().anyMatch(i ->
                        i.rule().equals("HE_EQUALS_USE_HASHCODE") && i.file().equals("moduleB/src/main/java/fx/SbBad.java")),
                "moduleB 귀속 issue 없음: " + issuesBFirst);
        assertTrue(issuesBFirst.stream().noneMatch(i -> i.file().equals("moduleA/src/main/java/fx/SbBad.java")),
                "moduleA로 잘못 귀속됨: " + issuesBFirst);
    }

    @Test
    void classes_디렉토리_자동_탐지() throws Exception {
        Files.createDirectories(repo.resolve("moduleA/build/classes/java/main"));
        Files.createDirectories(repo.resolve("moduleB/target/classes"));
        Files.createDirectories(repo.resolve(".git/build/classes/java/main")); // 제외 대상
        List<Path> dirs = SpotBugsAnalyzer.findClassesDirs(repo);
        assertEquals(2, dirs.size());
        assertTrue(dirs.stream().noneMatch(p -> p.toString().contains(".git")));
    }
}
