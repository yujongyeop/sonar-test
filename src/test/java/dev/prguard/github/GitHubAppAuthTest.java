package dev.prguard.github;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import static org.junit.jupiter.api.Assertions.*;

class GitHubAppAuthTest {

    @Test
    void jwt_구조와_서명_검증() throws Exception {
        KeyPair kp = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        Instant now = Instant.ofEpochSecond(1_700_000_000L);

        String jwt = GitHubAppAuth.jwt("12345", kp.getPrivate(), now);
        String[] parts = jwt.split("\\.");
        assertEquals(3, parts.length);

        String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
        assertTrue(payload.contains("\"iss\":\"12345\""));
        assertTrue(payload.contains("\"iat\":" + (now.getEpochSecond() - 60)));
        assertTrue(payload.contains("\"exp\":" + (now.getEpochSecond() + 540)));

        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(kp.getPublic());
        verifier.update((parts[0] + "." + parts[1]).getBytes());
        assertTrue(verifier.verify(Base64.getUrlDecoder().decode(parts[2])));
    }

    @Test
    void pkcs8_pem_읽기(@TempDir Path dir) throws Exception {
        KeyPair kp = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(kp.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        Path f = dir.resolve("key.pem");
        Files.writeString(f, pem);
        assertEquals(kp.getPrivate(), GitHubAppAuth.readPkcs8(f));
    }

    @Test
    void pkcs1_pem은_변환_안내_예외(@TempDir Path dir) throws Exception {
        String pem = "-----BEGIN RSA PRIVATE KEY-----\nMIIEow==\n-----END RSA PRIVATE KEY-----\n";
        Path f = dir.resolve("pkcs1.pem");
        Files.writeString(f, pem);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> GitHubAppAuth.readPkcs8(f));
        assertTrue(ex.getMessage().contains("openssl pkcs8"));
    }
}
