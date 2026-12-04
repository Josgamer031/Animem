package com.example

import com.example.data.GlobalSearchMatcher
import com.example.data.LatanimeParser
import com.example.data.SomosKudasaiParser
import com.example.model.AnimeProvider
import com.example.model.AnimeSummary
import com.example.model.NewsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SomosKudasaiAndGlobalSearchTest {

    @Test
    fun parseWpRestJson_extractsTitleCoverCategoryAuthorAndParagraphs() {
        val json = """
            [
              {
                "id": 45123,
                "date_gmt": "2026-12-03T18:30:00",
                "link": "https://somoskudasai.com/noticias/anime/dandadan-confirma-nueva-temporada/",
                "title": { "rendered": "&#171;Dandadan&#187; confirma su tercera temporada" },
                "excerpt": { "rendered": "<p>El estudio Science SARU revel&oacute; un nuevo avance promocional.</p>" },
                "content": { "rendered": "<p>La adaptaci&oacute;n al anime de Dandadan regresar&aacute; pr&oacute;ximamente con nuevos episodios.</p><p>Tambi&eacute;n se confirm&oacute; el regreso del elenco principal de voces.</p>" },
                "_embedded": {
                  "author": [{ "name": "Kudasai Redacci&oacute;n" }],
                  "wp:featuredmedia": [{ "source_url": "https://somoskudasai.com/wp-content/uploads/2026/12/dandadan-cover.jpg" }],
                  "wp:term": [[{ "name": "Anime" }]]
                }
              }
            ]
        """.trimIndent()

        val page = SomosKudasaiParser.parseWpRestJson(json, NewsCategory.ANIME, currentPage = 1, perPage = 20)
        assertEquals(1, page.articles.size)
        val article = page.articles.first()
        assertEquals("45123", article.id)
        assertEquals("«Dandadan» confirma su tercera temporada", article.title)
        assertEquals("https://somoskudasai.com/wp-content/uploads/2026/12/dandadan-cover.jpg", article.imageUrl)
        assertEquals("Anime", article.categoryLabel)
        assertEquals("Kudasai Redacción", article.author)
        assertEquals(2, article.contentParagraphs.size)
        assertTrue(article.summary.contains("Science SARU"))
    }

    @Test
    fun parseRssFeed_extractsArticlesAndMediaImage() {
        val rss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <item>
                  <title>El manga de Sakamoto Days supera nueva marca de copias</title>
                  <link>https://somoskudasai.com/noticias/manga/sakamoto-days-marca/</link>
                  <pubDate>Thu, 03 Dec 2026 14:00:00 +0000</pubDate>
                  <dc:creator>Editorial Kudasai</dc:creator>
                  <category>Manga</category>
                  <media:content url="https://somoskudasai.com/img/sakamoto.jpg" />
                  <description><![CDATA[<p>La popular obra de acci&oacute;n contin&uacute;a sumando lectores en todo el mundo.</p>]]></description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val page = SomosKudasaiParser.parseRssFeed(rss, NewsCategory.ALL, currentPage = 1)
        assertEquals(1, page.articles.size)
        val article = page.articles.first()
        assertEquals("El manga de Sakamoto Days supera nueva marca de copias", article.title)
        assertEquals("https://somoskudasai.com/img/sakamoto.jpg", article.imageUrl)
        assertEquals("Manga", article.categoryLabel)
        assertEquals("Editorial Kudasai", article.author)
        assertTrue(article.publishedLabel.isNotBlank())
    }

    @Test
    fun parseNewsHtmlAndDetail_extractsModernDivAnchorCardsAndBody() {
        val listingHtml = """
            <html><body>
              <main>
                <div class="grid">
                  <div class="wrapper">
                    <picture><source srcset="https://somoskudasai.com/wp-content/uploads/frieren.webp 1x" /><img src="data:image/gif;base64,R0lGOD" /></picture>
                    <h2><a href="/noticias/anime/frieren-temporada-2/">Frieren anuncia fecha oficial de estreno</a></h2>
                    <p>La nueva entrega llegar&aacute; el pr&oacute;ximo a&ntilde;o con producci&oacute;n renovada.</p>
                    <time datetime="2026-12-01T10:00:00Z">1 dic 2026</time>
                  </div>
                </div>
              </main>
            </body></html>
        """.trimIndent()

        val listing = SomosKudasaiParser.parseNewsHtml(listingHtml, NewsCategory.ANIME, currentPage = 1)
        assertEquals(1, listing.articles.size)
        val first = listing.articles.first()
        assertEquals("https://somoskudasai.com/noticias/anime/frieren-temporada-2/", first.url)
        assertEquals("Frieren anuncia fecha oficial de estreno", first.title)
        assertEquals("https://somoskudasai.com/wp-content/uploads/frieren.webp", first.imageUrl)

        val detailHtml = """
            <html>
              <head>
                <meta property="og:image" content="https://somoskudasai.com/wp-content/uploads/frieren-hero.jpg" />
              </head>
              <body>
                <article>
                  <h1 class="entry-title">Frieren anuncia fecha oficial de estreno</h1>
                  <div class="entry-content">
                    <p>El comit&eacute; de producci&oacute;n confirm&oacute; hoy el calendario de emisi&oacute;n para la esperada continuaci&oacute;n.</p>
                    <p>Adem&aacute;s, se presentaron los dise&ntilde;os oficiales de los nuevos personajes.</p>
                    <img src="https://somoskudasai.com/wp-content/uploads/frieren-char.jpg" />
                  </div>
                </article>
              </body>
            </html>
        """.trimIndent()

        val detail = SomosKudasaiParser.parseArticleDetail(first, detailHtml)
        assertEquals("https://somoskudasai.com/wp-content/uploads/frieren-hero.jpg", detail.article.imageUrl)
        assertEquals(2, detail.paragraphs.size)
        assertEquals(listOf("https://somoskudasai.com/wp-content/uploads/frieren-char.jpg"), detail.inlineImages)
    }

    @Test
    fun mergeGlobalSearchResults_pairsDubAndSub_andExcludesCastellanoInFavorOfLatino() {
        val jkItems = listOf(
            AnimeSummary(
                slug = "dandadan",
                title = "Dandadan",
                url = "https://jkanime.net/dandadan/",
                coverUrl = "https://cdn.example.com/dandadan-jk.jpg",
                type = "Anime",
                provider = AnimeProvider.JKANIME
            ),
            AnimeSummary(
                slug = "one-piece",
                title = "One Piece",
                url = "https://jkanime.net/one-piece/",
                coverUrl = "https://cdn.example.com/op-jk.jpg",
                type = "Anime",
                provider = AnimeProvider.JKANIME
            ),
            AnimeSummary(
                slug = "solo-leveling-2",
                title = "Solo Leveling Season 2",
                url = "https://jkanime.net/solo-leveling-2/",
                coverUrl = "https://cdn.example.com/sl2-jk.jpg",
                type = "Anime",
                provider = AnimeProvider.JKANIME
            )
        )

        val latHtml = """
            <html><body>
              <div class="row">
                <div class="col-md-4">
                  <a href="https://latanime.org/anime/dandadan-castellano">
                    <div class="series"><h2 class="my-1">Dandadan Castellano</h2></div>
                  </a>
                </div>
                <div class="col-md-4">
                  <a href="https://latanime.org/anime/dandadan">
                    <div class="series"><h2 class="my-1">Dandadan</h2></div>
                  </a>
                </div>
                <div class="col-md-4">
                  <a href="https://latanime.org/anime/dandadan-latino">
                    <div class="series"><h2 class="my-1">Dandadan Latino</h2></div>
                  </a>
                </div>
                <div class="col-md-4">
                  <a href="https://latanime.org/anime/one-piece-castellano">
                    <div class="series"><h2 class="my-1">One Piece Castellano</h2></div>
                  </a>
                </div>
                <div class="col-md-4">
                  <a href="https://latanime.org/anime/dragon-ball-daima-latino">
                    <div class="series"><h2 class="my-1">Dragon Ball Daima Latino</h2></div>
                  </a>
                </div>
              </div>
            </body></html>
        """.trimIndent()

        val latItems = LatanimeParser.parseDirectoryOrSearch(latHtml, 1).items

        val merged = GlobalSearchMatcher.mergeResults(
            query = "Dandadan",
            jkItems = jkItems,
            latItems = latItems
        )

        val dandadan = merged.firstOrNull { it.title.equals("Dandadan", ignoreCase = true) }
        assertNotNull(dandadan)
        assertTrue(dandadan!!.hasBoth)
        assertTrue(dandadan.hasDub)
        assertTrue(dandadan.hasSub)
        assertEquals("dandadan-latino", dandadan.latAnime?.slug)
        assertEquals(dandadan, merged.first())

        val onePiece = merged.firstOrNull { it.title == "One Piece" }
        assertNotNull(onePiece)
        assertTrue(onePiece!!.hasSub)
        assertFalse(onePiece.hasDub)
        assertNull(onePiece.latAnime)

        val sl2 = merged.firstOrNull { it.title == "Solo Leveling Season 2" }
        assertNotNull(sl2)
        assertTrue(sl2!!.hasSub)
        assertFalse(sl2.hasDub)

        val daima = merged.firstOrNull { it.title == "Dragon Ball Daima" }
        assertNotNull(daima)
        assertTrue(daima!!.hasDub)
        assertFalse(daima.hasSub)
        assertNull(daima.jkAnime)
    }
}
