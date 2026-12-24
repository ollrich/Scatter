package app.scatterto.core

/**
 * Macht aus einer Server-Eingabe („mastodon.social", „https://bsky.social/") eine Basis-URL mit
 * Schema und abschließendem „/" (Retrofit-Anforderung). Ohne Schema gilt https; geprüft wird das
 * ganze Schema, sonst bliebe ein Server wie „httpbin.example" ohne https stehen.
 */
fun normalizeBaseUrl(input: String): String {
    val trimmed = input.trim().removeSuffix("/")
    val hasScheme = trimmed.startsWith("https://") || trimmed.startsWith("http://")
    return if (hasScheme) "$trimmed/" else "https://$trimmed/"
}
