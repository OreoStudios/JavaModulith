# Typed functors and instance lifecycle

Use `functor(Class, parameters, factory)` to configure the default instance of an annotated class module. Use `bind(instanceId, Class, parameters, factory)` to create multiple instances with isolated services and resources. Factories receive a ModuleContext and execute only when their required dependencies are running.

```java
var runtime = ModuleRuntime.builder()
    .bind("wallet.east", WalletModule.class, 100, (p, ctx) -> new WalletModule(p))
    .bind("wallet.west", WalletModule.class, 200, (p, ctx) -> new WalletModule(p))
    .bind("checkout", CheckoutModule.class, settings, (p, ctx) -> new CheckoutModule(p))
    .dependsOn("checkout", "wallet.east::wallet", "wallet.west::wallet")
    .start();
```

A binding inherits declared dependencies unless overridden with `dependsOn`. Select named providers via explicit instance IDs. Consumers resolve APIs with `context.services().require("wallet.east", Wallet.class)` or a typed ServiceKey. Unqualified lookup fails if multiple authorized providers match.

After global startup, `stop(id)`, `start(id)` and `restart(id)` manage a single instance. A provider with running required dependents cannot be stopped. Restart creates a new object and lifecycle scope; failure does not restore the old object. Resources registered with the scope, services and registered listeners are cleaned up. Existing service references are not live proxies. In-flight asynchronous handlers are not cancelled. Named binding listeners are qualified by instance ID.

Package discovery and existing class registration remain available. Bindings currently require a type-level @ApplicationModule declaration. Configuration reload, constructor injection and event recovery are separate work.
