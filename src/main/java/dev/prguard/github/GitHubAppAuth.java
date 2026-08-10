package dev.prguard.github;

import org.kohsuke.github.GitHub;
import org.kohsuke.github.GitHubBuilder;
import org.kohsuke.github.extras.HttpClientGitHubConnector;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;

public final class GitHubAppAuth {

    private GitHubAppAuth() {}

    public static PrivateKey readPkcs8(Path pemFile) {
        if (!Files.isRegularFile(pemFile)) {
            throw new IllegalStateException("키 파일 없음: " + pemFile);
        }
        try {
            String pem = Files.readString(pemFile)
                    .replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(pem);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (Exception e) {
            throw new IllegalStateException("PKCS#8 키 읽기 실패: " + pemFile
                    + " (PKCS#1이면 openssl pkcs8 -topk8 -nocrypt로 변환 필요)", e);
        }
    }

    public static String jwt(String appId, PrivateKey key, Instant now) {
        try {
            String header = b64url("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
            String payload = b64url(("{\"iat\":" + (now.getEpochSecond() - 60)
                    + ",\"exp\":" + (now.getEpochSecond() + 540)
                    + ",\"iss\":\"" + appId + "\"}").getBytes(StandardCharsets.UTF_8));
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initSign(key);
            sig.update((header + "." + payload).getBytes(StandardCharsets.UTF_8));
            return header + "." + payload + "." + b64url(sig.sign());
        } catch (Exception e) {
            throw new IllegalStateException("JWT 생성 실패", e);
        }
    }

    public static GitHub connect(String appId, long installationId, Path pemFile) throws IOException {
        String jwt = jwt(appId, readPkcs8(pemFile), Instant.now());
        // 레거시 리플렉션 커넥터는 Java 17 모듈 차단(InaccessibleObjectException)에 걸리므로 명시 지정
        GitHub app = new GitHubBuilder().withConnector(new HttpClientGitHubConnector()).withJwtToken(jwt).build();
        String token = app.getApp().getInstallationById(installationId).createToken().create().getToken();
        return new GitHubBuilder().withConnector(new HttpClientGitHubConnector()).withAppInstallationToken(token).build();
    }

    private static String b64url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
