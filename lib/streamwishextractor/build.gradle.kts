plugins {
    alias(kei.plugins.library)
}

dependencies {
    implementation(project(":lib:unpacker"))
    implementation(project(":lib:playlisttoken"))
    implementation(project(":lib:playlistutils"))
    implementation(project(":lib:synchrony"))
}
