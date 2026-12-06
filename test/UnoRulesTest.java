import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Основные правила игры Уно (Таск 2)")
class UnoRulesTest {

    private static Card num(CardColor color, int value) {
        return new Card(color, new StandardEffects.NumberEffect(value));
    }

    private static Game scriptedGame(List<String> players, int handSize, List<Card> drawOrderTopFirst) {
        List<Card> reversed = new ArrayList<>(drawOrderTopFirst);
        Collections.reverse(reversed);
        Game game = new Game(players, reversed, new Random(1L), handSize, false);
        game.start();
        return game;
    }

    @Test
    @DisplayName("Стандартная колода содержит ровно 108 карт")
    void standardDeckHas108Cards() {
        List<Card> cards = Deck.createStandardCards();
        assertEquals(108, cards.size());
        long wildCount = cards.stream().filter(Card::requiresColorChoice).count();
        assertEquals(8, wildCount);
    }

    @Test
    @DisplayName("Раздача по 7 карт каждому игроку и цветная стартовая карта")
    void standardDealGivesSevenCardsEach() {
        Game game = new Game(List.of("Аня", "Боря", "Вика"), 100L);
        List<GameEvent> events = game.start();

        assertEquals(Game.Phase.PLAYING, game.getPhase());
        for (int i = 0; i < 3; i++) {
            assertEquals(7, game.getPlayer(i).getHandSize());
        }
        assertNotNull(game.getTopCard());
        assertNotNull(game.getActiveColor());
        assertEquals(108 - 21 - 1, game.getDrawPileSize());
        assertTrue(events.get(0) instanceof GameEvent.GameStarted);
    }

    @Test
    @DisplayName("Допустим ход по совпадению цвета")
    void playMatchesColor() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                2,
                List.of(
                        num(CardColor.RED, 5), num(CardColor.BLUE, 7),
                        num(CardColor.GREEN, 7), num(CardColor.YELLOW, 1),
                        num(CardColor.RED, 2)
                ));
        game.playCard(0, 0);
        assertEquals(CardColor.RED, game.getActiveColor());
        assertEquals(1, game.getCurrentPlayerIndex());
    }

    @Test
    @DisplayName("Допустим ход по совпадению числового номинала")
    void playMatchesNumber() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                1,
                List.of(
                        num(CardColor.BLUE, 2),
                        num(CardColor.YELLOW, 9),
                        num(CardColor.RED, 2)
                ));
        game.playCard(0, 0);
        assertEquals(Game.Phase.FINISHED, game.getPhase());
        assertEquals(CardColor.BLUE, game.getActiveColor());
    }

    @Test
    @DisplayName("Карта Пропуск хода пропускает следующего игрока")
    void skipEffectSkipsNextPlayer() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                2,
                List.of(
                        new Card(CardColor.RED, new StandardEffects.SkipEffect()), num(CardColor.BLUE, 1), num(CardColor.GREEN, 2),
                        num(CardColor.RED, 4), num(CardColor.BLUE, 3), num(CardColor.GREEN, 5),
                        num(CardColor.RED, 9)
                ));
        List<GameEvent> events = game.playCard(0, 0);
        assertEquals(2, game.getCurrentPlayerIndex());
        assertTrue(events.stream().anyMatch(e -> e instanceof GameEvent.PlayerSkipped ps && ps.playerName().equals("Боря")));
    }

    @Test
    @DisplayName("Карта Разворот меняет направление при 3+ игроках")
    void reverseChangesDirectionForThreePlayers() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                2,
                List.of(
                        new Card(CardColor.GREEN, new StandardEffects.ReverseEffect()), num(CardColor.BLUE, 1), num(CardColor.YELLOW, 2),
                        num(CardColor.RED, 4), num(CardColor.BLUE, 3), num(CardColor.GREEN, 5),
                        num(CardColor.GREEN, 8)
                ));
        game.playCard(0, 0);
        assertEquals(Game.Direction.COUNTER_CLOCKWISE, game.getDirection());
        assertEquals(2, game.getCurrentPlayerIndex());
    }

    @Test
    @DisplayName("Карта Разворот при игре вдвоём работает как Пропуск")
    void reverseActsLikeSkipForTwoPlayers() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                2,
                List.of(
                        new Card(CardColor.YELLOW, new StandardEffects.ReverseEffect()), num(CardColor.BLUE, 1),
                        num(CardColor.RED, 4), num(CardColor.BLUE, 3),
                        num(CardColor.YELLOW, 8)
                ));
        game.playCard(0, 0);
        assertEquals(0, game.getCurrentPlayerIndex());
    }

    @Test
    @DisplayName("Карта +2 заставляет следующего игрока взять 2 карты и пропустить ход")
    void drawTwoGivesTwoCardsAndSkips() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                2,
                List.of(
                        new Card(CardColor.RED, new StandardEffects.DrawTwoEffect()), num(CardColor.BLUE, 1), num(CardColor.YELLOW, 2),
                        num(CardColor.RED, 4), num(CardColor.BLUE, 3), num(CardColor.GREEN, 5),
                        num(CardColor.RED, 9),
                        num(CardColor.GREEN, 6), num(CardColor.YELLOW, 7)
                ));
        game.playCard(0, 0);
        assertEquals(2, game.getPendingDrawCount());
        game.acceptPendingDraw(1);
        assertEquals(4, game.getPlayer(1).getHandSize());
        assertEquals(2, game.getCurrentPlayerIndex());
    }

    @Test
    @DisplayName("Карта Смена цвета устанавливает выбранный цвет")
    void wildChangesColor() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                2,
                List.of(
                        new Card(null, new StandardEffects.WildEffect()), num(CardColor.BLUE, 1),
                        num(CardColor.RED, 4), num(CardColor.BLUE, 3),
                        num(CardColor.YELLOW, 8)
                ));
        game.playCard(0, 0, CardColor.GREEN);
        assertEquals(CardColor.GREEN, game.getActiveColor());
    }

    @Test
    @DisplayName("Карта +4 меняет цвет и выдаёт следующему игроку 4 карты")
    void wildDrawFourChangesColorAndDrawsFour() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                2,
                List.of(
                        new Card(null, new StandardEffects.WildDrawFourEffect()), num(CardColor.BLUE, 1), num(CardColor.YELLOW, 2),
                        num(CardColor.RED, 4), num(CardColor.BLUE, 3), num(CardColor.GREEN, 5),
                        num(CardColor.YELLOW, 8),
                        num(CardColor.RED, 1), num(CardColor.RED, 2), num(CardColor.RED, 3), num(CardColor.RED, 6)
                ));
        game.playCard(0, 0, CardColor.BLUE);
        assertEquals(CardColor.BLUE, game.getActiveColor());
        assertEquals(Game.Phase.AWAITING_CHALLENGE, game.getPhase());
        game.respondToChallenge(1, false);
        assertEquals(6, game.getPlayer(1).getHandSize());
        assertEquals(2, game.getCurrentPlayerIndex());
    }

    @Test
    @DisplayName("Добор неподходящей карты передаёт ход")
    void drawUnplayableCardAdvancesTurn() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                1,
                List.of(
                        num(CardColor.BLUE, 3), num(CardColor.GREEN, 4),
                        num(CardColor.RED, 9),
                        num(CardColor.YELLOW, 2)
                ));
        game.drawCard(0);
        assertEquals(Game.Phase.PLAYING, game.getPhase());
        assertEquals(2, game.getPlayer(0).getHandSize());
        assertEquals(1, game.getCurrentPlayerIndex());
    }

    @Test
    @DisplayName("Добор подходящей карты позволяет сразу сыграть её или спасовать")
    void drawPlayableCardAllowsPlayOrPass() {
        Game gamePlay = scriptedGame(
                List.of("Аня", "Боря"),
                1,
                List.of(
                        num(CardColor.BLUE, 3), num(CardColor.GREEN, 4),
                        num(CardColor.RED, 9),
                        num(CardColor.RED, 5)
                ));
        gamePlay.drawCard(0);
        assertEquals(Game.Phase.AFTER_DRAW, gamePlay.getPhase());
        gamePlay.playDrawnCard(0, null);
        assertEquals(1, gamePlay.getPlayer(0).getHandSize());
        assertEquals(1, gamePlay.getCurrentPlayerIndex());

        Game gamePass = scriptedGame(
                List.of("Аня", "Боря"),
                1,
                List.of(
                        num(CardColor.BLUE, 3), num(CardColor.GREEN, 4),
                        num(CardColor.RED, 9),
                        num(CardColor.RED, 5)
                ));
        gamePass.drawCard(0);
        gamePass.passTurn(0);
        assertEquals(Game.Phase.PLAYING, gamePass.getPhase());
        assertEquals(2, gamePass.getPlayer(0).getHandSize());
        assertEquals(1, gamePass.getCurrentPlayerIndex());
    }

    @Test
    @DisplayName("Объявление Уно защищает от штрафа, а забытое Уно штрафуется +2 картами")
    void unoDeclarationAndForgottenUnoPenalty() {
        Game safe = scriptedGame(
                List.of("Аня", "Боря"),
                2,
                List.of(
                        num(CardColor.RED, 1), num(CardColor.GREEN, 4),
                        num(CardColor.RED, 2), num(CardColor.BLUE, 5),
                        num(CardColor.RED, 9)
                ));
        safe.declareUno(0);
        safe.playCard(0, 0);
        assertFalse(safe.getPlayer(0).isUnoCatchable());
        assertThrows(InvalidMoveException.class, () -> safe.catchForgottenUno(1, 0));

        Game caught = scriptedGame(
                List.of("Аня", "Боря"),
                2,
                List.of(
                        num(CardColor.RED, 1), num(CardColor.GREEN, 4),
                        num(CardColor.RED, 2), num(CardColor.BLUE, 5),
                        num(CardColor.RED, 9),
                        num(CardColor.YELLOW, 6), num(CardColor.BLUE, 7)
                ));
        caught.playCard(0, 0);
        assertTrue(caught.getPlayer(0).isUnoCatchable());
        caught.catchForgottenUno(1, 0);
        assertEquals(3, caught.getPlayer(0).getHandSize());
    }

    @Test
    @DisplayName("Подсчёт очков в конце партии суммирует карты на руках проигравших")
    void finalScoringSumsRemainingCards() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                1,
                List.of(
                        num(CardColor.RED, 4),
                        new Card(CardColor.BLUE, new StandardEffects.SkipEffect()), // 20
                        new Card(null, new StandardEffects.WildEffect()),           // 50
                        num(CardColor.RED, 1)
                ));
        game.playCard(0, 0);
        assertEquals(Game.Phase.FINISHED, game.getPhase());
        assertEquals(0, game.getWinnerIndex());
        assertEquals(70, game.getWinnerRoundPoints());
    }
}
