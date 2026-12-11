import io.github.keiyoushi.gradle.api.ContentWarning

plugins {
    alias(kei.plugins.extension)
}

yuzono {
    name = "WatchAnimeHentai"
    versionCode = 1
    contentWarning = ContentWarning.NSFW
    libVersion = "16"

    source {
        name = "WatchAnimeHentai"
        lang = "pt-BR"
        baseUrl = "https://www.watchanimehentai.com"
    }

    deeplink {
        path("/pt/info/..*")
        path("/pt/episodios/..*")
    }
}
