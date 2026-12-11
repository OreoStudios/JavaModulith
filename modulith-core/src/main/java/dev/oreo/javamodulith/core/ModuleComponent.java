package dev.oreo.javamodulith.core;

import java.lang.annotation.*;

/** Module-scoped object constructed by JavaModulith. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ModuleComponent {}
