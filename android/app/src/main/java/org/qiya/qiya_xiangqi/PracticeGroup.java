package org.qiya.qiya_xiangqi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class PracticeGroup {
    final BeginnerCourse.Topic topic;
    final String title;
    final String key;
    final char iconPiece;
    final List<Lesson> templates;

    private PracticeGroup(BeginnerCourse.Topic topic, List<Lesson> templates) {
        Lesson first = templates.get(0);
        this.topic = topic;
        title = first.title;
        iconPiece = first.iconPiece;
        key = "topic-drill:" + first.id;
        this.templates = Collections.unmodifiableList(templates);
    }

    private PracticeGroup(BeginnerCourse.Topic topic, char piece, String title) {
        this.topic = topic;
        this.title = title;
        iconPiece = piece;
        key = "topic-drill:" + topic.name().toLowerCase(java.util.Locale.ROOT) + "-" + piece;
        templates = Collections.emptyList();
    }

    boolean stepwise() {
        return topic.listed() && topic != BeginnerCourse.Topic.MOVES;
    }

    static List<PracticeGroup> of(BeginnerCourse course, BeginnerCourse.Topic topic) {
        if (topic.advanced()) {
            List<PracticeGroup> groups = new ArrayList<>();
            for (int i = 0; i < AdvancedLines.NAMES.length; i++) {
                if (AdvancedLines.TOPICS[i] == topic)
                    groups.add(new PracticeGroup(topic, (char) ('0' + i), AdvancedLines.NAMES[i]));
            }
            return groups;
        }
        if (topic == BeginnerCourse.Topic.FINISHES) {
            List<PracticeGroup> groups = new ArrayList<>();
            for (int i = 0; i < MiddleMate.NAMES.length; i++)
                groups.add(new PracticeGroup(topic, (char) ('0' + i), MiddleMate.NAMES[i]));
            return groups;
        }
        if (topic == BeginnerCourse.Topic.PROTECTION || topic == BeginnerCourse.Topic.SAFE_CAPTURES) {
            boolean protect = topic == BeginnerCourse.Topic.PROTECTION;
            String kinds = protect ? "RNCPABK" : "RNCBAPK";
            String labels = protect ? "車馬炮兵士象將" : "車馬炮象士兵將";
            List<PracticeGroup> drills = new ArrayList<>();
            for (int i = 0; i < kinds.length(); i++) {
                drills.add(new PracticeGroup(topic, kinds.charAt(i), labels.charAt(i) + (protect ? "保子" : "吃子")));
            }
            return drills;
        }
        Map<String, List<Lesson>> byTitle = new LinkedHashMap<>();
        for (Lesson lesson : course.group(topic)) {
            byTitle.computeIfAbsent(lesson.title, key -> new ArrayList<>()).add(lesson);
        }
        List<PracticeGroup> groups = new ArrayList<>();
        for (List<Lesson> templates : byTitle.values()) groups.add(new PracticeGroup(topic, templates));
        return groups;
    }
}
