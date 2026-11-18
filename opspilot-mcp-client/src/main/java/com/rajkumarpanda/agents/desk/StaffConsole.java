package com.rajkumarpanda.agents.desk;

/**
 * The person at the desk. Servers can ask them questions (elicitation)
 * and ask to use their model (sampling); both go through here.
 */
public interface StaffConsole {

    void show(String text);

    /** Shows the question and returns the answer, or null at end of input. */
    String ask(String question);
}
