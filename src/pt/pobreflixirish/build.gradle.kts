import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Pobreflix Irish"
    versionCode = 7
    contentWarning = ContentWarning.NSFW
    libVersion = "16"

    source {
        lang = "pt-BR"
        baseUrl = "https://www.pobreflix.irish"
    }
}

dependencies {
    implementation(project(":lib:fireplayerextractor"))
    implementation(project(":lib:universalextractor"))
    implementation(project(":lib:playlistutils"))
    implementation(project(":lib:unpacker"))
}
