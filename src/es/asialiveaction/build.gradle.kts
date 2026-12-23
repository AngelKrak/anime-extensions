import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "AsiaLiveAction"
    versionCode = 64
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "es"
        baseUrl = "https://asialiveaction.com"
    }

    deeplink {
        path("/tv/..*")
        path("/pelicula/..*")
        path("/e/..*")
        path("/f/..*")
    }
}

dependencies {
    implementation(project(":lib:byseplayer"))
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:playlisttoken"))
    implementation(project(":lib:streamwishextractor"))
    implementation(project(":lib:vidaraextractor"))
    implementation(project(":lib:vidguardextractor"))
    implementation(project(":lib:vidmolyextractor"))
    implementation(project(":lib:vkextractor"))
}
