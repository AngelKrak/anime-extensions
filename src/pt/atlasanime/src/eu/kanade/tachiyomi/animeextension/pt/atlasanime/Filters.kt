package eu.kanade.tachiyomi.animeextension.pt.atlasanime

import eu.kanade.tachiyomi.animesource.model.AnimeFilter

class SectionFilter(selected: Int = 0) : AnimeFilter.Select<String>("Seção", SECTIONS.map { it.second }.toTypedArray(), selected) {
    val key get() = SECTIONS[state].first
}

val SECTIONS = listOf(
    "most-liked" to "Mais curtidos",
    "top-10" to "Top 10 da semana",
    "top-airing" to "Melhores em lançamento",
    "new-animes" to "Novidades",
    "new-animes-dubbed" to "Novos animes dublados",
    "tag-school" to "De volta às aulas",
    "tag-martial-arts" to "Artes marciais",
    "tag-female-harem" to "Cercado de pretendentes",
    "tag-reincarnation" to "Uma segunda vida",
    "tag-politics" to "Jogos de poder",
    "tag-philosophy" to "Reflexões profundas",
    "tag-super-robot" to "Super robôs gigantes",
    "tag-cute-girls-doing-cute-things" to "Fofura garantida",
    "tag-surreal-comedy" to "Comédia sem lógica",
    "tag-love-triangle" to "Corações divididos",
    "tag-post-apocalyptic" to "Depois do fim do mundo",
    "tag-food" to "De dar água na boca",
    "tag-witch" to "Bruxas e feitiços",
    "tag-magic" to "Magia e feitiçaria",
)
