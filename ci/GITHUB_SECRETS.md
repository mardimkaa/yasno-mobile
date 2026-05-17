# GitHub Secrets — Setup Guide

## Required Secrets

### Signing Secrets (Environment: `release`)

These secrets MUST be configured in a GitHub Environment named `release`,
NOT as repository-level secrets. This provides:
- Required reviewers before release deploys
- Deployment protection rules
- Audit log of which workflow runs accessed signing keys

| Secret Name | Scope | Description | How to Generate |
|-------------|-------|-------------|-----------------|
| `RELEASE_KEYSTORE_BASE64` | Environment: `release` | Signing keystore (base64) | `base64 -w0 release.jks` |
| `KEYSTORE_PASSWORD` | Environment: `release` | Keystore password | From keystore creation |
| `KEY_ALIAS` | Environment: `release` | Signing key alias | From keystore creation (e.g., `yasno-release`) |
| `KEY_PASSWORD` | Environment: `release` | Key password | From keystore creation |

### Deploy & CI Secrets (Repository-level)

| Secret Name | Scope | Description | How to Generate |
|-------------|-------|-------------|-----------------|
| `PLAY_STORE_SERVICE_ACCOUNT_JSON` | Repo | Play Console API key (base64) | Base64 of SA JSON from GCP → IAM |
| `GITLEAKS_LICENSE` | Repo | Gitleaks license key | Optional; free for public repos |

## Workflow → Secrets Mapping

| Workflow | Required Secrets |
|----------|-----------------|
| `pr-checks.yml` | `GITLEAKS_LICENSE` (optional) |
| `build-and-test.yml` | — |
| `release.yml` (build-release) | `RELEASE_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` |
| `release.yml` (deploy) | `PLAY_STORE_SERVICE_ACCOUNT_JSON` |
| `e2e-tests.yml` | — |

## Setup Commands

```bash
# ── 1. Generate signing keystore (do this ONCE) ──────────────
# Store the generated passwords in a password manager immediately.
STORE_PASS="$(openssl rand -base64 32)"
KEY_PASS="$(openssl rand -base64 32)"

keytool -genkeypair -v \
  -keystore release.jks \
  -keyalg RSA -keysize 2048 \
  -validity 10000 \
  -alias yasno-release \
  -storepass "$STORE_PASS" \
  -keypass "$KEY_PASS" \
  -dname "CN=ЯСНО,OU=Mobile,O=Yasno,L=Moscow,ST=Moscow,C=RU"

echo "Store password: $STORE_PASS"
echo "Key password:   $KEY_PASS"

# ── 2. Create GitHub Environment ─────────────────────────────
# Go to: GitHub → Settings → Environments → New environment → "release"
# Configure:
#   - Required reviewers: add at least 1 team lead
#   - Deployment branches: only "main" and "v*" tags
#   - Then add the 4 signing secrets below to this environment

# ── 3. Set signing secrets (in 'release' environment) ────────
# Via GitHub UI: Settings → Environments → release → Add secret
# Or via gh CLI:
gh secret set RELEASE_KEYSTORE_BASE64 --env release < <(base64 -w0 release.jks)
gh secret set KEYSTORE_PASSWORD --env release --body "$STORE_PASS"
gh secret set KEY_ALIAS --env release --body "yasno-release"
gh secret set KEY_PASSWORD --env release --body "$KEY_PASS"

# ── 4. Set repository-level secrets ──────────────────────────
gh secret set PLAY_STORE_SERVICE_ACCOUNT_JSON < <(base64 -w0 play-store-key.json)

# ── 5. Verify keystore fingerprint (record this!) ────────────
keytool -list -v -keystore release.jks -alias yasno-release \
  | grep "SHA256:" | head -1
# Save this SHA-256 fingerprint for Google Play App Signing verification.

# ── 6. Delete local keystore after uploading to GitHub ───────
# The keystore should only exist in:
#   a) GitHub Secrets (encrypted at rest)
#   b) Your password manager backup
rm release.jks
```

## Security Architecture

```
┌─────────────────────────────────────────────────────┐
│                  GitHub Repository                   │
│                                                      │
│  ┌──────────────────┐    ┌────────────────────────┐ │
│  │  Repo Secrets     │    │  Environment: release  │ │
│  │                    │    │  (requires approval)   │ │
│  │  PLAY_STORE_*      │    │                        │ │
│  │  GITLEAKS_*        │    │  RELEASE_KEYSTORE_B64  │ │
│  │                    │    │  KEYSTORE_PASSWORD     │ │
│  │                    │    │  KEY_ALIAS             │ │
│  └──────────────────┘    │  KEY_PASSWORD           │ │
│                           └────────────────────────┘ │
│                                    │                  │
│  ┌─────────────────────────────────┼──────────────┐  │
│  │  release.yml  (build-release)   ▼              │  │
│  │                                                │  │
│  │  1. Decode keystore → $RUNNER_TEMP/release.jks │  │
│  │     (outside checkout, auto-cleaned by runner) │  │
│  │                                                │  │
│  │  2. RELEASE_KEYSTORE_PATH env var → Gradle     │  │
│  │     (build.gradle.kts reads absolute path)     │  │
│  │                                                │  │
│  │  3. ./gradlew bundleRelease assembleRelease    │  │
│  │                                                │  │
│  │  4. apksigner verify --print-certs *.apk       │  │
│  │                                                │  │
│  │  5. rm $RUNNER_TEMP/release.jks (always)       │  │
│  └────────────────────────────────────────────────┘  │
│                           │                           │
│  ┌────────────────────────┼───────────────────────┐  │
│  │  release.yml  (deploy) ▼                       │  │
│  │                                                │  │
│  │  Downloads pre-signed AAB/APK artifacts.       │  │
│  │  NO signing secrets — only deploy credentials. │  │
│  └────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────┘
```

## Security Best Practices

1. **Environment protection**: Signing secrets in `release` Environment with required reviewers — prevents accidental or unauthorized releases
2. **Keystore outside checkout**: Decoded to `$RUNNER_TEMP` (not `app/release.jks`) — third-party Actions in the workflow can't read it from the repo checkout
3. **Minimal secret scope**: Deploy job never sees `KEYSTORE_PASSWORD` — it only gets pre-signed artifacts
4. **Signature verification**: `apksigner verify` runs after build to catch silent signing failures
5. **Graceful local fallback**: `build.gradle.kts` falls back to debug signing when release keystore is absent — `assembleRelease` works on developer machines
6. **Play App Signing**: Enroll in Google Play App Signing — even if the upload key leaks, Google holds the actual signing key
7. **Rotation**: Rotate `KEYSTORE_PASSWORD` / `KEY_PASSWORD` annually via `keytool -storepasswd` / `-keypasswd`
8. **Never commit**: `.gitignore` blocks `*.jks`, `*.keystore` — Gitleaks scans every PR for accidental commits
