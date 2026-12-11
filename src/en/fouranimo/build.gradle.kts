import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Zanix"
    className = "FourAnimo"
    versionCode = 27
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "en"
        baseUrl = "https://zanix.tr"
    }
}

// This module's NanoHTTPD 2.3.1 and core's NanoHTTPD fork both ship these files.
android {
    packaging {
        resources.pickFirsts += "META-INF/nanohttpd/*"
    }
}

dependencies {
    implementation("com.github.NanoHttpd.nanohttpd:nanohttpd:nanohttpd-project-2.3.1")
}
