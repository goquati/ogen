package de.quati.ogen.plugin.intern.codegen

import de.quati.kotlin.util.groupByNotNull
import de.quati.kotlin.util.poet.PackageName
import de.quati.ogen.plugin.intern.model.Component
import de.quati.ogen.plugin.intern.model.ComponentName
import de.quati.ogen.plugin.intern.model.ElementDiscriminatorInfo
import de.quati.ogen.plugin.intern.model.Spec
import de.quati.ogen.plugin.intern.model.config.SpecConfig


internal class CodeGenContext(
    val specConfig: SpecConfig,
    val spec: Spec,
    val globalGenContext: GlobalGenContext,
) : ComponentsContext by spec.components {
    val utilConfig = globalGenContext.specConfigs.util
    val packageModel: PackageName = specConfig.modelConfig.packageName
    val typeMappings = specConfig.modelConfig.typeMappings
    val schemaMappings = specConfig.modelConfig.schemaMappings
    val schemaPostfix = specConfig.modelConfig.postfix

    val discriminatorInfoMap: Map<ComponentName.Schema, ElementDiscriminatorInfo>
    val allSchemas = spec.components.schemas
    val schemaAliases = spec.components.schemaAliases
    val childSchemas = allSchemas.values.groupByNotNull { it.name.getParent() }
    val enumSchemas = allSchemas.values.filterIsInstance<Component.Schema.EnumString>().toSet()

    init {
        // The parser leaves untyped every sealed interface whose tags disagree with another's for the same class.
        discriminatorInfoMap = allSchemas.values
            .filterIsInstance<Component.Schema.SealedInterface>()
            .flatMap { si -> si.schemas.map { (tag, schema) -> Triple(schema.resolveAlias().name, tag, si) } }
            .groupBy { it.first }
            .mapValues { (schemaName, uses) ->
                val tag = uses.map { it.second }.distinct().singleOrNull()
                val discriminator = uses.map { it.third.discriminatorName }.distinct().singleOrNull()
                check(tag != null && discriminator != null) { "Sealed interfaces disagree on the tag of '$schemaName'" }
                ElementDiscriminatorInfo(
                    discriminatorName = discriminator,
                    elementName = tag,
                    interfaces = uses.map { it.third }.distinct(),
                )
            }
    }
}