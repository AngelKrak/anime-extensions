import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "DoramasLatinoX"
    versionCode = 1
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "es"
        baseUrl = "https://doramaslatinox.com"
    }

    deeplink {
        path("/series/..*")
        path("/peliculas/..*")
    }
}

dependencies {
    implementation(project(":lib:abyssextractor"))
    implementation(project(":lib:dailymotionextractor"))
    implementation(project(":lib:doodextractor"))
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:playlisttoken"))
    implementation(project(":lib:streamwishextractor"))
}
