package fixtures;

public class PmdBad {
    void g() {
        try {
            h();
        } catch (Exception e) {
        }
    }

    void h() throws Exception {
    }
}
