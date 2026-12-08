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
    final int defaultTarget;

    private PracticeGroup(BeginnerCourse.Topic topic, List<Lesson> templates) {
        Lesson first = templates.get(0);
        this.topic = topic;
        title = first.title;
        iconPiece = first.iconPiece;
        key = "topic-drill:" + first.id;
        this.templates = Collections.unmodifiableList(templates);
        defaultTarget = templates.size();
    }

    private PracticeGroup(BeginnerCourse.Topic topic, char piece, String title) {
        this.topic = topic;
        this.title = title;
        iconPiece = piece;
        key = "topic-drill:" + topic.name().toLowerCase(java.util.Locale.ROOT) + "-" + piece;
        templates = Collections.emptyList();
        defaultTarget = CourseProgress.DEFAULT_DRILL_TARGET;
    }

    boolean stepwise() {
        return topic == BeginnerCourse.Topic.PROTECTION || topic == BeginnerCourse.Topic.SAFE_CAPTURES ||
                topic == BeginnerCourse.Topic.MATES;
    }

    int maxSteps() {
        if (topic == BeginnerCourse.Topic.SAFE_CAPTURES && (iconPiece == 'A' || iconPiece == 'B')) return 2;
        if (topic == BeginnerCourse.Topic.MATES && title.equals("白脸將")) return 2;
        return 3;
    }

    static List<PracticeGroup> of(BeginnerCourse course, BeginnerCourse.Topic topic) {
        if (topic == BeginnerCourse.Topic.PROTECTION || topic == BeginnerCourse.Topic.SAFE_CAPTURES) {
            boolean protect = topic == BeginnerCourse.Topic.PROTECTION;
            String kinds = protect ? "RNCP" : "RNCBAP";
            String labels = protect ? "車馬炮兵" : "車馬炮象士兵";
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
