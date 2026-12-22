package com.example.pclectmng.occupy.mcp

/** 설명서의 한 쪽. [number]가 null이면 설명서에 없어 따로 적은 내용이다. */
internal class GuidePage(val number: Int?, val title: String, val text: String) {
    /** 1부의 실전 사례. 특정 강의실과 날짜의 예시여서, 기능을 찾을 때는 화면별 안내보다 뒤에 둔다. */
    val example = Regex("""^1부\s+사례""", RegexOption.MULTILINE).containsMatchIn(text)

    private val packedTitle = title.packed()
    private val packedText = text.packed()

    /** 맞는 낱말의 수를 먼저, 그다음 제목에 있는 수와 나온 횟수를 본다. 맞는 낱말이 없으면 null */
    fun score(words: List<String>): Int? {
        val found = words.filter { it in packedText || it in packedTitle }.ifEmpty { return null }
        return found.size * 1000 + found.count { it in packedTitle } * 100 + found.sumOf { packedText.split(it).size - 1 }.coerceAtMost(99)
    }
}

/**
 * 앱 화면에서 하는 방법을 설명하는 사용자 설명서. 내용은 서버에 내장된 user-guide.txt에 있다.
 * docs의 설명서(pptx)를 고치면 `./gradlew :mcpServer:updateUserGuide`로 새로 쓴다.
 * 설명서보다 나중에 생긴 화면은 guide-extra.txt에 적는다.
 */
internal object UserGuide {
    val pages: List<GuidePage> = read("/user-guide.txt").split('\u000c').map { page ->
        val (number, title, text) = page.split('\n', limit = 3)
        GuidePage(number.toInt(), title, text.trim())
    } + read("/guide-extra.txt").split('\n', limit = 2).let { (title, text) -> GuidePage(null, title, text.trim()) }

    /** [text]의 낱말이 많이 나오는 쪽부터. 띄어쓰기가 달라도 찾는다. */
    fun search(text: String): List<GuidePage> {
        val words = text.split(Regex("""[\s,·]+""")).map { it.packed() }.filter { it.isNotEmpty() }.distinct()
        return pages.mapNotNull { page -> page.score(words)?.let { page to it } }
            .sortedWith(compareByDescending<Pair<GuidePage, Int>> { it.second / 1000 }.thenBy { it.first.example }.thenByDescending { it.second })
            .map { it.first }
    }

    // Windows에서 내려받은 소스에서는 줄 끝이 CRLF일 수 있다.
    private fun read(name: String) = checkNotNull(UserGuide::class.java.getResourceAsStream(name)) { "$name 이 없음" }.use { it.readAllBytes().decodeToString() }.replace("\r\n", "\n")
}

private fun String.packed() = filterNot { it.isWhitespace() }.lowercase()
