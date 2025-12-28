package com.letibot.leti_schedule_bot.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public class GroupSchedule {

    @JsonProperty("group")
    private String group;

    @JsonProperty("days")
    private Map<String, DaySchedule> days; // "0", "1", ..., "6"

    public GroupSchedule() {}

    // Геттеры и сеттеры
    public String getGroup() { return group; }
    public void setGroup(String group) { this.group = group; }

    public Map<String, DaySchedule> getDays() { return days; }
    public void setDays(Map<String, DaySchedule> days) { this.days = days; }
}