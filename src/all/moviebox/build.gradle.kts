import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "Moviebox"
    className = "MovieBox"
    versionCode = 1160
    contentWarning = ContentWarning.SAFE
    libVersion = "16"

    source {
        lang = "all"
        baseUrl = "https://moviebox.ph"
    }
}

// This module's NanoHTTPD 2.3.1 and core's NanoHTTPD fork both ship these files.
android {
    packaging {
        resources.pickFirsts += "META-INF/nanohttpd/*"
    }
}

dependencies {
    implementation(project(":lib:episodemetadatafetcher"))
    implementation(project(":lib:playlistutils"))
    implementation("com.github.NanoHttpd.nanohttpd:nanohttpd:nanohttpd-project-2.3.1")
}
