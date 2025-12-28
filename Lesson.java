package com.letibot.leti_schedule_bot.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class Lesson {

    @JsonProperty("teacher")
    private String teacher;

    @JsonProperty("second_teacher")
    private String secondTeacher;

    @JsonProperty("subjectType")
    private String subjectType; // Лек, Пр, Лаб

    @JsonProperty("week")
    private String week; // "1" или "2"

    @JsonProperty("name")
    private String name;

    @JsonProperty("start_time")
    private String startTime;

    @JsonProperty("end_time")
    private String endTime;

    @JsonProperty("room")
    private String room;

    @JsonProperty("form")
    private String form; // standard, online, distant

    @JsonProperty("comment")
    private String comment;

    @JsonProperty("url")
    private String url;

    // Конструкторы
    public Lesson() {}

    public Lesson(String teacher, String subjectType, String week, String name,
                  String startTime, String endTime, String room, String form) {
        this.teacher = teacher;
        this.subjectType = subjectType;
        this.week = week;
        this.name = name;
        this.startTime = startTime;
        this.endTime = endTime;
        this.room = room;
        this.form = form;
    }

    // Геттеры и сеттеры
    public String getTeacher() { return teacher; }
    public void setTeacher(String teacher) { this.teacher = teacher; }

    public String getSecondTeacher() { return secondTeacher; }
    public void setSecondTeacher(String secondTeacher) { this.secondTeacher = secondTeacher; }

    public String getSubjectType() { return subjectType; }
    public void setSubjectType(String subjectType) { this.subjectType = subjectType; }

    public String getWeek() { return week; }
    public void setWeek(String week) { this.week = week; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getStartTime() { return startTime; }
    public void setStartTime(String startTime) { this.startTime = startTime; }

    public String getEndTime() { return endTime; }
    public void setEndTime(String endTime) { this.endTime = endTime; }

    public String getRoom() { return room; }
    public void setRoom(String room) { this.room = room; }

    public String getForm() { return form; }
    public void setForm(String form) { this.form = form; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }

    // Метод для красивого отображения
    public String toFormattedString(int index) {
        StringBuilder sb = new StringBuilder();

        if (index > 0) {
            sb.append(index).append(". ");
        }

        // время
        sb.append("🕐 ").append(startTime).append(" - ").append(endTime).append("\n");

        // предмет, тип
        sb.append("📖 ").append(name);
        if (subjectType != null && !subjectType.isEmpty()) {
            sb.append(" (").append(getSubjectTypeInRussian()).append(")");
        }
        sb.append("\n");

        // препод
        if (teacher != null && !teacher.isEmpty()) {
            sb.append("👨‍🏫 ").append(teacher);
            if (secondTeacher != null && !secondTeacher.isEmpty()) {
                sb.append(", ").append(secondTeacher);
            }
            sb.append("\n");
        }

        // аудитория
        if (room != null && !room.isEmpty()) {
            sb.append("📍 Ауд. ").append(room);
            if (form != null && !form.isEmpty()) {
                sb.append(" (").append(getFormInRussian()).append(")");
            }
        } else if (form != null && !form.isEmpty()) {
            sb.append("📍 ").append(getFormInRussian());
        }

        // ссылка (для онлайна)
        if (url != null && !url.isEmpty()) {
            sb.append("\n🔗 ").append(url);
        }

        return sb.toString();
    }

    private String getSubjectTypeInRussian() {
        return switch (subjectType) {
            case "Лек" -> "Лекция";
            case "Пр" -> "Практика";
            case "Лаб" -> "Лабораторная";
            default -> subjectType;
        };
    }

    private String getFormInRussian() {
        return switch (form) {
            case "standard" -> "Очно";
            case "online" -> "Онлайн";
            case "distant" -> "Дистанционно";
            default -> form;
        };
    }
}