package eu.kanade.tachiyomi.extension.tr.hentaiturk

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.time.OffsetDateTime

private const val CDN = "https://cdn.hentaiturk.com"

private val ID_REGEX = Regex("""/galeri/(\d+)""")
private val STRING_LITERAL = Regex(""""(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'""")
private val DATE_REGEX = Regex(""""datePublished"\s*:\s*"([^"]+)"""")

// Sitenin ana sayfasındaki kategori listesi (adres parçası = slug).
private val CATEGORIES = listOf(
    "Tümü" to "",
    "Büyük Göğüsler" to "buyuk-gogusler",
    "Tek Kadın" to "tek-kadin",
    "Tek Erkek" to "tek-erkek",
    "İçine Boşalma" to "icine-bosalma",
    "Oral Seks" to "oral-seks-2",
    "Erotik Yüz İfadesi" to "erotik-yuz-ifadesi",
    "Tam Renkli" to "tam-renkli",
    "Anal Seks" to "anal-seks",
    "Ensest" to "ensest",
    "Çorap" to "corap",
    "Röntgen" to "rontgen",
    "Olgun Kadın" to "olgun-kadin",
    "Büyük Penis" to "buyuk-penis",
    "Okul Üniforması" to "okul-uniformasi",
    "Grup Seks" to "grup-seks",
    "Mozaik Sansür" to "mozaik-sansur",
    "Çoklu Seri" to "coklu-seri",
    "Kıllı" to "killi",
    "Büyük Kalça" to "buyuk-kalca",
    "Öpüşme" to "opusme-2",
    "Gözlüklü" to "gozluklu",
    "Sansürsüz" to "sansursuz",
)

class HentaiTurk : HttpSource() {

    override val name = "HentaiTurk"
    override val baseUrl = "https://hentaiturk.com"
    override val lang = "tr"
    override val supportsLatest = true

    override val client: OkHttpClient = network.cloudflareClient

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")
        .add("Accept-Language", "tr-TR,tr;q=0.9,en-US;q=0.7,en;q=0.6")

    // ---------------------------------------------------------------- Listeler
    // Ana sayfa = tüm arşiv (en yeniden eskiye). Sayfa 1: "/", sayfa N: "/sayfa/N"

    override fun popularMangaRequest(page: Int): Request = GET(pagedUrl("", page), headers)

    override fun popularMangaParse(response: Response): MangasPage = parseListing(response)

    override fun latestUpdatesRequest(page: Int): Request = GET(pagedUrl("", page), headers)

    override fun latestUpdatesParse(response: Response): MangasPage = parseListing(response)

    override fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request {
        val slug = filters.filterIsInstance<CategoryFilter>().firstOrNull()?.slug.orEmpty()
        return when {
            query.isNotBlank() -> {
                val url = "$baseUrl/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", query.trim())
                    .apply { if (page > 1) addQueryParameter("page", page.toString()) }
                    .build()
                GET(url.toString(), headers)
            }
            slug.isNotBlank() -> GET(pagedUrl("/kategoriler/$slug", page), headers)
            else -> popularMangaRequest(page)
        }
    }

    override fun searchMangaParse(response: Response): MangasPage = parseListing(response)

    private fun pagedUrl(base: String, page: Int): String =
        if (page <= 1) "$baseUrl$base".ifEmpty { baseUrl } else "$baseUrl$base/sayfa/$page"

    private fun parseListing(response: Response): MangasPage {
        val document = response.toDocument()

        val mangas = document.select("article.manga-card").mapNotNull { card ->
            val link = card.selectFirst("a[href*=/galeri/]") ?: return@mapNotNull null
            val id = ID_REGEX.find(link.attr("href"))?.groupValues?.get(1) ?: return@mapNotNull null
            SManga.create().apply {
                url = "/galeri/$id"
                title = card.selectFirst(".manga-card-title")?.let { it.attr("title").ifBlank { it.text() } }
                    ?.trim().orEmpty()
                    .ifBlank { "Galeri $id" }
                thumbnail_url = coverOf(card, id)
            }
        }

        // Sitede sonraki sayfa varsa <link rel="next"> / <a rel="next"> bulunur.
        val hasNext = document.selectFirst("a[rel=next], link[rel=next]") != null
        return MangasPage(mangas, hasNext)
    }

    /**
     * Listede kapaklar çoğunlukla <canvas data-ht-src> ile karıştırılmış (scramble) geliyor ve
     * siteye ait JS ile çözülüyor. Düz <img> varsa onu, yoksa karıştırılmamış ilk sayfayı kullanırız.
     */
    private fun coverOf(scope: Element, id: String): String {
        val src = scope.selectFirst("img")?.attr("src").orEmpty()
        return if (src.isNotBlank() && !src.startsWith("data:")) {
            absolute(src)
        } else {
            "$CDN/uploads/mangas/$id/images/1.webp"
        }
    }

    // ---------------------------------------------------------------- Detay

    override fun mangaDetailsParse(response: Response): SManga {
        val document = response.toDocument()
        val id = ID_REGEX.find(response.request.url.encodedPath)?.groupValues?.get(1)
            ?: ID_REGEX.find(document.selectFirst("link[rel=canonical]")?.attr("href").orEmpty())
                ?.groupValues?.get(1)

        val categories = document.select(".md-attr-value a.md-tag[href*=/kategoriler/]")
            .map { it.text().trim() }.filter { it.isNotEmpty() }
        // "Renksiz" / "Renkli" gibi bağlantı olmayan etiketler
        val extraTags = document.select(".md-attr-value span.md-tag")
            .map { it.text().trim() }.filter { it.isNotEmpty() }
        val pages = document.selectFirst(".md-meta-row .bi-file-image")?.parent()?.text()?.trim()

        return SManga.create().apply {
            url = id?.let { "/galeri/$it" } ?: pathOf(response.request.url.toString())
            title = document.selectFirst("h1.md-title")?.text()?.trim()?.takeIf { it.isNotBlank() }
                ?: document.meta("og:title")
            thumbnail_url = id?.let { coverOf(document.selectFirst(".md-cover") ?: document, it) }
            description = listOfNotNull(pages, document.meta("description").takeIf { it.isNotBlank() })
                .joinToString("\n\n")
            genre = (extraTags + categories).distinct().joinToString(", ")
            status = SManga.COMPLETED
        }
    }

    // ---------------------------------------------------------------- Bölüm

    override fun chapterListParse(response: Response): List<SChapter> {
        val document = response.toDocument()
        val id = ID_REGEX.find(response.request.url.encodedPath)?.groupValues?.get(1)
            ?: ID_REGEX.find(document.selectFirst("link[rel=canonical]")?.attr("href").orEmpty())
                ?.groupValues?.get(1)
            ?: return emptyList()

        val readerPath = document.select("a[href*=/g/$id]")
            .map { pathOf(it.attr("href")) }
            .firstOrNull { it == "/g/$id" || it.startsWith("/g/$id/") }
            ?: "/g/$id/1"

        val published = DATE_REGEX.find(document.html())?.groupValues?.get(1).orEmpty()
        val dateMillis = runCatching { OffsetDateTime.parse(published).toInstant().toEpochMilli() }
            .getOrDefault(0L)

        return listOf(
            SChapter.create().apply {
                url = readerPath
                name = "Galeri"
                chapter_number = 1f
                date_upload = dateMillis
            },
        )
    }

    // ---------------------------------------------------------------- Sayfalar
    // Okuyucu sayfasında:  const images = ["https:\/\/cdn.hentaiturk.com\/...\/1.webp?v=...", ...];
    // Dizi serinin TÜM sayfalarını içerir (hangi sayfa açık olursa olsun).

    override fun pageListParse(response: Response): List<Page> {
        val document = response.toDocument()
        val script = document.select("script").joinToString("\n") { it.data().ifBlank { it.html() } }

        val block = Regex("""(?:const|let|var)\s+images\s*=\s*(\[[\s\S]*?\])""")
            .find(script)?.groupValues?.get(1).orEmpty()

        val urls = STRING_LITERAL.findAll(block)
            .map { unescape(it.value.substring(1, it.value.length - 1)) }
            .filter { it.startsWith("http") || it.startsWith("/") }
            .map(::absolute)
            .distinct()
            .toList()

        if (urls.isNotEmpty()) {
            return urls.mapIndexed { i, u -> Page(i, "", u) }
        }

        // Yedek: yalnızca açık olan sayfa
        val single = document.selectFirst("#reader-img")?.attr("src")?.takeIf { it.isNotBlank() }
        return if (single != null) listOf(Page(0, "", absolute(single))) else emptyList()
    }

    override fun imageUrlParse(response: Response): String = ""

    // ---------------------------------------------------------------- Filtre

    override fun getFilterList(): FilterList = FilterList(
        CategoryFilter(),
        Filter.Separator(),
        Filter.Header("Arama kutusuna metin yazılırsa kategori yok sayılır."),
    )

    private class CategoryFilter : Filter.Select<String>(
        "Kategori",
        CATEGORIES.map { it.first }.toTypedArray(),
    ) {
        val slug: String get() = CATEGORIES.getOrNull(state)?.second.orEmpty()
    }

    // ---------------------------------------------------------------- Yardımcılar

    private fun Response.toDocument(): Document =
        Jsoup.parse(body?.string().orEmpty(), request.url.toString())

    private fun Document.meta(name: String): String =
        selectFirst("meta[property=$name], meta[name=$name]")?.attr("content").orEmpty()

    private fun pathOf(raw: String): String {
        val clean = raw.substringBefore('#').substringBefore('?')
        return if (clean.startsWith("http")) {
            "/" + clean.substringAfter("://").substringAfter('/', "")
        } else {
            clean
        }
    }

    private fun absolute(s: String): String = when {
        s.startsWith("http") -> s
        s.startsWith("//") -> "https:$s"
        s.startsWith("/") -> "$baseUrl$s"
        else -> "$baseUrl/$s"
    }

    private fun unescape(s: String): String =
        s.replace("\\/", "/").replace("\\u0026", "&").replace("\\u002F", "/")
}
