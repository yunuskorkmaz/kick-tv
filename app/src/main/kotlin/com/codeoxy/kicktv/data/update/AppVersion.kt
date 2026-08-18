package com.codeoxy.kicktv.data.update

/**
 * A `major.minor.patch` app version.
 *
 * Release tags are compared as numbers rather than strings: "v1.10.0" is
 * newer than "v1.9.0" even though it sorts before it lexically.
 */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<AppVersion> {

    override fun compareTo(other: AppVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        /**
         * Accepts what GitHub release tags and `versionName` actually look
         * like: an optional `v` prefix, one to three numeric parts, and an
         * optional `-beta` / `+build` suffix that carries no ordering we can
         * rely on. Anything else returns null rather than being guessed at —
         * an unparseable version means "don't offer an update", never
         * "offer it anyway".
         */
        fun parse(raw: String?): AppVersion? {
            val withoutPrefix = raw?.trim()?.removePrefix("v")?.removePrefix("V") ?: return null
            val core = withoutPrefix.substringBefore('-').substringBefore('+')
            val parts = core.split('.')
            if (core.isEmpty() || parts.size > 3) return null
            val numbers = parts.map { part -> part.toIntOrNull()?.takeIf { it >= 0 } ?: return null }
            return AppVersion(
                major = numbers[0],
                minor = numbers.getOrElse(1) { 0 },
                patch = numbers.getOrElse(2) { 0 },
            )
        }
    }
}
