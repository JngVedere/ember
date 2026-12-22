pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "Ember"
include(":app", ":core", ":features:audio", ":features:display", ":features:wifi", ":features:gpu", ":features:controller")
include(":features:tools")
include(":features:google")
include(":features:updates")
include(":features:stylus")
include(":features:themestore")
