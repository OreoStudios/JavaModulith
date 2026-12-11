# Event recovery

Register reversible event-specific codecs through `builder.eventCodec(codec)` before starting the runtime. Only new codec-encoded publications can be replayed. Existing textual payloads remain readable for manual diagnostics.

`runtime.events().recoverFailed(batchSize)` atomically claims failed records, decodes the event and delivers it only to its original, uniquely identified listener. Existing pending entries are deliberately not replayed because they may be in flight. A crash during a claim may require operator reconciliation. Stable explicit listener IDs and idempotent handlers are required; this is at-least-once delivery, not exactly-once or a transactional outbox.

Optional `EventRetryCoordinator` runs bounded retry passes on a host-owned scheduled executor. Use a scheduler separate from the event executor and never call recovery on an engine/render thread. Close the coordinator before stopping the runtime. The host chooses the interval; attempts are not capped or persisted by this initial implementation. Legacy journals can opt into the new recovery SPI.
