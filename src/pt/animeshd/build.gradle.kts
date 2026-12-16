import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Animes HD"
    theme = "dooplay"
    versionCode = 6
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "pt-BR"
        baseUrl = "https://animeshd.to"
    }
}

dependencies {
    implementation(project(":lib:bloggerextractor"))
}
