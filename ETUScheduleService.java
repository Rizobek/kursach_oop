package com.letibot.leti_schedule_bot.service;

import com.letibot.leti_schedule_bot.model.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.*;

@Service
public class ETUScheduleService {

    private final RestTemplate restTemplate;
    private final String API_BASE_URL = "https://digital.etu.ru/api/mobile/schedule";

    // кэш для хранения расписаний
    private final Map<String, GroupSchedule> scheduleCache = new HashMap<>();

    public ETUScheduleService() {
        this.restTemplate = new RestTemplate();
        System.out.println("=== ETUScheduleService initialized ===");
    }

    /**
     * полное расписание группы
     */
    public GroupSchedule getGroupSchedule(String groupNumber) {
        // проверка кэша
        if (scheduleCache.containsKey(groupNumber)) {
            System.out.println("Using cached schedule for group " + groupNumber);
            return scheduleCache.get(groupNumber);
        }

        try {
            String url = API_BASE_URL + "?groupNumber=" + groupNumber;
            System.out.println("Fetching schedule from API: " + url);

            // Делаем запрос к API
            String jsonResponse = restTemplate.getForObject(url, String.class);

            if (jsonResponse == null || jsonResponse.isEmpty()) {
                System.err.println("Empty response from API for group " + groupNumber);
                return null;
            }

            System.out.println("Response received, length: " + jsonResponse.length());

            return parseGroupSchedule(jsonResponse, groupNumber);

        } catch (Exception e) {
            System.err.println("Error fetching schedule for group " + groupNumber + ": " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }

    /**
     * парсинг JSON ответа
     */
    private GroupSchedule parseGroupSchedule(String jsonResponse, String groupNumber) {
        try {
            // создаем ObjectMapper для парсинга
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();

            // парсим JSON как Map<String, Object>
            Map<String, Object> responseMap = mapper.readValue(jsonResponse, Map.class);

            // извлечение данных по номеру группы
            Map<String, Object> groupData = (Map<String, Object>) responseMap.get(groupNumber);

            if (groupData == null) {
                System.err.println("Group " + groupNumber + " not found in API response");
                System.err.println("Available keys in response: " + responseMap.keySet());
                return null;
            }

            // преобразуем в GroupSchedule
            GroupSchedule schedule = new GroupSchedule();
            schedule.setGroup((String) groupData.get("group"));

            // парсим дни
            Map<String, Object> daysMap = (Map<String, Object>) groupData.get("days");
            Map<String, DaySchedule> days = new HashMap<>();

            for (Map.Entry<String, Object> entry : daysMap.entrySet()) {
                String dayKey = entry.getKey();
                Map<String, Object> dayData = (Map<String, Object>) entry.getValue();

                DaySchedule daySchedule = new DaySchedule();
                daySchedule.setName((String) dayData.get("name"));

                // Парсим занятия
                List<Map<String, Object>> lessonsList = (List<Map<String, Object>>) dayData.get("lessons");
                List<Lesson> lessons = new ArrayList<>();

                for (Map<String, Object> lessonData : lessonsList) {
                    Lesson lesson = new Lesson();
                    lesson.setTeacher((String) lessonData.get("teacher"));
                    lesson.setSecondTeacher((String) lessonData.get("second_teacher"));
                    lesson.setSubjectType((String) lessonData.get("subjectType"));
                    lesson.setWeek((String) lessonData.get("week"));
                    lesson.setName((String) lessonData.get("name"));
                    lesson.setStartTime((String) lessonData.get("start_time"));
                    lesson.setEndTime((String) lessonData.get("end_time"));
                    lesson.setRoom((String) lessonData.get("room"));
                    lesson.setForm((String) lessonData.get("form"));
                    lesson.setComment((String) lessonData.get("comment"));
                    lesson.setUrl((String) lessonData.get("url"));

                    lessons.add(lesson);
                }

                daySchedule.setLessons(lessons);
                days.put(dayKey, daySchedule);
            }

            schedule.setDays(days);

            // сохраняем в кэш
            scheduleCache.put(groupNumber, schedule);
            System.out.println("Schedule for group " + groupNumber + " loaded successfully");

            return schedule;

        } catch (Exception e) {
            System.err.println("Error parsing JSON for group " + groupNumber + ": " + e.getMessage());
            e.printStackTrace();
            return null;
        }
    }

    /**
     * получение ближайшего занятия
     */
    public String getNearLesson(String groupNumber) {
        try {
            GroupSchedule schedule = getGroupSchedule(groupNumber);
            if (schedule == null) {
                return "❌ Группа " + groupNumber + " не найдена или API недоступно";
            }

            // текущий день и время
            LocalDate now = LocalDate.now();
            DayOfWeek today = now.getDayOfWeek();
            LocalTime currentTime = LocalTime.now();

            // номер недели (1=нечетная, 2=четная)
            int weekNumber = getCurrentWeekNumber();
            String targetWeek = String.valueOf(weekNumber);

            // день недели в ключ API (0-6)
            int dayIndex = today.getValue() - 1;
            if (dayIndex < 0) dayIndex = 6;

            // на сегодня
            DaySchedule daySchedule = schedule.getDays().get(String.valueOf(dayIndex));

            if (daySchedule != null && daySchedule.getLessons() != null && !daySchedule.getLessons().isEmpty()) {
                // поиск подходящей пары на сегодня
                List<Lesson> todayLessons = daySchedule.getLessons();
                Lesson nearestLesson = null;
                String messagePrefix = "";

                // вариант 1: пара идёт прямо сейчас
                for (Lesson lesson : todayLessons) {
                    if (!lesson.getWeek().equals(targetWeek)) {
                        continue;
                    }

                    LocalTime lessonStart = parseTime(lesson.getStartTime());
                    LocalTime lessonEnd = parseTime(lesson.getEndTime());

                    if ((currentTime.isAfter(lessonStart) || currentTime.equals(lessonStart))
                            && currentTime.isBefore(lessonEnd)) {
                        nearestLesson = lesson;
                        messagePrefix = "Сейчас идёт:\n";
                        break;
                    }
                }

                // вариант 2: следующая пара сегодня
                if (nearestLesson == null) {
                    for (Lesson lesson : todayLessons) {
                        if (!lesson.getWeek().equals(targetWeek)) {
                            continue;
                        }

                        LocalTime lessonStart = parseTime(lesson.getStartTime());

                        if (lessonStart.isAfter(currentTime)) {
                            nearestLesson = lesson;

                            // Проверяем, в перерыве ли мы
                            boolean isBreak = false;
                            for (Lesson pastLesson : todayLessons) {
                                if (pastLesson.getWeek().equals(targetWeek)) {
                                    LocalTime pastEnd = parseTime(pastLesson.getEndTime());
                                    if (currentTime.isAfter(pastEnd) && currentTime.isBefore(lessonStart)) {
                                        isBreak = true;
                                        break;
                                    }
                                }
                            }

                            messagePrefix = isBreak ? "После перерыва:\n" : "Ближайшая пара сегодня:\n";
                            break;
                        }
                    }
                }

                if (nearestLesson != null) {
                    // пара сегодня есть
                    String dayRussian = today.getDisplayName(TextStyle.FULL, new Locale("ru"));
                    String weekTypeRussian = weekNumber == 1 ? "нечетная" : "четная";

                    return messagePrefix + "📅 " + dayRussian + " (" + weekTypeRussian + " неделя)\n\n" +
                            nearestLesson.toFormattedString(0);
                }
            }

            // сегодня пар нет, ищем первый день с парами
            for (int i = 1; i <= 7; i++) {
                LocalDate futureDate = now.plusDays(i); // вычисление даты через i дней
                DayOfWeek futureDay = futureDate.getDayOfWeek(); // день недели для неё

                // пропуск воскресенье
                if (futureDay == DayOfWeek.SUNDAY) {
                    continue;
                }

                int futureDayIndex = futureDay.getValue() - 1; // индекс дня
                int futureWeekNumber = getWeekNumberForDate(futureDate); // номер недели
                String futureTargetWeek = String.valueOf(futureWeekNumber); // строка с номером недели

                DaySchedule futureDaySchedule = schedule.getDays().get(String.valueOf(futureDayIndex));

                if (futureDaySchedule != null && futureDaySchedule.getLessons() != null
                        && !futureDaySchedule.getLessons().isEmpty()) {

                    // поиск первой пары в этот день
                    Lesson firstLesson = null;
                    for (Lesson lesson : futureDaySchedule.getLessons()) {
                        if (lesson.getWeek().equals(futureTargetWeek)) {
                            firstLesson = lesson;
                            break;
                        }
                    }

                    if (firstLesson != null) {
                        String dayRussian = futureDay.getDisplayName(TextStyle.FULL, new Locale("ru"));
                        String weekTypeRussian = futureWeekNumber == 1 ? "нечетная" : "четная";
                        String dayOfWeek = "";

                        if (i == 1) {
                            dayOfWeek = "завтра";
                        } else if (i == 2) {
                            dayOfWeek = "послезавтра";
                        } else {
                            dayOfWeek = dayRussian.toLowerCase();
                        }

                        return "📅 Ближайшая пара будет " + dayOfWeek +
                                " (" + weekTypeRussian + " неделя):\n\n" +
                                firstLesson.toFormattedString(0);
                    }
                }
            }

            return "📭 Ближайших пар не найдено для группы " + groupNumber;

        } catch (Exception e) {
            System.err.println("Error in getNearLesson: " + e.getMessage());
            e.printStackTrace();
            return "⚠️ Ошибка при получении ближайшего занятия для группы " + groupNumber;
        }
    }

    /**
     * расписание на завтра
     */
    public String getTomorrowSchedule(String groupNumber) {
        try {
            GroupSchedule schedule = getGroupSchedule(groupNumber);
            if (schedule == null) {
                return "❌ Группа " + groupNumber + " не найдена или API недоступно";
            }

            LocalDate tomorrow = LocalDate.now().plusDays(1);
            DayOfWeek tomorrowDay = tomorrow.getDayOfWeek();

            // Проверяем, если завтра воскресенье
            if (tomorrowDay == DayOfWeek.SUNDAY) {
                return "📭 В воскресенье пар нет для группы " + groupNumber;
            }

            int weekNumber = getWeekNumberForDate(tomorrow);
            String targetWeek = String.valueOf(weekNumber);

            int dayIndex = tomorrowDay.getValue() - 1;

            DaySchedule daySchedule = schedule.getDays().get(String.valueOf(dayIndex));
            if (daySchedule == null || daySchedule.getLessons() == null || daySchedule.getLessons().isEmpty()) {
                return "📭 Завтра пар нет для группы " + groupNumber;
            }

            return formatDaySchedule(groupNumber, daySchedule, tomorrowDay, weekNumber, targetWeek);

        } catch (Exception e) {
            System.err.println("Error in getTomorrowSchedule: " + e.getMessage());
            return "⚠️ Ошибка при получении расписания на завтра для группы " + groupNumber;
        }
    }

    /**
     * Расписание на конкретный день
     */
    public String getDaySchedule(String groupNumber, String dayEnglish, String weekType) {
        try {
            GroupSchedule schedule = getGroupSchedule(groupNumber);
            if (schedule == null) {
                return "❌ Группа " + groupNumber + " не найдена или API недоступно";
            }

            int dayIndex = getDayIndexFromEnglish(dayEnglish);
            if (dayIndex == -1) {
                return "❌ Неправильное название дня. Используйте: monday, tuesday, wednesday, thursday, friday, saturday";
            }

            String targetWeek = weekType.equals("odd") ? "1" : "2";

            DaySchedule daySchedule = schedule.getDays().get(String.valueOf(dayIndex));
            if (daySchedule == null || daySchedule.getLessons() == null || daySchedule.getLessons().isEmpty()) {
                return "📭 В этот день пар нет для группы " + groupNumber;
            }

            DayOfWeek dayOfWeek = getDayOfWeekFromIndex(dayIndex);
            int weekNumber = weekType.equals("odd") ? 1 : 2;

            return formatDaySchedule(groupNumber, daySchedule, dayOfWeek, weekNumber, targetWeek);

        } catch (Exception e) {
            System.err.println("Error in getDaySchedule: " + e.getMessage());
            return "⚠️ Ошибка при получении расписания на день для группы " + groupNumber;
        }
    }

    /**
     * Расписание на всю неделю
     */
    public String getWeekSchedule(String groupNumber, String weekType) {
        try {
            GroupSchedule schedule = getGroupSchedule(groupNumber);
            if (schedule == null) {
                return "❌ Группа " + groupNumber + " не найдена или API недоступно";
            }

            String targetWeek = weekType.equals("odd") ? "1" : "2";
            String weekTypeRussian = weekType.equals("odd") ? "нечетную" : "четную";

            StringBuilder result = new StringBuilder();
            result.append("📅 Расписание на всю ").append(weekTypeRussian)
                    .append(" неделю для группы ").append(groupNumber).append(":\n\n");

            boolean hasLessons = false;

            for (int i = 0; i < 7; i++) {
                DaySchedule daySchedule = schedule.getDays().get(String.valueOf(i));
                if (daySchedule != null && daySchedule.getLessons() != null && !daySchedule.getLessons().isEmpty()) {

                    // фильтруем занятия по неделе
                    List<Lesson> filteredLessons = new ArrayList<>();
                    for (Lesson lesson : daySchedule.getLessons()) {
                        if (lesson.getWeek().equals(targetWeek)) {
                            filteredLessons.add(lesson);
                        }
                    }

                    if (!filteredLessons.isEmpty()) {
                        hasLessons = true;
                        DayOfWeek dayOfWeek = getDayOfWeekFromIndex(i);
                        String dayName = dayOfWeek.getDisplayName(TextStyle.FULL, new Locale("ru"));
                        dayName = dayName.substring(0, 1).toUpperCase() + dayName.substring(1);

                        result.append("--- ").append(dayName).append(" ---\n");

                        for (int j = 0; j < filteredLessons.size(); j++) {
                            result.append(filteredLessons.get(j).toFormattedString(j + 1)).append("\n\n");
                        }
                    }
                }
            }

            if (!hasLessons) {
                return "📭 На " + weekTypeRussian + " неделе пар нет для группы " + groupNumber;
            }

            return result.toString();

        } catch (Exception e) {
            System.err.println("Error in getWeekSchedule: " + e.getMessage());
            return "⚠️ Ошибка при получении расписания на неделю для группы " + groupNumber;
        }
    }

    // ========== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ==========

    /**
     * определение номера текущей недели (1=нечетная, 2=четная)
     * Считаем от 1 сентября этого года (1.09-7.09 - нечетная неделя была)
     */
    private int getCurrentWeekNumber() {
        LocalDate now = LocalDate.now();

        LocalDate startOfAcademicYear;
        if (now.getMonthValue() >= 9) {
            // Если сейчас сентябрь-декабрь, то учебный год начался 1 сентября этого года
            startOfAcademicYear = LocalDate.of(now.getYear(), 9, 1);
        } else {
            // Если сейчас январь-август, то учебный год начался 1 сентября прошлого года
            startOfAcademicYear = LocalDate.of(now.getYear() - 1, 9, 1);
        }

        // кол-во недель с начала учебного года
        long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(startOfAcademicYear, now);
        int weeksSinceStart = (int) (daysBetween / 7);

        // Определяем чётность: если 1 сентября была нечётная неделя,
        // то первая неделя (неделя 0) = нечётная
        int weekNumber = (weeksSinceStart % 2) + 1;

        System.out.println("Debug: startOfAcademicYear=" + startOfAcademicYear +
                ", daysBetween=" + daysBetween +
                ", weeksSinceStart=" + weeksSinceStart +
                ", weekNumber=" + weekNumber);

        return weekNumber;
    }

    private int getWeekNumberForDate(LocalDate date) {
        LocalDate startOfAcademicYear;
        if (date.getMonthValue() >= 9) {
            startOfAcademicYear = LocalDate.of(date.getYear(), 9, 1);
        } else {
            startOfAcademicYear = LocalDate.of(date.getYear() - 1, 9, 1);
        }

        long daysBetween = java.time.temporal.ChronoUnit.DAYS.between(startOfAcademicYear, date);
        int weeksSinceStart = (int) (daysBetween / 7);
        int weekNumber = (weeksSinceStart % 2) + 1;

        return weekNumber;
    }

    private LocalTime parseTime(String timeStr) {
        try {
            return LocalTime.parse(timeStr);
        } catch (Exception e) {
            return LocalTime.of(0, 0);
        }
    }

    private int getDayIndexFromEnglish(String dayEnglish) {
        return switch (dayEnglish.toLowerCase()) {
            case "monday" -> 0;
            case "tuesday" -> 1;
            case "wednesday" -> 2;
            case "thursday" -> 3;
            case "friday" -> 4;
            case "saturday" -> 5;
            case "sunday" -> 6;
            default -> -1;
        };
    }

    private DayOfWeek getDayOfWeekFromIndex(int index) {
        // 0=понедельник, 6=воскресенье
        return DayOfWeek.of((index % 7) + 1);
    }


    private String formatDaySchedule(String groupNumber, DaySchedule daySchedule, DayOfWeek day, int weekNumber, String targetWeek) {
        String dayRussian = day.getDisplayName(TextStyle.FULL, new Locale("ru"));
        String weekTypeRussian = weekNumber == 1 ? "нечетная" : "четная";

        StringBuilder result = new StringBuilder();
        result.append("📅 Расписание на ").append(dayRussian)
                .append(" (").append(weekTypeRussian).append(" неделя) для группы ")
                .append(groupNumber).append(":\n\n");

        // фильтруем занятия по неделе
        List<Lesson> filteredLessons = new ArrayList<>();
        for (Lesson lesson : daySchedule.getLessons()) {
            if (lesson.getWeek().equals(targetWeek)) {
                filteredLessons.add(lesson);
            }
        }

        if (filteredLessons.isEmpty()) {
            return "📭 В этот день пар нет для группы " + groupNumber + " на " + weekTypeRussian + " неделе";
        }

        for (int i = 0; i < filteredLessons.size(); i++) {
            result.append(filteredLessons.get(i).toFormattedString(i + 1)).append("\n\n");
        }

        return result.toString();
    }
}