import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Cinefilia Malversa"
    versionCode = 2
    contentWarning = ContentWarning.MIXED
    libVersion = "16"

    source {
        lang = "es"
        baseUrl = "https://ok.ru/cinefiliamalversa"
    }

    deeplink {
        path("/cinefiliamalversa/topic/..*")
        path("/group/70000006188245/topic/..*")
    }
}

dependencies {
    implementation(project(":lib:filemoonextractor"))
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:vidhideextractor"))
}
