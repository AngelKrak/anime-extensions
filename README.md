<div align="center">

| Instalar en Aniyomi | Instalar en Anikku | Build |
|:---:|:---:|:---:|
| [![Instalar](https://img.shields.io/badge/Toca%20para%20instalar%20el%20repo-gray?style=flat&labelColor=red)](https://intradeus.github.io/http-protocol-redirector/?r=aniyomi://add-repo?url=https://raw.githubusercontent.com/angelkrak2013/anime-repo/repo/index.min.json) | [![Instalar](https://img.shields.io/badge/Toca%20para%20instalar%20el%20repo-gray?style=flat&labelColor=red)](https://intradeus.github.io/http-protocol-redirector/?r=anikku://add-repo?url=https://raw.githubusercontent.com/angelkrak2013/anime-repo/repo/index.min.json) | [![CI](https://github.com/angelkrak2013/anime-extensions/actions/workflows/build_push.yml/badge.svg)](https://github.com/angelkrak2013/anime-extensions/actions/workflows/build_push.yml) |

</div>

# ![app icon](./.github/readme-images/app-icon.png) AngelKrak · Código fuente de las extensiones de anime

Código fuente en Kotlin de las extensiones de anime para **Aniyomi, Anikku, Animiru** y forks compatibles.

> [!IMPORTANT]
> **¿Solo quieres instalar las extensiones?** No necesitas este repositorio: aquí solo está el código.
> Las extensiones listas para instalar están en
> [**angelkrak2013/anime-repo**](https://github.com/angelkrak2013/anime-repo).

## Cómo instalar el catálogo

1. Abre la app y ve a **Más → Ajustes → Explorar → Repositorios de extensiones**.
2. Toca **Agregar** (`+`) y pega esta URL:

```text
https://raw.githubusercontent.com/angelkrak2013/anime-repo/repo/index.min.json
```

3. Vuelve a **Explorar → Extensiones** e instala las fuentes que quieras.

<!-- github-only -->
Si GitHub no carga en tu red, usa la misma lista desde Codeberg:

```text
https://codeberg.org/AngelKrak/anime-repo/raw/branch/repo/index.min.json
```

<!-- /github-only -->
Si tu app admite el índice en formato Protobuf, también puedes usar `index.pb` en lugar de
`index.min.json` en la URL.

## Qué es este repositorio

Es un fork de [yuzono/anime-extensions](https://github.com/yuzono/anime-extensions): incluye todas sus
extensiones, se sincroniza con él cada día y agrega otras que yuzono no publica.

### Extensiones propias

- **Español**: TV Anime, AnimeDBS, Drama Dunyam, Narto Drama.
- `lib/megaextractor` también resuelve enlaces de Transfer.it.

### Extensiones de otros repositorios de la comunidad

Se copiaron de sus repositorios originales y se adaptaron a este proyecto (nombres de paquete de las
libs, bloque `yuzono { }` e iconos). El crédito es de sus autores.

De [ProjectNox-org/anime-fonte-extensoes](https://github.com/ProjectNox-org/anime-fonte-extensoes):

- **Portugués (BR)** (28): Anikatsu, Anikyuu, AnimePlay, Animes HD, Animes Tokyo, AnimesOnline Blue, AnimesOnlines Net, AnimesROLL, AnimeXHD, Animy, Anistream, Aniture PT, Berry Animes, CineVEO, DarkMahou, HypeTv, New Reiwa, Pobreflix Irish, Rede Canais, RedeToons, Saimo TV, SeriesFlixNow, Startflix, Streamberry, Tomato, TopAnimes, WatchAnimeHentai, YUMEFREE

Las versiones de Nox de Animes Digital y DattebayoBR, que arreglan la reproducción y añaden filtros,
reemplazan a las de yuzono.

De [salmanbappi/sb-extensions-source](https://github.com/salmanbappi/sb-extensions-source):

- **Multi-idioma** (12): 4KHDHub, Anidap, Animex, Anivix, Castle TV, Lunar, Moviebox, Movix, Nepu, NetMirror, NetMovie, Seanime
- **Bengalí** (20): AgniSYS, Amader FTP, Bas play, BDIX Live TV, Bijoy, Cineplexbd, Dflix, DhakaFlix 2, Fanush, Fojik, FtpBd, ICC FTP, InfoMedia, Live Sports, Mango Live TV, Nagordola, Nowhdtime, Roar zone tv, RoarZone, Udvash
- **Inglés** (42): 1MinDrama, 2Dhive, AllAnime, AniChan, Anigato, Anikura, AniLab, AniLight, AnimeSaga, Animesalt, AnimeStream, Animostream, ANIMOTVSLASH, AniNeko, AniSnatch, Anitummy, Bingr, CinemaCity, Cinemaos, Dramanice, FboxTV, Flixer, Fullraces, Gogoanime, HiAnime (ms), Hianimes, Itachi, Miruro.tv, Movies2Watch, Moviewala, Myasiantv, Oneshows, OneTouch TV, Pornhub, Vegamovies, Vidbox, WatchAnimeZ, Watchroo, Zanix, Zanora, ZinkMovies, ZoroTv
- **Hindi** (4): DesiDubAnime, SubDubAnime, Toonhub4u, WatchAnimeWorld

Muchas de las fuentes en bengalí son servidores BDIX/FTP que solo funcionan con proveedores de
internet de Bangladés.

## Dónde vive cada cosa

<!-- github-only -->
| Repositorio | Contenido |
|---|---|
| [angelkrak2013/anime-extensions](https://github.com/angelkrak2013/anime-extensions) | **Principal.** Código fuente y CI que compila, firma y publica los APK. |
| [angelkrak2013/anime-repo](https://github.com/angelkrak2013/anime-repo) | Catálogo publicado: APK, iconos e índices (rama `repo`). |
| [Codeberg: AngelKrak/anime-extensions](https://codeberg.org/AngelKrak/anime-extensions) | Espejo del código fuente. |
| [Codeberg: AngelKrak/anime-repo](https://codeberg.org/AngelKrak/anime-repo) | Espejo del catálogo publicado. |

Los espejos de Codeberg se actualizan solos desde GitHub Actions; no hay que subirles cambios a mano.

<!-- /github-only -->
<!-- codeberg-only
| Repositorio | Contenido |
|---|---|
| [AngelKrak/anime-extensions](https://codeberg.org/AngelKrak/anime-extensions) | Código fuente. |
| [AngelKrak/anime-repo](https://codeberg.org/AngelKrak/anime-repo) | Catálogo publicado: APK, iconos e índices (rama `repo`). |

Estos repositorios se actualizan solos desde GitHub Actions cada vez que cambia el código.

-->
## Cómo funciona la automatización

- **`build_push.yml`**: con cada push a `master` compila las extensiones que cambiaron, las firma con la
  llave del proyecto y las publica en la rama `repo` de `anime-repo`. Después copia esa rama a Codeberg.
- **`sync_upstream.yml`**: cada día fusiona `yuzono/anime-extensions` en `master`. Si hay conflictos, la
  ejecución falla y hay que resolverlos a mano.
- **`mirror.yml`**: copia todas las ramas y etiquetas a Codeberg.
- **`community_sources.yml`**: cada lunes revisa si ProjectNox o salmanbappi agregaron extensiones que
  aquí no están y las lista en un issue. Se portan a mano; para descartar una, se agrega a
  `.github/community-ignore.txt`.

Secretos del repositorio:

| Secreto | Uso |
|---|---|
| `SIGNING_KEY`, `ALIAS`, `KEY_STORE_PASSWORD`, `KEY_PASSWORD` | Firmar los APK. |
| `BOT_PAT` | Publicar en `anime-repo` y subir la sincronización diaria. |
| `BACKUP_PAT`, `CODEBERG_TOKEN` | Actualizar los espejos. |
| `TMDB_API`, `WYZIE_API` | Claves por defecto de la extensión Mapple. |

## Desarrollo

Para empezar, lee [CONTRIBUTING.md](./CONTRIBUTING.md). Para compilar una extensión:

```bash
./gradlew :src:<idioma>:<fuente>:assembleDebug
```

Para traer los cambios de yuzono a mano:

```bash
git fetch upstream
git switch master && git merge upstream/master
git push origin master
```

## Licencia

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

## Aviso legal

Este proyecto no tiene ninguna relación con los proveedores de contenido. Las extensiones solo conectan
la app con sitios públicos de terceros; aquí no se aloja ni se retransmite ningún video.

Este proyecto no está afiliado a Aniyomi, Anikku ni Animiru: no pidas ayuda sobre estas extensiones en
sus canales oficiales. Todo el crédito del código base es de sus autores originales.
