package com.viettrans.aitranslator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {
    private static final String VN_CHARS =
            "ăâđêôơưàáạảãằắặẳẵầấậẩẫèéẹẻẽềếệểễìíịỉĩòóọỏõồốộổỗờớợởỡùúụủũừứựửữỳýỵỷỹ";
    /** %s, %d, %1$s, {0}, {}, và mã màu §x. */
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d+\\$)?[sdfxXcb%]|\\{\\d*\\}|§.");

    public static boolean looksVietnamese(String s) {
        int n = 0;
        String lower = s.toLowerCase();
        for (int i = 0; i < lower.length(); i++) {
            if (VN_CHARS.indexOf(lower.charAt(i)) >= 0 && ++n >= 2) return true;
        }
        return false;
    }

    public static int letterCount(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) n++;
        return n;
    }

    public static boolean shouldTranslate(String s) {
        if (s == null) return false;
        s = s.trim();
        if (s.length() < Config.MIN_CHARS.get()) return false;
        if (s.startsWith("[VI]") || s.startsWith("[AI Translator]")) return false;
        if (letterCount(s) < 3) return false;
        return !looksVietnamese(s);
    }

    /** Kiểm tra bản dịch không làm mất/sai placeholder (%s, §a, {0}...). */
    public static boolean placeholdersMatch(String src, String dst) {
        return tokens(src).equals(tokens(dst));
    }

    private static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        Matcher m = PLACEHOLDER.matcher(s);
        while (m.find()) out.add(m.group());
        Collections.sort(out);
        return out;
    }

    private TextUtil() {}
}
