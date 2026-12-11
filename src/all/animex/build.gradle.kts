import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Animex"
    className = "Animex"
    versionCode = 1065
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "all"
        baseUrl = "https://animex.one"
    }
}

// This module's NanoHTTPD 2.3.1 and core's NanoHTTPD fork both ship these files.
android {
    packaging {
        resources.pickFirsts += "META-INF/nanohttpd/*"
    }
}

dependencies {
    implementation(project(":lib:playlistutils"))
    implementation(project(":lib:m3u8server"))
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
