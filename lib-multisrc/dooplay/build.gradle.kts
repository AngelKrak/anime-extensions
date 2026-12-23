plugins {
    alias(kei.plugins.multisrc)
}

yuzono {
    baseVersionCode = 7
    libVersion = "16"

    deeplink {
        path("/.*/..*")
    }
}
