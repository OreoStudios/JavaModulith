# Typed configuration and constructor injection

For explicitly registered class modules, JavaModulith resolves a unique constructor (or one marked @Inject) from the module context, host-provided external services and authorized module APIs. Explicit factories remain unchanged. No Spring or Minecraft dependency is required.

Opt in with `@ApplicationModule(configuration = true)`, then supply `builder.configurationProvider(descriptor -> ...)`. The host chooses how configuration is persisted; MapModuleConfiguration is an in-memory implementation. Use `context.config(Settings.class)` to read a Java record; @ConfigKey maps fields and @ConfigRange validates numeric values.

After startup `runtime.reload(id)` reloads the provider and calls the existing module's reload callback. It does not restart the module or roll back partially applied user changes on failure. Configuration is saved during normal shutdown. Separate instances receive separate configuration when the provider keys by descriptor ID.

Package discovery retains its existing default factory behavior until constructor injection is integrated into discovery.
