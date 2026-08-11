# pr-guard

자바 PR 정적 분석 품질 게이트. SonarQube 없이 사내 젠킨스 + GitHub Checks API만으로 PR의 변경된 라인에 대해 Checkstyle/PMD/SpotBugs + 자체 규칙을 실행하고, 임계치를 넘으면 머지를 차단한다.

## 1. 개요와 동작 흐름

```
GitHub PR 생성/커밋 push
      │  (webhook, github-pullrequest 플러그인 자동 관리)
      ▼
Jenkins <Repo>(PR-Guard) 잡  [GitHubPRTrigger, HEAVY_HOOKS]
      │  PR head 브랜치 checkout
      ▼
빌드 도구 자동 감지 컴파일  (gradlew classes / mvnw compile — SpotBugs용, 실패 시 잡 실패)
      ▼
java -jar /opt/pr-guard/pr-guard-all.jar
      │  1) GitDiff: git diff -U0 base...head → 파일별 변경 라인 집합
      │  2) Checkstyle/PMD/SpotBugs/Custom 4개 엔진 실행 → Issue 목록
      │  3) 변경 라인 필터 + rule.disable / severity 오버라이드 적용
      │  4) QualityGate: 심각도별 건수 vs 임계치 평가
      ▼
GitHub Checks API (Check Run + 라인 annotation, 게이트 실패 시 conclusion=failure)
      ▼
브랜치 보호 규칙과 결합해 머지 차단
```

상태는 서버/DB 없이 stateless — 매 실행이 fat jar CLI 1회성 프로세스다.

## 2. CLI 사용법

```bash
java -jar pr-guard-all.jar \
  --repo <owner>/<repo> \
  --head-sha <sha> \
  --base-ref origin/<target-branch> \
  [--classes-dir <path>] \
  [--config <path>] \
  [--dry-run] \
  [--repo-root <path>]
```

| 인자 | 필수 | 설명 |
|---|---|---|
| `--repo` | O (`--dry-run` 시 불필요) | GitHub Checks를 게시할 리포 (`owner/name`) |
| `--head-sha` | O (`--dry-run` 시 불필요) | Check Run을 붙일 커밋 SHA (보통 `GITHUB_PR_HEAD_SHA`) |
| `--base-ref` | O | diff 기준 (보통 `origin/${GITHUB_PR_TARGET_BRANCH}`) |
| `--classes-dir` | X | SpotBugs가 읽을 컴파일된 클래스 경로. 생략 시 리포 전체에서 `build/classes/java/main`(Gradle)·`target/classes`(Maven)를 자동 탐색(멀티모듈 시 복수). 못 찾으면 SpotBugs만 건너뜀 |
| `--config` | X | `pr-guard.properties` 경로 (기본: `<repo-root>/pr-guard.properties`, 없으면 전부 기본값) |
| `--dry-run` | X | GitHub에 게시하지 않고 콘솔에 이슈·게이트 요약만 출력. 배선 검증용 |
| `--repo-root` | X | 대상 리포 루트 (기본: 현재 디렉터리) |
| `--pr-number` | X | 지정 시 게이트 결과를 PR 리뷰로도 게시 (통과 → APPROVE, 실패 → REQUEST_CHANGES) |

환경 변수 (dry-run이 아닐 때 필수):

| 변수 | 설명 |
|---|---|
| `PRGUARD_APP_ID` | GitHub App ID |
| `PRGUARD_INSTALLATION_ID` | 조직에 설치된 App의 Installation ID |
| `PRGUARD_KEY_FILE` | PKCS#8 변환된 App private key(.pem) 경로 |

exit code: `0` = 품질 게이트 통과, `1` = 게이트 실패(BLOCKER/CRITICAL/MAJOR 등 임계치 초과), `2` = 도구 자체 오류(설정 오류, 인증 실패, 예외 등).

## 3. `pr-guard.properties`

대상 리포 루트에 두면 자동으로 적용된다. 파일이 없으면 전 항목 기본값으로 동작.

| 키 | 기본값 | 설명 |
|---|---|---|
| `engines` | `checkstyle,pmd,spotbugs,custom` | 실행할 엔진 CSV |
| `rule.disable` | (없음) | 비활성화할 규칙명 CSV (엔진 무관 공통 적용) |
| `severity.<rule>` | 엔진 기본값 | 특정 규칙의 심각도 오버라이드 (예: `severity.NoSystemOut=CRITICAL`) |
| `gate.fail.BLOCKER` | `0` | BLOCKER 허용 건수 — 초과 시 게이트 실패 |
| `gate.fail.CRITICAL` | `0` | CRITICAL 허용 건수 |
| `gate.fail.MAJOR` | `10` | MAJOR 허용 건수 |
| `gate.fail.MINOR` / `gate.fail.INFO` | 무제한 | 지정 시에만 게이트에 반영 |
| `annotations.max` | `200` | GitHub Check Run에 게시할 annotation 총 상한 (초과분은 "and N more") |
| `checkstyle.config` | 내장 기본 설정 | 리포 내 Checkstyle 설정 파일 경로 |
| `pmd.rulesets` | `category/java/bestpractices.xml,category/java/codestyle.xml,category/java/design.xml,category/java/documentation.xml,category/java/errorprone.xml,category/java/multithreading.xml,category/java/performance.xml,category/java/security.xml` | PMD 룰셋 CSV (기본값은 PMD 8개 카테고리 전체) |

## 4. 분석 엔진과 심각도 매핑

| 엔진 | 통합 방식 | 심각도 정규화 |
|---|---|---|
| Checkstyle | 임베디드 API (`Checker` + 커스텀 `AuditListener`) | error → MAJOR, warning → MINOR |
| PMD 7 | 임베디드 API (`PmdAnalysis`) | priority 1 → BLOCKER … 5 → INFO |
| SpotBugs | 임베디드 `FindBugs2` + 커스텀 `BugReporter`, 컴파일된 클래스 필요. FindSecBugs 1.14.0 보안 플러그인 내장(SQLi·XSS·하드코딩 비밀·약한 암호화 등 140+ 패턴) | rank 1–4 → CRITICAL, 5–9 → MAJOR, 10+ → MINOR |
| Custom (JavaParser) | 파일당 1회 파싱 후 등록된 `JavaRule` 전체 적용 | 규칙별 `defaultSeverity()` |

Check Run 레벨 매핑: BLOCKER/CRITICAL → `failure`, MAJOR/MINOR → `warning`, INFO → `notice`. Annotation 메시지 형식은 `[engine:rule] message`.

### 노이즈 튜닝 가이드

PMD 8개 카테고리 전체를 기본으로 켜두면 리포에 따라 codestyle·documentation 카테고리(주석 필수, 네이밍 관례 등)가 과도한 노이즈로 느껴질 수 있다. 해당 두 카테고리를 빼려면 `pr-guard.properties`의 `pmd.rulesets`에 나머지 6개만 나열하면 된다: `pmd.rulesets=category/java/bestpractices.xml,category/java/design.xml,category/java/errorprone.xml,category/java/multithreading.xml,category/java/performance.xml,category/java/security.xml`. 카테고리 전체가 아니라 특정 규칙만 걸리는 경우는 `rule.disable=CommentRequired,ShortClassName,...`처럼 규칙명만 콕 집어 끌 수 있다. 그래도 MAJOR 건수가 부담스러우면 `gate.fail.MAJOR` 임계치를 리포 사정에 맞게 올려 게이트만 완화하는 방법도 있다.

## 5. GitHub App 셋업 (1회 수동)

1. GitHub organization(Enssel-KMS) 설정에서 App 생성 (예: `pr-guard`). **Webhook은 비활성** — 트리거는 젠킨스 `github-pullrequest` 플러그인이 담당한다.
2. 권한 설정: **Checks: Read & write**, **Pull requests: Read & write**, **Contents: Read-only**. (권한 변경 시 설치된 App 재승인이 필요하다.)
3. Private key(PEM)를 생성한 뒤 PKCS#8로 변환:
   ```bash
   openssl pkcs8 -topk8 -nocrypt -in app.pem -out app-pkcs8.pem
   ```
   (GitHub이 발급하는 키는 PKCS#1이라 변환 없이 그대로 쓰면 `PRGUARD_KEY_FILE` 로딩이 실패한다.)
4. 대상 조직 리포들에 App을 설치하고 **App ID**, **Installation ID**를 기록해 둔다 (App 설정 페이지 및 설치 URL에서 확인 가능).
5. 젠킨스에 credentials로 등록 (아래 §6 참고).
6. 브랜치 보호 규칙에 `pr-guard` 체크를 필수로 지정 (아래 §7 참고).

## 6. 젠킨스 배포

1. 빌드한 fat jar를 젠킨스 실행 노드의 `/opt/pr-guard/pr-guard-all.jar`에 복사한다.
   ```bash
   ./gradlew shadowJar
   scp build/libs/pr-guard-all.jar <jenkins-node>:/opt/pr-guard/pr-guard-all.jar
   ```
2. 젠킨스에 credentials 3개를 등록한다 (Manage Jenkins → Credentials):

   | ID | 타입 | 값 |
   |---|---|---|
   | `prguard-app-id` | Secret text | GitHub App ID |
   | `prguard-installation-id` | Secret text | Installation ID |
   | `prguard-app-key` | Secret file | §5에서 변환한 PKCS#8 PEM 파일 |

3. `jenkins/seed-jobs.sh`로 리포별 `<Repo>(PR-Guard)` 잡을 일괄 생성/갱신한다 (기존 잡이 있으면 config.xml만 갱신):
   ```bash
   JENKINS_URL=http://192.168.0.58:8080 JENKINS_AUTH=<user>:<api-token> \
     ./jenkins/seed-jobs.sh IMS-API HDS_ECM_API ...
   ```
   잡 생성 후, 젠킨스 글로벌 설정의 GitHub 서버 연결(기존 잡이 쓰는 것 재사용)이 해당 리포에 webhook을 걸 수 있는 권한(ADMIN)인지 첫 트리거 전에 확인한다.
4. 파일럿 검증: 신규 리포 1개로 먼저 잡을 시딩하고, 해당 리포에 테스트 PR을 올려 젠킨스 잡이 자동 트리거되는지, PR의 Checks 탭에 pr-guard 결과(annotation + summary)가 정상 게시되는지 확인한 뒤 전체 리포로 확대한다.
   ```bash
   JENKINS_URL=http://192.168.0.58:8080 JENKINS_AUTH=<user>:<api-token> \
     ./jenkins/seed-jobs.sh <파일럿-리포>
   ```

## 7. 브랜치 보호

대상 리포의 GitHub 브랜치 보호 규칙(main/master 등)에서 "Require status checks to pass before merging"을 켜고 `pr-guard` 체크를 필수로 추가한다. 이렇게 해야 품질 게이트 실패(conclusion=failure)가 실제로 머지를 막는다.

## 8. 커스텀 규칙 추가

1. `dev.prguard.rules.JavaRule`을 구현하는 클래스를 `src/main/java/dev/prguard/rules/`에 추가한다 (`id()`, `defaultSeverity()`, `check(CompilationUnit cu, String relativePath, List<Issue> out)`).
2. `dev.prguard.engine.CustomRuleAnalyzer`의 `RULES` 리스트에 인스턴스를 한 줄 추가한다.
   ```java
   private static final List<JavaRule> RULES = List.of(
           new NoSystemOutRule(),
           new TransactionalOnPrivateMethodRule(),
           new MyNewRule());
   ```
