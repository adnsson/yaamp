pluginManagement {
  repositories {
    gradlePluginPortal()
    google()
    mavenCentral()
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "Music"

include(":app")
// GitHub Actions: build library dari source. Di HP: pakai AAR di app/libs/.
if (System.getenv("GITHUB_ACTIONS") == "true") {
  listOf(
    "decent-usb-audio-driver",
    "decent-usb-audio-wrapper-media3",
    "decent-media3-decoder-flac",
  ).forEach { name ->
    include(":$name")
    project(":$name").projectDir = file("decent-player/libs/$name")
  }
}
