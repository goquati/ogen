package de.quati.ogen

import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@kotlin.jvm.JvmInline
@Serializable
value class CustomerId(val value: Uuid)
