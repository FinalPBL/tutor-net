# syntax=docker/dockerfile:1

FROM golang:1.24.8-alpine AS builder

ARG MINIO_VERSION=RELEASE.2025-10-15T17-29-55Z
ARG MC_VERSION=RELEASE.2025-08-13T08-35-41Z

RUN apk add --no-cache \
    bash \
    git \
    make \
    perl \
    ca-certificates

WORKDIR /src

# ------------------------------------------------------------
# Build MinIO server from the pinned upstream release.
# Use the upstream Makefile so release metadata/ldflags are kept.
# ------------------------------------------------------------

RUN git clone \
      --depth 1 \
      --branch "${MINIO_VERSION}" \
      https://github.com/minio/minio.git \
      /src/minio

RUN make -C /src/minio build && \
    mkdir -p /out && \
    install -m 0755 /src/minio/minio /out/minio

# ------------------------------------------------------------
# Build MinIO Client (mc) from its pinned upstream release.
# ------------------------------------------------------------

RUN git clone \
      --depth 1 \
      --branch "${MC_VERSION}" \
      https://github.com/minio/mc.git \
      /src/mc

RUN make -C /src/mc build && \
    install -m 0755 /src/mc/mc /out/mc

# ------------------------------------------------------------
# Runtime
# ------------------------------------------------------------

FROM alpine:3.22

RUN apk add --no-cache \
      ca-certificates \
      tzdata && \
    addgroup -g 1000 minio && \
    adduser \
      -D \
      -H \
      -u 1000 \
      -G minio \
      minio

COPY --from=builder /out/minio /usr/local/bin/minio
COPY --from=builder /out/mc /usr/local/bin/mc

ENV MC_CONFIG_DIR=/tmp/.mc

USER 1000:1000

EXPOSE 9000 9001

VOLUME ["/data"]

ENTRYPOINT ["minio"]
