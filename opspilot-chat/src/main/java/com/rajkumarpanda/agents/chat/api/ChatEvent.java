package com.rajkumarpanda.agents.chat.api;

/**
 * One Server-Sent Event of a streamed reply. The type becomes the event
 * name, so the browser can handle each kind separately.
 */
public record ChatEvent(String type, String text) {

    /** A piece of the answer. */
    static ChatEvent token(String text) {
        return new ChatEvent("token", text);
    }

    /** The agent called a tool: show it, so a slow answer is not silent. */
    static ChatEvent tool(String name) {
        return new ChatEvent("tool", name);
    }

    /** The answer is complete; the client must not reconnect. */
    static ChatEvent done(String finishReason) {
        return new ChatEvent("done", finishReason);
    }

    /** Something failed; the text is safe to show to the customer. */
    static ChatEvent error(String text) {
        return new ChatEvent("error", text);
    }
}
