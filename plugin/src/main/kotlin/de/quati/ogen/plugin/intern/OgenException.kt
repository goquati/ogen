package de.quati.ogen.plugin.intern

/** A failure to report to the user, e.g. an invalid spec; Gradle shows its message and fails the build. */
internal class OgenException(message: String) : RuntimeException(message)
