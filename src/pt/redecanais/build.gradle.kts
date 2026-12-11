import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Rede Canais"
    versionCode = 5
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "pt-BR"
        baseUrl = "https://redecanais.plus"
    }
}

// This module's NanoHTTPD 2.3.1 and core's NanoHTTPD fork both ship these files.
android {
    packaging {
        resources.pickFirsts += "META-INF/nanohttpd/*"
    }
}

dependencies {
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
