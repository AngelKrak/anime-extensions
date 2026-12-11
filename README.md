<div align="center">

|                                                                                                                          Install on Anikku                                                                                                                           |                                            Build                                             |                                                                                 Discord                                                                                 |
|:--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------:|:--------------------------------------------------------------------------------------------:|:-----------------------------------------------------------------------------------------------------------------------------------------------------------------------:|
| [![Install](https://img.shields.io/badge/Click%20here%20to%20install%20repo-gray?style=flat&labelColor=red)](https://intradeus.github.io/http-protocol-redirector/?r=aniyomi://add-repo?url=https://raw.githubusercontent.com/yuzono/anime-repo/repo/index.min.json) | ![CI](https://github.com/yuzono/anime-extensions/actions/workflows/build_push.yml/badge.svg) | [![Discord](https://img.shields.io/discord/1377136877491982366.svg?label=&labelColor=6A7EC2&color=7389D8&logo=discord&logoColor=FFFFFF)](https://discord.gg/85MZhUX688) |

![Visitor Count](https://count.getloli.com/get/@yuzono?theme=capoo-2)
</div>

# ![app icon](./.github/readme-images/app-icon.png) Anikku/Animiru Extensions
Anikku/Animiru is a free and open source anime player for Android 8.0 and above.

This repository contains the available extension catalogues for the [Anikku](https://github.com/komikku-app/anikku) or [Animiru](https://github.com/animiruorg/animiru) forks.

## About this fork

This is a personal fork of [yuzono/anime-extensions](https://github.com/yuzono/anime-extensions). It tracks
upstream `master` and adds extensions that upstream doesn't ship:

### Own extensions

- **Spanish**: TV Anime, AnimeDBS, Drama Dunyam, Narto Drama
- `lib/megaextractor` also resolves Transfer.it links.

### Ported from other community repos

These were copied from their source repos and adapted to this build (lib package names, `yuzono { }`
DSL, icons). Credit goes to their original authors.

From [ProjectNox-org/anime-fonte-extensoes](https://github.com/ProjectNox-org/anime-fonte-extensoes):

- **Portuguese (BR)** (28): Anikatsu, Anikyuu, AnimePlay, Animes HD, Animes Tokyo, AnimesOnline Blue, AnimesOnlines Net, AnimesROLL, AnimeXHD, Animy, Anistream, Aniture PT, Berry Animes, CineVEO, DarkMahou, HypeTv, New Reiwa, Pobreflix Irish, Rede Canais, RedeToons, Saimo TV, SeriesFlixNow, Startflix, Streamberry, Tomato, TopAnimes, WatchAnimeHentai, YUMEFREE

The Nox versions of Animes Digital and DattebayoBR, which fix playback and add filters, replace the
upstream ones.

From [salmanbappi/sb-extensions-source](https://github.com/salmanbappi/sb-extensions-source):

- **Multi** (12): 4KHDHub, Anidap, Animex, Anivix, Castle TV, Lunar, Moviebox, Movix, Nepu, NetMirror, NetMovie, Seanime
- **Bengali** (20): AgniSYS, Amader FTP, Bas play, BDIX Live TV, Bijoy, Cineplexbd, Dflix, DhakaFlix 2, Fanush, Fojik, FtpBd, ICC FTP, InfoMedia, Live Sports, Mango Live TV, Nagordola, Nowhdtime, Roar zone tv, RoarZone, Udvash
- **English** (42): 1MinDrama, 2Dhive, AllAnime, AniChan, Anigato, Anikura, AniLab, AniLight, AnimeSaga, Animesalt, AnimeStream, Animostream, ANIMOTVSLASH, AniNeko, AniSnatch, Anitummy, Bingr, CinemaCity, Cinemaos, Dramanice, FboxTV, Flixer, Fullraces, Gogoanime, HiAnime (ms), Hianimes, Itachi, Miruro.tv, Movies2Watch, Moviewala, Myasiantv, Oneshows, OneTouch TV, Pornhub, Vegamovies, Vidbox, WatchAnimeZ, Watchroo, Zanix, Zanora, ZinkMovies, ZoroTv
- **Hindi** (4): DesiDubAnime, SubDubAnime, Toonhub4u, WatchAnimeWorld

Many of the Bengali sources are BDIX/FTP servers that only work from Bangladeshi ISPs. The
salmanbappi sources need the `extensions.utils` helpers and `AnimeHttpHosterSource` in `core`, the
`jellyfin` theme, a few extractor libs and their changes to `cloudflareinterceptor` and `anilib`,
all ported along with them.

The repository link below installs the **upstream** Yūzōnō catalogue, which doesn't include the
extensions listed above. Build them from this fork with
`./gradlew :src:<lang>:<source>:assembleDebug`.

### Syncing with upstream

```bash
git fetch upstream
git switch master && git merge --ff-only upstream/master
git push origin master
```

## Recommended apps

### [Anikku](https://github.com/komikku-app/anikku)

### [Animiru](https://github.com/animiruorg/animiru)

## How to add the repo

**If you are new to repository/extensions, please read the [Yūzōnō Getting Started guide](https://yuzono.github.io/docs/guides/getting-started#adding-the-extension-repo) first.**

* You can add our repo by visiting the [Yūzōnō Website](https://yuzono.github.io/add-repo-ani)
* Otherwise, copy & paste the following URL:

```html
https://raw.githubusercontent.com/yuzono/anime-repo/repo/index.min.json
```

### Manual downloads

If you prefer to directly download the APK files, they are available via [website](https://yuzono.github.io/extensions-aniyomi/) or directly in this GitHub repository in the [`repo` branch](https://github.com/yuzono/anime-repo/tree/repo/apk).

## Requests

To request a new source or bug fix, [create an issue](https://github.com/yuzono/aniyomi-extensions/issues/new/choose).

Please note that creating an issue does not mean that the source will be added or fixed in a timely
fashion, because the work is volunteer-based. Some sources may also be impossible to do or prohibitively
difficult to maintain.

If you would like to see a request fulfilled and have the necessary skills to do so, consider contributing!
Issues are up-for-grabs for any developer if there is no assigned user already.

## Contributing

Contributions are welcome!

Check out the repo's [issue backlog](https://github.com/yuzono/anime-extensions/issues) for source requests and bug reports.

To get started with development, see [CONTRIBUTING.md](./CONTRIBUTING.md).

It might also be good to read our [CODE_OF_CONDUCT.md](./CODE_OF_CONDUCT.md).

## License

    Copyright 2015 Javier Tomás

    Licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.

## Disclaimer

This project does not have any affiliation with the content providers available.

This project is not affiliated with Anikku/Animiru. Don't ask for help about these extensions at the
official support means of Anikku/Animiru. All credits to the codebase goes to the original contributors.

The developer of this application does not have any affiliation with the content providers available.
