package com.lafz.keyboard.net

// The shapes of the JSON answers. Gson fills these classes by the names of the fields.
// A field that is missing in the JSON becomes null, 0 or false.

data class ServerAnswer(
    val token: String?,
    val user: ServerUser?,
    val board: String?,
    val boardAt: Long,
    val text: String?,
    val engine: String?,
    val error: String?,
)

data class ServerUser(val name: String, val email: String, val look: String?, val board: String?, val boardAt: Long)

data class GeminiAnswer(val candidates: List<GeminiCandidate>?)
data class GeminiCandidate(val content: GeminiContent?)
data class GeminiContent(val parts: List<GeminiPart>?)
data class GeminiPart(val text: String?, val thought: Boolean)

data class RouterAnswer(val choices: List<RouterChoice>?)
data class RouterChoice(val message: RouterMessage?)
data class RouterMessage(val content: String?)
