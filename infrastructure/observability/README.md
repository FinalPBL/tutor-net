# infrastructure/observability/

Observability stack configuration for TutorNET.

## Components

| Component | Purpose |
|---|---|
| OpenTelemetry Collector | Unified telemetry pipeline (traces, metrics, logs) |
| Prometheus | Metrics scraping and storage |
| Grafana | Dashboards and alerting |

## Design Principles

- All services emit OpenTelemetry data using the template's built-in observability foundation
- Structured JSON logs are the canonical log format
- Distributed traces propagate correlation IDs across service boundaries
- Metrics expose JVM, HTTP, and business-relevant indicators

## Current State

No observability stack configuration has been created yet.
Each service already includes the observability foundation from the golden template.
Centralized observability configuration will be added when multiple services
are running and need unified monitoring.
