pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "Redoble"
include(":app")
// Módulos compartidos (paso 2 del plan: modularizar). :core:common no depende de la app.
include(":core:common")
include(":core:i18n")
include(":core:designsystem")
include(":core:render")
include(":core:data")
include(":core:billing")
include(":feature:scenes")
include(":feature:media")
