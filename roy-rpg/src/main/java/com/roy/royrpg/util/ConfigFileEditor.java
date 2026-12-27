package com.roy.royrpg.util;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 0.4.0 관리자 GUI 토글용 — config.yml의 주석을 그대로 살리면서 특정 키 한 줄만 바꿉니다.
 * (Bukkit의 YamlConfiguration#save는 주석을 지우기 때문에 텍스트로 직접 한 줄만 고칩니다.)
 * 키를 찾지 못하거나 두 줄 이상으로 된 값이면 false를 돌려주고, 호출자가 YamlConfiguration 저장으로 대체합니다.
 */
public final class ConfigFileEditor {
    private static final Pattern KEY_LINE = Pattern.compile("^([A-Za-z0-9_.\\-]+)\\s*:(.*)$");

    private ConfigFileEditor() {
    }

    /**
     * {@code path}는 점으로 구분한 YAML 경로(예: {@code sidebar.enabled})입니다.
     * 값은 Boolean/Number/String을 지원하며, String은 큰따옴표로 감쌉니다.
     */
    public static boolean setValue(File file, String path, Object value) {
        if (file == null || path == null || path.isBlank() || value == null) {
            return false;
        }
        List<String> lines;
        try {
            lines = new ArrayList<>(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8));
        } catch (IOException ex) {
            return false;
        }
        String[] keys = path.split("\\.");
        List<String> pathStack = new ArrayList<>();
        List<Integer> indentStack = new ArrayList<>();
        int targetLine = -1;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.indexOf('\t') >= 0) {
                continue; // 탭 들여쓰기는 해석하지 않습니다.
            }
            String trimmed = line.stripLeading();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int indent = line.length() - trimmed.length();
            Matcher matcher = KEY_LINE.matcher(trimmed);
            if (!matcher.matches()) {
                continue;
            }
            while (!indentStack.isEmpty() && indentStack.get(indentStack.size() - 1) >= indent) {
                indentStack.remove(indentStack.size() - 1);
                pathStack.remove(pathStack.size() - 1);
            }
            indentStack.add(indent);
            pathStack.add(matcher.group(1));
            if (pathStack.size() == keys.length) {
                boolean match = true;
                for (int k = 0; k < keys.length; k++) {
                    if (!pathStack.get(k).equals(keys[k])) {
                        match = false;
                        break;
                    }
                }
                if (match) {
                    targetLine = i;
                    break;
                }
            }
        }
        if (targetLine < 0) {
            return false;
        }
        String line = lines.get(targetLine);
        String trimmed = line.stripLeading();
        int indent = line.length() - trimmed.length();
        String key = keys[keys.length - 1];
        int colon = trimmed.indexOf(':');
        String rest = trimmed.substring(colon + 1);
        int hash = commentStart(rest);
        String comment = hash >= 0 ? rest.substring(hash).stripLeading() : "";
        String formatted = format(value);
        if (formatted == null) {
            return false;
        }
        String newLine = " ".repeat(indent) + key + ": " + formatted + (comment.isEmpty() ? "" : " " + comment);
        lines.set(targetLine, newLine);
        try {
            Files.write(file.toPath(), lines, StandardCharsets.UTF_8);
            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    private static int commentStart(String rest) {
        boolean inQuotes = false;
        for (int i = 0; i < rest.length(); i++) {
            char c = rest.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == '#' && !inQuotes && (i == 0 || Character.isWhitespace(rest.charAt(i - 1)))) {
                return i;
            }
        }
        return -1;
    }

    private static String format(Object value) {
        if (value instanceof Boolean bool) {
            return bool ? "true" : "false";
        }
        if (value instanceof Number number) {
            return number.toString();
        }
        if (value instanceof String text) {
            return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        }
        return null;
    }
}
