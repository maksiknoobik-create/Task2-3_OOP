import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

/**
 * Основной игровой движок «Уно».
 * <p>
 * Управляет раздачей, проверкой допустимости ходов, применением эффектов, добором,
 * перетасовкой сброса, объявлением «Уно» и подсчётом очков.
 * Не печатает в консоль — возвращает события {@link GameEvent} и предоставляет состояние только для чтения.
 */
public final class Game implements CardEffect.TableState {

    /** Текущая фаза игровой партии. */
    public enum Phase {
        NOT_STARTED,
        PLAYING,
        AFTER_DRAW,
        AWAITING_CHALLENGE,
        FINISHED
    }

    /**
     * Данные активного оспаривания карты смены цвета (+4).
     *
     * @param challengerIndex          индекс игрока, принимающего решение об оспаривании
     * @param suspectIndex             индекс игрока, выложившего карту +4
     * @param previousActiveColor      цвет стола до розыгрыша карты +4
     * @param baseDrawCount            штраф при согласии (обычно 4)
     * @param failedChallengeDrawCount штраф при неудачном оспаривании (обычно 6)
     */
    public record ChallengeInfo(
            int challengerIndex,
            int suspectIndex,
            CardColor previousActiveColor,
            int baseDrawCount,
            int failedChallengeDrawCount) {
    }

    /** Направление передачи хода. */
    public enum Direction {
        CLOCKWISE(1, "По часовой"),
        COUNTER_CLOCKWISE(-1, "Против часовой");

        private final int step;
        private final String displayName;

        Direction(int step, String displayName) {
            this.step = step;
            this.displayName = displayName;
        }

        /**
         * Возвращает шаг индекса (+1 или -1).
         *
         * @return шаг
         */
        public int getStep() {
            return step;
        }

        /**
         * Возвращает название направления.
         *
         * @return название направления
         */
        public String getDisplayName() {
            return displayName;
        }

        /**
         * Возвращает противоположное направление хода.
         *
         * @return обратное направление
         */
        public Direction reversed() {
            return this == CLOCKWISE ? COUNTER_CLOCKWISE : CLOCKWISE;
        }
    }

    /** Доступное только для чтения представление игрока и его карт. */
    public static final class Player {
        private final int index;
        private final String name;
        private final List<Card> hand = new ArrayList<>();
        private boolean unoDeclared;

        private Player(int index, String name) {
            this.index = index;
            this.name = name;
        }

        /** @return индекс игрока (с 0) */
        public int getIndex() {
            return index;
        }

        /** @return имя игрока */
        public String getName() {
            return name;
        }

        /** @return неизменяемый список карт на руке */
        public List<Card> getHand() {
            return Collections.unmodifiableList(hand);
        }

        /** @return число карт в руке */
        public int getHandSize() {
            return hand.size();
        }

        /** @return {@code true}, если игрок объявил «Уно» */
        public boolean isUnoDeclared() {
            return unoDeclared;
        }

        /** @return {@code true}, если у игрока 1 карта без объявления «Уно» */
        public boolean isUnoCatchable() {
            return hand.size() == 1 && !unoDeclared;
        }

        /** @return сумма очков всех карт на руке */
        public int getPointsInHand() {
            int sum = 0;
            for (Card card : hand) {
                sum += card.getPoints();
            }
            return sum;
        }

        private void addCard(Card card) {
            hand.add(card);
        }

        private Card getCard(int cardIndex) {
            return hand.get(cardIndex);
        }

        private void removeCardAt(int cardIndex) {
            hand.remove(cardIndex);
        }

        private int indexOfCardReference(Card card) {
            for (int i = hand.size() - 1; i >= 0; i--) {
                if (hand.get(i) == card) {
                    return i;
                }
            }
            return -1;
        }

        private boolean hasColorCard(CardColor color) {
            for (Card card : hand) {
                if (card.getColor() == color) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final int DEFAULT_HAND_SIZE = 7;
    private static final int MIN_PLAYERS = 2;
    private static final int MAX_PLAYERS = 10;
    private static final int UNO_FORGOT_PENALTY = 2;

    private final List<Player> players;
    private final Deck deck;
    private final Random random;
    private final long seed;
    private final int initialHandSize;
    private final boolean shuffleOnStart;
    private final List<GameEvent> history = new ArrayList<>();

    private Phase phase = Phase.NOT_STARTED;
    private CardColor activeColor;
    private Direction direction = Direction.CLOCKWISE;
    private int currentPlayerIndex;
    private int pendingDrawCount;
    private Card drawnCardForDecision;
    private ChallengeInfo pendingChallenge;
    private Integer winnerIndex;
    private int winnerRoundPoints;
    private int consecutiveStalematePasses;

    /**
     * Создаёт стандартную партию из 108 карт с раздачей по 7 карт и заданным зерном ГСЧ.
     *
     * @param playerNames список имён игроков (от 2 до 10 уникальных имён)
     * @param seed        зерно генератора случайных чисел
     */
    public Game(List<String> playerNames, long seed) {
        this(playerNames, Deck.createStandardCards(), new Random(seed), seed, DEFAULT_HAND_SIZE, true);
    }

    /**
     * Создаёт партию с пользовательской колодой, размером стартовой руки и флагом перемешивания.
     *
     * @param playerNames     список имён игроков
     * @param cards           карты колоды
     * @param random          единый генератор случайных чисел партии
     * @param initialHandSize начальное число карт на руке
     * @param shuffleOnStart  перемешивать ли колоду при старте
     */
    public Game(
            List<String> playerNames,
            List<Card> cards,
            Random random,
            int initialHandSize,
            boolean shuffleOnStart) {
        this(playerNames, cards, random, 0L, initialHandSize, shuffleOnStart);
    }

    /**
     * Полный конструктор партии с явной передачей генератора и значения зерна.
     *
     * @param playerNames     список имён игроков
     * @param cards           карты колоды
     * @param random          единый генератор случайных чисел
     * @param seed            значение зерна для события старта
     * @param initialHandSize начальное число карт у каждого игрока
     * @param shuffleOnStart  перемешивать ли колоду при старте
     */
    public Game(
            List<String> playerNames,
            List<Card> cards,
            Random random,
            long seed,
            int initialHandSize,
            boolean shuffleOnStart) {
        Objects.requireNonNull(playerNames, "Список игроков не может быть null");
        Objects.requireNonNull(cards, "Список карт не может быть null");
        this.random = Objects.requireNonNull(random, "Генератор случайных чисел не может быть null");
        if (playerNames.size() < MIN_PLAYERS || playerNames.size() > MAX_PLAYERS) {
            throw new IllegalArgumentException("Число игроков должно быть от 2 до 10");
        }
        if (initialHandSize < 1) {
            throw new IllegalArgumentException("Стартовый размер руки должен быть >= 1");
        }
        this.players = createPlayers(playerNames);
        this.deck = new Deck(cards, random);
        this.seed = seed;
        this.initialHandSize = initialHandSize;
        this.shuffleOnStart = shuffleOnStart;
    }

    private static List<Player> createPlayers(List<String> names) {
        List<Player> list = new ArrayList<>(names.size());
        Set<String> unique = new HashSet<>();
        for (int i = 0; i < names.size(); i++) {
            String raw = names.get(i);
            if (raw == null || raw.isBlank()) {
                throw new IllegalArgumentException("Имя игрока не может быть пустым");
            }
            String trimmed = raw.trim();
            if (!unique.add(trimmed)) {
                throw new IllegalArgumentException("Имена игроков должны быть уникальными: " + trimmed);
            }
            list.add(new Player(i, trimmed));
        }
        return list;
    }

    /**
     * Возвращает единый генератор случайных чисел партии.
     *
     * @return генератор {@link Random}
     */
    public Random getRandom() {
        return random;
    }

    /**
     * Запускает партию: перемешивает колоду, раздаёт карты игрокам и открывает стартовую карту.
     *
     * @return события старта партии
     */
    public List<GameEvent> start() {
        if (phase != Phase.NOT_STARTED) {
            throw new InvalidMoveException("Партия уже запущена");
        }
        int required = players.size() * initialHandSize + 1;
        if (deck.getDrawPileSize() < required) {
            throw new IllegalStateException("Недостаточно карт для раздачи: нужно " + required);
        }
        if (shuffleOnStart) {
            deck.shuffle();
        }
        for (int round = 0; round < initialHandSize; round++) {
            for (Player player : players) {
                player.addCard(deck.draw().card());
            }
        }
        Card starter = drawStarterCard();
        deck.discard(starter);
        this.activeColor = starter.getColor() != null
                ? starter.getColor()
                : CardColor.values()[random.nextInt(CardColor.values().length)];
        this.phase = Phase.PLAYING;
        this.currentPlayerIndex = 0;

        List<String> names = players.stream().map(Player::getName).toList();
        return recordEvents(List.of(new GameEvent.GameStarted(names, starter, activeColor, seed)));
    }

    private Card drawStarterCard() {
        Card candidate = deck.draw().card();
        if (!shuffleOnStart) {
            return candidate;
        }
        int maxAttempts = deck.getDrawPileSize() + 1;
        for (int i = 0; i < maxAttempts && candidate.requiresColorChoice(); i++) {
            deck.returnToDrawPileAndShuffle(candidate);
            candidate = deck.draw().card();
        }
        return candidate;
    }

    /**
     * Выкладывает карту из руки текущего игрока без выбора цвета.
     *
     * @param playerIndex индекс игрока
     * @param cardIndex   индекс карты в руке
     * @return список событий хода
     */
    public List<GameEvent> playCard(int playerIndex, int cardIndex) {
        return playCard(playerIndex, cardIndex, null);
    }

    /**
     * Выкладывает карту из руки текущего игрока (с выбором цвета для диких карт).
     *
     * @param playerIndex индекс игрока
     * @param cardIndex   индекс карты в руке
     * @param chosenColor выбранный цвет (или {@code null})
     * @return список событий хода
     */
    public List<GameEvent> playCard(int playerIndex, int cardIndex, CardColor chosenColor) {
        requirePhase(Phase.PLAYING, "Сейчас нельзя выложить карту с руки");
        requireCurrentPlayer(playerIndex);
        Player player = players.get(playerIndex);
        if (cardIndex < 0 || cardIndex >= player.getHandSize()) {
            throw new InvalidMoveException("Некорректный индекс карты: " + cardIndex);
        }
        return executeCardPlay(player, cardIndex, chosenColor);
    }

    /**
     * Вытягивает одну карту при отсутствии хода.
     * Если вытянутая карта подходит, партия переходит в фазу {@link Phase#AFTER_DRAW}.
     *
     * @param playerIndex индекс текущего игрока
     * @return список событий хода
     */
    public List<GameEvent> drawCard(int playerIndex) {
        requirePhase(Phase.PLAYING, "Добор возможен только в основной фазе хода");
        requireCurrentPlayer(playerIndex);
        if (pendingDrawCount > 0) {
            throw new InvalidMoveException(
                    "На столе активен штраф +" + pendingDrawCount + ". Выложите +2 или заберите штраф");
        }

        Player player = players.get(playerIndex);
        List<GameEvent> events = new ArrayList<>();
        Deck.DrawResult result = deck.draw();
        if (result.reshuffledCount() > 0) {
            events.add(new GameEvent.DeckReshuffled(result.reshuffledCount()));
        }
        if (result.card() == null) {
            events.add(new GameEvent.DeckExhausted(player.getName()));
            consecutiveStalematePasses++;
            if (consecutiveStalematePasses >= players.size()) {
                finishGame(findLowestPointsPlayerIndex(), true, events);
            } else {
                currentPlayerIndex = nextIndex(currentPlayerIndex, 1);
            }
            return recordEvents(events);
        }

        Card drawn = result.card();
        consecutiveStalematePasses = 0;
        player.addCard(drawn);
        player.unoDeclared = false;
        events.add(new GameEvent.CardsDrawn(player.getName(), 1, false));

        if (drawn.canPlayOn(this)) {
            this.drawnCardForDecision = drawn;
            this.phase = Phase.AFTER_DRAW;
        } else {
            this.currentPlayerIndex = nextIndex(currentPlayerIndex, 1);
        }
        return recordEvents(events);
    }

    /**
     * Немедленно разыгрывает карту, вытянутую на этапе {@link Phase#AFTER_DRAW}.
     *
     * @param playerIndex индекс текущего игрока
     * @param chosenColor выбранный цвет (если карта дикая)
     * @return список событий хода
     */
    public List<GameEvent> playDrawnCard(int playerIndex, CardColor chosenColor) {
        requirePhase(Phase.AFTER_DRAW, "Нет вытянутой карты для немедленного хода");
        requireCurrentPlayer(playerIndex);
        Player player = players.get(playerIndex);
        int exactIndex = player.indexOfCardReference(drawnCardForDecision);
        if (exactIndex < 0) {
            throw new InvalidMoveException("Вытянутая карта не найдена в руке");
        }
        validateCardPlay(player.getCard(exactIndex), chosenColor);
        this.drawnCardForDecision = null;
        this.phase = Phase.PLAYING;
        return executeCardPlay(player, exactIndex, chosenColor);
    }

    /**
     * Отказывается от розыгрыша вытянутой карты в фазе {@link Phase#AFTER_DRAW} и передаёт ход.
     *
     * @param playerIndex индекс текущего игрока
     * @return список событий хода
     */
    public List<GameEvent> passTurn(int playerIndex) {
        requirePhase(Phase.AFTER_DRAW, "Пас доступен только после добора пригодной карты");
        requireCurrentPlayer(playerIndex);
        this.drawnCardForDecision = null;
        this.phase = Phase.PLAYING;
        this.currentPlayerIndex = nextIndex(currentPlayerIndex, 1);
        return recordEvents(List.of(new GameEvent.TurnPassed(players.get(playerIndex).getName())));
    }

    /**
     * Забирает накопленный штраф (например, от карты или цепочки {@code +2}) и завершает свой ход.
     *
     * @param playerIndex индекс текущего игрока
     * @return список событий хода
     */
    public List<GameEvent> acceptPendingDraw(int playerIndex) {
        requirePhase(Phase.PLAYING, "Забрать накопленный штраф можно только в свой ход");
        requireCurrentPlayer(playerIndex);
        if (pendingDrawCount <= 0) {
            throw new InvalidMoveException("Сейчас нет активного накопленного штрафа");
        }
        Player player = players.get(playerIndex);
        int amount = pendingDrawCount;
        pendingDrawCount = 0;

        List<GameEvent> events = new ArrayList<>();
        drawCards(player, amount, true, true, events);
        currentPlayerIndex = nextIndex(currentPlayerIndex, 1);
        return recordEvents(events);
    }

    /**
     * Принимает решение по оспариванию карты смены цвета (+4) с проверкой руки сыгравшего.
     *
     * @param playerIndex индекс следующего игрока, которому адресован штраф
     * @param challenge   {@code true} — оспорить с проверкой руки, {@code false} — принять штраф 4 карты
     * @return список событий разрешения спора
     */
    public List<GameEvent> respondToChallenge(int playerIndex, boolean challenge) {
        requirePhase(Phase.AWAITING_CHALLENGE, "Сейчас нет активного оспаривания карты смены цвета");
        if (playerIndex != pendingChallenge.challengerIndex()) {
            throw new InvalidMoveException(
                    "Решение должен принять игрок " + players.get(pendingChallenge.challengerIndex()).getName());
        }

        ChallengeInfo info = this.pendingChallenge;
        Player challenger = players.get(info.challengerIndex());
        Player suspect = players.get(info.suspectIndex());
        List<GameEvent> events = new ArrayList<>();

        if (!challenge) {
            int drawn = drawCards(challenger, info.baseDrawCount(), true, false, events);
            events.add(new GameEvent.ChallengeResolved(
                    challenger.getName(), suspect.getName(), false, false, drawn, challenger.getName()));
            this.pendingChallenge = null;
            if (suspect.getHandSize() == 0) {
                finishGame(suspect.getIndex(), false, events);
            } else {
                this.phase = Phase.PLAYING;
                this.currentPlayerIndex = nextIndex(challenger.getIndex(), 1);
            }
            return recordEvents(events);
        }

        boolean guilty = suspect.hasColorCard(info.previousActiveColor());
        if (guilty) {
            int drawn = drawCards(suspect, info.baseDrawCount(), true, false, events);
            events.add(new GameEvent.ChallengeResolved(
                    challenger.getName(), suspect.getName(), true, true, drawn, suspect.getName()));
            this.pendingChallenge = null;
            this.phase = Phase.PLAYING;
            this.currentPlayerIndex = challenger.getIndex();
        } else {
            int drawn = drawCards(challenger, info.failedChallengeDrawCount(), true, false, events);
            events.add(new GameEvent.ChallengeResolved(
                    challenger.getName(), suspect.getName(), true, false, drawn, challenger.getName()));
            this.pendingChallenge = null;
            if (suspect.getHandSize() == 0) {
                finishGame(suspect.getIndex(), false, events);
            } else {
                this.phase = Phase.PLAYING;
                this.currentPlayerIndex = nextIndex(challenger.getIndex(), 1);
            }
        }
        return recordEvents(events);
    }

    /**
     * Фиксирует объявление «Уно» для игрока с 1 картой (или с 2 картами перед своим ходом).
     *
     * @param playerIndex индекс игрока
     * @return список событий
     */
    public List<GameEvent> declareUno(int playerIndex) {
        requireActiveGame();
        validatePlayerIndex(playerIndex);
        Player player = players.get(playerIndex);
        if (player.isUnoDeclared()) {
            throw new InvalidMoveException("Игрок " + player.getName() + " уже объявил «Уно»");
        }
        boolean hasOne = player.getHandSize() == 1;
        boolean beforeSecondToLast = player.getHandSize() == 2
                && currentPlayerIndex == playerIndex
                && phase == Phase.PLAYING;
        if (!hasOne && !beforeSecondToLast) {
            throw new InvalidMoveException("Объявить «Уно» можно только с 1 картой или перед ходом с 2 картами");
        }
        player.unoDeclared = true;
        return recordEvents(List.of(new GameEvent.UnoDeclared(player.getName())));
    }

    /**
     * Штрафует игрока с 1 картой без объявления «Уно» на 2 карты.
     *
     * @param reporterIndex индекс заметившего игрока
     * @param targetIndex   индекс нарушителя
     * @return список событий
     */
    public List<GameEvent> catchForgottenUno(int reporterIndex, int targetIndex) {
        requireActiveGame();
        validatePlayerIndex(reporterIndex);
        validatePlayerIndex(targetIndex);
        if (reporterIndex == targetIndex) {
            throw new InvalidMoveException("Нельзя оштрафовать самого себя");
        }
        Player target = players.get(targetIndex);
        if (!target.isUnoCatchable()) {
            throw new InvalidMoveException("Игрока " + target.getName() + " сейчас нельзя поймать на «Уно»");
        }
        List<GameEvent> events = new ArrayList<>();
        int drawn = drawCards(target, UNO_FORGOT_PENALTY, true, false, events);
        target.unoDeclared = false;
        events.add(new GameEvent.UnoPenaltyApplied(target.getName(), players.get(reporterIndex).getName(), drawn));
        return recordEvents(events);
    }

    private void validateCardPlay(Card card, CardColor chosenColor) {
        if (!card.canPlayOn(this)) {
            throw new InvalidMoveException(
                    "Карту " + card + " нельзя выложить на " + getTopCard()
                            + " (активный цвет: " + activeColor.getDisplayName() + ")");
        }
        if (card.requiresColorChoice() && chosenColor == null) {
            throw new InvalidMoveException("Для карты " + card + " необходимо выбрать цвет");
        }
    }

    private List<GameEvent> executeCardPlay(Player player, int cardIndex, CardColor chosenColor) {
        Card card = player.getCard(cardIndex);
        validateCardPlay(card, chosenColor);

        consecutiveStalematePasses = 0;
        player.removeCardAt(cardIndex);
        if (player.getHandSize() != 1) {
            player.unoDeclared = false;
        }

        CardColor previousColor = this.activeColor;
        deck.discard(card);
        if (card.getColor() != null) {
            this.activeColor = card.getColor();
        }

        List<GameEvent> effectEvents = new ArrayList<>();
        ActiveTurnContext context = new ActiveTurnContext(card, previousColor, chosenColor, effectEvents);
        card.getEffect().apply(context);

        List<GameEvent> turnEvents = new ArrayList<>();
        turnEvents.add(new GameEvent.CardPlayed(player.getName(), card, this.activeColor));
        turnEvents.addAll(effectEvents);

        if (player.getHandSize() == 0) {
            if (phase == Phase.AWAITING_CHALLENGE) {
                currentPlayerIndex = pendingChallenge.challengerIndex();
                return recordEvents(turnEvents);
            }
            if (pendingDrawCount > 0) {
                int targetIdx = nextIndex(player.getIndex(), 1 + context.extraSkips);
                int penalty = pendingDrawCount;
                pendingDrawCount = 0;
                drawCards(players.get(targetIdx), penalty, true, true, turnEvents);
            }
            finishGame(player.getIndex(), false, turnEvents);
            return recordEvents(turnEvents);
        }

        if (phase == Phase.AWAITING_CHALLENGE) {
            currentPlayerIndex = pendingChallenge.challengerIndex();
            return recordEvents(turnEvents);
        }

        currentPlayerIndex = nextIndex(currentPlayerIndex, 1 + context.extraSkips);
        return recordEvents(turnEvents);
    }

    private int drawCards(
            Player player,
            int count,
            boolean penalty,
            boolean emitDrawEvent,
            List<GameEvent> events) {
        int drawnTotal = 0;
        for (int i = 0; i < count; i++) {
            Deck.DrawResult result = deck.draw();
            if (result.reshuffledCount() > 0) {
                events.add(new GameEvent.DeckReshuffled(result.reshuffledCount()));
            }
            if (result.card() == null) {
                events.add(new GameEvent.DeckExhausted(player.getName()));
                break;
            }
            player.addCard(result.card());
            drawnTotal++;
        }
        if (drawnTotal > 0) {
            consecutiveStalematePasses = 0;
            if (player.getHandSize() != 1) {
                player.unoDeclared = false;
            }
            if (emitDrawEvent) {
                events.add(new GameEvent.CardsDrawn(player.getName(), drawnTotal, penalty));
            }
        }
        return drawnTotal;
    }

    private void finishGame(int winnerIdx, boolean stalemate, List<GameEvent> events) {
        Map<String, Integer> pointsByPlayer = new LinkedHashMap<>();
        int totalPoints = 0;
        for (Player p : players) {
            int pts = p.getPointsInHand();
            pointsByPlayer.put(p.getName(), pts);
            if (p.getIndex() != winnerIdx) {
                totalPoints += pts;
            }
        }
        this.winnerIndex = winnerIdx;
        this.winnerRoundPoints = totalPoints;
        this.phase = Phase.FINISHED;
        this.drawnCardForDecision = null;
        this.pendingChallenge = null;
        this.pendingDrawCount = 0;
        events.add(new GameEvent.GameFinished(
                players.get(winnerIdx).getName(),
                totalPoints,
                Collections.unmodifiableMap(pointsByPlayer),
                stalemate));
    }

    private int findLowestPointsPlayerIndex() {
        int best = 0;
        for (int i = 1; i < players.size(); i++) {
            Player candidate = players.get(i);
            Player curr = players.get(best);
            if (candidate.getPointsInHand() < curr.getPointsInHand()
                    || (candidate.getPointsInHand() == curr.getPointsInHand()
                    && candidate.getHandSize() < curr.getHandSize())) {
                best = i;
            }
        }
        return best;
    }

    private int nextIndex(int from, int steps) {
        int size = players.size();
        int raw = (from + steps * direction.getStep()) % size;
        return raw < 0 ? raw + size : raw;
    }

    private void requirePhase(Phase expected, String msg) {
        if (phase != expected) {
            throw new InvalidMoveException(msg + " (текущая фаза: " + phase + ")");
        }
    }

    private void requireActiveGame() {
        if (phase == Phase.NOT_STARTED || phase == Phase.FINISHED) {
            throw new InvalidMoveException("Действие недоступно в фазе " + phase);
        }
    }

    private void requireCurrentPlayer(int playerIndex) {
        validatePlayerIndex(playerIndex);
        if (playerIndex != currentPlayerIndex) {
            throw new InvalidMoveException("Сейчас ход игрока " + players.get(currentPlayerIndex).getName());
        }
    }

    private void validatePlayerIndex(int playerIndex) {
        if (playerIndex < 0 || playerIndex >= players.size()) {
            throw new InvalidMoveException("Некорректный индекс игрока: " + playerIndex);
        }
    }

    private List<GameEvent> recordEvents(List<GameEvent> events) {
        history.addAll(events);
        return Collections.unmodifiableList(new ArrayList<>(events));
    }

    /** @return неизменяемый журнал всех событий партии */
    public List<GameEvent> getHistory() {
        return Collections.unmodifiableList(history);
    }

    /** @return текущая фаза партии */
    public Phase getPhase() {
        return phase;
    }

    @Override
    public Card getTopCard() {
        return deck.getTopDiscard();
    }

    @Override
    public CardColor getActiveColor() {
        return activeColor;
    }

    @Override
    public int getPendingDrawCount() {
        return pendingDrawCount;
    }

    /** @return данные активного оспаривания +4 или {@code null} */
    public ChallengeInfo getPendingChallenge() {
        return pendingChallenge;
    }

    /** @return текущее направление хода */
    public Direction getDirection() {
        return direction;
    }

    /** @return индекс текущего игрока */
    public int getCurrentPlayerIndex() {
        return currentPlayerIndex;
    }

    /** @return текущий игрок */
    public Player getCurrentPlayer() {
        return players.get(currentPlayerIndex);
    }

    /** @return неизменяемый список игроков */
    public List<Player> getPlayers() {
        return Collections.unmodifiableList(players);
    }

    /**
     * Возвращает игрока по индексу.
     *
     * @param index индекс игрока
     * @return представление игрока
     */
    public Player getPlayer(int index) {
        validatePlayerIndex(index);
        return players.get(index);
    }

    /**
     * Возвращает индексы карт игрока, допустимых к выкладыванию на текущем ходу.
     *
     * @param playerIndex индекс игрока
     * @return список индексов допустимых карт
     */
    public List<Integer> getPlayableCardIndices(int playerIndex) {
        validatePlayerIndex(playerIndex);
        if (phase == Phase.NOT_STARTED || phase == Phase.FINISHED || phase == Phase.AWAITING_CHALLENGE) {
            return List.of();
        }
        if (phase == Phase.AFTER_DRAW) {
            if (playerIndex != currentPlayerIndex || drawnCardForDecision == null) {
                return List.of();
            }
            int idx = players.get(playerIndex).indexOfCardReference(drawnCardForDecision);
            return idx >= 0 && drawnCardForDecision.canPlayOn(this) ? List.of(idx) : List.of();
        }
        Player player = players.get(playerIndex);
        List<Integer> playable = new ArrayList<>();
        for (int i = 0; i < player.getHandSize(); i++) {
            if (player.getCard(i).canPlayOn(this)) {
                playable.add(i);
            }
        }
        return Collections.unmodifiableList(playable);
    }

    /** @return вытянутая карта в фазе {@link Phase#AFTER_DRAW} или {@code null} */
    public Card getDrawnCardForDecision() {
        return drawnCardForDecision;
    }

    /** @return размер закрытой колоды добора */
    public int getDrawPileSize() {
        return deck.getDrawPileSize();
    }

    /** @return размер стопки сброса */
    public int getDiscardPileSize() {
        return deck.getDiscardPileSize();
    }

    /** @return индекс победителя или {@code null} */
    public Integer getWinnerIndex() {
        return winnerIndex;
    }

    /** @return победитель или {@code null} */
    public Player getWinner() {
        return winnerIndex == null ? null : players.get(winnerIndex);
    }

    /** @return очки, набранные победителем за партию */
    public int getWinnerRoundPoints() {
        return winnerRoundPoints;
    }

    private final class ActiveTurnContext implements CardEffect.TurnContext {

        private final Card playedCard;
        private final CardColor previousActiveColor;
        private final CardColor chosenColor;
        private final List<GameEvent> events;
        private int extraSkips;

        private ActiveTurnContext(
                Card playedCard,
                CardColor previousActiveColor,
                CardColor chosenColor,
                List<GameEvent> events) {
            this.playedCard = playedCard;
            this.previousActiveColor = previousActiveColor;
            this.chosenColor = chosenColor;
            this.events = events;
        }

        @Override
        public CardColor getPreviousActiveColor() {
            return previousActiveColor;
        }

        @Override
        public CardColor getChosenColor() {
            return chosenColor;
        }

        @Override
        public void setActiveColor(CardColor color) {
            if (color == null) {
                throw new InvalidMoveException("Цвет не может быть null");
            }
            activeColor = color;
        }

        @Override
        public void reverseDirection() {
            direction = direction.reversed();
            events.add(new GameEvent.DirectionReversed(direction));
            if (players.size() == 2) {
                skipNextPlayer();
            }
        }

        @Override
        public void skipNextPlayer() {
            int skippedIdx = nextIndex(currentPlayerIndex, 1 + extraSkips);
            extraSkips++;
            events.add(new GameEvent.PlayerSkipped(players.get(skippedIdx).getName()));
        }

        @Override
        public void drawForNextPlayerAndSkip(int count) {
            int targetIdx = nextIndex(currentPlayerIndex, 1 + extraSkips);
            extraSkips++;
            drawCards(players.get(targetIdx), count, true, true, events);
            events.add(new GameEvent.PlayerSkipped(players.get(targetIdx).getName()));
        }

        @Override
        public void addPendingDraw(int count) {
            if (count <= 0) {
                throw new IllegalArgumentException("Штраф добора должен быть положительным");
            }
            pendingDrawCount += count;
        }

        @Override
        public void initiateDrawChallenge(int baseDraw, int failedChallengeDraw, CardColor previousColor) {
            int challengerIdx = nextIndex(currentPlayerIndex, 1 + extraSkips);
            pendingChallenge = new ChallengeInfo(
                    challengerIdx,
                    currentPlayerIndex,
                    previousColor,
                    baseDraw,
                    failedChallengeDraw);
            phase = Phase.AWAITING_CHALLENGE;
        }

        @Override
        public int getCurrentPlayerIndex() {
            return currentPlayerIndex;
        }

        @Override
        public int getNextPlayerIndex() {
            return nextIndex(currentPlayerIndex, 1 + extraSkips);
        }

        @Override
        public int getPlayerCount() {
            return players.size();
        }

        @Override
        public void drawCardsForPlayer(int playerIndex, int count) {
            validatePlayerIndex(playerIndex);
            if (count <= 0) {
                throw new IllegalArgumentException("Число добираемых карт должно быть положительным");
            }
            drawCards(players.get(playerIndex), count, true, true, events);
        }

        @Override
        public void emitCustomEvent(String description) {
            Objects.requireNonNull(description, "Описание события не может быть null");
            events.add(new GameEvent.CustomEffectApplied(playedCard.getEffect().getName(), description));
        }
    }
}
