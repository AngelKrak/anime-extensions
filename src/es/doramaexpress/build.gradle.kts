import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "DoramaExpress"
    versionCode = 1
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "es"
        baseUrl = "https://doramaexpress.com"
    }

    deeplink {
        path("/serie/..*")
        path("/movies/..*")
    }
}

dependencies {
    implementation(project(":lib:abyssextractor"))
    implementation(project(":lib:byseplayer"))
    implementation(project(":lib:doodextractor"))
    implementation(project(":lib:luluextractor"))
    implementation(project(":lib:mixdropextractor"))
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:playlisttoken"))
    implementation(project(":lib:streamtapeextractor"))
    implementation(project(":lib:streamwishextractor"))
    implementation(project(":lib:uqloadextractor"))
    implementation(project(":lib:vidguardextractor"))
    implementation(project(":lib:vidhideextractor"))
    implementation(project(":lib:vkextractor"))
    implementation(project(":lib:voeextractor"))
}
