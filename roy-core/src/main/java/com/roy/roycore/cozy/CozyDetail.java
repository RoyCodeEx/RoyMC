package com.roy.roycore.cozy;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RoyCore 1.8.0 — 아늑함 스캔 상세 결과(범주별 점수 요약).
 *
 * <p>{@code roycore_cozy_status.detail_json} 에 저장되는 JSON 과 1:1 대응합니다.</p>
 */
public record CozyDetail(
        boolean roofOk,
        boolean anchorCovered,
        double coverage,
        int anchorLight,
        boolean partial,
        int lightKinds,
        int lightPoints,
        int furnitureKinds,
        int furniturePoints,
        int decorationKinds,
        int decorationPoints,
        int structureKinds,
        int structurePoints
) {
    public static final CozyDetail EMPTY = new CozyDetail(false, false, 0.0, 0, false, 0, 0, 0, 0, 0, 0, 0, 0);

    /** 저장용 JSON 문자열. */
    public String toJson() {
        return "{"
                + "\"roofOk\":" + roofOk
                + ",\"anchorCovered\":" + anchorCovered
                + ",\"coverage\":" + String.format(java.util.Locale.ROOT, "%.3f", coverage)
                + ",\"anchorLight\":" + anchorLight
                + ",\"partial\":" + partial
                + ",\"lightKinds\":" + lightKinds
                + ",\"lightPoints\":" + lightPoints
                + ",\"furnitureKinds\":" + furnitureKinds
                + ",\"furniturePoints\":" + furniturePoints
                + ",\"decorationKinds\":" + decorationKinds
                + ",\"decorationPoints\":" + decorationPoints
                + ",\"structureKinds\":" + structureKinds
                + ",\"structurePoints\":" + structurePoints
                + "}";
    }

    /** JSON 문자열에서 복원합니다. 비어 있거나 깨졌으면 {@link #EMPTY}. */
    public static CozyDetail fromJson(String json) {
        if (json == null || json.isBlank()) {
            return EMPTY;
        }
        try {
            return new CozyDetail(
                    bool(json, "roofOk"),
                    bool(json, "anchorCovered"),
                    number(json, "coverage"),
                    (int) Math.round(number(json, "anchorLight")),
                    bool(json, "partial"),
                    (int) Math.round(number(json, "lightKinds")),
                    (int) Math.round(number(json, "lightPoints")),
                    (int) Math.round(number(json, "furnitureKinds")),
                    (int) Math.round(number(json, "furniturePoints")),
                    (int) Math.round(number(json, "decorationKinds")),
                    (int) Math.round(number(json, "decorationPoints")),
                    (int) Math.round(number(json, "structureKinds")),
                    (int) Math.round(number(json, "structurePoints")));
        } catch (RuntimeException ex) {
            return EMPTY;
        }
    }

    private static double number(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)").matcher(json);
        return m.find() ? Double.parseDouble(m.group(1)) : 0.0;
    }

    private static boolean bool(String json, String key) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(true|false)").matcher(json);
        return m.find() && "true".equals(m.group(1));
    }
}
