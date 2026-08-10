package dev.prguard.rules;

import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import dev.prguard.model.Issue;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CustomRulesTest {

    private List<Issue> run(JavaRule rule, String source) {
        CompilationUnit cu = StaticJavaParser.parse(source);
        List<Issue> out = new ArrayList<>();
        rule.check(cu, "T.java", out);
        return out;
    }

    @Test
    void System_out_println_검출() {
        List<Issue> issues = run(new NoSystemOutRule(), """
                class T {
                    void f() {
                        System.out.println("x");
                        System.err.println("y");
                        log.info("ok");
                    }
                }
                """);
        assertEquals(2, issues.size());
        assertEquals(3, issues.get(0).startLine());
        assertEquals("NoSystemOut", issues.get(0).rule());
    }

    @Test
    void private_메서드의_Transactional_검출() {
        List<Issue> issues = run(new TransactionalOnPrivateMethodRule(), """
                class T {
                    @Transactional
                    private void save() {
                    }

                    @Transactional
                    public void ok() {
                    }
                }
                """);
        assertEquals(1, issues.size());
        assertEquals(2, issues.get(0).startLine());
        assertEquals("TransactionalOnPrivateMethod", issues.get(0).rule());
    }

    @Test
    void 위반_없으면_빈_목록() {
        assertTrue(run(new NoSystemOutRule(), "class T { void f() { } }").isEmpty());
    }
}
