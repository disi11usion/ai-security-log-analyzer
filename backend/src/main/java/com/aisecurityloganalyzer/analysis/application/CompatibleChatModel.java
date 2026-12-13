package com.aisecurityloganalyzer.analysis.application;

import com.aisecurityloganalyzer.model.cloudflare.Scenario;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

record CompatibleChatModel(Function<byte[], byte[]> exchange, String model, int maxCompletion) implements ChatModel {
    CompatibleChatModel(Function<byte[], byte[]> exchange) {
        this(exchange, ChatAnalysisModel.VERSION, 0);
    }

    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    @Override
    public ChatResponse call(Prompt prompt) {
        var messages = List.of(Map.of("role", "system", "content", prompt.getSystemMessage().getText()),
                Map.of("role", "user", "content", prompt.getUserMessage().getText()));
        var fields = new java.util.HashMap<String, Object>(Map.of("model", model, "messages", messages,
                "response_format", Map.of("type", "json_object"), "stream", false));
        if (maxCompletion > 0) fields.put("max_completion_tokens", maxCompletion);
        if (Scenario.GLM.equals(model)) fields.put("chat_template_kwargs", Map.of("enable_thinking", false));
        byte[] response = exchange.apply(JSON.writeValueAsBytes(fields));
        return new ChatResponse(List.of(new Generation(new AssistantMessage(parseContent(model, response)))));
    }

    static String parseContent(String model, byte[] response) {
        try {
            var root = JSON.readTree(response);
            var choices = root.path("choices");
            if (root.has("error") || !model.equals(root.path("model").asString())
                    || !choices.isArray() || choices.size() != 1) {
                throw new AnalysisOutputValidator.InvalidOutput();
            }
            var choice = choices.get(0);
            var message = choice.path("message");
            var content = message.path("content");
            // An explicit empty list in an OpenAI-compatible GLM response contains no calls.
            var calls = message.path("tool_calls");
            boolean emptyGlmCalls = Scenario.GLM.equals(model) && calls.isArray() && calls.isEmpty();
            if (!"stop".equals(choice.path("finish_reason").asString())
                    || !"assistant".equals(message.path("role").asString()) || !content.isString() || content.asString().isBlank()
                    || (message.hasNonNull("tool_calls") && !emptyGlmCalls)
                    || message.hasNonNull("function_call") || message.hasNonNull("refusal")) {
                throw new AnalysisOutputValidator.InvalidOutput();
            }
            return content.asString();
        } catch (JacksonException malformed) {
            throw new AnalysisOutputValidator.InvalidOutput();
        }
    }
}
