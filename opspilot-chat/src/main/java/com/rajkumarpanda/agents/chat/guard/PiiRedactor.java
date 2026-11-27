package com.rajkumarpanda.agents.chat.guard;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes payment card numbers, Aadhaar numbers and PAN numbers from text
 * before it reaches a model, a log or the conversation memory. A support
 * agent never needs them, and a model provider should never receive them.
 */
public final class PiiRedactor {

    /** Not in the middle of a longer number: no digit just before... */
    private static final String NOT_INSIDE = "(?<!\\d[ -]?)";

    /** ...and none just after. */
    private static final String NOT_BEFORE = "(?![ -]?\\d)";

    /** 13 to 19 digits, with optional spaces or hyphens between them. */
    private static final Pattern CARD = Pattern.compile(
            NOT_INSIDE + "\\d(?:[ -]?\\d){12,18}" + NOT_BEFORE);

    /** Aadhaar: 12 digits, first digit 2-9, often written 4-4-4. */
    private static final Pattern AADHAAR = Pattern.compile(NOT_INSIDE
            + "[2-9]\\d{3}[ -]?\\d{4}[ -]?\\d{4}" + NOT_BEFORE);

    /** PAN, India's tax ID: five letters, four digits, one letter. */
    private static final Pattern PAN =
            Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b");

    private PiiRedactor() {
    }

    public static String redact(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = replaceCards(text);
        result = AADHAAR.matcher(result).replaceAll("[AADHAAR]");
        return PAN.matcher(result).replaceAll("[PAN]");
    }

    /** Only digit runs that pass the Luhn check: order IDs stay intact. */
    private static String replaceCards(String text) {
        Matcher m = CARD.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String digits = m.group().replaceAll("[ -]", "");
            m.appendReplacement(out, luhn(digits) ? "[CARD]"
                    : Matcher.quoteReplacement(m.group()));
        }
        m.appendTail(out);
        return out.toString();
    }

    static boolean luhn(String digits) {
        int sum = 0;
        boolean twice = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int d = digits.charAt(i) - '0';
            if (twice) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            twice = !twice;
        }
        return sum % 10 == 0;
    }
}
