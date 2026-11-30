package com.akaal.skygemstudios.dev.mundane.engine.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Light-weight look at a shell script: the external commands it starts, line by line.
 * Not a shell parser - it only has to be good enough to warn about missing tools.
 */
final class ScriptInspector {

    private static final Set<String> SKIP = Set.of(
            // keywords
            "if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done", "case", "esac", "in", "function",
            "select", "time", "!", "{", "}", "[[", "]]", "(", ")", ";;",
            // builtins
            "echo", "printf", "cd", "pwd", "export", "set", "unset", "source", ".", "exit", "return", "true", "false",
            "test", "[", "read", "shift", "local", "declare", "readonly", "trap", "wait", "eval", "exec", "alias",
            "unalias", "type", "command", "builtin", "let", "pushd", "popd", "umask", "ulimit", "hash", "jobs",
            "kill", "getopts", "break", "continue", "mapfile", "typeset");
    private static final Pattern ASSIGNMENT = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*=");
    private static final Pattern HEREDOC = Pattern.compile("<<-?\\s*['\"]?([A-Za-z_][A-Za-z0-9_]*)['\"]?");

    private ScriptInspector() {
    }

    record Command(int line, String name) {
    }

    static List<Command> commands(String script) {
        List<Command> commands = new ArrayList<>();
        String[] lines = script.split("\n", -1);
        String heredocEnd = null;
        boolean continuation = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (heredocEnd != null) {
                if (line.equals(heredocEnd)) heredocEnd = null;
                continue;
            }
            boolean wasContinuation = continuation;
            continuation = line.endsWith("\\");
            Matcher heredoc = HEREDOC.matcher(line);
            if (heredoc.find()) heredocEnd = heredoc.group(1);
            if (wasContinuation || line.isEmpty() || line.startsWith("#")) continue;

            for (String token : line.split("\\s+")) {
                if (ASSIGNMENT.matcher(token).find()) {
                    if (token.contains("$(") || token.contains("`")) break; // FOO=$(cmd ...) - the rest is a substitution
                    continue;                                               // FOO=bar cmd
                }
                if (SKIP.contains(token)) {
                    if (Set.of("then", "else", "do", "!", "{", "time").contains(token)) continue; // command follows
                    break;
                }
                if (token.startsWith("$") || token.startsWith("\"") || token.startsWith("'") || token.startsWith("(")
                        || token.endsWith(")") || token.startsWith("-")) break;
                commands.add(new Command(i + 1, token.replaceAll("[;&|]+$", "")));
                break;
            }
        }
        return commands;
    }
}
