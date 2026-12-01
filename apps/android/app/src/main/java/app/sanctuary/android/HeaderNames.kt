package app.sanctuary.android

/** Prefer the account's first name; never expose an email as the personal header. */
internal fun firstNameForHeader(vararg candidates: String?): String? = candidates
    .mapNotNull { it?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { name -> name.isNotBlank() && '@' !in name } }
    .firstOrNull()
