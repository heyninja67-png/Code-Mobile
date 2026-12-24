package com.ninja.code.data

object ProviderCatalog {
    val presets = listOf(
        ProviderPreset(
            id = "nvidia_nim",
            name = "NVIDIA NIM",
            baseUrl = "https://integrate.api.nvidia.com/v1",
            model = "nvidia/nemotron-3.5-super-vl-120b-a12b",
            hint = "NVIDIA-hosted models. Requires an NVIDIA API key."
        ),
        ProviderPreset(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            model = "openrouter/free",
            hint = "Use openrouter/free or an exact model ID such as a :free variant."
        ),
        ProviderPreset(
            id = "groq",
            name = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            model = "openai/gpt-oss-120b",
            hint = "Fast inference. Free access and model availability depend on your account."
        ),
        ProviderPreset(
            id = "anthropic",
            name = "Anthropic",
            baseUrl = "https://api.anthropic.com",
            model = "claude-sonnet-4-5-20250929",
            format = ApiFormat.ANTHROPIC_MESSAGES,
            hint = "Anthropic Messages API. Billing and model access are managed by Anthropic."
        ),
        ProviderPreset(
            id = "custom",
            name = "Custom OpenAI-compatible",
            baseUrl = "https://api.example.com/v1",
            model = "",
            hint = "Any HTTPS endpoint compatible with OpenAI Chat Completions."
        )
    )

    fun settingsFor(id: String): ProviderSettings {
        val preset = presets.firstOrNull { it.id == id } ?: presets.last()
        return ProviderSettings(
            providerId = preset.id,
            displayName = preset.name,
            baseUrl = preset.baseUrl,
            model = if (preset.id == "anthropic" || preset.id == "custom") "" else preset.model,
            format = preset.format,
            enableWorkspaceTools = preset.format == ApiFormat.OPENAI_CHAT
        )
    }

    fun find(id: String): ProviderPreset? = presets.firstOrNull { it.id == id }
}
