import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Pandrama"
    versionCode = 17
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "es"
        baseUrl {
            mirrors(
                "https://pandrama.eu",
                "https://pandrama.at",
            )
        }
    }
}

dependencies {
    implementation(project(":lib:filemoonextractor"))
    implementation(project(":lib:luluextractor"))
    implementation(project(":lib:okruextractor"))
    implementation(project(":lib:universalextractor"))
    implementation(project(":lib:vidaraextractor"))
    implementation(project(":lib:vidhideextractor"))
    implementation(project(":lib:vidmolyextractor"))
    implementation(project(":lib:vimeosextractor"))
    implementation(project(":lib:vkextractor"))
    implementation(project(":lib:voeextractor"))
}
