
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Точка входа консольного приложения «Уно».
 */
public final class Main {

    private static final long DEFAULT_SEED = 42L;

    private Main() {
    }

    /**
     * Запускает меню игры или быструю симуляцию при передаче {@code --sim}.
     *
     * @param args аргументы командной строки ({@code --sim}, {@code --seed=...}, {@code --players=...})
     * @throws IOException при ошибке чтения ввода
     */
    public static void main(String[] args) throws IOException {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));

        if (hasFlag(args, "--sim")) {
            long seed = parseLongArg(args, "--seed=", DEFAULT_SEED);
            int botCount = (int) Math.max(2, Math.min(10, parseLongArg(args, "--players=", 4)));
            runBotSimulation(botCount, seed, in, out);
            return;
        }

        out.println("==========================================");
        out.println("      Карточная игра «УНО» (Java 21)");
        out.println("==========================================");

        while (true) {
            out.println("""
                    \nВыберите режим:
                      1 — Человек против ботов
                      2 — Симуляция партии (только боты)
                      3 — Настраиваемый состав игроков
                      0 — Выход""");
            out.print("Ваш выбор: ");
            String choice = in.readLine();
            if (choice == null || choice.trim().equals("0")) {
                out.println("До свидания!");
                return;
            }
            switch (choice.trim()) {
                case "1" -> {
                    long seed = askSeed(in, out);
                    int bots = askIntInRange(in, out, "Число ботов (1..5): ", 1, 5);
                    out.print("Ваше имя (Enter = Игрок): ");
                    String rawName = in.readLine();
                    String humanName = (rawName == null || rawName.isBlank()) ? "Игрок" : rawName.trim();
                    runHumanVsBots(humanName, bots, seed, in, out);
                }
                case "2" -> {
                    long seed = askSeed(in, out);
                    int bots = askIntInRange(in, out, "Число ботов (2..10): ", 2, 10);
                    runBotSimulation(bots, seed, in, out);
                }
                case "3" -> runCustomMatch(in, out);
                default -> out.println("Выберите 0, 1, 2 или 3.");
            }
        }
    }

    private static void runHumanVsBots(
            String humanName,
            int botCount,
            long seed,
            BufferedReader in,
            PrintStream out) throws IOException {
        List<String> names = new ArrayList<>();
        Map<Integer, Bot> bots = new LinkedHashMap<>();
        names.add(humanName);
        for (int i = 1; i <= botCount; i++) {
            names.add("Бот-" + i);
            bots.put(i, i % 2 == 1 ? Bot.smart() : Bot.random());
        }
        ConsoleUI.run(new Game(names, seed), bots, in, out);
    }

    private static void runBotSimulation(
            int botCount,
            long seed,
            BufferedReader in,
            PrintStream out) throws IOException {
        List<String> names = new ArrayList<>();
        Map<Integer, Bot> bots = new LinkedHashMap<>();
        for (int i = 0; i < botCount; i++) {
            Bot bot = i % 2 == 0 ? Bot.smart() : Bot.random();
            names.add(bot.getStrategyName().split(" ")[0] + "-" + (i + 1));
            bots.put(i, bot);
        }
        ConsoleUI.run(new Game(names, seed), bots, in, out);
    }

    private static void runCustomMatch(BufferedReader in, PrintStream out) throws IOException {
        long seed = askSeed(in, out);
        int count = askIntInRange(in, out, "Число игроков (2..10): ", 2, 10);
        List<String> names = new ArrayList<>();
        Map<Integer, Bot> bots = new LinkedHashMap<>();

        for (int i = 0; i < count; i++) {
            out.printf("Имя игрока #%d (Enter = Игрок-%d): ", i + 1, i + 1);
            String raw = in.readLine();
            String name = (raw == null || raw.isBlank()) ? "Игрок-" + (i + 1) : raw.trim();
            while (names.contains(name)) {
                out.print("Имя занято, введите другое: ");
                raw = in.readLine();
                name = (raw == null || raw.isBlank()) ? "Игрок-" + (i + 1) + "_" + (i + 10) : raw.trim();
            }
            names.add(name);
            out.print("Тип (1=Человек, 2=Тактический бот, 3=Случайный бот): ");
            String type = in.readLine();
            if ("2".equals(type == null ? "" : type.trim())) {
                bots.put(i, Bot.smart());
            } else if ("3".equals(type == null ? "" : type.trim())) {
                bots.put(i, Bot.random());
            }
        }
        ConsoleUI.run(new Game(names, seed), bots, in, out);
    }

    private static long askSeed(BufferedReader in, PrintStream out) throws IOException {
        while (true) {
            out.print("Введите зерно seed (Enter = " + DEFAULT_SEED + "): ");
            String line = in.readLine();
            if (line == null || line.isBlank()) {
                return DEFAULT_SEED;
            }
            try {
                return Long.parseLong(line.trim());
            } catch (NumberFormatException ex) {
                out.println("Введите целое число (например, 42).");
            }
        }
    }

    private static int askIntInRange(BufferedReader in, PrintStream out, String prompt, int min, int max)
            throws IOException {
        while (true) {
            out.print(prompt);
            String line = in.readLine();
            if (line == null) {
                return min;
            }
            try {
                int v = Integer.parseInt(line.trim());
                if (v >= min && v <= max) {
                    return v;
                }
            } catch (NumberFormatException ignored) {
            }
            out.printf("Введите число от %d до %d.%n", min, max);
        }
    }

    private static boolean hasFlag(String[] args, String flag) {
        for (String arg : args) {
            if (flag.equalsIgnoreCase(arg)) {
                return true;
            }
        }
        return false;
    }

    private static long parseLongArg(String[] args, String prefix, long def) {
        for (String arg : args) {
            if (arg.startsWith(prefix)) {
                try {
                    return Long.parseLong(arg.substring(prefix.length()));
                } catch (NumberFormatException ignored) {
                    return def;
                }
            }
        }
        return def;
    }
}
