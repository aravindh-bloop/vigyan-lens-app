pluginManagement {
  includeBuild("build-logic")
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "vigyan-lens"

include(":app")
include(":core:common")
include(":core:designsystem")
include(":core:perf")
include(":core:testing")
include(":platform:camera")
include(":platform:sensors")
include(":platform:ar")
include(":platform:assets")
include(":platform:speech")
include(":ai:llm")
include(":ai:vision")
include(":ai:rag")
include(":ai:cloud")
include(":ai:router")
include(":domain:experiments")
include(":domain:laboratory")
include(":domain:showlearn")
include(":feature:home")
include(":feature:lab")
include(":feature:heroes")
include(":feature:showlearn")
include(":feature:scan")
include(":server")
include(":tools:validate-content")
include(":benchmark")
include(":third_party:gallery")
include(":tools:content-gen")
