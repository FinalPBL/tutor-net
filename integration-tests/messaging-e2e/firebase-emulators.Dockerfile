# Offline-ready Firebase Auth + Firestore emulator image for kernel-isolated E10/E11 tests.
# Build context MUST be the repository root so this image reuses the exact committed
# services/messaging-service/firebase/package-lock.json and firestore rules/indexes.
#
# Build online during the pre-stage phase. Firestore is a separately downloaded JAR;
# Auth is bundled in the package-lock-pinned Firebase CLI and is started during staging.
# Run exclusively with --pull never inside compose.internal.yaml's internal network.
FROM eclipse-temurin:21-jre-alpine@sha256:51ab5e3302e7141ce665ca3ea85e8b5cd648eafbc3c0c90dd79d6537684e4555

RUN apk add --no-cache nodejs npm curl iproute2 \
    && addgroup -S -g 65532 appgroup \
    && adduser -S -D -H -u 65532 -G appgroup appuser \
    && mkdir -p /app /opt/firebase-cache/firebase/emulators /var/run/firebase-work /var/run/firebase-config

WORKDIR /app

ENV FIREBASE_EMULATORS_PATH=/opt/firebase-cache/firebase/emulators \
    HOME=/var/run/firebase-config \
    XDG_CONFIG_HOME=/var/run/firebase-config \
    XDG_CACHE_HOME=/var/run/firebase-config/.cache \
    TMPDIR=/tmp \
    CI=true \
    NO_UPDATE_NOTIFIER=1 \
    DO_NOT_TRACK=1 \
    FIREBASE_SKIP_UPDATE_CHECK=true

COPY services/messaging-service/firebase/package.json ./package.json
COPY services/messaging-service/firebase/package-lock.json ./package-lock.json
COPY services/messaging-service/firebase/firestore.rules ./firestore.rules
COPY services/messaging-service/firebase/firestore.indexes.json ./firestore.indexes.json
COPY integration-tests/messaging-e2e/firebase.internal.json ./firebase.internal.json

RUN npm ci --ignore-scripts --no-audit --no-fund \
    && node /app/node_modules/firebase-tools/lib/bin/firebase.js setup:emulators:firestore \
    && node /app/node_modules/firebase-tools/lib/bin/firebase.js emulators:exec --only auth,firestore --project demo-tutornet --config /app/firebase.internal.json "true" \
    && set -- /opt/firebase-cache/firebase/emulators/cloud-firestore-emulator-*.jar \
    && test "$#" -eq 1 \
    && sha256sum "$1" > /opt/firebase-cache/emulator-jar.sha256 \
    && test -s /opt/firebase-cache/emulator-jar.sha256 \
    && emulator_jar_sha256="$(cut -d ' ' -f 1 /opt/firebase-cache/emulator-jar.sha256)" \
    && package_lock_sha256="$(sha256sum /app/package-lock.json | cut -d ' ' -f 1)" \
    && firebase_tools_package_integrity="$(node -p "require('/app/package-lock.json').packages['node_modules/firebase-tools'].integrity")" \
    && firebase_tools_version="$(node -p "require('/app/node_modules/firebase-tools/package.json').version")" \
    && test -n "$firebase_tools_package_integrity" \
    && printf '{"projectId":"demo-tutornet","firebaseToolsVersion":"%s","firebaseToolsPackageIntegrity":"%s","packageLockSha256":"%s","emulatorJarSha256":"%s"}\n' \
        "$firebase_tools_version" "$firebase_tools_package_integrity" "$package_lock_sha256" "$emulator_jar_sha256" \
        > /opt/firebase-cache/provenance.json \
    && chown -R 65532:65532 /app /opt/firebase-cache /var/run/firebase-work /var/run/firebase-config

WORKDIR /var/run/firebase-work
USER 65532:65532

EXPOSE 8085 9099

ENTRYPOINT ["node", "/app/node_modules/firebase-tools/lib/bin/firebase.js", "emulators:start", "--only", "auth,firestore", "--project", "demo-tutornet", "--config", "/app/firebase.internal.json"]
