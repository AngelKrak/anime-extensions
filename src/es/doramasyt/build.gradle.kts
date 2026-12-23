import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Doramasyt"
    versionCode = 54
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "es"
        baseUrl = "https://www.doramasyt.com"
    }

    deeplink {
        path("/dorama/..*")
        path("/ver/..*")
    }
}

dependencies {
    implementation(project(":lib:uqloadextractor"))
    implementation(project(":lib:streamsilkextractor"))
    implementation(project(":lib:streamtapeextractor"))
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:voeextractor"))
    implementation(project(":lib:byseplayer"))
    implementation(project(":lib:playlisttoken"))
    implementation(project(":lib:streamwishextractor"))
    implementation(project(":lib:doodextractor"))
    implementation(project(":lib:mixdropextractor"))
    implementation(project(":lib:universalextractor"))
    implementation(project(":lib:megaextractor"))
    implementation(project(":lib:mp4uploadextractor"))
    implementation(project(":lib:luluextractor"))
    implementation(project(":lib:vidguardextractor"))
    implementation(project(":lib:pixeldrainextractor"))
    implementation(project(":lib:mediafireextractor"))
}
