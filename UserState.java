package com.letibot.leti_schedule_bot.model;

public class UserState {
    private Long chatId;
    private String currentMenu;
    private String selectedAction;
    private String weekType;
    private String day;

    public UserState() {}

    public UserState(Long chatId, String currentMenu, String selectedAction) {
        this.chatId = chatId;
        this.currentMenu = currentMenu;
        this.selectedAction = selectedAction;
    }

    // Геттеры и сеттеры
    public Long getChatId() { return chatId; }
    public void setChatId(Long chatId) { this.chatId = chatId; }

    public String getCurrentMenu() { return currentMenu; }
    public void setCurrentMenu(String currentMenu) { this.currentMenu = currentMenu; }

    public String getSelectedAction() { return selectedAction; }
    public void setSelectedAction(String selectedAction) { this.selectedAction = selectedAction; }

    public String getWeekType() { return weekType; }
    public void setWeekType(String weekType) { this.weekType = weekType; }

    public String getDay() { return day; }
    public void setDay(String day) { this.day = day; }
}