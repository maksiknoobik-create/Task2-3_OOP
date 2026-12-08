import java.util.List;
import java.util.Map;

/**
 * События, возвращаемые игровой механикой вместо прямого вывода в консоль.
 */
public sealed interface GameEvent permits
        GameEvent.GameStarted,
        GameEvent.CardPlayed,
        GameEvent.CardsDrawn,
        GameEvent.TurnPassed,
        GameEvent.DirectionReversed,
        GameEvent.PlayerSkipped,
        GameEvent.DeckReshuffled,
        GameEvent.DeckExhausted,
        GameEvent.UnoDeclared,
        GameEvent.UnoPenaltyApplied,
        GameEvent.ChallengeResolved,
        GameEvent.CustomEffectApplied,
        GameEvent.GameFinished {

    /** Партия началась, карты розданы и открыта стартовая карта. */
    record GameStarted(List<String> playerNames, Card initialTopCard, CardColor initialColor, long seed)
            implements GameEvent {
    }

    /** Игрок выложил карту на стол. */
    record CardPlayed(String playerName, Card card, CardColor activeColor) implements GameEvent {
    }

    /** Игрок взял карты из колоды (обычный добор или штраф). */
    record CardsDrawn(String playerName, int count, boolean penalty) implements GameEvent {
    }

    /** Игрок оставил вытянутую карту себе и передал ход. */
    record TurnPassed(String playerName) implements GameEvent {
    }

    /** Направление хода изменено на противоположное. */
    record DirectionReversed(Game.Direction newDirection) implements GameEvent {
    }

    /** Следующий игрок пропустил ход. */
    record PlayerSkipped(String playerName) implements GameEvent {
    }

    /** Стопка сброса перетасована обратно в колоду добора. */
    record DeckReshuffled(int cardsReturned) implements GameEvent {
    }

    /** В колоде и сбросе больше нет свободных карт для добора. */
    record DeckExhausted(String playerName) implements GameEvent {
    }

    /** Игрок объявил «Уно». */
    record UnoDeclared(String playerName) implements GameEvent {
    }

    /** Игрок оштрафован за забытое объявление «Уно». */
    record UnoPenaltyApplied(String targetName, String reporterName, int penaltyCards) implements GameEvent {
    }

    /** Завершена проверка оспаривания карты смены цвета (+4). */
    record ChallengeResolved(
            String challengerName,
            String suspectName,
            boolean challenged,
            boolean guilty,
            int drawnCards,
            String penalizedPlayerName) implements GameEvent {
    }

    /** Сработал дополнительный или пользовательский эффект карты. */
    record CustomEffectApplied(String cardName, String description) implements GameEvent {
    }

    /** Партия завершена и подсчитаны очки победителя. */
    record GameFinished(
            String winnerName,
            int roundPoints,
            Map<String, Integer> remainingPointsByPlayer,
            boolean stalemate) implements GameEvent {
    }
}
