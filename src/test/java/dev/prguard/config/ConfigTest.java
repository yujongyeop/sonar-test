package dev.prguard.config;

import dev.prguard.model.Severity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class ConfigTest {

    @TempDir Path dir;

    @Test
    void 파일_없으면_기본값() {
        Config c = Config.load(dir.resolve("absent.properties"));
        assertEquals(Set.of("checkstyle", "pmd", "spotbugs", "custom"), c.engines());
        assertTrue(c.disabledRules().isEmpty());
        assertEquals(0, c.gateThreshold(Severity.BLOCKER));
        assertEquals(0, c.gateThreshold(Severity.CRITICAL));
        assertEquals(10, c.gateThreshold(Severity.MAJOR));
        assertEquals(Integer.MAX_VALUE, c.gateThreshold(Severity.INFO));
        assertEquals(200, c.annotationsMax());
        assertEquals(Severity.MAJOR, c.severityOverride("Whatever", Severity.MAJOR));
        assertEquals("category/java/bestpractices.xml,category/java/codestyle.xml,"
                + "category/java/design.xml,category/java/documentation.xml,category/java/errorprone.xml,"
                + "category/java/multithreading.xml,category/java/performance.xml,category/java/security.xml",
                c.pmdRulesets());
    }

    @Test
    void 파일_값이_기본값을_덮어씀() throws Exception {
        Path f = dir.resolve("pr-guard.properties");
        Files.writeString(f, """
                engines=checkstyle,custom
                rule.disable=MagicNumber, UnusedImports
                severity.NoSystemOut=CRITICAL
                gate.fail.MAJOR=0
                annotations.max=50
                """);
        Config c = Config.load(f);
        assertEquals(Set.of("checkstyle", "custom"), c.engines());
        assertEquals(Set.of("MagicNumber", "UnusedImports"), c.disabledRules());
        assertEquals(Severity.CRITICAL, c.severityOverride("NoSystemOut", Severity.MAJOR));
        assertEquals(0, c.gateThreshold(Severity.MAJOR));
        assertEquals(50, c.annotationsMax());
    }

    @Test
    void severity_값이_잘못되면_예외() throws Exception {
        Path f = dir.resolve("pr-guard.properties");
        Files.writeString(f, "severity.NoSystemOut=CRITICALL");
        Config c = Config.load(f);
        IllegalStateException e = assertThrows(IllegalStateException.class,
            () -> c.severityOverride("NoSystemOut", Severity.MAJOR));
        assertTrue(e.getMessage().contains("severity.NoSystemOut"), "에러 메시지에 키 이름 포함");
    }

    @Test
    void annotations_max_값이_숫자가_아니면_예외() throws Exception {
        Path f = dir.resolve("pr-guard.properties");
        Files.writeString(f, "annotations.max=not-a-number");
        Config c = Config.load(f);
        IllegalStateException e = assertThrows(IllegalStateException.class,
            () -> c.annotationsMax());
        assertTrue(e.getMessage().contains("annotations.max"), "에러 메시지에 키 이름 포함");
    }

    @Test
    void engines_값에_알수없는_이름이_있으면_예외() throws Exception {
        Path f = dir.resolve("pr-guard.properties");
        Files.writeString(f, "engines=checkstyle,typo-engine");
        Config c = Config.load(f);
        IllegalStateException e = assertThrows(IllegalStateException.class,
            () -> c.engines());
        assertTrue(e.getMessage().contains("engines="), "에러 메시지에 키 이름 포함");
    }
}
