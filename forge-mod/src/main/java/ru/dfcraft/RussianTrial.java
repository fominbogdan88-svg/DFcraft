package ru.dfcraft;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Original practice prompts based on the EGE task-four stress format, not FIPI bank quotations. */
final class RussianTrial {
    private record Question(String[] options, int answer) { }
    private static final Question[] QUESTIONS = {
        new Question(new String[]{"кАталог", "катАлог", "каталОг", "кАталОг"}, 3),
        new Question(new String[]{"жАлюзи", "жалЮзи", "жалюзИ", "жАлюзИ"}, 3),
        new Question(new String[]{"тОрты", "тортЫ", "тОртЫ", "торты"}, 1),
        new Question(new String[]{"срЕдства", "средствА", "средстВА", "средства"}, 1),
        new Question(new String[]{"кУхонный", "кухОнный", "кухоннЫй", "кухонный"}, 1),
        new Question(new String[]{"красИвее", "красивЕе", "красивеЕ", "красивее"}, 1),
        new Question(new String[]{"цепОчка", "цЕпочка", "цепочкА", "цепочка"}, 1),
        new Question(new String[]{"дОговор", "догОвор", "договор", "договОр"}, 4),
        new Question(new String[]{"квАртал", "квартАл", "кварТал", "квартал"}, 2),
        new Question(new String[]{"шАрфы", "шарфЫ", "шАрфЫ", "шарфы"}, 1)
    };
    private RussianTrial() { }
    static int count() { return QUESTIONS.length; }
    static void show(ServerPlayer p, int index) {
        Question q = QUESTIONS[Math.clamp(index, 0, QUESTIONS.length - 1)];
        p.sendSystemMessage(Component.literal("Кафедра: выберите вариант, где заглавной буквой верно обозначено ударение.").withStyle(ChatFormatting.AQUA));
        for (int i = 0; i < q.options().length; i++) {
            int number = i + 1;
            p.sendSystemMessage(Component.literal("[" + number + "] " + q.options()[i]).withStyle(style -> style
                .withColor(ChatFormatting.YELLOW).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/di_answer " + number))));
        }
        p.sendSystemMessage(Component.literal("Нажмите вариант или введите /di_answer и его номер."));
    }
    static boolean correct(int question, int answer) {
        return question >= 0 && question < QUESTIONS.length && QUESTIONS[question].answer() == answer;
    }
}
