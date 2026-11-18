package com.rajkumarpanda.agents.desk;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Component;

/** Reads and writes the terminal. Questions from servers come in on MCP
 *  threads while the main thread waits for the agent, so one lock. */
@Component
class TerminalConsole implements StaffConsole {

    private final BufferedReader in = new BufferedReader(
            new InputStreamReader(System.in, StandardCharsets.UTF_8));
    private final PrintStream out = System.out;

    @Override
    public synchronized void show(String text) {
        out.println(text);
    }

    @Override
    public synchronized String ask(String question) {
        out.print(question + " ");
        out.flush();
        try {
            return in.readLine();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
