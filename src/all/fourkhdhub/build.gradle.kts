import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "4KHDHub"
    versionCode = 18
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "all"
        id = 1358941295719324683L
        baseUrl = "https://4khdhub.one"
    }
}

dependencies {
    implementation(project(":lib:vidhideextractor"))
}
