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
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Дополнения Таска 3: накопление +2, оспаривание +4 и расширяемость (OCP)")
class StackingAndExtensibilityTest {

    private static Card num(CardColor color, int value) {
        return new Card(color, new StandardEffects.NumberEffect(value));
    }

    private static Game scriptedGame(List<String> players, int handSize, List<Card> drawOrderTopFirst) {
        List<Card> reversed = new ArrayList<>(drawOrderTopFirst);
        Collections.reverse(reversed);
        Game game = new Game(players, reversed, new Random(7L), handSize, false);
        game.start();
        return game;
    }

    @Test
    @DisplayName("Накопление штрафа +2 поверх +2 (цепочка +2 -> +4 -> +6) и добор всей суммы")
    void drawTwoStackingAccumulatesPenalty() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                2,
                List.of(
                        new Card(CardColor.RED, new StandardEffects.DrawTwoEffect()),
                        new Card(CardColor.BLUE, new StandardEffects.DrawTwoEffect()),
                        new Card(CardColor.GREEN, new StandardEffects.DrawTwoEffect()),
                        num(CardColor.YELLOW, 1), num(CardColor.YELLOW, 2), num(CardColor.YELLOW, 3),
                        num(CardColor.RED, 8),
                        num(CardColor.RED, 1), num(CardColor.RED, 2), num(CardColor.RED, 3),
                        num(CardColor.BLUE, 4), num(CardColor.BLUE, 5), num(CardColor.BLUE, 6)
                ));

        game.playCard(0, 0);
        assertEquals(2, game.getPendingDrawCount());

        game.playCard(1, 0);
        assertEquals(4, game.getPendingDrawCount());

        game.playCard(2, 0);
        assertEquals(6, game.getPendingDrawCount());
        assertEquals(0, game.getCurrentPlayerIndex());

        game.acceptPendingDraw(0);
        assertEquals(0, game.getPendingDrawCount());
        assertEquals(1 + 6, game.getPlayer(0).getHandSize());
        assertEquals(1, game.getCurrentPlayerIndex());
    }

    @Test
    @DisplayName("При активном штрафе +2 нельзя выложить обычную или дикую карту или вызвать drawCard")
    void cannotBypassPendingDrawPenalty() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                2,
                List.of(
                        new Card(CardColor.RED, new StandardEffects.DrawTwoEffect()), num(CardColor.RED, 5),
                        num(CardColor.YELLOW, 1), new Card(null, new StandardEffects.WildEffect()),
                        num(CardColor.RED, 3),
                        num(CardColor.BLUE, 8), num(CardColor.BLUE, 9)
                ));

        game.playCard(0, 0);
        assertEquals(2, game.getPendingDrawCount());
        assertThrows(InvalidMoveException.class, () -> game.playCard(1, 0));
        assertThrows(InvalidMoveException.class, () -> game.playCard(1, 1, CardColor.GREEN));
        assertThrows(InvalidMoveException.class, () -> game.drawCard(1));
    }

    @Test
    @DisplayName("Последняя карта +2 в руке сразу выдаёт штраф сопернику перед подсчётом очков")
    void lastCardDrawTwoAppliesPenaltyAndFinishes() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                1,
                List.of(
                        new Card(CardColor.RED, new StandardEffects.DrawTwoEffect()),
                        num(CardColor.BLUE, 5),
                        num(CardColor.RED, 9),
                        num(CardColor.GREEN, 8), num(CardColor.YELLOW, 7)
                ));

        game.playCard(0, 0);
        assertEquals(Game.Phase.FINISHED, game.getPhase());
        assertEquals(0, game.getWinnerIndex());
        assertEquals(3, game.getPlayer(1).getHandSize());
        assertEquals(5 + 8 + 7, game.getWinnerRoundPoints());
    }

    @Test
    @DisplayName("Отказ от оспаривания +4: следующий игрок берёт 4 карты и пропускает ход")
    void challengeDeclinedDrawsFourAndSkips() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                2,
                List.of(
                        new Card(null, new StandardEffects.WildDrawFourEffect()), num(CardColor.GREEN, 1), num(CardColor.YELLOW, 2),
                        num(CardColor.BLUE, 3), num(CardColor.GREEN, 4), num(CardColor.YELLOW, 5),
                        num(CardColor.RED, 9),
                        num(CardColor.RED, 1), num(CardColor.RED, 2), num(CardColor.RED, 3), num(CardColor.RED, 4)
                ));

        game.playCard(0, 0, CardColor.BLUE);
        assertEquals(Game.Phase.AWAITING_CHALLENGE, game.getPhase());

        List<GameEvent> events = game.respondToChallenge(1, false);
        assertEquals(Game.Phase.PLAYING, game.getPhase());
        assertEquals(6, game.getPlayer(1).getHandSize());
        assertEquals(2, game.getCurrentPlayerIndex());
        assertTrue(events.stream().anyMatch(e ->
                e instanceof GameEvent.ChallengeResolved cr && !cr.challenged() && cr.drawnCards() == 4));
    }

    @Test
    @DisplayName("Успешное оспаривание +4 (блеф раскрыт): сыгравший берёт 4 карты, ход у оспорившего")
    void challengeSucceedsWhenSuspectHeldPreviousColor() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                2,
                List.of(
                        new Card(null, new StandardEffects.WildDrawFourEffect()), num(CardColor.GREEN, 1), num(CardColor.YELLOW, 2),
                        num(CardColor.RED, 7),
                        num(CardColor.GREEN, 4), num(CardColor.YELLOW, 5),
                        num(CardColor.RED, 9),
                        num(CardColor.BLUE, 1), num(CardColor.BLUE, 2), num(CardColor.BLUE, 3), num(CardColor.BLUE, 4)
                ));

        game.playCard(0, 0, CardColor.GREEN);
        List<GameEvent> events = game.respondToChallenge(1, true);

        assertEquals(Game.Phase.PLAYING, game.getPhase());
        assertEquals(5, game.getPlayer(0).getHandSize());
        assertEquals(2, game.getPlayer(1).getHandSize());
        assertEquals(1, game.getCurrentPlayerIndex());
        assertTrue(events.stream().anyMatch(e ->
                e instanceof GameEvent.ChallengeResolved cr && cr.challenged() && cr.guilty() && cr.drawnCards() == 4));
    }

    @Test
    @DisplayName("Неудачное оспаривание +4 (другая дикая карта не считается нарушением): оспоривший берёт 6 карт")
    void challengeFailsEvenWithWildInSuspectHand() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                2,
                List.of(
                        new Card(null, new StandardEffects.WildDrawFourEffect()), num(CardColor.GREEN, 1), num(CardColor.YELLOW, 2),
                        new Card(null, new StandardEffects.WildEffect()),
                        num(CardColor.GREEN, 4), num(CardColor.YELLOW, 5),
                        num(CardColor.RED, 9),
                        num(CardColor.BLUE, 1), num(CardColor.BLUE, 2), num(CardColor.BLUE, 3),
                        num(CardColor.BLUE, 4), num(CardColor.BLUE, 5), num(CardColor.BLUE, 6)
                ));

        game.playCard(0, 0, CardColor.YELLOW);
        List<GameEvent> events = game.respondToChallenge(1, true);

        assertEquals(Game.Phase.PLAYING, game.getPhase());
        assertEquals(1, game.getPlayer(0).getHandSize());
        assertEquals(8, game.getPlayer(1).getHandSize());
        assertEquals(2, game.getCurrentPlayerIndex());
        assertTrue(events.stream().anyMatch(e ->
                e instanceof GameEvent.ChallengeResolved cr && cr.challenged() && !cr.guilty() && cr.drawnCards() == 6));
    }

    @Test
    @DisplayName("Последняя карта +4 после оспаривания завершает партию с учётом штрафа в очках")
    void lastCardWildDrawFourFinishesAfterChallenge() {
        Game game = scriptedGame(
                List.of("Аня", "Боря"),
                1,
                List.of(
                        new Card(null, new StandardEffects.WildDrawFourEffect()),
                        num(CardColor.BLUE, 4),
                        num(CardColor.RED, 9),
                        num(CardColor.GREEN, 1), num(CardColor.GREEN, 2), num(CardColor.GREEN, 3),
                        num(CardColor.GREEN, 4), num(CardColor.GREEN, 5), num(CardColor.GREEN, 6)
                ));

        game.playCard(0, 0, CardColor.GREEN);
        game.respondToChallenge(1, true);

        assertEquals(Game.Phase.FINISHED, game.getPhase());
        assertEquals(0, game.getWinnerIndex());
        assertEquals(4 + 1 + 2 + 3 + 4 + 5 + 6, game.getWinnerRoundPoints());
    }

    @Test
    @DisplayName("Ответить на оспаривание может только вызванный игрок")
    void wrongPlayerCannotRespondToChallenge() {
        Game game = scriptedGame(
                List.of("Аня", "Боря", "Вика"),
                1,
                List.of(
                        new Card(null, new StandardEffects.WildDrawFourEffect()), num(CardColor.GREEN, 1), num(CardColor.YELLOW, 2),
                        num(CardColor.RED, 9)
                ));

        game.playCard(0, 0, CardColor.BLUE);
        assertThrows(InvalidMoveException.class, () -> game.respondToChallenge(2, true));
        assertThrows(InvalidMoveException.class, () -> game.playCard(1, 0));
    }

    @Test
    @DisplayName("Добавление новой карты с новым эффектом (Землетрясение) не требует правки существующих классов")
    void customCardEffectWorksWithoutModifyingExistingClasses() throws IOException {
        final class EarthquakeEffect implements CardEffect {
            @Override
            public String getName() {
                return "Землетрясение";
            }

            @Override
            public int getPoints() {
                return 30;
            }

            @Override
            public boolean canPlay(Card self, TableState state) {
                if (state.getPendingDrawCount() > 0) {
                    return false;
                }
                return self.getColor() == state.getActiveColor()
                        || state.getTopCard().getEffect() instanceof EarthquakeEffect;
            }

            @Override
            public void apply(TurnContext context) {
                int current = context.getCurrentPlayerIndex();
                for (int i = 0; i < context.getPlayerCount(); i++) {
                    if (i != current) {
                        context.drawCardsForPlayer(i, 1);
                    }
                }
                context.emitCustomEvent("Все соперники берут по 1 карте от землетрясения!");
            }
        }

        Card earthquake = new Card(CardColor.RED, new EarthquakeEffect());
        List<Card> deck = new ArrayList<>(List.of(
                earthquake, num(CardColor.BLUE, 4), num(CardColor.GREEN, 7),
                num(CardColor.YELLOW, 1), num(CardColor.BLUE, 2), num(CardColor.GREEN, 3),
                num(CardColor.RED, 9),
                num(CardColor.YELLOW, 5), num(CardColor.YELLOW, 6)
        ));
        Collections.reverse(deck);

        Game game = new Game(List.of("Аня", "Боря", "Вика"), deck, new Random(1L), 2, false);
        game.start();

        List<GameEvent> events = game.playCard(0, 0);
        assertEquals(1, game.getPlayer(0).getHandSize());
        assertEquals(3, game.getPlayer(1).getHandSize());
        assertEquals(3, game.getPlayer(2).getHandSize());
        assertTrue(events.stream().anyMatch(e -> e instanceof GameEvent.CustomEffectApplied));
        assertTrue(ConsoleUI.formatEvent(events.get(0)).contains("Землетрясение"));

        List<Card> extendedStandard = new ArrayList<>(Deck.createStandardCards());
        extendedStandard.add(earthquake);
        extendedStandard.add(new Card(CardColor.BLUE, new EarthquakeEffect()));
        Game botGame = new Game(List.of("Бот-1", "Бот-2"), extendedStandard, new Random(77L), 7, true);
        try (PrintStream devNull = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
             BufferedReader emptyIn = new BufferedReader(new StringReader(""))) {
            ConsoleUI.run(botGame, Map.of(0, Bot.smart(), 1, Bot.random()), emptyIn, devNull);
        }
        assertEquals(Game.Phase.FINISHED, botGame.getPhase());
    }
}
