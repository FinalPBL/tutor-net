#!/usr/bin/env bash
# macOS/Linux equivalent of create-service.ps1: instantiates a TutorNET business service
# from the golden backend template. Same steps, same output.
#
#   ./scripts/create-service.sh <name> <package> [--dry-run]
#   ./scripts/create-service.sh profile-service com.tutornet.profile
#
# The generated AGENTS.md text is read from create-service.ps1, so the two scripts cannot drift.
# Needs bash, perl and a JDK (for the Maven Wrapper's spotless:apply).
set -euo pipefail

if [[ $# -lt 2 || $# -gt 3 || ( $# -eq 3 && $3 != "--dry-run" ) ]]; then
    echo "Usage: $0 <name> <package> [--dry-run]" >&2
    exit 1
fi
NAME=$1
PACKAGE=$2
DRY_RUN=${3:-}

REPO_ROOT=$(cd "$(dirname "$0")/.." && pwd)
TEMPLATE_DIR="$REPO_ROOT/spring-backend-microservice-template"
TARGET_DIR="$REPO_ROOT/services/$NAME"
PS1_SCRIPT="$REPO_ROOT/scripts/create-service.ps1"

TEMPLATE_PACKAGE='com.company.microservice'
TEMPLATE_PACKAGE_PATH='com/company/microservice'
TEMPLATE_ARTIFACT_ID='spring-backend-microservice-template'
TEMPLATE_APP_NAME='microservice-template'
TEMPLATE_CLASS_NAME='MicroserviceTemplateApplication'

step() { echo "  --> $1"; }
ok() { echo "  OK  $1"; }
fail() { echo "  FAIL $1" >&2; exit 1; }

echo
echo "=== TutorNET Service Instantiation ==="
echo

# Step 1-4: validate inputs and paths
step "Validating service name: '$NAME'"
[[ $NAME =~ ^[a-z][a-z0-9-]+[a-z0-9]$ ]] ||
    fail "Service name '$NAME' is invalid. Use lowercase alphanumeric characters and hyphens (e.g. profile-service)."
ok "Service name '$NAME' is valid."

step "Validating Java package: '$PACKAGE'"
[[ $PACKAGE =~ ^[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)+$ ]] ||
    fail "Package '$PACKAGE' is invalid. Use dot-separated lowercase Java package identifiers (e.g. com.tutornet.profile)."
ok "Package '$PACKAGE' is valid."

step "Checking golden template at: $TEMPLATE_DIR"
[[ -d $TEMPLATE_DIR ]] ||
    fail "Golden template not found at '$TEMPLATE_DIR'. Ensure spring-backend-microservice-template exists at the repository root."
[[ -f $TEMPLATE_DIR/pom.xml ]] || fail "Template directory exists but pom.xml is missing. Template may be corrupt."
ok "Golden template found."

step "Checking target does not already exist: $TARGET_DIR"
[[ ! -e $TARGET_DIR ]] || fail "Target directory '$TARGET_DIR' already exists. Remove it first or choose a different name."
ok "Target directory does not exist."

# Step 5: derive names (com.tutornet.profile -> ProfileApplication, "Profile Service")
LAST_PART=${PACKAGE##*.}
SERVICE_CLASS_NAME="$(printf '%s' "${LAST_PART:0:1}" | tr '[:lower:]' '[:upper:]')${LAST_PART:1}Application"
PACKAGE_PATH=${PACKAGE//.//}
HUMAN_NAME=$(printf '%s' "${NAME//-/ }" | perl -pe 's/(\w+)/\u\L$1/g')
step "Derived main class name: $SERVICE_CLASS_NAME"
step "Derived package path:    $PACKAGE_PATH"

echo
echo "--- Instantiation Plan ---"
echo "  Source template : $TEMPLATE_DIR"
echo "  Target service  : $TARGET_DIR"
echo "  Maven artifactId: $NAME"
echo "  Java package    : $PACKAGE  (was: $TEMPLATE_PACKAGE)"
echo "  Main class      : $SERVICE_CLASS_NAME  (was: $TEMPLATE_CLASS_NAME)"
echo "  Optional caps   : ALL DISABLED (enable explicitly after instantiation)"
echo

if [[ $DRY_RUN == "--dry-run" ]]; then
    echo "  [DRY-RUN] DRY RUN mode — no files will be created."
    echo "  [DRY-RUN] Re-run without --dry-run to execute."
    echo
    exit 0
fi

# Step 6: copy template, skipping build output, logs, VCS data and nested template artifacts
step "Copying template to $TARGET_DIR ..."
mkdir -p "$TARGET_DIR"
cp -R "$TEMPLATE_DIR/." "$TARGET_DIR/"
find "$TARGET_DIR" -depth \( -name target -o -name .git -o -name logs \
    -o -name spring-backend-microservice-template \) -exec rm -rf {} +
find "$TARGET_DIR" -type f \( -name '*.log' -o -name '*.log.gz' \) -delete
ok "Template files copied."

# Step 7: move Java sources to the new package and drop the empty com/company parents
step "Relocating Java sources from '$TEMPLATE_PACKAGE_PATH' to '$PACKAGE_PATH' ..."
for root in "$TARGET_DIR/src/main/java" "$TARGET_DIR/src/test/java"; do
    [[ -d $root/$TEMPLATE_PACKAGE_PATH ]] || continue
    mkdir -p "$(dirname "$root/$PACKAGE_PATH")"
    mv "$root/$TEMPLATE_PACKAGE_PATH" "$root/$PACKAGE_PATH"
    dir=$(dirname "$root/$TEMPLATE_PACKAGE_PATH")
    while [[ $dir != "$root" ]]; do
        rmdir "$dir" 2>/dev/null || true
        dir=$(dirname "$dir")
    done
done
ok "Java source directories relocated."

# Step 7b: rename the main class file
step "Renaming main application class file: $TEMPLATE_CLASS_NAME.java -> $SERVICE_CLASS_NAME.java ..."
MAIN_DIR="$TARGET_DIR/src/main/java/$PACKAGE_PATH"
if [[ -f $MAIN_DIR/$TEMPLATE_CLASS_NAME.java ]]; then
    mv "$MAIN_DIR/$TEMPLATE_CLASS_NAME.java" "$MAIN_DIR/$SERVICE_CLASS_NAME.java"
    ok "Main class file renamed to $SERVICE_CLASS_NAME.java"
elif [[ -f $MAIN_DIR/$SERVICE_CLASS_NAME.java ]]; then
    ok "Main class file already named $SERVICE_CLASS_NAME.java (no rename needed)"
else
    echo "  WARNING: Could not locate main class file at expected path: $MAIN_DIR/$TEMPLATE_CLASS_NAME.java"
    echo "  Review the service main class filename manually."
fi

# Step 8: text replacements. Literal and case-insensitive, in the same order as PowerShell's -replace.
step "Applying text replacements across service files ..."
export TEMPLATE_PACKAGE PACKAGE TEMPLATE_ARTIFACT_ID NAME TEMPLATE_APP_NAME TEMPLATE_CLASS_NAME \
    SERVICE_CLASS_NAME HUMAN_NAME
count=0
while IFS= read -r -d '' file; do
    perl -0777 -pe '
        s/\Q$ENV{TEMPLATE_PACKAGE}\E/$ENV{PACKAGE}/gi;
        s/\Q$ENV{TEMPLATE_ARTIFACT_ID}\E/$ENV{NAME}/gi;
        s/\Q$ENV{TEMPLATE_APP_NAME}\E/$ENV{NAME}/gi;
        s/\Q$ENV{TEMPLATE_CLASS_NAME}\E/$ENV{SERVICE_CLASS_NAME}/gi;
        s/<name>Spring Backend Microservice Template<\/name>/<name>$ENV{HUMAN_NAME}<\/name>/gi;
        s/<description>Business-free Spring Boot reference template for backend microservices<\/description>/<description>TutorNET $ENV{HUMAN_NAME}<\/description>/gi;
    ' "$file" > "$file.tmp"
    if cmp -s "$file" "$file.tmp"; then
        rm "$file.tmp"
    else
        cat "$file.tmp" > "$file" && rm "$file.tmp" # keep the original file's permissions
        count=$((count + 1))
    fi
done < <(find "$TARGET_DIR" -type f \( -name '*.java' -o -name '*.xml' -o -name '*.yml' -o -name '*.yaml' \
    -o -name '*.properties' -o -name '*.md' -o -name '*.txt' -o -name .gitignore -o -name .dockerignore \
    -o -name .editorconfig \) -print0)
ok "Text replacements applied to $count file(s)."

# Step 9: service AGENTS.md, taken from the here-string in create-service.ps1
step "Writing service-appropriate AGENTS.md ..."
awk '/^\$ServiceAgentsMdContent = @"$/ {on=1; next} /^"@$/ {on=0} on' "$PS1_SCRIPT" |
    sed -e 's/``/`/g' -e "s/\\\$HumanNameForAgents/$HUMAN_NAME/g" |
    perl -pe 'chomp if eof' > "$TARGET_DIR/AGENTS.md" # a here-string has no trailing newline
grep -q "AI entry point" "$TARGET_DIR/AGENTS.md" || fail "Could not read the AGENTS.md text from $PS1_SCRIPT."
ok "Service AGENTS.md written at: $TARGET_DIR/AGENTS.md"

# Step 9b: package renaming changes import order, so normalise formatting, then drop build output
step "Running Spotless formatting normalization (mvn spotless:apply) ..."
chmod +x "$TARGET_DIR/mvnw"
(cd "$TARGET_DIR" && ./mvnw -B -ntp spotless:apply) ||
    fail "Spotless normalization failed. The generated source was not created."
rm -rf "$TARGET_DIR/target"
ok "Spotless normalization complete — generated source is canonically formatted."
ok "Spotless build output removed — generated service starts without target/."

# Step 10: verify minimum viable structure
step "Verifying minimum viable structure ..."
missing=()
for rel in pom.xml mvnw mvnw.cmd "src/main/java/$PACKAGE_PATH" src/main/resources/application.yml \
    src/main/resources/db/migration/core/V1__init_core.sql; do
    [[ -e $TARGET_DIR/$rel ]] || missing+=("$rel")
done
if [[ ${#missing[@]} -gt 0 ]]; then
    echo
    echo "  WARNING: The following expected paths were not found after instantiation:"
    printf '    - %s\n' "${missing[@]}"
    echo "  Review the service directory manually before building."
else
    ok "Minimum viable structure verified."
fi

cat <<EOF

=== Service Created Successfully ===

  Location : $TARGET_DIR

Next steps:
  1. Open the service in your IDE: $TARGET_DIR
  2. Review pom.xml — update groupId if needed (currently: com.company)
  3. Add service-owned business Flyway migrations:
       src/main/resources/db/migration/<context>/
  4. Implement domain / application / adapter layers
  5. Select and enable optional capabilities in application.yml:
       platform.idempotency.enabled=true
       platform.messaging.outbox.enabled=true
       platform.messaging.inbox.enabled=true
       platform.cache.enabled=true
       platform.messaging.kafka.enabled=true
  6. Add tests
  7. Verify the build:
       cd $TARGET_DIR
       ./mvnw -U -B -ntp clean verify

  Do NOT add production business schema to the golden template.
  Do NOT enable optional capabilities unless explicitly required.

EOF
