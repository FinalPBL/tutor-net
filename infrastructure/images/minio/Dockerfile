FROM golang:1.26.10-alpine@sha256:87c65a688975c0b1d4585d204874c45ca78354670e3a5f11368c5a492303d696 AS builder

ARG MINIO_VERSION=RELEASE.2025-10-15T17-29-55Z
ARG MC_VERSION=RELEASE.2025-08-13T08-35-41Z

ENV GOTOOLCHAIN=local

RUN apk add --no-cache \
    bash \
    ca-certificates \
    git \
    make \
    perl

WORKDIR /src

COPY verify.go verify_test.go /checks/

RUN git clone \
      --depth 1 \
      --branch "${MINIO_VERSION}" \
      https://github.com/minio/minio.git \
      /src/minio \
    && git clone \
      --depth 1 \
      --branch "${MC_VERSION}" \
      https://github.com/minio/mc.git \
      /src/mc

# Patch dependencies with versions containing fixes reported by Trivy.
RUN cd /src/minio \
    && go get \
      github.com/apache/thrift@v0.24.0 \
      github.com/buger/jsonparser@v1.1.2 \
      github.com/go-jose/go-jose/v4@v4.1.6 \
      github.com/klauspost/compress@v1.18.7 \
      github.com/prometheus/prometheus@v0.311.3 \
      github.com/rabbitmq/amqp091-go@v1.13.0 \
      go.opentelemetry.io/otel/sdk@v1.44.0 \
      golang.org/x/crypto@v0.58.0 \
      golang.org/x/net@v0.62.0 \
      golang.org/x/text@v0.43.0 \
      google.golang.org/grpc@v1.83.2 \
    && GOFLAGS="-mod=mod" make build

RUN cd /src/mc \
    && go get \
      github.com/klauspost/compress@v1.18.7 \
      github.com/prometheus/prometheus@v0.311.3 \
      golang.org/x/crypto@v0.58.0 \
      golang.org/x/net@v0.62.0 \
      golang.org/x/text@v0.43.0 \
      google.golang.org/grpc@v1.83.2 \
    && GOFLAGS="-mod=mod" make build

# Inspect the linked executables, including effective replacement modules, rather
# than assuming go get's exit code proves which dependencies entered each binary.
RUN go test /checks/verify.go /checks/verify_test.go \
    && go run /checks/verify.go /src/minio/minio /src/mc/mc \
    && go version -m /src/minio/minio /src/mc/mc

FROM alpine:3.22@sha256:bfe7ceb9f09ec0566c48fb93356e45a47a00be5a1dd14fa5b909e7709c66b034

RUN apk add --no-cache \
      ca-certificates \
      tzdata \
    && addgroup -g 1000 minio \
    && adduser -D -H -u 1000 -G minio minio \
    && mkdir -p /data \
    && chown -R 1000:1000 /data

COPY --from=builder /src/minio/minio /usr/local/bin/minio
COPY --from=builder /src/mc/mc /usr/local/bin/mc

ENV MC_CONFIG_DIR=/tmp/.mc

USER 1000:1000

EXPOSE 9000 9001

VOLUME ["/data"]

ENTRYPOINT ["minio"]
