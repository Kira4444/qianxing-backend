package com.ruoyi.web.controller;

import java.util.Map;
import java.util.Set;

/** Only public, declarative quiz styles may cross the admin/catalog boundary. */
final class QuizAppearance {
    private QuizAppearance() {}

    static boolean valid(QxController.Item item) {
        Map<String,Object> values = item.appearance();
        if (values == null || values.isEmpty()) return true;
        if (!item.fourAxis() && !item.soul()) return false;
        for (var entry : values.entrySet()) {
            Object v = entry.getValue();
            if (entry.getKey() == null || v == null) return false;
            boolean ok = switch (entry.getKey()) {
                case "primaryColor", "backgroundColor", "textColor", "buttonColor", "selectedColor",
                     "borderColor", "progressColor", "actionColor" -> v instanceof String color && color.matches("#[a-fA-F0-9]{6}");
                case "fontSize" -> integer(v,16,24);
                case "optionSize" -> integer(v,13,20);
                case "borderRadius" -> integer(v,0,30);
                case "borderWidth" -> integer(v,0,4);
                case "optionHeight" -> integer(v,44,80);
                case "gap" -> integer(v,4,20);
                case "padding" -> integer(v,10,30);
                case "duration" -> integer(v,100,500);
                case "nextDelay" -> integer(v,150,800);
                case "particleCount" -> integer(v,0,16);
                case "shadow", "bounce", "smooth" -> v instanceof Boolean;
                case "animation" -> Set.of("slide","fade","zoom","none").contains(v);
                case "clickEffect" -> Set.of("spark","heart","crystal","none").contains(v);
                default -> false;
            };
            if (!ok) return false;
        }
        return true;
    }

    // Gson reads numeric JSON values from the database as doubles.
    private static boolean integer(Object v, int min, int max) {
        if (!(v instanceof Number n)) return false;
        double x = n.doubleValue();
        return x >= min && x <= max && x == Math.rint(x);
    }
}
