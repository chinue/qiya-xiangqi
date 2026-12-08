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

    static List<PracticeGroup> of(BeginnerCourse course, BeginnerCourse.Topic topic) {
        Map<String, List<Lesson>> byTitle = new LinkedHashMap<>();
        for (Lesson lesson : course.group(topic)) {
            byTitle.computeIfAbsent(lesson.title, key -> new ArrayList<>()).add(lesson);
        }
        List<PracticeGroup> groups = new ArrayList<>();
        for (List<Lesson> templates : byTitle.values()) groups.add(new PracticeGroup(topic, templates));
        return groups;
    }
}
