package ru.dfcraft;

import java.util.Arrays;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Exercises 1–10 from the linked practice collection, with that collection's answer key. */
final class RussianTrial {
    private record Question(String[] options, String answer) { }
    private static final Question[] QUESTIONS = {
        new Question(new String[]{"выл..вать, разб..рающийся, вел..колепный", "прист..жная (лошадь), по..вился, сп..шить", "сост..вление, опл..тить, благосл..вить", "прик..сновение, заг..релый, запр..сить", "скр..пя (зубами), р..ликвия, г..ниальный"}, "134"),
        new Question(new String[]{"безотл..гательный, раск..лоть, оп..здать", "изв..стить, ут..шение, м..тодичен", "недор..сль, вым..кший, проп..лоть", "пок..яние, укр..титель, созд..вать", "зан..маться, проб..раться, ижд..венец"}, "235"),
        new Question(new String[]{"обн..жить, пост..новка, к..тастрофа", "обл..живший, накл..нилась, вопл..тить", "безобл..чный, предст..вление, приг..рь", "сов..ршенство, посв..тить (поэму), трен..р", "сл..пились, расщ..пить, выдв..жение"}, "123"),
        new Question(new String[]{"г..рюющий, покл..нение, д..льнейшая", "пл..вец, пож..леть, м..взолей", "об..дрённый, раст..лковать, оп..лчение", "у..звлённый, м..сник, посв..тить", "зам..чание, проч..тать, ж..леть"}, "34"),
        new Question(new String[]{"п..норама, м..ршрут, ск..кать", "к..мпозиция, вым..кнуть (под дождём), к..снулся", "р..гламент, м..лодия, зап..рать", "отр..слевой, тр..диция, обн..жать", "загл..денье, выб..рать, прим..рять (вещи)"}, "124"),
        new Question(new String[]{"заж..мать, оп..раться, прим..рение (сторон)", "к..сой (взгляд), оз..рение, г..ревать", "отв..рить (овощи), зар..сли, прик..снуться", "р..сток, несг..раемый, к..рзина", "п..рила, д..скуссия, с..рена"}, "14"),
        new Question(new String[]{"оз..ряться, просм..треть, к..рнавал", "ар..стократ, м..нистерство, д..визия", "пр..оритет, оп..рение, атт..стат", "прил..жение, г..ризонт, стр..тегия", "расст..лается, д..плом, ум..ротворение"}, "25"),
        new Question(new String[]{"к..мфорт, выск..зать, пр..фессия", "сп..раль, заст..лить, д..ректор", "р..монт, зам..чать, затв..рдеть", "предв..рительный, прид..рожный, пл..нетарий", "дек..рация, м..чёные (яблоки), пл..вец"}, "35"),
        new Question(new String[]{"ч..стота (вращений), нест..бильно, ф..нтазия", "распол..житься, б..лото, сл..жить", "выж..гание, л..нейка, разр..дить (морковь)", "прик..снуться, м..кать, тр..вяной", "гр..мыхало, в..здушный, притв..риться"}, "125"),
        new Question(new String[]{"перекл..каться, подсв..тить, разб..рёт (вещи)", "ум..лять (о прощении), задр..жала, г..лосистый", "ш..девр, ув..дать (от жары), сч..тать", "бл..стеть, зап..реть, б..режливый", "зам..хнулся, подг..реть, упл..тнить"}, "24")
    };
    private RussianTrial() { }
    static int count() { return QUESTIONS.length; }
    static void show(ServerPlayer p, int index) {
        Question q = QUESTIONS[Math.clamp(index, 0, QUESTIONS.length - 1)];
        p.sendSystemMessage(Component.literal("Кафедра: укажите все ряды, в которых пропущена одна и та же буква.").withStyle(ChatFormatting.AQUA));
        for (int i = 0; i < q.options().length; i++)
            p.sendSystemMessage(Component.literal((i + 1) + ") " + q.options()[i]).withStyle(ChatFormatting.YELLOW));
        p.sendSystemMessage(Component.literal("Введите номера без пробелов, например: /di_answer 245. Порядок не важен."));
    }
    static boolean correct(int question, String answer) {
        if (question < 0 || question >= QUESTIONS.length || !answer.matches("[1-5]{1,5}")) return false;
        char[] chars = answer.toCharArray();
        Arrays.sort(chars);
        for (int i = 1; i < chars.length; i++) if (chars[i] == chars[i - 1]) return false;
        return QUESTIONS[question].answer().equals(new String(chars));
    }
}
