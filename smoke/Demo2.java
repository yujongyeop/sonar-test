package smoke;

public class Demo2 {

    @Transactional
    private void update() {
    }

    boolean check(String s) {
        System.err.println(s);
        if (s == "ok") {
            return true;
        }
        return false;
    }
}
