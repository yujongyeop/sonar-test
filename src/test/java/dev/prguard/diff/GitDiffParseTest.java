package dev.prguard.diff;

import org.junit.jupiter.api.Test;
import java.util.BitSet;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class GitDiffParseTest {

    @Test
    void 단일_hunk_추가_라인() {
        String diff = """
                diff --git a/src/A.java b/src/A.java
                --- a/src/A.java
                +++ b/src/A.java
                @@ -10,0 +11,3 @@ class A {
                +int a;
                +int b;
                +int c;
                """;
        Map<String, BitSet> r = GitDiff.parse(diff);
        assertEquals(java.util.Set.of("src/A.java"), r.keySet());
        assertTrue(r.get("src/A.java").get(11));
        assertTrue(r.get("src/A.java").get(13));
        assertFalse(r.get("src/A.java").get(14));
    }

    @Test
    void 라인수_생략은_1로_취급() {
        String diff = """
                +++ b/B.java
                @@ -5 +5 @@ class B {
                -old
                +new
                """;
        assertTrue(GitDiff.parse(diff).get("B.java").get(5));
    }

    @Test
    void 순수_삭제_hunk는_라인_없음() {
        String diff = """
                +++ b/C.java
                @@ -7,2 +6,0 @@ class C {
                -gone
                -gone
                """;
        assertTrue(GitDiff.parse(diff).get("C.java").isEmpty());
    }

    @Test
    void 여러_파일과_여러_hunk() {
        String diff = """
                +++ b/D.java
                @@ -1,0 +2,2 @@
                +x
                +y
                @@ -20,1 +30,1 @@
                +z
                +++ b/E.java
                @@ -0,0 +1,1 @@
                +w
                """;
        Map<String, BitSet> r = GitDiff.parse(diff);
        assertTrue(r.get("D.java").get(2) && r.get("D.java").get(3) && r.get("D.java").get(30));
        assertTrue(r.get("E.java").get(1));
        assertEquals(2, r.size());
    }

    @Test
    void 삭제된_파일의_dev_null_헤더_이후_hunk는_무시() {
        String diff = """
                +++ b/F.java
                @@ -1,0 +1,1 @@
                +f
                +++ /dev/null
                @@ -1,5 +0,0 @@
                -dead
                """;
        Map<String, BitSet> r = GitDiff.parse(diff);
        assertEquals(1, r.size());
        assertTrue(r.get("F.java").get(1));
    }
}
