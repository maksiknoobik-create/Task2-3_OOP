import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Граничные ситуации, исключения и воспроизводимость по зерну (Таск 2)")
class InvalidMovesAndSimulationTest {

    private static Card num(CardColor color, int value) {
        return new Card(color, new StandardEffects.NumberEffect(value));
    }

    private static Game scriptedGame(List<String> players, int handSize, List<Card> drawOrderTopFirst) {
        List<Card> reversed = new ArrayList<>(drawOrderTopFirst);
        Collections.reverse(reversed);
        Game game = new Game(players, reversed, new Random(9L), handSize, false);
        game.start();
        return game;
    }

    private static List<GameEvent> runBotMatch(long seed) throws IOException {
        List<String> names = List.of("Тактический-1", "Случайный-2", "Тактический-3", "Случайный-4");
        Map<Integer, Bot> bots = new LinkedHashMap<>();
        bots.put(0, Bot.smart());
        bots.put(1, Bot.random());
        bots.put(2, Bot.smart());
        bots.put(3, Bot.random());

        Game game = new Game(names, seed);
        try (PrintStream out = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
             BufferedReader in = new BufferedReader(new StringReader(""))) {
            ConsoleUI.run(game, bots, in, out);
        }
        assertEquals(Game.Phase.FINISHED, game.getPhase());
        return game.getHistory();
    }

    @Test
    @DisplayName("Ход до старта игры и повторный старт выбрасывают InvalidMoveException")
    void playBeforeStartAndDoubleStartThrow() {
        Game game = new Game(List.of("Аня", "Боря"), 5L);
        assertThrows(InvalidMoveException.class, () -> game.playCard(0, 0));
        game.start();
        assertThrows(InvalidMoveException.class, game::start);
    }

    @Test
    @DisplayName("Ход чужим игроком и неверный индекс карты выбрасывают InvalidMoveException")
    void wrongTurnAndBadCardIndexThrow() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                1,
                List.of(num(CardColor.RED, 1), num(CardColor.RED, 2), num(CardColor.RED, 3)));
        assertThrows(InvalidMoveException.class, () -> game.playCard(1, 0));
        assertThrows(InvalidMoveException.class, () -> game.playCard(0, -1));
        assertThrows(InvalidMoveException.class, () -> game.playCard(0, 4));
    }

    @Test
    @DisplayName("Неподходящая карта и дикая карта без выбора цвета выбрасывают InvalidMoveException")
    void illegalCardOrNullWildColorThrows() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                2,
                List.of(
                        num(CardColor.BLUE, 7), num(CardColor.GREEN, 1),
                        new Card(null, new StandardEffects.WildEffect()), num(CardColor.YELLOW, 2),
                        num(CardColor.RED, 3)
                ));
        assertThrows(InvalidMoveException.class, () -> game.playCard(0, 0));
        assertThrows(InvalidMoveException.class, () -> game.playCard(0, 1, null));
        assertEquals(2, game.getPlayer(0).getHandSize());
    }

    @Test
    @DisplayName("В фазе AFTER_DRAW нельзя выложить другую карту с руки через playCard")
    void cannotPlayOtherHandCardInAfterDrawPhase() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                2,
                List.of(
                        num(CardColor.RED, 1), num(CardColor.GREEN, 4),
                        num(CardColor.BLUE, 2), num(CardColor.YELLOW, 5),
                        num(CardColor.RED, 9),
                        new Card(null, new StandardEffects.WildEffect())
                ));
        game.drawCard(0);
        assertEquals(Game.Phase.AFTER_DRAW, game.getPhase());
        assertThrows(InvalidMoveException.class, () -> game.playCard(0, 0));
        assertThrows(InvalidMoveException.class, () -> game.playDrawnCard(0, null));
        assertEquals(Game.Phase.AFTER_DRAW, game.getPhase());
    }

    @Test
    @DisplayName("Недопустимое объявление Уно и попытка оштрафовать себя вызывают исключение")
    void invalidUnoAndSelfCatchThrow() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                3,
                List.of(
                        num(CardColor.RED, 1), num(CardColor.GREEN, 4),
                        num(CardColor.RED, 2), num(CardColor.BLUE, 5),
                        num(CardColor.RED, 3), num(CardColor.YELLOW, 6),
                        num(CardColor.RED, 9)
                ));
        assertThrows(InvalidMoveException.class, () -> game.declareUno(0));
        assertThrows(InvalidMoveException.class, () -> game.catchForgottenUno(0, 0));
        assertThrows(InvalidMoveException.class, () -> game.catchForgottenUno(0, 1));
    }

    @Test
    @DisplayName("Перетасовка сброса при исчерпании колоды сохраняет верхнюю карту")
    void discardReshufflesOnEmptyDrawPile() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                2,
                List.of(
                        num(CardColor.RED, 1), num(CardColor.RED, 2),
                        num(CardColor.BLUE, 8), num(CardColor.GREEN, 9),
                        num(CardColor.RED, 5)
                ));
        game.playCard(0, 0);
        game.playCard(1, 0);
        assertEquals(0, game.getDrawPileSize());
        assertEquals(3, game.getDiscardPileSize());

        List<GameEvent> events = game.drawCard(0);
        assertTrue(events.stream().anyMatch(e -> e instanceof GameEvent.DeckReshuffled dr && dr.cardsReturned() == 2));
        assertEquals(1, game.getDiscardPileSize());
        assertEquals(num(CardColor.RED, 2), game.getTopCard());
    }

    @Test
    @DisplayName("Полное исчерпание колоды и сброса безопасно завершает ничейную партию")
    void completeDeckExhaustionEndsGameSafely() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                1,
                List.of(
                        num(CardColor.BLUE, 8),
                        num(CardColor.GREEN, 2),
                        num(CardColor.RED, 9)
                ));
        game.drawCard(0);
        List<GameEvent> second = game.drawCard(1);
        assertEquals(Game.Phase.FINISHED, game.getPhase());
        assertEquals(1, game.getWinnerIndex());
        assertTrue(second.stream().anyMatch(e -> e instanceof GameEvent.GameFinished gf && gf.stalemate()));

        Deck empty = new Deck(List.of(), new Random(1L));
        assertNull(empty.draw().card());
    }

    @Test
    @DisplayName("Одинаковый seed воспроизводит точно такую же полную партию ботов")
    void sameSeedProducesIdenticalGame() throws IOException {
        List<GameEvent> first = runBotMatch(2026042L);
        List<GameEvent> second = runBotMatch(2026042L);
        assertEquals(first, second);

        List<GameEvent> other = runBotMatch(999L);
        assertNotEquals(first, other);
    }

    @Test
    @DisplayName("Смешанная партия человек и бот корректно проходит через ConsoleUI")
    void humanAndBotMatchThroughConsoleUI() throws IOException {
        List<Card> order = List.of(
                num(CardColor.RED, 5),
                num(CardColor.BLUE, 8),
                num(CardColor.RED, 1)
        );
        List<Card> reversed = new ArrayList<>(order);
        Collections.reverse(reversed);
        Game game = new Game(List.of("Максим", "Бот"), reversed, new Random(1L), 1, false);

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
             BufferedReader in = new BufferedReader(new StringReader("1\n"))) {
            ConsoleUI.run(game, Map.of(1, Bot.smart()), in, out);
        }
        assertEquals(Game.Phase.FINISHED, game.getPhase());
        assertEquals(8, game.getWinnerRoundPoints());
        assertTrue(buffer.toString(StandardCharsets.UTF_8).contains("Победитель: Максим!"));
    }
}
