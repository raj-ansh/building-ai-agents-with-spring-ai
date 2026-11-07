package com.rajkumarpanda.agents.chat;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Which folder under classpath:prompts/ the application uses. */
@ConfigurationProperties("opspilot.prompts")
public record PromptProperties(@DefaultValue("v1") String version) {
}
