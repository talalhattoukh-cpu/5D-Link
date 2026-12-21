package com.fivedlink.app;

import android.content.Context;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resource-backed interface translations. File names, metadata and diagnostics stay original. */
final class AppText {
    private static final Map<String, Map<String, String>> CACHE = new ConcurrentHashMap<>();
    static CharSequence ui(Context context, CharSequence source) {
        if (source == null) return null;
        String language = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
        if (language.equals("en")) return source;
        String original = source.toString();
        Map<String,String> words = CACHE.get(language);
        if (words == null) {
            String[] keys = context.getResources().getStringArray(R.array.ui_source);
            String[] values = context.getResources().getStringArray(R.array.ui_translation);
            words = new HashMap<>();
            for (int i=0;i<Math.min(keys.length, values.length);i++) words.put(keys[i], values[i]);
            CACHE.put(language, words);
        }
        String exact = words.get(original);
        if (exact != null) return exact;
        if (original.contains("\n")) {
            String[] lines = original.split("\n", -1);
            StringBuilder result = new StringBuilder();
            boolean changed = false;
            for (int i=0;i<lines.length;i++) {
                CharSequence translated = ui(context, lines[i]);
                changed |= !lines[i].contentEquals(translated);
                if (i>0) result.append('\n');
                result.append(translated);
            }
            return changed ? result.toString() : source;
        }
        // Status arrows and separators are presentation, not separate translation entries.
        for (String arrow : new String[]{"  ⌄", "  ⌃"}) {
            if (original.endsWith(arrow)) return ui(context, original.substring(0, original.length()-arrow.length())) + arrow;
        }
        if (original.contains("·")) {
            String[] parts = original.split("\\s*·\\s*", -1);
            StringBuilder result = new StringBuilder();
            boolean changed = false;
            for (String part : parts) {
                if (result.length()>0) result.append(" · ");
                CharSequence translated = ui(context,part);
                changed |= !part.contentEquals(translated);
                result.append(translated);
            }
            return changed ? result.toString() : source;
        }
        Matcher action = Pattern.compile("^(Copy JPEG|Copy|Delete) (\\d+)$").matcher(original);
        if(action.matches()) return ui(context,action.group(1))+" "+action.group(2);
        Matcher result = Pattern.compile("^(Deleted|Failed|Not processed): (\\d+)$").matcher(original);
        if(result.matches()) return ui(context,result.group(1))+": "+result.group(2);
        Matcher count = Pattern.compile("^(\\d+) photos?$").matcher(original);
        if (count.matches()) return ui(context,"Photos") + ": " + count.group(1);
        Matcher subset = Pattern.compile("^(\\d+) of (\\d+) photos( copied)?$").matcher(original);
        if (subset.matches()) return ui(context, subset.group(3)==null ? "Photos" : "Photos copied") + ": " + subset.group(1) + " / " + subset.group(2);
        return source;
    }
    static String text(Context context, String source) { return ui(context, source).toString(); }
    private AppText() { }
}
