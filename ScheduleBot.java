package com.letibot.leti_schedule_bot.bot;

import com.letibot.leti_schedule_bot.model.UserState;
import com.letibot.leti_schedule_bot.service.ETUScheduleService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardRemove;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ScheduleBot extends TelegramLongPollingBot {

    @Value("${telegram.bot.name}")
    private String botName;

    @Value("${telegram.bot.token}")
    private String token;

    private final ETUScheduleService scheduleService;
    private final Map<Long, UserState> userStates = new HashMap<>();

    @Autowired
    public ScheduleBot(ETUScheduleService scheduleService) {
        this.scheduleService = scheduleService;
        System.out.println("=== ScheduleBot bean created ===");
    }

    @Override
    public String getBotUsername() {
        return botName;
    }

    @Override
    public String getBotToken() {
        return token;
    }

    @Override
    public void onUpdateReceived(Update update) {
        try {
            if (update.hasMessage() && update.getMessage().hasText()) {
                String messageText = update.getMessage().getText();
                long chatId = update.getMessage().getChatId();

                System.out.println("Received: '" + messageText + "' from: " + chatId);

                //обработка старта
                if (messageText.equals("/start")) {
                    userStates.remove(chatId); // сброс состояния
                    sendMainMenu(chatId, "👋 Привет! Я бот с расписанием ЛЭТИ.\n\n" +
                            "📚 Выберите действие:");
                    return;
                }

                // проверка состояния
                UserState state = userStates.get(chatId);

                if (state != null) {
                    if ("awaiting_group".equals(state.getCurrentMenu())) {
                        // группа
                        handleGroupInput(chatId, messageText, state);
                        return;
                    } else if ("week_type".equals(state.getCurrentMenu())) {
                        // тип недели
                        handleState(chatId, messageText, state);
                        return;
                    } else if ("day_selection".equals(state.getCurrentMenu())) {
                        // inline кнопочки
                        return;
                    }
                }

                // нет состояния/не соответствует условиями
                handleCommand(chatId, messageText);
            } else if (update.hasCallbackQuery()) {
                // Обработка нажатий на inline кнопочки
                handleCallbackQuery(update.getCallbackQuery());
            }
        } catch (Exception e) {
            System.err.println("Error in onUpdateReceived: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void handleCommand(long chatId, String command) {
        try {
            System.out.println("Processing command: '" + command + "'");

            //состояние есть или нет
            UserState state = userStates.get(chatId);
            if (state != null) {
                handleState(chatId, command, state);
                return;
            }

            String cleanCommand = command.toLowerCase()
                    .replace("📚", "")
                    .replace("📅", "")
                    .replace("📖", "")
                    .replace("🗓️", "")
                    .trim();

            System.out.println("Clean command: '" + cleanCommand + "'");

            if (cleanCommand.contains("ближайшая") || cleanCommand.contains("ближайшая пара")) {
                UserState newState = new UserState(chatId, "awaiting_group", "near_lesson");
                userStates.put(chatId, newState);
                sendMessageWithSimpleKeyboard(chatId, "Введите номер группы (например: 4353):");
            }
            else if (cleanCommand.contains("завтра")) {
                UserState newState = new UserState(chatId, "awaiting_group", "tomorrow");
                userStates.put(chatId, newState);
                sendMessageWithSimpleKeyboard(chatId, "Введите номер группы (например: 4353):");
            }
            else if (cleanCommand.contains("день")) {
                UserState newState = new UserState(chatId, "week_type", "day");
                userStates.put(chatId, newState);
                sendWeekTypeSelection(chatId);
            }
            else if (cleanCommand.contains("неделя")) {
                UserState newState = new UserState(chatId, "week_type", "week");
                userStates.put(chatId, newState);
                sendWeekTypeSelection(chatId);
            }
            else {
                sendMainMenu(chatId, "❌ Неизвестная команда. Выберите действие:");
            }
        } catch (Exception e) {
            System.err.println("Error in handleCommand: " + e.getMessage());
            e.printStackTrace();
            sendMainMenu(chatId, "⚠️ Произошла ошибка. Попробуйте снова.");
        }
    }

    private void handleState(long chatId, String input, UserState state) {
        try {
            System.out.println("Handling state for user " + chatId + ": " +
                    state.getCurrentMenu() + ", input: '" + input + "'");

            switch (state.getCurrentMenu()) {
                case "week_type":
                    String lowerInput = input.toLowerCase();

                    if (lowerInput.contains("нечетная")) {
                        System.out.println("Выбрана нечетная неделя");
                        state.setWeekType("odd");
                        userStates.put(chatId, state);

                        if ("day".equals(state.getSelectedAction())) {
                            System.out.println("Переход к выбору дня");
                            state.setCurrentMenu("day_selection");
                            userStates.put(chatId, state);
                            sendDaySelection(chatId);
                        } else if ("week".equals(state.getSelectedAction())) {
                            System.out.println("Переход к запросу группы для недели");
                            state.setCurrentMenu("awaiting_group");
                            userStates.put(chatId, state);
                            sendMessageWithSimpleKeyboard(chatId, "Введите номер группы (например: 4353):");
                        }
                    }
                    else if (lowerInput.contains("четная")) {
                        System.out.println("Выбрана четная неделя");
                        state.setWeekType("even");
                        userStates.put(chatId, state);

                        if ("day".equals(state.getSelectedAction())) {
                            System.out.println("Переход к выбору дня");
                            state.setCurrentMenu("day_selection");
                            userStates.put(chatId, state);
                            sendDaySelection(chatId);
                        } else if ("week".equals(state.getSelectedAction())) {
                            System.out.println("Переход к запросу группы для недели");
                            state.setCurrentMenu("awaiting_group");
                            userStates.put(chatId, state);
                            sendMessageWithSimpleKeyboard(chatId, "Введите номер группы (например: 4353):");
                        }
                    }
                    else {
                        System.out.println("Ввод не распознан: '" + input + "', показываем меню выбора недели снова");
                        sendWeekTypeSelection(chatId);
                    }
                    break;

                case "day_selection":
                    System.out.println("В состоянии day_selection, обработка через callback");
                    break;

                case "awaiting_group":
                    System.out.println("В состоянии awaiting_group");
                    break;

                default:
                    System.out.println("Неизвестное состояние: " + state.getCurrentMenu());
                    userStates.remove(chatId);
                    sendMainMenu(chatId, "❌ Что-то пошло не так. Начните снова с /start");
            }
        } catch (Exception e) {
            System.err.println("Error in handleState: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void handleGroupInput(long chatId, String groupNumber, UserState state) {
        try {
            System.out.println("Handling group input: " + groupNumber + " for action: " + state.getSelectedAction());

            String response;

            switch (state.getSelectedAction()) {
                case "near_lesson":
                    response = scheduleService.getNearLesson(groupNumber);
                    break;
                case "tomorrow":
                    response = scheduleService.getTomorrowSchedule(groupNumber);
                    break;
                case "day":
                    response = scheduleService.getDaySchedule(groupNumber, state.getDay(), state.getWeekType());
                    break;
                case "week":
                    response = scheduleService.getWeekSchedule(groupNumber, state.getWeekType());
                    break;
                default:
                    response = "❌ Ошибка. Попробуйте снова.";
            }

            System.out.println("Response length: " + (response != null ? response.length() : 0));

            userStates.remove(chatId);

            sendMainMenu(chatId, response);
        } catch (Exception e) {
            System.err.println("Error in handleGroupInput: " + e.getMessage());
            e.printStackTrace();
            sendMainMenu(chatId, "⚠️ Ошибка при обработке запроса. Попробуйте снова.");
        }
    }

    private void handleCallbackQuery(org.telegram.telegrambots.meta.api.objects.CallbackQuery callbackQuery) {
        try {
            long chatId = callbackQuery.getMessage().getChatId();
            String callbackData = callbackQuery.getData();

            System.out.println("Callback data: " + callbackData + " for chat: " + chatId);

            UserState state = userStates.get(chatId);
            if (state == null) {
                sendMainMenu(chatId, "👋 Возвращаемся в главное меню:");
                return;
            }

            if (callbackData.startsWith("day_")) {
                String day = callbackData.substring(4);
                state.setDay(day);
                state.setCurrentMenu("awaiting_group");
                userStates.put(chatId, state);

                sendMessageWithSimpleKeyboard(chatId, "Введите номер группы (например: 4353):");
            }

            execute(new org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery(
                    callbackQuery.getId()
            ));
        } catch (Exception e) {
            System.err.println("Error in handleCallbackQuery: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void sendMainMenu(long chatId, String text) {
        try {
            SendMessage message = new SendMessage();
            message.setChatId(String.valueOf(chatId));
            message.setText(text);

            ReplyKeyboardMarkup keyboardMarkup = new ReplyKeyboardMarkup();
            List<KeyboardRow> keyboard = new ArrayList<>();

            KeyboardRow row1 = new KeyboardRow();
            row1.add(new KeyboardButton("📚 Ближайшая пара"));
            row1.add(new KeyboardButton("📅 Завтра"));

            KeyboardRow row2 = new KeyboardRow();
            row2.add(new KeyboardButton("📖 День"));
            row2.add(new KeyboardButton("🗓️ Неделя"));

            keyboard.add(row1);
            keyboard.add(row2);

            keyboardMarkup.setKeyboard(keyboard);
            keyboardMarkup.setResizeKeyboard(true);
            keyboardMarkup.setOneTimeKeyboard(false);

            message.setReplyMarkup(keyboardMarkup);

            execute(message);
            System.out.println("Main menu sent to chat: " + chatId);
        } catch (Exception e) {
            System.err.println("Error sending main menu: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void sendWeekTypeSelection(long chatId) {
        try {
            SendMessage message = new SendMessage();
            message.setChatId(String.valueOf(chatId));
            message.setText("Выберите тип недели:");

            ReplyKeyboardMarkup keyboardMarkup = new ReplyKeyboardMarkup();
            List<KeyboardRow> keyboard = new ArrayList<>();

            KeyboardRow row1 = new KeyboardRow();
            row1.add(new KeyboardButton("Четная неделя"));
            row1.add(new KeyboardButton("Нечетная неделя"));

            keyboard.add(row1);

            keyboardMarkup.setKeyboard(keyboard);
            keyboardMarkup.setResizeKeyboard(true);
            keyboardMarkup.setOneTimeKeyboard(true);

            message.setReplyMarkup(keyboardMarkup);

            execute(message);
            System.out.println("Week type selection sent to chat: " + chatId);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void sendDaySelection(long chatId) {
        try {
            SendMessage message = new SendMessage();
            message.setChatId(String.valueOf(chatId));
            message.setText("Выберите день недели:");

            InlineKeyboardMarkup inlineKeyboardMarkup = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();

            String[] days = {"monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"};
            String[] dayNames = {"Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"};

            for (int i = 0; i < days.length; i += 2) {
                List<InlineKeyboardButton> row = new ArrayList<>();

                InlineKeyboardButton button1 = new InlineKeyboardButton();
                button1.setText(dayNames[i]);
                button1.setCallbackData("day_" + days[i]);
                row.add(button1);

                if (i + 1 < days.length) {
                    InlineKeyboardButton button2 = new InlineKeyboardButton();
                    button2.setText(dayNames[i + 1]);
                    button2.setCallbackData("day_" + days[i + 1]);
                    row.add(button2);
                }

                rows.add(row);
            }

            inlineKeyboardMarkup.setKeyboard(rows);
            message.setReplyMarkup(inlineKeyboardMarkup);

            execute(message);
            System.out.println("Day selection sent to chat: " + chatId);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void sendMessageWithSimpleKeyboard(long chatId, String text) {
        try {
            SendMessage message = new SendMessage();
            message.setChatId(String.valueOf(chatId));
            message.setText(text);

            ReplyKeyboardRemove keyboardRemove = new ReplyKeyboardRemove();
            keyboardRemove.setRemoveKeyboard(true);

            message.setReplyMarkup(keyboardRemove);

            execute(message);
            System.out.println("Simple message sent to chat: " + chatId);
        } catch (Exception e) {
            System.err.println("Error sending message: " + e.getMessage());
            e.printStackTrace();
        }
    }
}