import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "TuDorama"
    versionCode = 1
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "es"
        baseUrl = "https://tudorama.com"
    }

    deeplink {
        path("/serie/..*")
        path("/pelicula/..*")
    }
}

dependencies {
    implementation(project(":lib:abyssextractor"))
    implementation(project(":lib:byseplayer"))
    implementation(project(":lib:pixeldrainextractor"))
    implementation(project(":lib:playlisttoken"))
    implementation(project(":lib:streamwishextractor"))
    implementation(project(":lib:universalextractor"))
    implementation(project(":lib:vidhideextractor"))
    implementation(project(":lib:voeextractor"))
}
