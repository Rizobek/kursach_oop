package com.letibot.leti_schedule_bot.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class DaySchedule {

    @JsonProperty("name")
    private String name;

    @JsonProperty("lessons")
    private List<Lesson> lessons;

    public DaySchedule() {}

    // Геттеры и сеттеры
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public List<Lesson> getLessons() { return lessons; }
    public void setLessons(List<Lesson> lessons) { this.lessons = lessons; }
}