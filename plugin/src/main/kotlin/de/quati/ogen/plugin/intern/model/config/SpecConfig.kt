package de.quati.ogen.plugin.intern.model.config

import de.quati.ogen.plugin.EndpointInfo
import de.quati.ogen.plugin.intern.codegen.CodeGenContext
import de.quati.ogen.plugin.intern.codegen.GlobalGenContext
import de.quati.ogen.plugin.intern.model.Spec
import de.quati.ogen.plugin.intern.oas.OasParseResult
import de.quati.ogen.plugin.intern.parsing.parse
import de.quati.ogen.plugin.intern.OgenException

internal data class SpecConfig(
    /** Names the spec in messages, e.g. its file path. */
    val specName: String,
    /** Reads the spec; called once, on first use of [oasParseResult]. */
    private val parseSpec: () -> OasParseResult,
    val modelConfig: GeneratorConfig.Model,
    val generatorConfigs: List<GeneratorConfig>,
    /** Whether the models and the Spring controller parameters carry Jakarta Bean Validation annotations. */
    val beanValidation: Boolean,
    private val resolveValidatorConfig: () -> ValidatorConfig?,
    val operationIdGenerator: ((EndpointInfo) -> String?)?,
) {
    /** The validator settings: the spec's own over those of `ogen {}`; null if the spec isn't validated. */
    val validatorConfig: ValidatorConfig? get() = resolveValidatorConfig()

    /** The spec as the own parser reads it: loaded with what it refers to, migrated to 3.2, bundled, checked. */
    val oasParseResult: OasParseResult by lazy(parseSpec)

    context(c: GlobalGenContext)
    fun toCodeGenContext() = CodeGenContext(
        specConfig = this,
        spec = toSpec(),
        globalGenContext = c,
    )

    /**
     * The spec code is generated from. As before with swagger-parser, problems in the spec do not stop generation
     * (the validator reports them); only a spec that cannot be read at all does.
     */
    fun toSpec(): Spec {
        val result = oasParseResult
        val api = result.openApi ?: throw OgenException(
            "The spec '$specName' cannot be read:\n" + result.errors.joinToString("\n") { "\t$it" }
        )
        return api.parse(result.sourceVersion!!, this)
    }
}
