package com.apps.nudi.agent

import com.apps.nudi.attach.Attachment
import com.apps.nudi.llm.ToolSpec
import org.json.JSONObject

/** One thing Nudi can do. The LLM picks a skill by emitting a tool call with its [name]. */
interface NudiSkill {
    val name: String
    val description: String

    /** JSON Schema for the tool arguments. */
    val parameters: JSONObject

    /** Side-effecting skills (alarms, messages, opening apps) must be confirmed on the panel first. */
    val requiresConfirmation: Boolean
        get() = false

    suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult

    fun toToolSpec(): ToolSpec = ToolSpec(name = name, description = description, parameters = parameters)
}

data class SkillExecutionContext(
    val transcript: String,
    val attachments: List<Attachment>,
)

data class SkillResult(
    val message: String,
    val success: Boolean = true,
)

class SkillRegistry(private val skills: List<NudiSkill>) {
    fun toolSpecs(): List<ToolSpec> = skills.map { it.toToolSpec() }
    fun find(name: String): NudiSkill? = skills.firstOrNull { it.name == name }
}
