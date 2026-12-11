# Observability and extension discovery

The optional modulith-observability artifact exposes pull-based Prometheus text using ModulithPrometheusExporter.render(runtime). The host supplies its own HTTP endpoint. OpenTelemetryModulithReporter accepts a host-owned Meter; add the OpenTelemetry API dependency at runtime and retain one reporter per runtime. Do not collect on game render threads if the journal performs synchronous database I/O.

Runtime metrics include cumulative event and listener counters, per-instance start/stop counts and the most recent successful startup duration. architectureJson() and architectureMarkdown() export validated runtime descriptors.

ModuleContributor providers can be registered using META-INF/services/dev.oreo.javamodulith.core.ModuleContributor and loaded with builder.discoverContributors(). This is ordinary classpath discovery, not a dynamic plugin classloader or cross-process bridge.
