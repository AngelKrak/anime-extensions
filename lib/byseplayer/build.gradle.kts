plugins {
    alias(kei.plugins.library)
}

android {
    sourceSets {
        named("main") {
            manifest.srcFile("AndroidManifest.xml")
        }
    }
}

dependencies {
    implementation(project(":lib:byseaccess"))
}
