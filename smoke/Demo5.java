package smoke;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class Demo5 {

    byte[] hash(byte[] data) throws NoSuchAlgorithmException {
        MessageDigest md = MessageDigest.getInstance("MD5");
        return md.digest(data);
    }
}
