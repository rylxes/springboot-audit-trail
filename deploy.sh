#!/bin/bash
# ============================================================================
# deploy.sh — Commit, Test & Deploy Audit Trail to Maven Central
# ============================================================================
#
# Usage:
#   ./deploy.sh                    # Run tests only (dry run)
#   ./deploy.sh --deploy-central   # Full deploy: commit, test, sign, upload
#   ./deploy.sh --skip-tests       # Deploy without running tests
#
# Prerequisites:
#   1. GPG key configured:
#      gpg --list-keys (must show your signing key)
#
#   2. Maven settings (~/.m2/settings.xml):
#      <settings>
#        <servers>
#          <server>
#            <id>central</id>
#            <username>TOKEN_USERNAME</username>
#            <password>TOKEN_PASSWORD</password>
#          </server>
#        </servers>
#      </settings>
#
#      Get tokens from: https://central.sonatype.com → Account → Generate User Token
#
#   3. Java 17+ and Maven 3.9+ installed
# ============================================================================

set -euo pipefail

# --- Config ---
PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
JAVA_HOME_PATH="/Users/rylxes/Library/Java/JavaVirtualMachines/azul-17.0.13/Contents/Home"
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

# --- Parse args ---
DEPLOY_CENTRAL=false
SKIP_TESTS=false
COMMIT_MSG=""

for arg in "$@"; do
    case $arg in
        --deploy-central)
            DEPLOY_CENTRAL=true
            ;;
        --skip-tests)
            SKIP_TESTS=true
            ;;
        --message=*)
            COMMIT_MSG="${arg#*=}"
            ;;
        -h|--help)
            echo "Usage: $0 [--deploy-central] [--skip-tests] [--message='commit msg']"
            echo ""
            echo "  (no args)          Run tests only (dry run)"
            echo "  --deploy-central   Full deploy: commit, test, sign, upload to Maven Central"
            echo "  --skip-tests       Skip running tests before deploy"
            echo "  --message='msg'    Custom git commit message"
            exit 0
            ;;
    esac
done

# --- Functions ---
log_step() { echo -e "\n${BLUE}▶ $1${NC}"; }
log_ok()   { echo -e "${GREEN}✓ $1${NC}"; }
log_warn() { echo -e "${YELLOW}⚠ $1${NC}"; }
log_err()  { echo -e "${RED}✗ $1${NC}"; }

cd "$PROJECT_DIR"

# --- Step 0: Validate environment ---
log_step "Validating environment..."

if [ -d "$JAVA_HOME_PATH" ]; then
    export JAVA_HOME="$JAVA_HOME_PATH"
    log_ok "JAVA_HOME set to $JAVA_HOME"
else
    log_warn "Default JAVA_HOME not found, using system Java"
fi

java_version=$("$JAVA_HOME/bin/java" -version 2>&1 | head -1)
log_ok "Java: $java_version"

if ! command -v mvn &> /dev/null; then
    log_err "Maven not found. Install with: brew install maven"
    exit 1
fi

mvn_version=$(mvn --version | head -1)
log_ok "Maven: $mvn_version"

# --- Step 1: Git commit ---
if [ "$DEPLOY_CENTRAL" = true ]; then
    log_step "Committing changes to Git..."

    if [ -z "$COMMIT_MSG" ]; then
        VERSION=$(mvn help:evaluate -Dexpression=project.version -q -DforceStdout 2>/dev/null || echo "1.0.0")
        COMMIT_MSG="Release v${VERSION} — audit trail library"
    fi

    git add -A
    if git diff --cached --quiet 2>/dev/null; then
        log_warn "No changes to commit"
    else
        git commit -m "$COMMIT_MSG"
        log_ok "Committed: $COMMIT_MSG"
    fi

    log_step "Pushing to remote..."
    git push
    log_ok "Pushed to remote"
fi

# --- Step 2: Clean ---
log_step "Cleaning previous build..."
mvn clean -q
log_ok "Clean complete"

# --- Step 3: Compile ---
log_step "Compiling all modules..."
mvn compile -q
log_ok "Compilation successful (all 9 modules)"

# --- Step 4: Tests ---
if [ "$SKIP_TESTS" = false ]; then
    log_step "Running tests..."
    if mvn test; then
        log_ok "All tests passed"
    else
        log_err "Tests failed! Fix tests before deploying."
        exit 1
    fi
else
    log_warn "Tests skipped (--skip-tests)"
fi

# --- Step 5: Deploy to Maven Central ---
if [ "$DEPLOY_CENTRAL" = true ]; then
    log_step "Building & deploying (sources + javadoc + GPG signed)..."

    # Verify GPG is available
    if ! command -v gpg &> /dev/null; then
        log_err "GPG not found. Install with: brew install gnupg"
        exit 1
    fi

    gpg_keys=$(gpg --list-keys --keyid-format short 2>/dev/null | grep -c "pub" || true)
    if [ "$gpg_keys" -eq 0 ]; then
        log_err "No GPG keys found. Generate one with: gpg --gen-key"
        exit 1
    fi
    log_ok "GPG key found ($gpg_keys key(s))"

    # Verify Maven settings.xml has 'central' server
    if ! grep -q '<id>central</id>' ~/.m2/settings.xml 2>/dev/null; then
        log_warn "No 'central' server found in ~/.m2/settings.xml"
        echo ""
        echo "Add to ~/.m2/settings.xml:"
        echo '  <settings>'
        echo '    <servers>'
        echo '      <server>'
        echo '        <id>central</id>'
        echo '        <username>YOUR_TOKEN_USERNAME</username>'
        echo '        <password>YOUR_TOKEN_PASSWORD</password>'
        echo '      </server>'
        echo '    </servers>'
        echo '  </settings>'
        echo ""
        echo "Get tokens from: https://central.sonatype.com → Account → Generate User Token"
        echo ""
        read -p "Continue anyway? (y/N) " -n 1 -r
        echo
        if [[ ! "$REPLY" =~ ^[Yy]$ ]]; then
            exit 1
        fi
    fi

    # Deploy with release profile
    mvn deploy -P release -DskipTests

    log_ok "Artifacts uploaded to Maven Central Portal!"
    echo ""
    echo -e "${GREEN}═══════════════════════════════════════════════════════════${NC}"
    echo -e "${GREEN}   Deployment uploaded to Maven Central Portal!${NC}"
    echo -e "${GREEN}═══════════════════════════════════════════════════════════${NC}"
    echo ""
    echo "Next steps:"
    echo "  1. Go to https://central.sonatype.com/publishing"
    echo "  2. Find your deployment"
    echo "  3. Verify the artifacts look correct"
    echo "  4. Click 'Publish' to release to Maven Central"
    echo ""
    echo "After publishing, your artifacts will be available at:"
    echo "  https://central.sonatype.com/artifact/io.github.rylxes.audit/audit-trail-spring-boot-starter"

    # --- Git tag & push ---
    log_step "Tagging and pushing release..."
    VERSION=$(mvn help:evaluate -Dexpression=project.version -q -DforceStdout 2>/dev/null || echo "1.0.0")
    if git tag "v$VERSION" 2>/dev/null; then
        log_ok "Tagged: v$VERSION"
    else
        log_warn "Tag v$VERSION already exists"
    fi
    git push origin --tags
    log_ok "Tags pushed to remote"

else
    echo ""
    echo -e "${GREEN}═══════════════════════════════════════════════════════════${NC}"
    echo -e "${GREEN}   Dry run complete! All checks passed.${NC}"
    echo -e "${GREEN}═══════════════════════════════════════════════════════════${NC}"
    echo ""
    echo "To deploy to Maven Central, run:"
    echo "  ./deploy.sh --deploy-central"
fi
