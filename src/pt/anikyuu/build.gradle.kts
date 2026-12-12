import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Anikyuu"
    versionCode = 29
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "pt-BR"
        baseUrl = "https://j-s-an.github.io"
    }
}

dependencies {
    implementation(project(":lib:bloggerextractor"))
    implementation(project(":lib:googledriveplayerextractor"))
    implementation(project(":lib:filemoonextractor"))
    implementation(project(":lib:m3u8server"))
    implementation(project(":lib:playlistutils"))
    implementation(project(":lib:unpacker"))
}
