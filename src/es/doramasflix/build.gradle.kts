import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Doramasflix"
    versionCode = 66
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "es"
        baseUrl {
            mirrors(
                "https://doramasflix.in",
                "https://doramasflix.io",
                "https://doramasflix.co",
            )
        }
    }

    deeplink {
        path("/doramas-online/..*")
        path("/peliculas-online/..*")
        path("/variedades-online/..*")
        path("/episodios/..*")
        path("/doramas/..*")
        path("/peliculas/..*")
        path("/variedades/..*")
        path("/capitulos/..*")
        path("/temporadas/..*")
    }
}

dependencies {
    implementation(project(":lib:playlisttoken"))
    implementation(project(":lib:vudeoextractor"))
    implementation(project(":lib:uqloadextractor"))
    implementation(project(":lib:streamwishextractor"))
    implementation(project(":lib:byseplayer"))
    implementation(project(":lib:streamlareextractor"))
    implementation(project(":lib:youruploadextractor"))
    implementation(project(":lib:streamtapeextractor"))
    implementation(project(":lib:doodextractor"))
    implementation(project(":lib:voeextractor"))
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:mp4uploadextractor"))
    implementation(project(":lib:mixdropextractor"))
    implementation(project(":lib:burstcloudextractor"))
    implementation(project(":lib:fastreamextractor"))
    implementation(project(":lib:upstreamextractor"))
    implementation(project(":lib:vidhideextractor"))
}
