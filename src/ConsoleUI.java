
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Консольный слой отображения и ввода команд.
 * Полностью отделён от игровой механики {@link Game}: форматирует события и управляет циклом ходов.
 */
public final class ConsoleUI {

    private ConsoleUI() {
    }

    /**
     * Запускает партию с указанным составом ботов и людей до её завершения или выхода.
     *
     * @param game игровой движок
     * @param bots карта ботов по индексам игроков (остальные игроки управляются человеком)
     * @param in   поток чтения команд человека
     * @param out  поток вывода журнала партии
     * @throws IOException при ошибке чтения ввода
     */
    public static void run(
            Game game,
            Map<Integer, Bot> bots,
            BufferedReader in,
            PrintStream out) throws IOException {
        Objects.requireNonNull(game, "Игра не может быть null");
        Objects.requireNonNull(bots, "Карта ботов не может быть null");
        Objects.requireNonNull(in, "Поток ввода не может быть null");
        Objects.requireNonNull(out, "Поток вывода не может быть null");

        if (game.getPhase() == Game.Phase.NOT_STARTED) {
            printEvents(game.start(), out);
        }

        while (game.getPhase() != Game.Phase.FINISHED) {
            int currentIdx = game.getCurrentPlayerIndex();
            Bot bot = bots.get(currentIdx);
            if (bot != null) {
                printEvents(bot.playTurn(game, currentIdx), out);
            } else if (!handleHumanTurn(game, currentIdx, in, out)) {
                out.println("Партия прервана пользователем.");
                break;
            }
        }
    }

    /**
     * Форматирует игровое событие в строку для вывода в консоль.
     *
     * @param event событие игровой механики
     * @return строка журнала
     */
    public static String formatEvent(GameEvent event) {
        return switch (event) {
            case GameEvent.GameStarted e -> String.format(
                    "=== Партия началась (seed=%d) ===%nИгроки: %s%nСтартовая карта: %s | Активный цвет: %s",
                    e.seed(),
                    String.join(", ", e.playerNames()),
                    e.initialTopCard(),
                    e.initialColor().getDisplayName());
            case GameEvent.CardPlayed e -> String.format(
                    "%s выкладывает %s (активный цвет: %s)",
                    e.playerName(), e.card(), e.activeColor().getDisplayName());
            case GameEvent.CardsDrawn e -> e.penalty()
                    ? String.format("%s забирает штраф: %d карт(ы)", e.playerName(), e.count())
                    : String.format("%s добирает из колоды: %d карт(у)", e.playerName(), e.count());
            case GameEvent.TurnPassed e -> String.format(
                    "%s оставляет взятую карту себе и передаёт ход", e.playerName());
            case GameEvent.DirectionReversed e -> String.format(
                    "Направление хода развернулось: %s", e.newDirection().getDisplayName());
            case GameEvent.PlayerSkipped e -> String.format(
                    "%s пропускает ход", e.playerName());
            case GameEvent.DeckReshuffled e -> String.format(
                    "Колода закончилась — сброс (%d карт) перетасован обратно в колоду", e.cardsReturned());
            case GameEvent.DeckExhausted e -> String.format(
                    "Карты в колоде и сбросе закончились (%s не смог добрать)", e.playerName());
            case GameEvent.UnoDeclared e -> String.format(
                    "%s громко объявляет: «УНО!»", e.playerName());
            case GameEvent.UnoPenaltyApplied e -> String.format(
                    "%s ловит %s на забытом «УНО» — штраф +%d карты!",
                    e.reporterName(), e.targetName(), e.penaltyCards());
            case GameEvent.ChallengeResolved e -> formatChallenge(e);
            case GameEvent.CustomEffectApplied e -> String.format(
                    "Эффект [%s]: %s", e.cardName(), e.description());
            case GameEvent.GameFinished e -> formatFinished(e);
        };
    }

    private static String formatChallenge(GameEvent.ChallengeResolved e) {
        if (!e.challenged()) {
            return String.format("%s принимает штраф от %s и берёт %d карты",
                    e.challengerName(), e.suspectName(), e.drawnCards());
        }
        if (e.guilty()) {
            return String.format(
                    "%s оспаривает +4 игрока %s: блеф раскрыт! %s берёт %d карты, ход остаётся у %s",
                    e.challengerName(), e.suspectName(), e.penalizedPlayerName(), e.drawnCards(), e.challengerName());
        }
        return String.format(
                "%s оспаривает +4 игрока %s: нарушения не было! %s берёт %d карт и пропускает ход",
                e.challengerName(), e.suspectName(), e.penalizedPlayerName(), e.drawnCards());
    }

    private static String formatFinished(GameEvent.GameFinished e) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== Партия завершена ===\n");
        if (e.stalemate()) {
            sb.append("Колода исчерпана (ничейная развязка по минимуму очков).\n");
        }
        sb.append(String.format("Победитель: %s! Набрано очков за раунд: %d%n", e.winnerName(), e.roundPoints()));
        sb.append("Оставшиеся карты у игроков (в очках):");
        for (Map.Entry<String, Integer> entry : e.remainingPointsByPlayer().entrySet()) {
            sb.append(String.format("%n  - %s: %d очк.", entry.getKey(), entry.getValue()));
        }
        return sb.toString();
    }

    private static boolean handleHumanTurn(
            Game game,
            int playerIndex,
            BufferedReader in,
            PrintStream out) throws IOException {
        if (game.getPhase() == Game.Phase.AWAITING_CHALLENGE) {
            return handleHumanChallenge(game, playerIndex, in, out);
        }
        if (game.getPhase() == Game.Phase.AFTER_DRAW) {
            return handleHumanAfterDraw(game, playerIndex, in, out);
        }

        printTableAndHand(game, playerIndex, out);

        while (game.getPhase() == Game.Phase.PLAYING && game.getCurrentPlayerIndex() == playerIndex) {
            out.print("Ваш ход (номер карты, draw/взять, take/штраф, uno, catch <игрок>, help, quit): ");
            String line = in.readLine();
            if (line == null) {
                return false;
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            String[] parts = trimmed.split("\\s+");
            String cmd = parts[0].toLowerCase(Locale.ROOT);
            switch (cmd) {
                case "quit", "exit", "выход" -> {
                    return false;
                }
                case "help", "?", "помощь" -> out.println("""
                        Команды:
                          <номер> [цвет] [uno] — выложить карту (пример: '2 синий' или '1 uno')
                          draw / взять / d     — добрать 1 карту из колоды (без активного штрафа)
                          take / штраф / t     — забрать накопленный штраф (+2, +4, ...)
                          uno / уно            — объявить «Уно» (при 2 картах до хода или при 1 карте)
                          catch <номер|имя>    — поймать игрока без «Уно» (+2 карты штрафа)
                          quit / выход         — завершить партию""");
                case "uno", "уно" -> {
                    try {
                        printEvents(game.declareUno(playerIndex), out);
                    } catch (InvalidMoveException ex) {
                        out.println("Ошибка: " + ex.getMessage());
                    }
                }
                case "catch", "поймать" -> handleCatch(game, playerIndex, parts, out);
                case "draw", "взять", "d" -> {
                    try {
                        printEvents(game.drawCard(playerIndex), out);
                        return true;
                    } catch (InvalidMoveException ex) {
                        out.println("Ошибка: " + ex.getMessage());
                    }
                }
                case "take", "штраф", "t" -> {
                    try {
                        printEvents(game.acceptPendingDraw(playerIndex), out);
                        return true;
                    } catch (InvalidMoveException ex) {
                        out.println("Ошибка: " + ex.getMessage());
                    }
                }
                default -> {
                    Integer oneBased = parsePositiveInt(parts[0]);
                    if (oneBased == null) {
                        out.println("Неизвестная команда. Введите 'help'.");
                        continue;
                    }
                    int cardIndex = oneBased - 1;
                    Game.Player player = game.getPlayer(playerIndex);
                    if (cardIndex < 0 || cardIndex >= player.getHandSize()) {
                        out.println("Нет карты с номером " + oneBased + ".");
                        continue;
                    }
                    Card chosenCard = player.getHand().get(cardIndex);
                    CardColor chosenColor = parseColorArg(parts);
                    if (chosenCard.requiresColorChoice() && chosenColor == null) {
                        chosenColor = promptColor(in, out);
                        if (chosenColor == null) {
                            return false;
                        }
                    }
                    try {
                        if (hasUnoFlag(parts) && player.getHandSize() == 2 && !player.isUnoDeclared()) {
                            printEvents(game.declareUno(playerIndex), out);
                        }
                        printEvents(game.playCard(playerIndex, cardIndex, chosenColor), out);
                        return true;
                    } catch (InvalidMoveException ex) {
                        out.println("Недопустимый ход: " + ex.getMessage());
                    }
                }
            }
        }
        return true;
    }

    private static boolean handleHumanChallenge(
            Game game,
            int playerIndex,
            BufferedReader in,
            PrintStream out) throws IOException {
        Game.ChallengeInfo info = game.getPendingChallenge();
        Game.Player suspect = game.getPlayer(info.suspectIndex());
        out.printf("%n--- Оспаривание +4 ---%n%s сыграл [+4] и выбрал %s (ранее был %s).%n",
                suspect.getName(),
                game.getActiveColor().getDisplayName(),
                info.previousActiveColor().getDisplayName());
        while (true) {
            out.printf("Оспорить ход %s (при провале возьмёте %d карт вместо %d)? (да/нет): ",
                    suspect.getName(), info.failedChallengeDrawCount(), info.baseDrawCount());
            String line = in.readLine();
            if (line == null) {
                return false;
            }
            String ans = line.trim().toLowerCase(Locale.ROOT);
            if (ans.equals("да") || ans.equals("yes") || ans.equals("y") || ans.equals("д")) {
                printEvents(game.respondToChallenge(playerIndex, true), out);
                return true;
            }
            if (ans.equals("нет") || ans.equals("no") || ans.equals("n") || ans.equals("н")) {
                printEvents(game.respondToChallenge(playerIndex, false), out);
                return true;
            }
            out.println("Введите 'да' или 'нет'.");
        }
    }

    private static boolean handleHumanAfterDraw(
            Game game,
            int playerIndex,
            BufferedReader in,
            PrintStream out) throws IOException {
        Card drawn = game.getDrawnCardForDecision();
        out.printf("Взятая карта %s подходит для хода!%n", drawn);
        while (true) {
            out.print("Сыграть её сразу? (да/нет): ");
            String line = in.readLine();
            if (line == null) {
                return false;
            }
            String ans = line.trim().toLowerCase(Locale.ROOT);
            if (ans.equals("да") || ans.equals("yes") || ans.equals("y") || ans.equals("д")) {
                CardColor color = drawn.requiresColorChoice() ? promptColor(in, out) : null;
                if (drawn.requiresColorChoice() && color == null) {
                    return false;
                }
                printEvents(game.playDrawnCard(playerIndex, color), out);
                return true;
            }
            if (ans.equals("нет") || ans.equals("no") || ans.equals("n") || ans.equals("н")) {
                printEvents(game.passTurn(playerIndex), out);
                return true;
            }
            out.println("Введите 'да' или 'нет'.");
        }
    }

    private static void handleCatch(Game game, int reporterIndex, String[] parts, PrintStream out) {
        if (parts.length < 2) {
            out.println("Укажите номер игрока или его имя после catch.");
            return;
        }
        Integer oneBased = parsePositiveInt(parts[1]);
        int targetIndex = oneBased != null ? oneBased - 1 : -1;
        if (targetIndex < 0) {
            for (Game.Player p : game.getPlayers()) {
                if (p.getName().equalsIgnoreCase(parts[1])) {
                    targetIndex = p.getIndex();
                    break;
                }
            }
        }
        try {
            printEvents(game.catchForgottenUno(reporterIndex, targetIndex), out);
        } catch (InvalidMoveException ex) {
            out.println("Не удалось оштрафовать: " + ex.getMessage());
        }
    }

    private static void printTableAndHand(Game game, int playerIndex, PrintStream out) {
        out.println("\n------------------------------------------------------------");
        out.printf("Верхняя карта: %s | Активный цвет: %s | Направление: %s%n",
                game.getTopCard(),
                game.getActiveColor().getDisplayName(),
                game.getDirection().getDisplayName());
        out.printf("Колода: %d | Сброс: %d", game.getDrawPileSize(), game.getDiscardPileSize());
        if (game.getPendingDrawCount() > 0) {
            out.printf(" | НАКОПЛЕННЫЙ ШТРАФ: +%d", game.getPendingDrawCount());
        }
        out.println();
        out.print("Игроки: ");
        List<Game.Player> players = game.getPlayers();
        for (int i = 0; i < players.size(); i++) {
            Game.Player p = players.get(i);
            if (i > 0) {
                out.print(" | ");
            }
            if (i == game.getCurrentPlayerIndex()) {
                out.print('*');
            }
            out.print(p.getName() + "(" + p.getHandSize()
                    + (p.isUnoCatchable() ? " [БЕЗ УНО!]" : (p.isUnoDeclared() && p.getHandSize() == 1 ? " [УНО]" : ""))
                    + ")");
        }
        out.println();

        Game.Player current = game.getPlayer(playerIndex);
        List<Integer> playable = game.getPlayableCardIndices(playerIndex);
        out.println("Ваши карты (" + current.getName() + "):");
        List<Card> hand = current.getHand();
        for (int i = 0; i < hand.size(); i++) {
            out.printf("  %2d) %s%s%n", i + 1, hand.get(i), playable.contains(i) ? "  <-- можно пойти" : "");
        }
        if (game.getPendingDrawCount() > 0) {
            out.printf("ВНИМАНИЕ: активен штраф +%d! Сыграйте +2 или введите 'штраф' (take).%n",
                    game.getPendingDrawCount());
        }
        if (current.getHandSize() == 2 && !current.isUnoDeclared()) {
            out.println("Подсказка: осталось 2 карты — введите 'uno' или '<номер> uno'!");
        }
        for (Game.Player p : players) {
            if (p.getIndex() != playerIndex && p.isUnoCatchable()) {
                out.printf("Замечено нарушение: %s без УНО! Введите 'catch %d'.%n", p.getName(), p.getIndex() + 1);
            }
        }
    }

    private static CardColor promptColor(BufferedReader in, PrintStream out) throws IOException {
        while (true) {
            out.print("Выберите цвет (1=Красный[К], 2=Жёлтый[Ж], 3=Зелёный[З], 4=Синий[С]): ");
            String line = in.readLine();
            if (line == null) {
                return null;
            }
            CardColor parsed = parseColorToken(line.trim());
            if (parsed != null) {
                return parsed;
            }
            out.println("Неверный цвет. Введите 1..4 или К/Ж/З/С.");
        }
    }

    private static void printEvents(List<GameEvent> events, PrintStream out) {
        for (GameEvent event : events) {
            out.println(formatEvent(event));
        }
    }

    private static boolean hasUnoFlag(String[] parts) {
        for (int i = 1; i < parts.length; i++) {
            String t = parts[i].toLowerCase(Locale.ROOT);
            if (t.equals("uno") || t.equals("уно")) {
                return true;
            }
        }
        return false;
    }

    private static CardColor parseColorArg(String[] parts) {
        for (int i = 1; i < parts.length; i++) {
            CardColor color = parseColorToken(parts[i]);
            if (color != null) {
                return color;
            }
        }
        return null;
    }

    private static CardColor parseColorToken(String token) {
        return switch (token.toLowerCase(Locale.ROOT)) {
            case "1", "r", "red", "к", "красный" -> CardColor.RED;
            case "2", "y", "yellow", "ж", "жёлтый", "желтый" -> CardColor.YELLOW;
            case "3", "g", "green", "з", "зелёный", "зеленый" -> CardColor.GREEN;
            case "4", "b", "blue", "с", "синий" -> CardColor.BLUE;
            default -> null;
        };
    }

    private static Integer parsePositiveInt(String text) {
        try {
            int val = Integer.parseInt(text);
            return val > 0 ? val : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
