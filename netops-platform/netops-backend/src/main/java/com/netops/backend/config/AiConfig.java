package com.netops.backend.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the Spring AI ChatClient to the locally hosted Ollama instance running a
 * small-scale DeepSeek model (e.g. deepseek-r1:1.5b or deepseek-coder:1.3b depending
 * on whether narrative or structured reasoning is prioritized).
 *
 * Model + connection details are externalized in application.yml under
 * spring.ai.ollama.* so the model can be swapped without code changes.
 */
@Configuration
public class AiConfig {

    @Bean
    public ChatClient chatClient(OllamaChatModel ollamaChatModel) {
        return ChatClient.builder(ollamaChatModel)
                .defaultSystem("""
                        You are a concise network operations assistant. You explain incidents
                        to on-call supervisors in plain language and suggest plausible root causes
                        based on historical context. You never invent specific error codes, IP
                        addresses, or metrics - those are supplied separately by the system.
                        """)
                .build();
    }
}
