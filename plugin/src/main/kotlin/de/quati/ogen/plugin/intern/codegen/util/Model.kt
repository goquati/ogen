package de.quati.ogen.plugin.intern.codegen.util

import de.quati.ogen.plugin.intern.codegen.GlobalGenContext
import de.quati.ogen.plugin.intern.tasks.Generator

/**
 * Writes the helper serializers the generated models use. Only the model generator registers them, so without one
 * (no model config, or only `model { skipGeneration = true }`, #155) or without any helper needed (#164) there is no
 * file; a stale one from an earlier run is then deleted with the other unwritten files.
 */
context(c: GlobalGenContext)
internal fun Generator.syncModelUtils() {
    if (!c.hasSerializers) return
    directorySync(packageName = c.utilConfig.model.packageName) {
        sync(fileName = "Serializer.kt") {
            addType(c.buildSerializerTypeSpec())
        }
    }
}
