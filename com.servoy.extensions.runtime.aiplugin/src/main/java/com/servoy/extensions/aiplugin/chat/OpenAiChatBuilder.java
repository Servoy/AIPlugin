package com.servoy.extensions.aiplugin.chat;

import java.util.List;

import org.mozilla.javascript.annotations.JSFunction;

import com.servoy.extensions.aiplugin.ProviderLoader;
import com.servoy.j2db.documentation.ServoyDocumented;
import com.servoy.j2db.plugins.IClientPluginAccess;
import com.servoy.j2db.scripting.IJavaScriptType;
import com.servoy.j2db.util.Pair;

import dev.langchain4j.service.AiServices;

/**
 * OpenAiChatBuilder is a builder for configuring and creating OpenAI chat
 * clients. Allows setting API key, model name, temperature, and memory token
 * limits for the OpenAI model.
 */
@ServoyDocumented
public class OpenAiChatBuilder extends BaseChatBuilder<OpenAiChatBuilder> implements IJavaScriptType
{
	private String apiKey;
	private String baseUrl;
	private Double temperature;
	private String reasoningEffort;
	private Boolean useResponsesApi;

	/**
	 * The OpenAI model name (default: "gpt-5").
	 */
	private String modelName = "gpt-5";

	/**
	 * Constructs an OpenAiChatBuilder with the given plugin access.
	 *
	 * @param access The client plugin access instance.
	 */
	public OpenAiChatBuilder(IClientPluginAccess access)
	{
		super(access);
	}

	/**
	 * Sets base url for an api like IONOS that is compatible with OpenAI API.
	 *
	 * @param url The base URL.
	 * @return This builder instance.
	 */
	@JSFunction
	public OpenAiChatBuilder baseUrl(String url)
	{
		this.baseUrl = url;
		return this;
	}

	/**
	 * Sets the OpenAI API key.
	 *
	 * @param key The API key.
	 * @return This builder instance.
	 */
	@JSFunction
	public OpenAiChatBuilder apiKey(String key)
	{
		this.apiKey = key;
		return this;
	}

	/**
	 * Sets the OpenAI model name.
	 *
	 * @param modelName The model name.
	 * @return This builder instance.
	 */
	@JSFunction
	public OpenAiChatBuilder modelName(@SuppressWarnings("hiding") String modelName)
	{
		this.modelName = modelName;
		return this;
	}

	/**
	 * Sets the temperature for the OpenAI model.
	 *
	 * @param temperature The temperature value.
	 * @return This builder instance.
	 */
	@JSFunction
	public OpenAiChatBuilder temperature(Double temperature)
	{
		this.temperature = temperature;
		return this;
	}

	/**
	 * The reasoning effort levels accepted by the OpenAI Responses API.
	 *
	 * <p>
	 * Kept as a plain literal list on purpose: this class is loaded by the Servoy documentation
	 * loader ({@code ScriptObjectRegistry.getScriptObjectForClass}) even when the OpenAI provider
	 * JARs are not installed. Referencing an OpenAI SDK type (such as {@code ReasoningEffort.Known})
	 * here would run during class initialization and fail with a {@link NoClassDefFoundError} before
	 * {@link #build()} gets a chance to report the missing provider cleanly via {@link ProviderLoader}.
	 * </p>
	 */
	public static final List<String> VALID_REASONING_EFFORTS = List.of("none", "minimal", "low", "medium", "high", "xhigh", "max");

	/**
	 * Sets the reasoning effort level for reasoning models. Must be one of the values accepted by
	 * the OpenAI Responses API (case-insensitive): {@code none}, {@code minimal}, {@code low},
	 * {@code medium}, {@code high}, {@code xhigh} or {@code max}. Only effective when using the Responses API;
	 * silently ignored for the Chat Completions fallback.
	 *
	 * @param reasoningEffort The reasoning effort level.
	 * @return This builder instance.
	 */
	@JSFunction
	public OpenAiChatBuilder reasoningEffort(@SuppressWarnings("hiding") String reasoningEffort)
	{
		if (reasoningEffort != null)
		{
			String normalized = reasoningEffort.trim().toLowerCase();
			if (!VALID_REASONING_EFFORTS.contains(normalized))
			{
				throw new IllegalArgumentException(
					"Invalid reasoning effort '" + reasoningEffort + "'. Must be one of: " + String.join(", ", VALID_REASONING_EFFORTS));
			}
			this.reasoningEffort = normalized;
		}
		else
		{
			this.reasoningEffort = null;
		}
		return this;
	}

	/**
	 * Explicitly controls whether to use the OpenAI Responses API.
	 * When set to true, the Responses API is used regardless of baseUrl.
	 * When set to false, the Chat Completions API is used regardless of baseUrl.
	 * When not set, the decision is automatic based on the baseUrl.
	 *
	 * @param useResponsesApi Whether to use the Responses API.
	 * @return This builder instance.
	 */
	@JSFunction
	public OpenAiChatBuilder useResponsesApi(@SuppressWarnings("hiding") Boolean useResponsesApi)
	{
		this.useResponsesApi = useResponsesApi;
		return this;
	}

	/**
	 * Builds and returns a ChatClient configured with the specified OpenAI model
	 * settings.
	 *
	 * <p>
	 * IMPORTANT: When you no longer use the ChatClient returned by .build(), do call .close() on it in order to release
	 * resources like MCP server connections or processes.
	 * </p>
	 *
	 * @return A configured ChatClient instance.
	 */
	@Override
	@JSFunction
	public ChatClient build()
	{
		ProviderLoader.ensureAvailable(
			"dev.langchain4j.model.openai.OpenAiStreamingChatModel",
			"OpenAI",
			"openai");
		Pair<AiServices<Assistant>, List< ? extends AutoCloseable>> assistantBuilderAndUsedCloseables = createAssistantBuilder();
		return OpenAiChatDelegate.build(access, assistantBuilderAndUsedCloseables,
			apiKey, modelName, baseUrl, temperature, reasoningEffort, tokens, shouldUseResponsesApi());
	}

	// package-private so that OpenAiChatBuilderTest, in this package, can call it without reflection
	boolean shouldUseResponsesApi()
	{
		if (Boolean.TRUE.equals(useResponsesApi)) return true;
		if (Boolean.FALSE.equals(useResponsesApi)) return false;
		return baseUrl == null || baseUrl.startsWith("https://api.openai.com");
	}
}
