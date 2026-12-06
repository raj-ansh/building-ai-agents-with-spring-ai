import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chapter 24: a Claude Code hook. After each Edit or Write, Claude Code
 * sends the tool call as JSON on standard input. If the file is Java and
 * has lines over 80 characters, exit code 2 shows the message to Claude,
 * which then wraps them. Runs with the JDK alone: java LineLength.java
 */
class LineLength {

    static final int MAX = 80;

    static final Pattern FILE_PATH =
            Pattern.compile("\"file_path\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    public static void main(String[] args) throws Exception {
        String input = new String(System.in.readAllBytes());
        Matcher match = FILE_PATH.matcher(input);
        if (!match.find()) {
            return;
        }
        // JSON escapes backslashes: C:\\code becomes C:\code.
        Path file = Path.of(match.group(1).replace("\\\\", "\\"));
        if (!file.toString().endsWith(".java") || !Files.exists(file)) {
            return;
        }
        List<String> lines = Files.readAllLines(file);
        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            int length = lines.get(i).length();
            if (length > MAX && !lines.get(i).startsWith("import ")) {
                tooLong.append("%s:%d has %d characters%n"
                        .formatted(file.getFileName(), i + 1, length));
            }
        }
        if (!tooLong.isEmpty()) {
            System.err.println(tooLong
                    + "Wrap these lines at " + MAX + " characters.");
            System.exit(2);
        }
    }
}
