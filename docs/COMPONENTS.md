# Module components and catalog

Use @ModuleComponent on a concrete module-local class. Package discovery finds these components automatically; explicit class and named instance registrations can use builder.component(instanceId, Component.class). Components are created before the module lifecycle entrypoint and use constructor injection with cycle and ambiguity detection. Public interfaces marked @ModuleApi or @NamedInterface are published; other components remain local. AutoCloseable resources and annotated event listeners are owned by the instance lifecycle. Package-discovered lifecycle entrypoints also support constructor injection.

The immutable ModuleCatalog exposes validated module descriptors and architecture reports. runtime.catalog() represents the runtime's selected set.

Components should not inject services published later by their own lifecycle start callback; use a component-published API or defer that lookup. Explicit user-created factories can access context.components() directly.
