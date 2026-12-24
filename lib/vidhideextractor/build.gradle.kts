plugins {
    alias(kei.plugins.library)
}

dependencies {
    implementation(project(":lib:hlsdash"))
    implementation(project(":lib:playlisttoken"))
    implementation(project(":lib:playlistutils"))
    implementation(project(":lib:unpacker"))
}
