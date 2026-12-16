// CI only: looks dependencies up in Google's mirror of Maven Central first. Maven Central itself
// blocks a runner for minutes (429) when its IP has made too many requests.
beforeSettings {
    val mirrorUrl = uri("https://maven-central.storage-download.googleapis.com/maven2/")
    listOf(pluginManagement.repositories, dependencyResolutionManagement.repositories).forEach { repositories ->
        repositories.maven {
            name = "MavenCentralMirror"
            url = mirrorUrl
            mavenContent { releasesOnly() }
        }
    }
    // Declaring a plugin repository turns the default one off, which some included builds rely on.
    pluginManagement.repositories.gradlePluginPortal()
}
