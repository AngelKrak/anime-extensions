import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "NetMirror"
    versionCode = 1100
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    // Keep in step with PLATFORMS in NetMirror.kt. The ids are the ones the sources had before
    // they moved to generated ids, so existing libraries keep working.
    listOf(
        "Netflix" to 5181466391484419888L,
        "Prime Video" to 5181466391484419889L,
        "Hotstar" to 5181466391484419890L,
        "Disney" to 5181466391484419891L,
        "Marvel" to 5181466391484419892L,
        "Star Wars" to 5181466391484419893L,
        "Pixar" to 5181466391484419894L,
    ).forEach { (sourceName, sourceId) ->
        source {
            name = sourceName
            lang = "all"
            baseUrl = "https://net89.cc"
            id = sourceId
        }
    }
}

dependencies {
    implementation(project(":lib:cloudflareinterceptor"))
    implementation(project(":lib:playlistutils"))
}
